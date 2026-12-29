#!/usr/bin/env python3
"""Execute the registered, unlocked readiness pilot with local resource supervision."""
from collections import Counter
import importlib.util
import json
from pathlib import Path
import sys

here = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("monitor", here / "v052-experiment.py")
monitor = importlib.util.module_from_spec(spec)
spec.loader.exec_module(monitor)
jar = Path(sys.argv[1]).resolve(strict=True)
out = Path(sys.argv[2]).resolve()
plan = monitor.ROOT / "profiles/v054-readiness.json"
protocol = json.loads(plan.read_text())
base = protocol["base"]
limits = {"processSeconds": base["commandSeconds"] + 5, "leanMiB": base["leanRssMiB"],
          "storageMiBPerRun": base["storageMiB"]}
jvm = ["java", f'-Xmx{base["javaHeapMiB"]}m', "-jar", jar]
out.mkdir()
monitor.write(out / "registration.json", {"protocolSha256": monitor.digest(plan), "executableSha256": monitor.digest(jar),
    "foundationSha256": monitor.digest(monitor.ROOT / "lean/Foundation.lean"),
    "auditorSha256": monitor.digest(monitor.ROOT / "lean/StructuralAuditV2.lean")})


def command(folder, label, args):
    return monitor.command(folder, label, jvm + args, limits)


reservation = out / "seal"
if command(out, "reserve", ["readiness-reserve", reservation, plan])["exit"] != 0:
    raise SystemExit("Failed to seal reservations")
(reservation / "reservations.json").chmod(0o444)
if command(out, "screen", ["readiness-screen", reservation, plan])["exit"] != 0:
    raise SystemExit("Failed to screen metadata")


def summarize(job):
    study = json.loads((job / "study.json").read_text())
    accounting = json.loads((job / "accounting.json").read_text())
    result = {"coveredStates": len(study["states"]), "coverage": Counter(), "outcomes": Counter(),
              "levels": Counter(), "kinds": Counter(), "productiveStates": 0, "continuationOutcomes": Counter(),
              "maxContinuation": 0, "generationNanos": 0, "retrievalNanos": 0, "verificationMs": 0, "ablation": Counter(),
              "usefulProperties": 0, "elapsedNanos": study["elapsedNanos"],
              "recheckNanos": study["recheck"]["verifierNanos"],
              "decisions": accounting["decisions"], "proofSteps": accounting["proofSteps"],
              "nativeCalls": accounting["nativeCalls"], "integrityRecheckCalls": accounting["nativeRecheckCalls"],
              "cutoff": accounting["cutoff"]}
    def costs(attempt, depth):
        result["retrievalNanos"] += attempt["costs"]["retrievalNanos"]
        if attempt["receipt"]:
            result["verificationMs"] += attempt["receipt"]["elapsedMillis"]
        if attempt["ablation"]:
            result["ablation"][attempt["ablation"]] += 1
        if depth:
            result["continuationOutcomes"][attempt["outcome"]] += 1
            result["maxContinuation"] = max(depth, result["maxContinuation"])
        if attempt["continuation"]:
            costs(attempt["continuation"], depth + 1)
    for state, selection in zip(study["states"], accounting["coverage"]):
        result["generationNanos"] += state["generationNanos"]
        result["coverage"]["emptyStates"] += not state["offers"]
        result["coverage"]["offered"] += len(state["offers"])
        productive = False
        for offer, p in zip(state["offers"], selection["probabilities"]):
            result["coverage"]["eligible"] += offer["admissible"]
            result["coverage"]["positiveProbability"] += offer["admissible"] and p["numerator"] > 0
            result["coverage"]["sampled"] += p["sampled"]
            result["coverage"]["executed"] += offer["inclusion"]
            result["coverage"]["eligibleUnexplored"] += offer["admissible"] and not offer["inclusion"]
        for a in state["attempts"]:
            result["outcomes"][a["outcome"]] += 1
            result["kinds"][a["elaborated"]["shape"]["form"]] += 1
            if a["achievement"]:
                result["levels"][a["achievement"]] += 1
            if a["outcome"] == "VERIFIED" and a["achievement"] in {"M1","M2","M3_DIAGRAM","M4"}:
                result["usefulProperties"] += 1
                productive = True
            costs(a, 0)
        result["productiveStates"] += productive
    return result


jobs = [(f"I-coverage-{family}", family, "I", "coverage") for family in protocol["unlockedPilot"]]
jobs += [(f"{arm}-{mode}-{family}", family, arm, mode) for mode, families in protocol["comparisons"].items()
         for family in families for arm in ("S", "G")]
results = {}
for key, family, arm, mode in jobs:
    folder = out / key
    folder.mkdir()
    evidence = folder / "evidence"
    timing = command(folder, "execute", ["readiness-study", evidence, plan, str(family), arm, mode, reservation])
    row = {"family": family, "arm": arm, "mode": mode, "monitor": timing}
    if timing["exit"] == 0:
        row.update(summarize(evidence))
    monitor.write(folder / "summary.json", row)
    results[key] = row
    print(key, timing["exit"], row.get("usefulProperties"), row.get("coverage"), flush=True)

replays = {}
for key, _, _, mode in jobs:
    if mode != "coverage" or results[key]["monitor"]["exit"] != 0:
        continue
    folder = out / key
    timing = command(folder, "validate", ["structural-study-validate", folder / "evidence", plan, folder / "replay"])
    replays[key] = {"monitor": timing, "validated": timing["exit"] == 0}
    print("replay", key, timing["exit"], flush=True)
monitor.write(out / "results.json", {"trials": results, "replays": replays, "eligibility": "RESEARCH_ONLY"})
