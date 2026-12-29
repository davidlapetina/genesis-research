#!/usr/bin/env python3
"""Check archived proof receipts, scope and matched trajectory streams.

The roles distinguish familiar mechanisms from unseen compounds following the
experimental distinction in Keysers et al. (ICLR 2020, Section 2).
"""
from pathlib import Path
import hashlib
import json
import sys

root = Path(sys.argv[1]).resolve()


def read(path):
    return json.loads(path.read_text())


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def verified(trial):
    decision = trial["audit"]["decision"]
    certificate = Path(trial["certificate"]).resolve()
    assert root in certificate.parents
    assert sha(certificate) == trial["audit"]["sourceSha256"]
    assert trial["status"] == decision["status"] == "VERIFIED"
    assert not decision["axioms"] and not decision["forbidden"]
    return decision["dependencies"]


summary = read(root / "summary.json")
pairs = {}
for path in root.glob("collect/*/example-*/pair.json"):
    row = read(path)
    assert row["role"] in {"train", "validation"}
    verified(row["teaching"])
    verified(row["acquisition"])
    assert "Genesis.c9890000" in row["removed"]
    assert all(f"Genesis.c{item['declaration']['id']}" not in row["removed"] for item in row["visible"])
    if row["status"] in {"PROOF_ENABLING", "PROOF_ACCELERATING"}:
        for field in ("with", "replay"):
            assert "Genesis.c9700001" in verified(row[field])
    pairs[row["key"]] = row

dataset = root / "dataset"
for path, digest in read(dataset / "seal.json").items():
    assert sha(dataset / path) == digest
features = [json.loads(line) for line in (dataset / "features.jsonl").read_text().splitlines()]
labels = [json.loads(line) for line in (dataset / "labels.jsonl").read_text().splitlines()]
assert len(features) == len(labels) == summary["final"]["train"]["unique"] + summary["final"]["validation"]["unique"]
assert len({label["helperKey"] for label in labels}) == len(labels)
for feature, label in zip(features, labels, strict=True):
    pair = pairs[label["key"]]
    assert set(feature) == {"target", "context", "obstacle"}
    assert feature["target"] == pair["target"] and feature["obstacle"] == pair["obstacle"]
    for entry in feature["context"]:
        assert "proof" not in entry["shape"]
        assert entry["shape"].get("statement") != label["label"]
    assert pair["target"] != pair["hidden"]

memory_pairs = 0
for path in root.glob("memory/*/memory/trajectory.json"):
    memory = read(path)
    direct = read(path.parents[1] / "direct/trajectory.json")
    for a, b in zip(direct["turns"], memory["turns"], strict=True):
        assert a["key"] == b["key"] and a["target"] == b["target"]
        assert max(a["work"], b["work"]) <= 1440
        if b["added"] is not None:
            witnesses = [offer for offer in b["offers"] if offer["outcome"] in {"PROOF_ENABLING", "PROOF_ACCELERATING"}]
            for witness in witnesses:
                verified(witness["acquisition"])
                assert f"Genesis.c{b['added']}" in verified(witness["with"])
            assert len(witnesses) == 1
        memory_pairs += 1
print(json.dumps({"pairs": len(pairs), "screened_rows": len(labels), "matched_targets": memory_pairs}))
