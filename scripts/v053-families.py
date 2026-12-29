#!/usr/bin/env python3
"""Read-only reservation and historical exposure inventory for the typed study."""
from collections import defaultdict
import hashlib
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]


def digest(contents):
    return hashlib.sha256(contents).hexdigest()


def key(value):
    return digest(json.dumps(value, separators=(",", ":"), sort_keys=True).encode())


def signatures(family, stages, alternate):
    result = []
    for stage in range(stages):
        code = (family * 4 + stage) % 27
        constructors = [(0,)] if alternate else []
        constructors.extend([(), ()])
        for unused in range(2 if alternate else 3):
            constructors.append((-1,) * (code % 3 + 1))
            code //= 3
        # Ignore constructor ordering for this scheme, while retaining full payload arities.
        result.append(key(sorted(constructors)))
    return sorted(set(result))


def exposure():
    run = ROOT / "runs/v05-autonomous-pilot"
    rows = {}
    for path in sorted(run.glob("cycle-*/models/*/checkpoint.json")):
        checkpoint = json.loads(path.read_text())
        weights = path.parent / "weights.bin"
        if digest(weights.read_bytes()) != checkpoint["weights"]:
            raise ValueError(f"{path} has inconsistent weights")
        identity = digest(path.read_bytes())
        rows[identity] = {"checkpoint": str(path.relative_to(ROOT)), "weights": checkpoint["weights"],
                          "dataset": checkpoint["dataset"], "directParent": checkpoint.get("parent"),
                          "exposure": checkpoint.get("snapshots", [])}
    by_weights = {row["weights"]: identity for identity, row in rows.items()}
    for identity, row in rows.items():
        seen = {identity}
        parent = row["directParent"]
        ancestors = []
        while parent:
            resolved = parent if parent in rows else by_weights.get(parent)
            if resolved is None or resolved in seen:
                break
            ancestors.append(resolved)
            seen.add(resolved)
            parent = rows[resolved]["directParent"]
        row["resolvedAncestry"] = ancestors
        row["unresolvedParent"] = parent
        transitive = set((item.get("universe"), item.get("snapshot")) for item in row["exposure"])
        for ancestor in ancestors:
            transitive.update((item.get("universe"), item.get("snapshot")) for item in rows[ancestor]["exposure"])
        row["transitivelyExposedSnapshots"] = sorted(transitive)
    return rows


def main():
    profile_path = ROOT / "profiles/v053-study.json"
    plan = json.loads(profile_path.read_text())
    study_root = Path(sys.argv[1])
    output = Path(sys.argv[2])
    roles = {}
    for family, role in plan["familyReservations"].items():
        roles[int(family)] = {"role": role, "seed": plan["seeds"][family],
            "active": int(family) in plan["activeFamilies"],
            "unorderedSignatureFingerprints": signatures(int(family), plan["stages"], False),
            "alternateUnorderedSignatureFingerprints": signatures(int(family), plan["stages"], True)}
    edges = []
    for a in list(roles):
        for b in roles:
            if a >= b:
                continue
            left = set(roles[a]["unorderedSignatureFingerprints"] + roles[a]["alternateUnorderedSignatureFingerprints"])
            right = set(roles[b]["unorderedSignatureFingerprints"] + roles[b]["alternateUnorderedSignatureFingerprints"])
            if left & right:
                edges.append({"families": [a, b], "kind": "constructor-order-normalized-fingerprint",
                              "overlap": sorted(left & right), "verifiedIsomorphism": False})
    schemas = defaultdict(set)
    proofs = defaultdict(set)
    exact_proof_bytes = defaultdict(set)
    for path in sorted(study_root.glob("*/evidence/study.json")):
        study = json.loads(path.read_text())
        family = study["family"]
        for state in study["states"]:
            for attempt in state["attempts"]:
                if attempt["outcome"] != "VERIFIED":
                    continue
                shape = attempt["elaborated"]["shape"]
                if shape["form"] == "parameterizedSchema":
                    schemas[key({"form": shape["form"], "iterations": shape["iterations"]})].add(family)
                receipt_root = path.parent / attempt["artifact"] / "Candidate.lean"
                exact_proof_bytes[digest(receipt_root.read_bytes())].add(family)
                if shape["form"] == "typedClaim":
                    def simplify(p):
                        if isinstance(p, dict):
                            dropped = {"function", "sort", "concept", "context", "equality", "motive"}
                            return {k: simplify(v) for k, v in p.items() if k not in dropped}
                        if isinstance(p, list):
                            return [simplify(v) for v in p]
                        return p
                    proofs[key(simplify(shape["proof"]))].add(family)
    for index, category in ((schemas, "identical-operation-parameterized-statement"),
                            (proofs, "coarse-proof-trajectory"), (exact_proof_bytes, "exact-Lean-submission-bytes")):
        for fingerprint, families in index.items():
            if len(families) > 1:
                edges.append({"families": sorted(families), "kind": category, "fingerprint": fingerprint})
    parents = {family: family for family in roles}
    def root(family):
        while parents[family] != family:
            family = parents[family]
        return family
    for edge in edges:
        first, *others = edge["families"]
        for family in others:
            parents[root(first)] = root(family)
    groups = defaultdict(list)
    for family in parents:
        groups[root(family)].append(family)
    previous = exposure()
    with output.open("x") as stream:
        json.dump({"protocolSha256": digest(profile_path.read_bytes()), "roles": roles, "edges": edges,
          "conservativeComponents": list(groups.values()),
          "observedActiveComponents": len({root(family) for family in plan["activeFamilies"]}),
          "validatedIndependentEvaluationComponents": 0, "lockedEvaluationExecuted": False,
          "permittedCommonFoundation": "Genesis.U, equality, Lean kernel primitives",
          "historicalPilotCheckpointInventory": previous, "usesHistoricalCheckpoint": False,
          "existingLeakageGateChanged": False, "trainingEligible": False}, stream, indent=2, sort_keys=True)
        stream.write("\n")


if __name__ == "__main__":
    main()
