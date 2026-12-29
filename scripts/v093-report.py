"""Recompute v0.9.3 proof yield, paired comparisons, and costs from local evidence."""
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
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def authenticate(run, certificate, receipt):
    path = (run / certificate).resolve(strict=True)
    if not path.is_relative_to(run) or sha(path) != receipt["sourceSha256"]:
        raise ValueError(f"Unmatched certificate {certificate}")
    decision = receipt["decision"]
    if decision["status"] == "VERIFIED" and (decision["axioms"] or decision["forbidden"]):
        raise ValueError(f"Verified proof exceeds trust limit: {certificate}")


def summarize(run, trials):
    groups = defaultdict(Counter)
    levels = defaultdict(lambda: defaultdict(Counter))
    successes = defaultdict(dict)
    for trial in trials:
        target = trial["target"]
        group = f'{target["role"]}/{trial["arm"]}/{trial["budget"]}'
        stats = groups[group]
        stats["goals"] += 1
        passed = trial["status"] == "VERIFIED"
        stats["proved"] += passed
        stats[trial["status"]] += 1
        successes[group][target["key"]] = target["site"], passed
        level = levels[group][target["family"] or target["recipe"]]
        level["goals"] += 1
        level["proved"] += passed
        stats["nanos"] += trial["nanos"]
        if trial["counters"] is not None:
            stats.update(trial["counters"])
        if trial["trace"] is None:
            if trial["status"] != "SAMPLED_REFUTATION" or trial["finite"]["counterexample"] is None:
                raise ValueError("Missing explanation for skipped conjecture")
            continue
        result = load(run / trial["trace"])
        if trial["status"] != result["status"]:
            raise ValueError("Mismatched proof status")
        for submit in result["submissions"]:
            authenticate(run, submit["certificate"], submit["audit"])
            if submit["status"] == "VERIFIED":
                stats["proofTokens"] += len(submit["program"])
                stats["statesOnSolved"] += result["counters"]["states"]
                stats["nanosOnSolved"] += result["nanos"]
                stats["theoremReuse"] += "Genesis.c901002" in submit["audit"]["decision"]["dependencies"]
    return groups, levels, successes


def paired(reference, contender):
    if reference.keys() != contender.keys():
        raise ValueError("Missing paired target")
    clusters = defaultdict(list)
    for key, (site, passed) in reference.items():
        clusters[site].append(int(contender[key][1]) - int(passed))
    all_diffs = [x for values in clusters.values() for x in values]
    bootstrap = sorted(statistics.mean(x for s in sample for x in clusters[s])
                       for sample in itertools.product(clusters, repeat=len(clusters)))

    def quantile(p):
        slot = p * (len(bootstrap) - 1)
        low = int(slot)
        high = min(low + 1, len(bootstrap) - 1)
        return bootstrap[low] + (bootstrap[high] - bootstrap[low]) * (slot - low)

    lo, hi = quantile(0.025), quantile(0.975)
    change = statistics.mean(all_diffs)
    return {
        "difference": change, "interval95": [lo, hi], "criterionMet": change >= 0.1 and lo > 0,
        "wins": all_diffs.count(1), "losses": all_diffs.count(-1),
        "lineages": {s: {"goals": len(values), "net": sum(values)} for s, values in clusters.items()},
    }


def report(run):
    frontier = load(run / "frontier.json")
    acquisitions = load(run / "acquired.json")
    contrasts = load(run / "contrast.json")
    gate = load(run / "acquisition-gate.json")
    categories = defaultdict(Counter)
    frontier_runs = []
    for row in frontier:
        target = row["target"]
        categories[target["family"]][row["category"]] += 1
        frontier_runs.extend(row["runs"])
    budgets = defaultdict(Counter)
    ambiguity = Counter()
    ordinary_c = []
    for row in frontier:
        for record in row["runs"]:
            stats = budgets[record["budget"]]
            stats["goals"] += 1
            stats["proved"] += record["status"] == "VERIFIED"
            stats["nanos"] += record["nanos"]
            stats.update(record["counters"])
        if row["category"] == "C":
            ordinary_c.append(row["runs"][1]["counters"]["states"])
        elif row["category"] not in "ABCD":
            ambiguity[row["category"]] += 1
    summarize(run, frontier_runs)

    teachers = 0
    teacher_costs = Counter()
    teacher_by_key = {}
    operation_ancestry = {}
    for folder in sorted(run.iterdir()):
        basis = folder / "basis.json"
        if basis.exists():
            operation_ancestry[folder.name] = load(basis)["operationAncestry"]
        for path in folder.glob("teacher-only/candidate-*.json"):
            detail = load(path)
            authenticate(run, detail["receipt"], detail["audit"])
            teacher_costs[detail["target"]["role"]] += detail["audit"]["elapsedMillis"]
            if detail["audit"]["decision"]["status"] == "VERIFIED":
                teachers += 1
                teacher_by_key[detail["target"]["key"]] = detail
    acquired_counts = defaultdict(Counter)
    programs = set()
    for entry in acquisitions:
        goal = entry["target"]
        category = entry["category"]
        submission = run / entry["receipt"]
        if "teacher-only" in submission.parts:
            raise ValueError("Acquired training references a teacher proof")
        row = next(info for info in frontier if info["target"]["key"] == goal["key"])
        earliest = next(r for r in row["runs"] if r["budget"] == entry["budget"])
        real = load(run / earliest["trace"])
        proof = next(p for p in real["submissions"] if p["status"] == "VERIFIED")
        if proof["certificate"] != entry["receipt"]:
            raise ValueError("Acquired receipt differs from the evaluated search path")
        acquired_counts[category]["proofs"] += 1
        acquired_counts[category]["positions"] += len(entry["lesson"]["positions"])
        acquired_counts[category]["literalTeacherMatches"] += proof["program"] == teacher_by_key[goal["key"]]["program"]
        if category == "C":
            programs.add(tuple(proof["program"]))

    groups = defaultdict(set)
    good = defaultdict(set)
    bad = defaultdict(set)
    pairs_by_kind = Counter()
    for pair in contrasts:
        decision = pair["decision"]
        key = tuple(decision["features"])
        exact = (pair["key"], tuple(decision["prefix"]))
        groups[key].add(exact)
        good[key].add(pair["positive"])
        bad[key].add(pair["negative"])
        pairs_by_kind[pair["failure"]["kind"]] += 1
    all_vectors = defaultdict(set)
    replay_nanos = 0
    for path in (run / "frontier-search").glob("*/frozen-decisions.json"):
        visit = load(path)
        replay_nanos += visit["nanos"]
        for d in visit["decisions"]:
            key = tuple(d["features"])
            all_vectors[key].add((path.parent.name, tuple(d["prefix"])))
            if abs(sum(d["probabilities"].values()) - 1) > 1e-6:
                raise ValueError("Unnormalized probability row")

    evaluation_rows = load(run / "evaluation-search/summary.json")
    evaluation, levels, wins = summarize(run, evaluation_rows)
    by_target = defaultdict(dict)
    for row in evaluation_rows:
        if row["target"]["role"] == "evaluation" and row["arm"] == "frozen":
            by_target[row["target"]["key"]][row["budget"]] = row
    heldout_gaps = []
    for rungs in by_target.values():
        ordinary = rungs[768]
        extended = next((rungs[b] for b in (1600, 3200) if rungs[b]["status"] == "VERIFIED"), None)
        if extended is not None and ordinary["status"] == "RESOURCE_CENSORED" and ordinary["counters"]["states"] == 768 \
                and extended["counters"]["states"] > 768:
            heldout_gaps.append({"target": ordinary["target"], "budget": extended["budget"],
                                 "states": extended["counters"]["states"], "trace": extended["trace"]})
    comparisons = {}
    for student in ("frontier", "contrast"):
        selected = wins.get(f"evaluation/{student}/768")
        if not selected:
            continue
        opponents = ("frozen", "replay", "ordinary", "teacher") if student == "frontier" else ("frontier",)
        comparisons[student] = {
            control: paired(wins[f"evaluation/{control}/768"], selected)
            for control in opponents if f"evaluation/{control}/768" in wins}
    strong = wins["evaluation/frozen/3200"]
    frozen = wins["evaluation/frozen/768"]
    extra = {key for key, (_, flag) in strong.items() if flag and not frozen[key][1]}
    recovery = {}
    for arm in ("frontier", "contrast", "ordinary", "replay", "teacher"):
        results = wins.get(f"evaluation/{arm}/768")
        if results:
            recovery[arm] = {"extraFrozenGoalsRecovered": sum(results[k][1] for k in extra), "extraFrozenGoals": len(extra)}

    fit = None
    if (run / "update/selected.json").exists():
        fit = load(run / "update/selected.json")
        for model in load(run / "update/checkpoints.json"):
            if sha(run / "update" / model["weights"]) != model["sha256"]:
                raise ValueError("Checkpoint changed")
            label = model["weights"].removesuffix(".weights")
            tests, _, _ = summarize(run, load(run / "update-validation" / label / "summary.json"))
            if tests[f"validation/{label}/768"]["proved"] != model["validationProved"]:
                raise ValueError("Validation selection detached from result")

    return {
        "pilot": load(run / "pilot-gate.json"), "acquisitionGate": gate, "qualification": load(run / "qualification.json"),
        "frontier": budgets, "categoryByFamily": categories, "ambiguity": ambiguity,
        "ordinaryStatesForCategoryC": ordinary_c, "acquired": acquired_counts, "distinctCategoryCPrograms": len(programs),
        "teacherVerified": teachers, "nativeTeacherMillis": teacher_costs, "operationAncestry": operation_ancestry,
        "contrast": {"labels": pairs_by_kind, "exploredPairs": sum(p["seenInSearch"] for p in contrasts),
                     "pairVectorAliasGroups": sum(len(values) > 1 for values in groups.values()),
                     "conflictingVectorGroups": sum(bool(good[key] & bad[key]) for key in groups),
                     "fullPathAliasedGroups": sum(len(values) > 1 for values in all_vectors.values()),
                     "replayNanos": replay_nanos},
        "evaluation": evaluation, "levels": levels, "heldoutObservedGaps": heldout_gaps, "comparisons": comparisons, "budgetGapRecovery": recovery, "selection": fit,
    }


if __name__ == "__main__":
    print(json.dumps(report(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
