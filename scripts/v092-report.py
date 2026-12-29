"""Produce the local v0.9.2 report from audited programs and fixed comparison groups."""
from collections import Counter, defaultdict
from pathlib import Path
import hashlib
import itertools
import json
import statistics
import sys


def load(path):
    return json.loads(path.read_text())


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def authenticate(run, certificate, receipt):
    path = (run / certificate).resolve(strict=True)
    if not path.is_relative_to(run) or sha(path) != receipt["sourceSha256"]:
        raise ValueError(f"Unmatched native receipt: {certificate}")
    decision = receipt["decision"]
    if decision["status"] == "VERIFIED" and (decision["axioms"] or decision["forbidden"]):
        raise ValueError(f"Unexpected dependencies: {certificate}")


def summarize(run, trials):
    groups = defaultdict(Counter)
    levels = defaultdict(lambda: defaultdict(Counter))
    wins = defaultdict(dict)
    for trial in trials:
        goal = trial["goal"]
        arm = trial["arm"]
        label = goal["role"] + "/" + arm
        group = groups[label]
        result = trial["result"]
        group["goals"] += 1
        passed = result is not None and result["status"] == "VERIFIED"
        group["proved"] += passed
        wins[label][goal["key"]] = (goal["site"], passed)
        level = levels[label][goal["band"] or goal["family"]]
        level["goals"] += 1
        level["proved"] += passed
        if result is None:
            if trial["finite"] is None or trial["finite"]["counterexample"] is None:
                raise ValueError("Missing explanation for a conjecture skipped by the prover")
            group["sampledRefutations"] += 1
            continue
        group["attempted"] += 1
        group["elapsedNanos"] += result["nanos"]
        group[result["status"]] += 1
        for key, value in result["counters"].items():
            group[key] += value
        for submit in result["submissions"]:
            authenticate(run, submit["certificate"], submit["audit"])
            if submit["status"] == "VERIFIED":
                group["origin/" + submit["origin"]] += 1
                group["proofTokens"] += len(submit["program"])
                group["theoremReuse"] += "Genesis.c901002" in submit["audit"]["decision"]["dependencies"]
    return groups, levels, wins


def paired(reference, contender):
    if reference.keys() != contender.keys():
        raise ValueError("The paired targets differ")
    by_seed = defaultdict(list)
    for key, (site, passed) in reference.items():
        by_seed[site].append(int(contender[key][1]) - int(passed))
    data = [x for values in by_seed.values() for x in values]
    bootstrap = []
    for sample in itertools.product(by_seed, repeat=len(by_seed)):
        bootstrap.append(statistics.mean(x for site in sample for x in by_seed[site]))
    bootstrap.sort()

    def quantile(p):
        slot = p * (len(bootstrap) - 1)
        low = int(slot)
        high = min(low + 1, len(bootstrap) - 1)
        return bootstrap[low] + (bootstrap[high] - bootstrap[low]) * (slot - low)

    lo, hi = quantile(0.025), quantile(0.975)
    change = statistics.mean(data)
    return {
        "difference": change, "interval95": [lo, hi], "criterionMet": change >= 0.10 and lo > 0,
        "wins": data.count(1), "losses": data.count(-1), "stable": data.count(0),
        "lineages": {s: {"goals": len(values), "net": sum(values)} for s, values in by_seed.items()},
    }


def report(run):
    cohorts = load(run / "cohorts.json")
    cal = load(run / "calibration/selection.json")
    gate = load(run / "acquisition-gate.json")
    acquired = load(run / "acquired-training.json")
    cuts = load(run / "hindsight-training.json")
    role_keys = [goal["key"] for group in cohorts["roles"].values() for goal in group]
    if len(role_keys) != len(set(role_keys)):
        raise ValueError("Duplicate statement across cohorts")
    if len({item["goal"]["key"] for item in acquired + cuts}) != len(acquired) + len(cuts):
        raise ValueError("Duplicate accepted experience")
    for item in cuts:
        if item["goal"]["key"] in role_keys:
            raise ValueError("A hindsight statement appeared in a held-out or generated cohort")

    teachers = 0
    teacher_sources = {}
    operation_ancestry = {}
    for folder in sorted(run.iterdir()):
        basis = folder / "basis.json"
        if basis.exists():
            operation_ancestry[folder.name] = load(basis)["operationAncestry"]
        for file in folder.glob("teacher-only/candidate-*.json"):
            detail = load(file)
            authenticate(run, detail["certificate"], detail["audit"])
            if detail["audit"]["decision"]["status"] == "VERIFIED":
                teachers += 1
                teacher_sources[detail["goal"]["key"]] = detail
    acquisition_trials = load(run / "acquisition-search/trials.json")
    a_summary, _, _ = summarize(run, acquisition_trials)
    for row in acquired:
        if row["origin"] != "MODEL_SEARCH" or "teacher-only" in row["receipt"]:
            raise ValueError("Acquired supervision points to a teacher proof")
    identical = 0
    for trial in acquisition_trials:
        teacher = teacher_sources.get(trial["goal"]["key"])
        if not teacher or not trial["result"]:
            continue
        identical += any(s["program"] == teacher["program"] and s["status"] == "VERIFIED"
                         for s in trial["result"]["submissions"])
    cut_attempts = 0
    for path in (run / "acquisition-search").glob("*/hindsight-*.json"):
        item = load(path)
        authenticate(run, item["certificate"], item["audit"])
        cut_attempts += 1
    for row in cuts:
        if row["origin"] != "VERIFIED_FAILED_BRANCH":
            raise ValueError("Incorrect hindsight provenance")

    groups, levels, wins = summarize(run, load(run / "outcomes/trials.json"))
    comparisons = {}
    for treatment in ("expert", "hindsight"):
        current = wins.get(f"evaluation/{treatment}/guided")
        if not current:
            continue
        comparisons[treatment] = {
            control: paired(wins[f"evaluation/{control}/guided"], current)
            for control in ("frozen", "replay", "synthetic") if f"evaluation/{control}/guided" in wins}
    audit_path = run / "hindsight-qualification.json"
    cut_qualification = load(audit_path) if audit_path.is_file() else []
    if "hindsight" in comparisons:
        comparisons["hindsight"]["qualifiedForWeightClaim"] = len(cut_qualification) == len(cuts) and all(
            item["qualified"] for item in cut_qualification)
    frozen = groups["evaluation/frozen/guided"]
    realized = frozen["proved"] / frozen["goals"]
    selections = None
    if (run / "update/selected.json").exists():
        selections = load(run / "update/selected.json")
        for model in load(run / "update/checkpoints.json"):
            if sha(run / "update" / model["weights"]) != model["sha256"]:
                raise ValueError("Saved checkpoint changed")
            label = model["weights"].removesuffix(".weights")
            validation_file = run / "update-validation" / label / "trials.json"
            verified_validation, _, _ = summarize(run, load(validation_file))
            if verified_validation["validation/" + label]["proved"] != model["validationProved"]:
                raise ValueError("Validation result no longer matches the checkpoint selection record")

    return {
        "calibration": cal, "cohorts": {r: len(goals) for r, goals in cohorts["roles"].items()},
        "qualification": {"prospective": cohorts["qualified"], "realizedFrozenRate": realized,
                          "headroom": 0.25 <= realized <= 0.65},
        "teacherVerified": teachers, "operationAncestry": operation_ancestry,
        "acquisition": {"gate": gate, "results": a_summary, "exactTeacherProgram": identical,
                        "nativeHindsightAttempts": cut_attempts, "hindsightQualification": cut_qualification,
                        "uniqueAcquiredPositions": sum(len(a["lesson"]["positions"]) for a in acquired),
                        "uniqueHindsightPositions": sum(len(a["lesson"]["positions"]) for a in cuts)},
        "selection": selections, "evaluation": groups, "levels": levels, "comparisons": comparisons,
    }


if __name__ == "__main__":
    print(json.dumps(report(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
