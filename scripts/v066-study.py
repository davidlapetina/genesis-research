#!/usr/bin/env python3
"""Independent confirmation coordinator. Core mathematical work runs in pinned Java and Lean."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from collections import Counter
import hashlib
import json
from pathlib import Path
import random
import signal
import subprocess
import time

ARMS = "ABCDE"


def load(path):
    return json.loads(path.read_text())


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write(path, value):
    pending = path.with_suffix(".pending")
    with pending.open("x") as handle:
        json.dump(value, handle, indent=2, sort_keys=True)
        handle.write(chr(10))
    pending.replace(path)


def command(log, args, timeout=100):
    log.parent.mkdir(parents=True, exist_ok=True)
    t = time.monotonic()
    with log.open("x") as out:
        p = subprocess.Popen([str(x) for x in args], stdout=out, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            code = p.wait(timeout=timeout)
        except subprocess.TimeoutExpired:
            import os
            os.killpg(p.pid, signal.SIGKILL)
            p.wait()
            code = 124
    write(log.with_suffix(".status.json"), {"exit": code, "wallSeconds": time.monotonic() - t})
    if code:
        raise RuntimeError(f"experiment process exit {code}, see {log}")


def phase(root, plan, seal, role, arms, data=None):
    families = [f for f in plan["families"] if f["role"] == role]
    old = Path("runs/v065-generation")
    weights = {"C": old / "frozen/decoder.weights", "D": old / "updated/decoder.weights", "E": root / "updated/decoder.weights"}

    def run(family):
        name = family["id"]
        order = list(arms)
        random.Random(family["seed"] ^ 0x660353).shuffle(order)
        for arm in order:
            destination = root / "episodes" / str(name) / arm
            destination.parent.mkdir(parents=True, exist_ok=True)
            command(root / "logs" / f"{name}-{arm}.log",
                    ["java", "-Xmx384m", "-jar", root / "genesis.jar", "conjecture-episode", destination,
                     root / "prepared", name, arm, root / "learner.jar", weights.get(arm, "-"), data or "-"])
            x = load(destination / "results.json")
            if x["family"] != name or x["role"] != role or x["policy"] != arm or x["snapshot"] != seal["worlds"][str(name)]:
                raise ValueError(f"mismatched episode {name}-{arm}")
            if arm in weights and x["checkpoint"] != sha(weights[arm]):
                raise ValueError(f"mismatched checkpoint {name}-{arm}")
            discoveries = [a for a in x["attempts"] if a["outcome"] == "USEFUL_VERIFIED"]
            if len({a["key"] for a in discoveries}) != len(discoveries) or len(discoveries) != len(x["discoveries"]):
                raise ValueError(f"nonunique discovery {name}-{arm}")
            for a in x["attempts"]:
                audit = a["verification"]
                if audit is not None and sha(destination / a["nativeSource"] / "Candidate.lean") != audit["sourceSha256"]:
                    raise ValueError(f"changed certificate {name}-{arm}")
                if a["outcome"] in {"USEFUL_VERIFIED", "CERTIFIED_DIRECT_REUSE", "CERTIFIED_SYMMETRIC_REUSE"} and audit["decision"]["status"] != "VERIFIED":
                    raise ValueError(f"unverified credit {name}-{arm}")

    with ThreadPoolExecutor(max_workers=4) as workers:
        list(workers.map(run, families))


def summarize(root, plan, role, arms):
    groups, totals = {}, {a: Counter() for a in arms}
    seen = {}
    for family in plan["families"]:
        if family["role"] != role:
            continue
        name = family["id"]
        groups[name] = {}
        for arm in arms:
            e = root / "episodes" / str(name) / arm
            result = load(e / "results.json")
            attempts = result["attempts"]
            count = Counter(a["outcome"] for a in attempts)
            useful = [a for a in attempts if a["outcome"] == "USEFUL_VERIFIED"]
            for a in useful:
                seen.setdefault(a["key"], set()).add(name)
            group = {"credited": len(useful), "attempts": len(attempts), "multiOperation": sum(len(a["operations"]) > 1 for a in useful),
                     "heterogeneousBinders": sum(len(set(a["statement"]["sorts"])) > 1 for a in useful),
                     "nativeSubmissions": result["nativeSubmissions"], "wallStops": int(result["wallExhausted"]),
                     "processSeconds": load(root / "logs" / f"{name}-{arm}.status.json")["wallSeconds"],
                     "researchNanos": result["elapsedNanos"], "prefixRecheckNanos": result["preprocessingNanos"],
                     **dict(count)}
            for key in ("proofWork", "filterWork", "nativeNanos", "generationNanos", "filterNanos", "searchNanos"):
                group[key] = sum(a[key] for a in attempts)
            inference = e / "inference.json"
            if inference.exists():
                rpc = load(inference)
                group["decoderCalls"] = rpc["calls"]
                group["decoderRoundTripNanos"] = rpc["roundTripNanos"]
            if arm == "A":
                observations = [item for f in e.glob("symbolic-*.json") for item in load(f)]
                group["symbolicRawCandidates"] = sum(len(item["candidates"]) for item in observations)
                group["symbolicObservationWork"] = sum(item["evaluationWork"] for item in observations)
                group["symbolicGenerationWork"] = sum(item["generationWork"] for item in observations)
            groups[name][arm] = group
            totals[arm].update(group)
    return {"groups": groups, "totals": {a: dict(t) for a, t in totals.items()},
            "creditedAcrossContextCollisions": sum(len(ids) > 1 for ids in seen.values())}


def analysis(test, plan):
    groups = list(test["groups"].values())
    n = len(groups)
    total = test["totals"]
    contrasts = {}
    if test["creditedAcrossContextCollisions"]:
        return {"decision": "INCONCLUSIVE", "reason": "Cross-context credited target overlap", **test}
    if any(total[k].get("NATIVE_REJECTED", 0) for k in ARMS):
        return {"decision": "INCONCLUSIVE", "reason": "Native rejection in evaluated arm", **test}
    for control in "CD":
        best = total[control]["credited"]
        observed = (total["E"]["credited"] - best) / best if best else None
        rng = random.Random(660366)
        samples = []
        for _ in range(20_000):
            draws = rng.choices(groups, k=n)
            base = sum(g[control]["credited"] for g in draws)
            if base:
                samples.append((sum(g["E"]["credited"] for g in draws) - base) / base)
        samples.sort()
        ci = [samples[int((len(samples)-1) * q)] for q in (0.025, 0.975)] if samples else None
        contrasts[control] = {"relative": observed, "paired95": ci,
                              "winContexts": sum(g["E"]["credited"] > g[control]["credited"] for g in groups)}
    strongest = max("CD", key=lambda a: total[a]["credited"])
    utilization = total[strongest]["credited"] / (n * plan["proofs"])
    decision = "INCONCLUSIVE"
    if n == 20 and all(c["relative"] is not None and c["relative"] >= .2 and c["paired95"][0] > 0 for c in contrasts.values()):
        decision = "CONTINUE"
    elif n == 20 and utilization <= .8 and contrasts[strongest]["paired95"] and contrasts[strongest]["paired95"][1] < .2:
        decision = "STOP THIS LEARNING ARCHITECTURE"
    return {"decision": decision, "strongestFrozen": strongest, "strongestFrozenUtilization": utilization,
            "comparisons": contrasts, **test}


def args_experience(root, override):
    return override if override is not None else root / "experience"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    parser.add_argument("phase", choices=["calibrate", "adapt", "test"])
    parser.add_argument("--experience", type=Path)
    a = parser.parse_args()
    root = a.run
    sealed = root / "prepared"
    plan = load(sealed / "plan.json")
    seal = load(sealed / "seal.json")
    if a.phase == "calibrate":
        phase(root, plan, seal, "validation", "CD")
        result = summarize(root, plan, "validation", "CD")
        use = max(t["credited"] for t in result["totals"].values()) / (6 * plan["proofs"])
        write(root / "calibration.json", {"gate": .30 <= use <= .79 and not result["creditedAcrossContextCollisions"]
              and not any(t.get("NATIVE_REJECTED", 0) for t in result["totals"].values()),
              "strongestUtilization": use, **result})
    elif a.phase == "adapt":
        phase(root, plan, seal, "adapt", "D")
    else:
        calibration = load(root / "calibration.json")
        if not calibration["gate"]:
            write(root / "summary.json", {"decision": "INCONCLUSIVE", "reason": "Development utilization gate failed"})
            return
        experience = args_experience(root, a.experience)
        choice = load(experience / "selection.json")["primary"]
        data = experience / choice
        frozen = Path("runs/v065-generation")
        artifacts = [sealed / "seal.json", root / "genesis.jar", root / "learner.jar",
                     frozen / "frozen/decoder.weights", frozen / "updated/decoder.weights",
                     data / "manifest.json", data / "rows.json", data / "exposed-targets.json",
                     root / "updated/decoder.weights", root / "updated/fit.json", root / "calibration.json",
                     Path("scripts/v066-study.py"), Path("docs/V066_PROTOCOL.md")]
        write(root / "evaluation-lock.json", {str(p): sha(p) for p in artifacts})
        phase(root, plan, seal, "test", ARMS, data)
        write(root / "summary.json", analysis(summarize(root, plan, "test", ARMS), plan))


if __name__ == "__main__":
    main()
