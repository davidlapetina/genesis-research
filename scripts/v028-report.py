"""Summarize already-open v0.28 evidence without executing search or reading historical runs."""
import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path
import statistics


def read(path):
    return json.loads(path.read_text())


def scores(rows, keys):
    groups = defaultdict(list)
    for row in rows:
        groups[tuple(row[k] for k in keys)].append(row)
    result = []
    for key, group in sorted(groups.items()):
        accepted = [row for row in group if row["status"] == "VERIFIED"]
        elapsed = sum(row["elapsedNanos"] for row in group)
        verification = sum(row["verificationNanos"] for row in group)
        result.append(dict(zip(keys, key)) | {
            "statuses": dict(Counter(row["status"] for row in group)),
            "procedureOutcomes": dict(Counter(row["procedureOutcome"] for row in group)),
            "verified": [[row["program"], row["slot"]] for row in accepted],
            "medianWork": statistics.median(row["work"] for row in group),
            "elapsedMillis": round(elapsed / 1e6, 3),
            "verificationMillis": round(verification / 1e6, 3),
            "verificationShare": round(verification / elapsed, 4),
            "censoredWithoutVerifier": [
                [row["program"], row["slot"], row["work"], round(row["elapsedNanos"] / 1e6, 3)]
                for row in group if row["status"].endswith("CENSORED") and not row["sources"]
            ],
        })
    return result


def native_index(root):
    entries = []
    for source in sorted(root.rglob("Candidate.lean")):
        digest = hashlib.sha256(source.read_bytes()).hexdigest()
        receipt_path = source.parent / "receipt.json"
        if receipt_path.is_file():
            receipt = read(receipt_path)["audit"]
            if receipt["sourceSha256"] != digest:
                raise ValueError(f"Native source drift at {source}")
            decision = receipt["decision"]
            if decision["status"] == "VERIFIED" and (decision["axioms"] or decision["forbidden"]):
                raise ValueError(f"Invalid positive receipt at {source}")
            status = decision["status"]
        else:
            messages = [json.loads(line) for line in (source.parent / "lean.jsonl").read_text().splitlines()]
            roots = [
                json.loads(m["data"].removeprefix("GENESIS_AUDIT ")) for m in messages
                if m["data"].startswith("GENESIS_AUDIT ")
            ]
            root_decl = source.read_text().split("#genesis_audit 1 ")[-1].split()[0]
            accepted = [
                r for r in roots if r["declaration"] == root_decl and r["accepted"]
                and not r["axioms"] and not r["forbidden"]
            ]
            status = "VERIFIED" if len(accepted) == 1 and not any(
                m["severity"] == "error" for m in messages
            ) and (source.parent / "stderr.log").stat().st_size == 0 else "UNKNOWN_OR_REJECTED"
        entries.append({"source": str(source), "sha256": digest, "status": status})
    return entries


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    run = parser.parse_args().run
    root = run / "measurements"
    tuning = read(root / "tuning.json")
    confirmation = read(root / "confirmation.json")
    sources = native_index(root)
    index = {str(Path(entry["source"])): entry["status"] for entry in sources}
    for row in tuning + confirmation:
        if row["status"] == "VERIFIED" and (not row["sources"] or index[row["sources"][-1]] != "VERIFIED"):
            raise ValueError(f"Unverified positive outcome {row['program']}/{row['slot']}/{row['arm']}")
    summary = {
        "selection": read(root / "selection.json"),
        "gate": read(root / "gate.json"),
        "tuning": scores(tuning, ("family", "workCap", "wallCap")),
        "confirmation": scores(confirmation, ("family", "arm", "workCap", "wallCap")),
        "verificationProbe": read(root / "verification-probe" / "probes.json"),
        "nativeCounts": dict(Counter(entry["status"] for entry in sources)),
        "nativeEvidence": sources,
    }
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
