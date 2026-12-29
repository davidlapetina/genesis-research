#!/usr/bin/env python3
"""Read the registered experiment products and create a compact reporting payload."""
from collections import Counter
import json
from pathlib import Path
import sys


def load(path):
    return json.loads(path.read_text())


def scope(row):
    d = row["decision"]
    action = d["action"]
    return ((action.get("concept") or {}).get("shape") or {}).get("form") or (
        "legacyDefinition" if action.get("definition") else "legacyEquality")


def typed_instance(shape, verification):
    if shape.get("form") != "typedClaim":
        return False
    proof = shape["proof"]
    while proof.get("proof") == "symmetry":
        proof = proof["inner"]
    return (proof.get("proof") == "application"
            and f'Genesis.c{proof["concept"]}' in verification["dependencies"])


def summarize(root):
    seed_states, candidates, labels, structural_fingerprints = set(), set(), set(), set()
    typed_candidates, typed_labels = set(), set()
    outcomes, typed_outcomes, forms, cross_typed = Counter(), Counter(), Counter(), Counter()
    fingerprints_by_run = {}
    total = typed = 0
    results = {}
    for arm, runs in load(root / "results.json")["arms"].items():
        results[arm] = []
        for run in runs:
            folder = root / f'{arm}-{run["seed"]}'
            valid = load(folder / "replay.json")
            if not valid["verified"] or valid["declarations"] != run["nativeInspected"]:
                raise ValueError(f"{folder} has an incomplete mathematical replay")
            rows = [row for line in (folder / "export/experience.jsonl").read_text().splitlines()
                    if (row := json.loads(line))["decision"] is not None]
            track = f'{arm}/{run["seed"]}'
            dependencies = {}
            fingerprints_by_run[track] = []
            ends = []
            instantiations = []
            productive = set()
            typed_productive = set()
            scored_theorems = 0
            inspector = {}
            with (folder / "inspect.json").open() as messages:
                for line in messages:
                    data = json.loads(line).get("data", "")
                    if data.startswith("AUDIT_INSPECT "):
                        observation = json.loads(data.removeprefix("AUDIT_INSPECT "))
                        inspector[observation["name"]] = observation
            if len(inspector) != valid["declarations"]:
                raise ValueError(f"{folder} has missing inspection rows")
            for timing in run["timings"]:
                if timing["exit"] != 0:
                    raise ValueError(f"{folder} failed: {timing}")
                operation = timing["command"][4] if timing["command"][0] == "java" else "inspect"
                ends.append((operation, timing["seconds"]))
            for row in rows:
                d = row["decision"]
                action = d["action"]
                status = action["status"]
                occurrence = (row["inputSnapshot"], d["candidateId"], status)
                total += 1
                seed_states.add(row["inputSnapshot"])
                candidates.add(d["candidateId"])
                labels.add(occurrence)
                outcomes[status] += 1
                form = scope(row)
                forms[form] += 1
                if d["outcomes"]["verified"] and d["category"] != "GENERATED_DEFINITION":
                    shape = (action.get("concept") or {}).get("shape", {})
                    name = "Genesis." + action["id"]
                    instance = typed_instance(shape, action["verification"])
                    if instance:
                        instantiations.append({"declaration": name, "method": "direct-typed-instantiation",
                                               "familyCertificates": 0})
                    closed_relation = shape.get("statement", {}).get("relation", 0) > 0
                    legacy_instance = action["method"] in (
                        "certified-corpus-instance", "certified-corpus-definitional-instance")
                    if not (instance or closed_relation or legacy_instance or inspector[name]["definitional"]):
                        scored_theorems += 1
                        productive.add(row["epoch"])
                        if form == "typedClaim":
                            typed_productive.add(row["epoch"])
                if not form.startswith("typed"):
                    continue
                typed += 1
                typed_candidates.add(d["candidateId"])
                typed_labels.add(occurrence)
                typed_outcomes[status] += 1
                if d["outcomes"]["verified"] and form == "typedInductive":
                    structural_fingerprints.add(d["candidateId"])
                    fingerprints_by_run[track].append(d["candidateId"])
                shape = action["concept"]["shape"]
                if d["outcomes"]["verified"] and form == "typedRelation":
                    dependencies[action["id"]] = shape["sorts"]
                if d["outcomes"]["verified"] and form == "typedClaim":
                    statement = shape["statement"]
                    sorts = statement["sorts"] or dependencies.get("c" + str(statement["relation"]), [])
                    if len(set(sorts)) > 1:
                        cross_typed[track] += 1
            timing_values = [value for operation, value in ends if operation == "universe-run"]
            growth = []
            for index in range(1, len(timing_values) + 1):
                report = load(folder / f"epoch-{index}.json")
                growth.append({"epoch": index, "wallSeconds": timing_values[index-1],
                               "restoredDeclarations": report["restoredDeclarations"],
                               "restoreMs": report["restoration"]["totalNanos"] / 1e6,
                               "ledgerLoadMs": report["ledgerLoadNanos"] / 1e6,
                               "enumerationEvaluations": report["sessionWork"]["finiteTermEvaluations"],
                               "usedJavaHeapBytes": report["heapUsedBytes"]})
            frontiers = [dict(frontier, productive=frontier["epoch"] in productive,
                              typedProductive=frontier["epoch"] in typed_productive) for frontier in run["frontiers"]]
            results[arm].append({
                "seed": run["seed"], "frontiers": frontiers, "timingByEpoch": growth,
                "discoverySeconds": sum(timing_values), "exportSeconds": dict(ends)["universe-export"],
                "restoreSamples": load(folder / "export/restoration.json"),
                "verified": run["verified"], "verifiedDefinitions": run["uniqueVerifiedDefinitions"],
                "scoredTheorems": scored_theorems, "verifiedTypedTheorems": run["typedTheorems"],
                "verifiedCrossCarrierTheorems": cross_typed[track], "certificates": run["certificates"] + instantiations,
                "redundancyFiltered": run["filtered"], "crossCategoryFiltered": run["crossFiltered"],
                "proofStrategies": run["proofStrategies"], "statementShapes": run["normalizedStatementShapes"],
                "directDefinitionEdges": len(run["directDefinitionEdges"]),
                "directTheoremEdges": len(run["directTheoremEdges"]),
                "transitiveOnlyEdges": len(run["transitiveOnlyEdges"]), "generatedDepth": run["maxGeneratedDependencyDepth"],
                "matchedAblations": run["matchedAblations"],
                "verificationMs": run["nativeVerificationMillis"], "proofSteps": run["proofSteps"],
                "legacyRetrievalMs": run["retrievalNanos"] / 1e6,
                "peakSampledLeanRssBytes": max(timing["peakSampledLeanRssBytes"] for timing in run["timings"]),
                "storageBytes": run["storageBytes"]})
    return {"arms": results, "dataset": {"decisionRows": total, "uniqueOutcomeTriples": len(labels),
           "distinctInputSnapshotDigests": len(seed_states), "distinctCandidateDigests": len(candidates),
           "structuralRows": typed, "distinctStructuralOutcomeTriples": len(typed_labels),
           "distinctStructuralCandidateDigests": len(typed_candidates), "forms": forms, "outcomes": outcomes,
           "structuralOutcomes": typed_outcomes, "admittedGeneratedInductiveSignatures": len(structural_fingerprints),
           "inductiveFingerprintsByRun": fingerprints_by_run}}


if __name__ == "__main__":
    with Path(sys.argv[2]).open("x") as output:
        json.dump(summarize(Path(sys.argv[1])), output, sort_keys=True, indent=2)
        output.write("\n")
