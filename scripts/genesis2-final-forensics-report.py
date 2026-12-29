"""Verify the frozen five-pair dossier and summarize existing certificates without launching Lean."""
import argparse
import hashlib
import json
from pathlib import Path


def load(path):
    return json.loads(path.read_text())


def verify_receipt(receipt):
    source = Path(receipt["source"])
    audit = receipt["audit"]
    digest = hashlib.sha256(source.read_bytes()).hexdigest()
    if digest != audit["sourceSha256"]:
        raise ValueError(f"Native source drift: {source}")
    decision = audit["decision"]
    if decision["status"] == "VERIFIED" and (decision["axioms"] or decision["forbidden"]):
        raise ValueError(f"Native dependency violation: {source}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("corrected", type=Path)
    parser.add_argument("compositional", type=Path)
    args = parser.parse_args()
    roots = [r / "run" for r in (args.original, args.corrected, args.compositional)]
    commitments = [load(r / "docket.json") for r in roots]
    if not commitments[0] == commitments[1] == commitments[2] or len(commitments[0]) != 5:
        raise ValueError("Forensic pair commitment mismatch")
    original, corrected, compositional = (load(r / "result.json") for r in roots)
    output = []
    for case, a, b, t in zip(commitments[0], original, corrected, compositional, strict=True):
        key = (case["seed"], case["ordinal"])
        if any((row["seed"], row["ordinal"]) != key for row in (a, b, t)):
            raise ValueError("Forensic result did not match committed pair")
        rows = [*a["attempts"], *b["attempts"], t]
        for row in rows:
            if row["receipt"]:
                verify_receipt(row["receipt"])
            if row["status"] == "VERIFIED" and (not row["receipt"] or
                    row["receipt"]["audit"]["decision"]["status"] != "VERIFIED"):
                raise ValueError("Missing or nonpositive certificate")
        output.append({
            "seed": key[0], "ordinal": key[1], "width": case["width"],
            "originalArchivedSplit": a["oldArchivedNanos"],
            "originalSplitReplay": a["splitReplay"],
            "originalDiagram": a["attempts"],
            "correctedDiagram": b["attempts"],
            "compositional": t,
            "verified": any(row["status"] == "VERIFIED" for row in rows),
            "certifiedUtility": t["utility"] or b["certifiedUtility"] or a["certifiedUtility"],
        })
    print(json.dumps({
        "rows": output,
        "verifiedPairs": sum(item["verified"] for item in output),
        "pairsReachingArchivedUtilityThreshold": sum(
            bool(item["certifiedUtility"] and item["certifiedUtility"]["thresholdReached"]) for item in output
        ),
    }, indent=2))


if __name__ == "__main__":
    main()
