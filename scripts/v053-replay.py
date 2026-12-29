#!/usr/bin/env python3
"""Replay selected entire studies and export provenance-bound typed observations."""
import argparse
import importlib.util
import json
from pathlib import Path

here = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("monitor", here / "v052-experiment.py")
monitor = importlib.util.module_from_spec(spec)
spec.loader.exec_module(monitor)
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("jar", type=Path)
parser.add_argument("collection", type=Path)
parser.add_argument("output", type=Path)
parser.add_argument("arms", nargs="+")
args = parser.parse_args()
protocol = monitor.ROOT / "profiles/v053-study.json"
plan = json.loads(protocol.read_text())
limits = {"processSeconds": plan["commandSeconds"], "leanMiB": plan["leanRssMiB"],
          "storageMiBPerRun": plan["storageMiB"]}
jvm = ["java", f'-Xmx{plan["javaHeapMiB"]}m', "-jar", args.jar.resolve(strict=True)]
out = args.output.resolve()
out.mkdir()
results = {}
for label in args.arms:
    source = (args.collection / label / "evidence").resolve(strict=True)
    job = out / label
    job.mkdir()
    timing = monitor.command(job, "validate", jvm + ["structural-study-validate", source, protocol,
        job / "replay"], limits)
    result = json.loads((job / "validate.json").read_text()) if timing["exit"] == 0 else {"verified": False}
    results[label] = result | {"monitor": timing}
    print(label, timing["exit"], result, flush=True)
monitor.write(out / "validation.json", results)
if any(not r["verified"] for r in results.values()):
    raise SystemExit(1)
