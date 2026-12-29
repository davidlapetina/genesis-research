"""Summarize v0.9.1 development evidence and authenticate native submissions."""
from collections import Counter, defaultdict
from pathlib import Path
import hashlib
import json
import statistics
import sys


def load(path):
    return json.loads(path.read_text())


def sha(path):
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def authenticate(run, certificate, audit):
    if audit is None:
        return
    path = (run / certificate).resolve(strict=True)
    if not path.is_relative_to(run) or sha(path) != audit["sourceSha256"]:
        raise ValueError(f"Unmatched native receipt: {path}")
    if audit["decision"]["status"] == "VERIFIED" and (audit["decision"]["axioms"] or audit["decision"]["forbidden"]):
        raise ValueError(f"Verified proof exceeds trust boundary: {path}")


def properties(proposition, field):
    if isinstance(proposition, dict):
        if field in proposition:
            yield proposition[field]
        for property in proposition.values():
            yield from properties(property, field)
    elif isinstance(proposition, list):
        for part in proposition:
            yield from properties(part, field)


def encoding_ambiguity(lessons):
    ambiguity = {}
    for kind in ("legacy", "structured"):
        groups = defaultdict(lambda: defaultdict(set))
        for lesson in lessons:
            for p in lesson["positions"]:
                key = tuple(p[kind]["features"])
                scope = p["focused"]
                groups[key]["variableBinding"].add(
                    (scope["variables"], tuple(properties(scope, "index"))))
                groups[key]["hypothesisIdentity"].add(
                    json.dumps(scope["facts"], sort_keys=True))
                groups[key]["operatorIdentity"].add(tuple(properties(scope, "function")))
                groups[key]["pendingSubgoals"].add(json.dumps(p["pending"], sort_keys=True))
        ambiguity[kind] = {
            field: sum(len(v[field]) > 1 for v in groups.values())
            for field in ("variableBinding", "hypothesisIdentity", "operatorIdentity", "pendingSubgoals")
        }
        ambiguity[kind]["featureGroups"] = len(groups)
    return ambiguity


def witness_proofs(cert):
    if not cert:
        return 0
    return (cert["rule"] == "WITNESS") + sum(witness_proofs(child) for child in cert["children"])


def scientific_a(run):
    folder = run / "scientific-a"
    if not (folder / "qualification.json").exists():
        return None
    status = load(folder / "qualification.json")
    if not status["qualified"]:
        return {"qualification": status}
    arms = defaultdict(dict)
    context = {}
    for trial in load(folder / "trials.json"):
        goal = trial["target"]
        key = goal["ref"]["key"]
        status_result = trial["result"]["status"] == "VERIFIED"
        arms[trial["arm"]][key] = status_result
        context[key] = goal["site"]
        for submission in trial["result"]["submissions"]:
            authenticate(run, submission["certificate"], submission["audit"])
    assert len(context) == status["eligible"]
    assert all(len(trials) == len(context) for trials in arms.values())
    strongest = max(("direct", "symbolic"), key=lambda arm: sum(arms[arm].values()))
    comparisons = {}
    import itertools
    import math
    for arm in ("guided", "hybrid"):
        wins = losses = 0
        differences = defaultdict(list)
        for key, site in context.items():
            value = int(arms[arm][key]) - int(arms[strongest][key])
            wins += value > 0
            losses += value < 0
            differences[site].append(value)
        replicates = []
        for sample in itertools.product(sorted(differences), repeat=len(differences)):
            entries = [item for site in sample for item in differences[site]]
            replicates.append(statistics.mean(entries))
        replicates.sort()

        def quantile(p):
            index = p * (len(replicates) - 1)
            lower, upper = math.floor(index), math.ceil(index)
            return replicates[lower] + (replicates[upper] - replicates[lower]) * (index - lower)

        lower, upper = quantile(0.025), quantile(0.975)
        disagreements = wins + losses
        paired_p = min(1.0, 2 * sum(math.comb(disagreements, j) for j in range(min(wins, losses) + 1))
                       / 2 ** disagreements)
        comparisons[arm] = {"wins": wins, "losses": losses, "difference": (wins - losses) / len(context),
                            "interval95": [lower, upper], "exactSignP": paired_p,
                            "criterionMet": lower > 0 and paired_p <= 0.025,
                            "seedDifferences": {site: {"goals": len(values), "net": sum(values)}
                                                for site, values in sorted(differences.items())}}
    return {"qualification": status, "strongestSymbolic": strongest, "goals": len(context),
            "arms": {arm: sum(results.values()) for arm, results in arms.items()}, "paired": comparisons}


def report(run):
    result = {}
    lessons = load(run / "train.json")
    scoped = load(run / "scoped-training.json")
    result["representations"] = encoding_ambiguity(lessons + scoped)
    result["collection"] = load(run / "collection.json")
    result["pilot"] = load(run / "pilot.json")
    result["completeTrainingLevels"] = dict(Counter(item["level"] for item in lessons))
    old = run / "diagnostics"
    failures = load(old / "failure-attempts.json")
    result["archivalFailureCounts"] = dict(Counter(f["category"] for f in failures))
    delay = [max(0, f["offset"] - f["firstTeacherDivergence"]) for f in failures]
    result["archivalFailureDelayFromTeacherDivergence"] = {
        "median": statistics.median(delay), "separated": sum(d > 0 for d in delay)
    }

    witness_diag = defaultdict(Counter)
    for trial in load(old / "witness-trials.json"):
        intervention = witness_diag[trial["condition"]]
        intervention["goals"] += 1
        intervention["proved"] += trial["result"]["status"] == "VERIFIED"
        for submission in trial["result"]["submissions"]:
            authenticate(run, submission["certificate"], submission["audit"])
    result["witnessDiagnostics"] = witness_diag

    sites = {}
    for directory in sorted(run.iterdir()):
        rows_file = directory / "rows.json"
        if not rows_file.exists():
            continue
        rows = load(rows_file)
        basis = load(directory / "basis.json")
        sites[directory.name] = (rows, basis["operationAncestry"])
        for row in rows:
            authenticate(run, row["certificate"], row["audit"])
            if row["included"] and row["status"] not in ("VERIFIED", "UNPLANTED"):
                raise ValueError("Unverified positive row")
        for path in directory.glob("scoped-*.json"):
            row = load(path)
            authenticate(run, row["certificate"], row["audit"])

    frozen = load(run / "fit/selected.json")
    if sha(run / "fit" / frozen["weights"]) != frozen["sha256"]:
        raise ValueError("Selected weights changed")
    result["selected"] = frozen
    scores = defaultdict(list)
    for checkpoint in load(run / "fit/checkpoints.json"):
        if sha(run / "fit" / checkpoint["weights"]) != checkpoint["sha256"]:
            raise ValueError("Candidate weights changed")
        if checkpoint["validationProved"] >= 0:
            scores[f'{checkpoint["representation"]}/{checkpoint["size"]}/e{checkpoint["epoch"]}'].append(
                {"seed": checkpoint["seed"], "proofs": checkpoint["validationProved"], "loss": checkpoint["validationLoss"]}
            )
    result["validationAblations"] = scores

    per_arm = defaultdict(Counter)
    proved = defaultdict(set)
    losses = defaultdict(Counter)
    levels = defaultdict(lambda: defaultdict(Counter))
    exposures = defaultdict(Counter)
    training_basis = {fingerprint for name, (_, fingerprints) in sites.items() if name.startswith("train")
                      for fingerprint in fingerprints}
    selected_keys = {lesson["key"] for lesson in lessons[:frozen["size"]] + scoped}
    seen_families = {lesson["family"] for lesson in lessons[:frozen["size"]] + scoped}
    seen_shapes = set()
    seen_compositions = set()
    seen_dependencies = set()
    for name, (rows, _) in sites.items():
        if name.startswith("train"):
            for row in rows:
                if row["included"] and row["key"] in selected_keys:
                    seen_shapes.add(tuple(row["quality"]["skeleton"]))
                    seen_compositions.add(tuple(row["quality"]["mechanisms"]))
                    seen_dependencies.add(tuple(row["audit"]["decision"]["dependencies"]))
    for trial in load(run / "benchmark/trials.json"):
        cohort, arm, target = trial["cohort"], trial["arm"], trial["target"]
        row = target["ref"]
        label = f"{cohort}/{arm}"
        result_row = trial["result"]
        counts = per_arm[label]
        counts["goals"] += 1
        counts["nanos"] += result_row["nanos"]
        counts["proved"] += result_row["status"] == "VERIFIED"
        for key, value in result_row["counters"].items():
            counts[key] += value
        levels[label][row["level"]]["goals"] += 1
        levels[label][row["level"]]["proved"] += result_row["status"] == "VERIFIED"
        source = sites[target["site"]]
        datum = next(item for item in source[0] if item["index"] == row["index"])
        if arm == "direct":
            exposures[cohort]["goals"] += 1
            exposures[cohort]["statementSeen"] += row["key"] in selected_keys
            exposures[cohort]["familySeen"] += row["family"] in seen_families
            exposures[cohort]["shapeSeenInNewSelectedTraining"] += tuple(datum["quality"]["skeleton"]) in seen_shapes
            exposures[cohort]["compositionSeenInNewSelectedTraining"] += tuple(datum["quality"]["mechanisms"]) in seen_compositions
            exposures[cohort]["operationFingerprintOverlapInNewTraining"] += bool(set(source[1]) & training_basis)
            if datum["audit"]:
                exposures[cohort]["dependencyNamePatternSeenInNewSelectedTraining"] += (
                    tuple(datum["audit"]["decision"]["dependencies"]) in seen_dependencies
                )
        for submit in result_row["submissions"]:
            authenticate(run, submit["certificate"], submit["audit"])
            if submit["status"] == "VERIFIED":
                proved[label].add(row["key"])
                counts["origin/" + submit["origin"]] += 1
                counts["witnessClosures"] += witness_proofs(submit["proof"])
                counts["actualTheoremReuse"] += "Genesis.c901002" in submit["audit"]["decision"]["dependencies"]
        for event in result_row["trace"]:
            if event["failure"]:
                losses[label][event["failure"]] += 1

    paired = {}
    direct = proved["development/direct"]
    for arm in ("frozen-v09", "improved", "incremental", "guided", "symbolic", "hybrid"):
        other = proved[f"development/{arm}"]
        paired[arm] = {"both": len(other & direct), "armOnly": len(other - direct), "directOnly": len(direct - other)}
    reserve = run / "scientific-reserve"
    if (reserve / "qualification.json").exists():
        result["reserve"] = load(reserve / "qualification.json")
        for teacher in reserve.glob("*/teacher-*.json"):
            item = load(teacher)
            authenticate(run, item["certificate"], item["audit"])
    science = scientific_a(run)
    if science is not None:
        result["scientificA"] = science
    result.update(matchedArms=per_arm, byLevel=levels, failureReasons=losses,
                  pairedWithDirect=paired, exposure=exposures)
    return result


if __name__ == "__main__":
    print(json.dumps(report(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
