#!/usr/bin/env python3
"""Bind a calibration-only budget amendment to immutable previously prepared worlds."""
import hashlib
import json
from pathlib import Path
import shutil
import sys


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


original, amended, profile = map(Path, sys.argv[1:])
src = original / "prepared"
dst = amended / "prepared"
before = json.loads((src / "plan.json").read_text())
after = json.loads(profile.read_text())
expected = dict(before, proofs=40)
if before["proofs"] != 30 or expected != after:
    raise ValueError("amendment may change only the formal discovery cap")
seal = json.loads((src / "seal.json").read_text())
registration = (original / "prepared.sha256").read_text().split()[0]
if digest(src / "seal.json") != registration or seal["plan"] != digest(src / "plan.json"):
    raise ValueError("original plan changed")
for field, filename in {"reference": "reference.json", "exposure": "exposure.json", "bootstrap": "bootstrap/manifest.json"}.items():
    if digest(src / filename) != seal[field]:
        raise ValueError("registered inputs changed")
dst.mkdir()
(dst / "bootstrap").mkdir()
for relative in ("reference.json", "exposure.json", "bootstrap/manifest.json"):
    shutil.copyfile(src / relative, dst / relative)
for family, expected_digest in seal["worlds"].items():
    relative = Path("family-" + family) / "world.json"
    if digest(src / relative) != expected_digest:
        raise ValueError("registered world changed")
    (dst / relative).parent.mkdir()
    shutil.copyfile(src / relative, dst / relative)
shutil.copyfile(profile, dst / "plan.json")
seal.update(engine=digest(amended / "genesis.jar"), learner=digest(amended / "learner.jar"), plan=digest(profile))
with (dst / "seal.json").open("x") as handle:
    json.dump(seal, handle, indent=2, sort_keys=True)
