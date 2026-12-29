"""Check and summarize a frozen, completed Genesis 2 run without invoking Lean."""
import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path


def read(path):
    return json.loads(path.read_text())


def analyze(root):
    worlds = read(root / "study.json")
    decision = read(root / "decision.json")
    audits = []
    for path in sorted(root.rglob("receipt.json")):
        receipt = read(path)
        source = path.with_name("Candidate.lean")
        digest = hashlib.sha256(source.read_bytes()).hexdigest()
        if digest != receipt["digest"]:
            raise ValueError(f"Native source drift: {source}")
        roots = receipt["roots"]
        if receipt["status"] == "VERIFIED" and (
            len(roots) != receipt["declarations"] or any(
                r["status"] != "VERIFIED" or r["axioms"] or r["forbidden"] for r in roots.values()
            )
        ):
            raise ValueError(f"Invalid positive receipt: {path}")
        audits.append({
            "path": str(path), "digest": digest, "status": receipt["status"],
            "roots": len(roots), "bytes": receipt["bytes"], "auditMillis": receipt["auditNanos"] / 1e6,
        })
    totals = defaultdict(Counter)
    details = []
    for world in worlds:
        seed = world["seed"]
        folder = root / f"world-{seed}"
        world_row = {k: v for k, v in world.items() if k != "arms"}
        world_row["arms"] = []
        for arm in world["arms"]:
            phase = folder / f'round{arm["round"]}' / arm["name"]
            if arm != read(phase / "arm.json"):
                raise ValueError(f"Arm record mismatch: {phase}")
            detail = {k: v for k, v in arm.items() if k != "outcomes"}
            detail["coverage"] = [q["query"] for q in arm["outcomes"] if q["status"] == "VERIFIED"]
            detail["semanticUses"] = sum(q["semanticUse"] for q in arm["outcomes"])
            detail["macroUses"] = sum(q["macroUsed"] for q in arm["outcomes"])
            if detail["coverage"]:
                audit = read(phase / "native/receipt.json")
                positive = [audit["roots"][f"Genesis.query{q}"] for q in detail["coverage"]]
                if audit["status"] != "VERIFIED" or len(positive) != audit["verified"]:
                    raise ValueError(f"Query receipt mismatch: {phase}")
                detail["factUses"] = sum(
                    any(d.startswith("Genesis.fact") for d in root["dependencies"]) for root in positive
                )
            else:
                detail["factUses"] = 0
            totals[f'{arm["round"]}/{arm["name"]}'].update({
                "verified": len(detail["coverage"]), "semanticUses": detail["semanticUses"],
                "macroUses": detail["macroUses"], "factUses": detail["factUses"],
                "queries": len(arm["outcomes"]),
            })
            world_row["arms"].append(detail)
        details.append(world_row)
    return {
        "decision": decision,
        "totals": totals,
        "worlds": details,
        "nativeCounts": Counter(a["status"] for a in audits),
        "auditedDeclarations": sum(a["roots"] for a in audits),
        "nativeReceipts": audits,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    print(json.dumps(analyze(parser.parse_args().run / "run"), indent=2))


if __name__ == "__main__":
    main()
