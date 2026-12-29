#!/usr/bin/env python3
"""Materialize the bounded study views from retained core evidence."""
from hashlib import sha256
import json
from pathlib import Path
import re
import sys


def load(path):
    return json.loads(path.read_text())


root, family_report, output = map(Path, sys.argv[1:4])
results = load(root / "results.json")
runs = []
failures = []
certificates = []
for arm, items in results["arms"].items():
    for item in items:
        if item["monitor"]["exit"] != 0:
            failures.append(item)
            continue
        runs.append({key: item[key] for key in ("arm", "family", "productive", "states", "empty",
                                                "nonredundant", "executed")} | {"seconds": item["monitor"]["seconds"]})
        if arm != "I":
            continue
        path = root / f'I-{item["family"]}/evidence'
        study = load(path / "study.json")
        for state in study["states"]:
            for a in state["attempts"]:
                if a["achievement"] not in ("M4", "M4_INSTANCE", "M5_APPLICATION"):
                    continue
                source = path / a["artifact"] / "Candidate.lean"
                receipt = a["receipt"]
                digest = sha256(source.read_bytes()).hexdigest()
                if digest != receipt["sourceSha256"] or receipt["decision"]["status"] != "VERIFIED":
                    raise ValueError(f"{source} differs from its stored receipt")
                declaration = f'c{a["elaborated"]["id"]}'
                match = re.search(rf"^theorem {declaration} .*?(?=^end Genesis)", source.read_text(), re.M | re.S)
                if match is None:
                    raise ValueError(f"{source} has no named declaration")
                certificates.append({"title": f'I / family {item["family"]} / {a["achievement"]} / {declaration}',
                    "statement": match.group(0).strip(), "evidence": {"kind": "core structural trial native receipt",
                    "source": str(source), "sha256": digest, "audit": receipt["decision"], "stage": state["stage"],
                    "matchedWithoutSchema": a["ablation"]}})
leakage = load(family_report)
metadata = {"structuralStudy": {"runs": runs, "certificates": certificates, "failures": failures,
    "isolation": {key: leakage[key] for key in ("roles", "conservativeComponents", "observedActiveComponents",
                                               "validatedIndependentEvaluationComponents", "trainingEligible")},
    "baselines": results["baselineContext"]}}
with output.open("x") as stream:
    json.dump(metadata, stream, sort_keys=True, indent=2)
    stream.write("\n")
