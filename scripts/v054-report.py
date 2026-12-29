#!/usr/bin/env python3
"""Read-only aggregation for readiness, exposure, and the Observatory."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys


def load(path):
    return json.loads(path.read_text())


def sha(data):
    return hashlib.sha256(data).hexdigest()


def write(path, data):
    with path.open("x") as stream:
        json.dump(data, stream, indent=2, sort_keys=True)
        stream.write("\n")


root = Path(sys.argv[1])
output = Path(sys.argv[2])
history = load(Path("runs/v053-acceptance/families.json"))
old_appearances = {}
for family in (12, 29):
    run = Path(f"runs/v053-comparison/I-{family}/evidence")
    study = load(run / "study.json")
    exact_inputs = set()
    declarations = set()
    generic = set()
    for state in study["states"]:
        for attempt in state["attempts"]:
            if attempt["outcome"] != "VERIFIED":
                continue
            root_candidate = run / attempt["artifact"] / "Candidate.lean"
            exact_inputs.add(sha(root_candidate.read_bytes()))
            shape = attempt["elaborated"]["shape"]
            if shape["form"] == "parameterizedSchema":
                entire = root_candidate.read_text()
                name = "theorem c" + str(attempt["elaborated"]["id"])
                statement = entire[entire.rindex(name):].split(" :=", 1)[0].split(" ", 2)[2]
                declarations.add(sha(statement.encode()))
                generic.add(shape["iterations"])
    old_appearances[family] = (exact_inputs, declarations, generic)


def components(predicate):
    parents = {int(f): int(f) for f in history["roles"]}
    def find(f):
        while parents[f] != f:
            f = parents[f]
        return f
    for edge in history["edges"]:
        if predicate(edge["kind"]):
            first, *rest = edge["families"]
            for f in rest:
                parents[find(f)] = find(first)
    return len({find(f) for f in parents})


old_edges = Counter(e["kind"] for e in history["edges"])
left, right = old_appearances.values()
audit = {"scope": "v0.5.3 pair I-12 and I-29 plus the four reserved family metadata",
         "classification": {
            "A_exactProofInputOverlap": len(left[0] & right[0]),
            "B_firstClassSchemaStatementOverlap": len(left[1] & right[1]),
            "C_certifiedCrossCarrierEquivalence": 0,
            "D_crossUniverseInheritedDeclarations": 0,
            "E_fingerprintOverlapPairs": old_edges["constructor-order-normalized-fingerprint"],
            "F_genericSchemaOverlap": len(left[2] & right[2]),
            "G_foundation": "same approved bytes and primitives",
            "H_procedure": "same v0.5.3 constructor, fold and composition mechanisms"},
         "componentAblation": {"allRecordedEdges": components(lambda k: True),
          "fingerprintEdgesOnly": components(lambda k: k == "constructor-order-normalized-fingerprint"),
          "schemaEdgesOnly": components(lambda k: k == "identical-operation-parameterized-statement"),
          "neither": components(lambda k: False)},
         "historicalPilotCheckpointInventory": history["historicalPilotCheckpointInventory"]}
write(output / "family-collapse.json", audit)

stats = Counter()
outcomes = Counter()
categories = Counter()
for name, trial in load(root / "results.json")["replays"].items():
    if not trial["validated"]:
        continue
    encoded = load(root / name / "replay/encoded.json")
    if encoded["productionTrainingEligible"] or encoded["encoding"] != "typed-counterfactual-2":
        raise ValueError(f"{name} has unexpected authority")
    states = {}
    stats["replayedFamilies"] += 1
    for row in encoded["rows"]:
        stats["offers"] += 1
        stats["eligible"] += row["admissible"]
        stats["positiveInclusion"] += row["admissible"] and row["selection"]["numerator"] > 0
        stats["unobserved"] += row["outcome"] is None
        stats["knownOutcomes"] += row["outcome"] is not None
        outcomes[row["observationStatus"]] += 1
        states.setdefault(row["stateIndex"], []).append(row)
        labels = row["objectives"]
        for objective, value in labels.items():
            categories[objective] += value is not None
    stats["statesWithOffers"] += len(states)
    stats["competingObservedStates"] += sum(sum(r["outcome"] is not None for r in rows) >= 2 for rows in states.values())
    stats["differentObservedStatuses"] += sum(len({r["outcome"]["outcome"] for r in rows if r["outcome"]}) > 1 for rows in states.values())
    stats["verifiedVsOtherPropertyStates"] += sum(
        any(r["phase"].startswith("property") and r["outcome"] and r["outcome"]["outcome"] == "VERIFIED" for r in rows)
        and any(r["phase"].startswith("property") and r["outcome"] and r["outcome"]["outcome"] in
                ("COUNTEREXAMPLE","UNRESOLVED","REDUNDANT") for r in rows) for rows in states.values())
write(output / "dataset-summary.json", {"counts": stats, "outcomes": outcomes, "objectiveLabels": categories,
    "historicalTargetExposure": "Not exhaustively assessed across archived campaigns",
    "optimizationAuthority": False})

results = load(root / "results.json")
tracks = load(root / "screen.json")["tracks"]
trials = []
for name, trial in results["trials"].items():
    record = {"name": name, "arm": trial["arm"], "mode": trial["mode"], "family": trial["family"],
              "exit": trial["monitor"]["exit"], "wallSeconds": trial["monitor"]["seconds"]}
    for field in ("decisions","proofSteps","nativeCalls","outcomes","coverage","productiveStates","usefulProperties","cutoff"):
        if field in trial:
            record[field] = trial[field]
    trials.append(record)
withholding = load(output / "withholding/results.json")
certificates = []
for row in withholding:
    receipt = row["nativeReceipt"]
    if receipt is None:
        continue
    path = output / "withholding" / row["proofArtifact"]
    data = path.read_bytes()
    if sha(data) != receipt["sourceSha256"] or receipt["decision"]["status"] != "VERIFIED":
        raise ValueError("Invalid reported ablation receipt")
    lean = data.decode()
    declaration = lean[lean.rindex("theorem c900000 "):].split("\nend Genesis")[0].strip()
    certificates.append({"family": row["family"], "cap": row["limit"], "arm": row["schemaAvailable"],
        "statementAndProof": declaration, "source": str(path), "sha256": sha(data), "native": receipt["decision"]})
write(output / "observatory-input.json", {"readiness": {"tracks": tracks, "trials": trials, "dataset": dict(stats),
    "collapse": audit["classification"], "withholding": withholding, "certificates": certificates,
    "recommendations": {"A":"NO-GO","B":"NO-GO","C":"NO-GO","productionPromotion":"NO-GO"}}})
