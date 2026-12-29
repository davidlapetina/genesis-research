#!/usr/bin/env python3
"""Aggregate completed individual-state trials without reclassifying unknown outcomes."""
from collections import Counter
import json
from pathlib import Path
import sys


def load(path):
    return json.loads(path.read_text())


def proof_shape(value):
    if isinstance(value, dict):
        return {k: proof_shape(v) for k, v in value.items()
                if k in {"proof", "inner", "first", "second", "branches", "premises"}}
    if isinstance(value, list):
        return [proof_shape(v) for v in value]
    return value


def main():
    directory, output = map(Path, sys.argv[1:3])
    source = load(directory / "results.json")
    out = {}
    for arm, runs in source["arms"].items():
        summary = Counter()
        verdicts = Counter()
        unique_claims = set()
        proof_patterns = set()
        structural_signatures = set()
        distinct_contexts_by_run = []
        extrema = Counter()
        for run in runs:
            if not run.get("states"):
                summary["failedRuns"] += 1
                continue
            study = load(directory / f'{arm}-{run["family"]}/evidence/study.json')
            states = study["states"]
            distinct_contexts_by_run.append({"family": run["family"],
                "uniqueCorpusSnapshots": len({state["snapshot"] for state in states}),
                "propertyOpportunities": sum(state["phase"] in ("property","property-followup") for state in states),
                "productiveCorpusSnapshots": len({state["snapshot"] for state, profile in zip(states, run["states"])
                    if profile["nonredundantVerifiedProperty"] > 0})})
            for key in ("productive", "empty", "noVerifiedOutcome", "nonredundant", "offered", "admissible",
                        "executed", "verificationMs", "proofSteps", "retrievalNanos", "generationNanos",
                        "branchNanos", "enabling", "nativeReconstructionNanos"):
                summary[key] += run[key]
            for state in states:
                summary["redundancyNanos"] += sum(o["eligibilityNanos"] for o in state["offers"])
                for attempt in state["attempts"]:
                    already = state["offers"][attempt["action"]]["eligibilityNanos"]
                    summary["redundancyNanos"] += attempt["costs"]["redundancyNanos"] - already
            summary["states"] += len(states)
            summary["wallSeconds"] += run["monitor"]["seconds"]
            summary["unknownUnexecuted"] += run["offered"] - run["executed"]
            summary["eligibleUnexecuted"] += run["admissible"] - run["executed"]
            summary["productiveAlternatives"] += sum(row["productiveAlternatives"] for row in run["states"])
            summary["counterexamples"] += sum(row["counterexamples"] for row in run["states"])
            summary["unresolved"] += sum(row["unresolved"] for row in run["states"])
            summary["kiloBytesRetained"] += run["monitor"]["storageBytes"] / 1024
            extrema["leanRssBytes"] = max(extrema["leanRssBytes"], run["monitor"]["peakSampledLeanRssBytes"])
            extrema["processTreeRssBytes"] = max(extrema["processTreeRssBytes"], run["monitor"]["peakSampledProcessTreeBytes"])
            verdicts.update(run["levels"])
            for state in states:
                for a in state["attempts"]:
                    if a["outcome"] != "VERIFIED":
                        continue
                    shape = a["elaborated"]["shape"]
                    if shape["form"] == "typedInductive":
                        structural_signatures.add(json.dumps(shape["constructors"]))
                    if shape["form"] == "typedClaim":
                        proof_patterns.add(json.dumps(proof_shape(shape["proof"]), sort_keys=True))
                    if shape["form"] == "parameterizedInstance":
                        unique_claims.add((run["family"], shape["schema"], shape["diagram"]["premise"]))
        out[arm] = {"performance": dict(summary), "levels": dict(verdicts), "peaks": dict(extrema),
                    "distinctLocalSchemaInstances": len(unique_claims), "constructorSignatures": len(structural_signatures),
                    "coarseProofPatterns": len(proof_patterns), "contextCounts": distinct_contexts_by_run}
    with output.open("x") as stream:
        json.dump(out, stream, indent=2, sort_keys=True)
        stream.write("\n")


if __name__ == "__main__":
    main()
