#!/usr/bin/env python3
"""Summarize committed v0.6.5 episodes with family-paired uncertainty."""
import argparse
from collections import Counter
import json
from pathlib import Path
import random

ARMS = "ABCDE"


def load(path):
    return json.loads(path.read_text())


def consume(root, plan, role):
    groups = {}
    totals = {arm: Counter() for arm in ARMS}
    for family in plan["families"]:
        if family["role"] != role:
            continue
        name = family["id"]
        group = {}
        for arm in ARMS if role != "adapt" else "C":
            run = root / "episodes" / str(name) / arm
            file = run / "results.json"
            if not file.exists():
                continue
            result = load(file)
            receipts = result["attempts"]
            count = Counter(r["outcome"] for r in receipts)
            group[arm] = count["USEFUL_VERIFIED"]
            metrics = {"attempts": len(receipts), "typedStatements": sum(r["statement"] is not None for r in receipts),
                       "nativeSubmissions": result["nativeSubmissions"], "wallStops": int(result["wallExhausted"]),
                       "elapsedNanos": result["elapsedNanos"], "preprocessingNanos": result["preprocessingNanos"]}
            for name_ in ("filterWork", "proofWork", "generationNanos", "filterNanos", "searchNanos", "nativeNanos"):
                metrics[name_] = sum(r[name_] for r in receipts)
            metrics["allInNanos"] = metrics["elapsedNanos"] + metrics["preprocessingNanos"]
            metrics["multiOperation"] = sum(r["outcome"] == "USEFUL_VERIFIED" and len(r["operations"]) > 1 for r in receipts)
            metrics["crossCarrierBinders"] = sum(r["outcome"] == "USEFUL_VERIFIED"
                                                and len(set(r["statement"]["sorts"])) > 1 for r in receipts)
            metrics["epoch1Verified"] = sum(r["outcome"] == "USEFUL_VERIFIED" and r["epoch"] == 0 for r in receipts)
            metrics["epoch2Verified"] = sum(r["outcome"] == "USEFUL_VERIFIED" and r["epoch"] == 1 for r in receipts)
            metrics["crossEpochDependencies"] = sum(r["epoch"] == 1 and r["verification"] is not None
                and r["verification"]["decision"]["status"] == "VERIFIED"
                and any(d.startswith("Genesis.c92") for d in r["verification"]["decision"].get("dependencies", []))
                for r in receipts)
            if arm == "A":
                prefilter = [r for source in run.glob("symbolic-*.json") for r in load(source)]
                metrics["symbolicRawCandidates"] = sum(len(r["candidates"]) for r in prefilter)
                metrics["symbolicGenerationWork"] = sum(r["generationWork"] for r in prefilter)
                metrics["symbolicObservationWork"] = sum(r["evaluationWork"] for r in prefilter)
            totals[arm].update(count)
            totals[arm].update(metrics)
        if group:
            groups[name] = group
    return {"groups": groups, "totals": {arm: dict(values) for arm, values in totals.items() if values}}


def paired(groups, totals, n, threshold):
    comparisons = {}
    for control in "CAE":
        diff = [item["D"] - item[control] for item in groups.values()]
        rng = random.Random(650371)
        distribution = sorted(sum(rng.choices(diff, k=n)) / n for _ in range(20_000))
        baseline = totals[control].get("USEFUL_VERIFIED", 0)
        updated = totals["D"].get("USEFUL_VERIFIED", 0)
        gap = (updated - baseline) / baseline if baseline else None
        throughput = updated / totals["D"]["allInNanos"] * 1.0e9
        reference_throughput = baseline / totals[control]["allInNanos"] * 1.0e9
        comparisons[control] = {"relative": gap, "delta": updated - baseline,
                                "winGroups": sum(x > 0 for x in diff), "lossGroups": sum(x < 0 for x in diff),
                                "paired95MeanCount": [distribution[500], distribution[19499]],
                                "practical": gap is not None and gap >= threshold,
                                "perSecondDelta": throughput - reference_throughput}
    return comparisons


def withholding(root):
    totals = {}
    for folder in (root / "withholding").glob("*"):
        probes = load(folder / "results.json")
        baseline = {p["key"]: p for p in probes if p["arm"] == "WITHHELD"}
        for row in probes:
            arm = row["arm"]
            if arm == "WITHHELD":
                continue
            base = baseline[row["key"]]
            stats = totals.setdefault(arm, Counter())
            stats["probes"] += 1
            stats["baselineVerified"] += base["verified"]
            stats["grownVerified"] += row["verified"]
            stats["enabling"] += row["verified"] and not base["verified"]
            stats["regression"] += base["verified"] and not row["verified"]
            if base["verified"] and row["verified"]:
                stats["pairedProofWorkSaved"] += base["work"] - row["work"]
            if row["verified"]:
                deps = row["receipt"]["decision"].get("dependencies", [])
                stats["nativeAcquiredLemmaReuse"] += any(d.startswith("Genesis.c92") for d in deps)
    return {arm: dict(values) for arm, values in totals.items()}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    args = parser.parse_args()
    root = args.run
    plan = load(root / "prepared/plan.json")
    results = {role: consume(root, plan, role) for role in ("adapt", "validation", "test", "trajectory")}
    registration = load(root / "validation-gate.json")
    test_gate = root / "test-integrity.json"
    qualified = test_gate.exists() and load(test_gate)["passed"]
    n = len(results["test"]["groups"])
    comparisons = {}
    decision = "STOP"
    if qualified and n == 12:
        comparisons = paired(results["test"]["groups"], results["test"]["totals"], n, plan["threshold"])
        if all(c["practical"] and c["perSecondDelta"] > 0 for c in comparisons.values()):
            if all(c["paired95MeanCount"][0] > 0 and c["winGroups"] > n / 2 for c in comparisons.values()):
                decision = "CONTINUE"
            else:
                decision = "CONDITIONAL CONTINUE"
    report = {"decision": decision, "qualifiedTest": qualified, "validation": registration, "comparisons": comparisons,
              "results": results, "withholding": withholding(root), "initial": load(root / "frozen/fit.json"),
              "updated": load(root / "updated/fit.json"), "productionPromotion": False}
    path = root / "summary.json"
    with path.open("x") as handle:
        json.dump(report, handle, indent=2, sort_keys=True)
        handle.write("\n")


if __name__ == "__main__":
    main()
