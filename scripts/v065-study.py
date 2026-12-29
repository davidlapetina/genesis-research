#!/usr/bin/env python3
"""Execute the registered phases from local artifacts. No model selection uses evaluation results."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import random
import subprocess
import time

ARMS = "ABCDE"


def read(path):
    return json.loads(path.read_text())


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write(path, value):
    pending = path.with_suffix(path.suffix + ".pending")
    with pending.open("x") as handle:
        json.dump(value, handle, indent=2, sort_keys=True)
        handle.write("\n")
    pending.replace(path)


def command(log, args, timeout=90):
    log.parent.mkdir(parents=True, exist_ok=True)
    start = time.monotonic()
    with log.open("x") as out:
        result = subprocess.run([str(x) for x in args], stdout=out, stderr=subprocess.STDOUT, timeout=timeout)
    write(log.with_suffix(".status.json"), {"exit": result.returncode, "wallSeconds": time.monotonic() - start})
    result.check_returncode()


def audit_episode(result, arm, family, snapshot, directory):
    assert result["family"] == family["id"] and result["role"] == family["role"]
    assert result["policy"] == arm and result["snapshot"] == snapshot
    claims = result["discoveries"]
    discoveries = [attempt for attempt in result["attempts"] if attempt["outcome"] == "USEFUL_VERIFIED"]
    assert len(claims) == len(discoveries)
    for attempt in result["attempts"]:
        receipt = attempt["verification"]
        if receipt is not None:
            assert sha(directory / attempt["nativeSource"] / "Candidate.lean") == receipt["sourceSha256"]
        if attempt["outcome"] in {"USEFUL_VERIFIED", "CERTIFIED_DIRECT_REUSE"}:
            assert receipt["decision"]["status"] == "VERIFIED"
    return {entry["key"] for entry in discoveries}


def phase(root, role, plan, seal):
    families = [f for f in plan["families"] if f["role"] == role]
    learner = root / "learner.jar"
    core = root / "genesis.jar"
    prepared = root / "prepared"
    frozen = root / "frozen/decoder.weights"
    updated = root / "updated/decoder.weights"
    dataset = root / "adapt-data"

    def run_family(family):
        name = family["id"]
        arms = ["C"] if role == "adapt" else list(ARMS)
        random.Random(family["seed"] ^ 0x651047).shuffle(arms)
        for arm in arms:
            destination = root / "episodes" / str(name) / arm
            destination.parent.mkdir(parents=True, exist_ok=True)
            weights = {"C": frozen, "D": updated}.get(arm, "-")
            command(root / "logs" / f"{name}-{arm}.log", ["java", "-Xmx384m", "-jar", core, "conjecture-episode",
                    destination, prepared, name, arm, learner, weights, "-" if role == "adapt" else dataset])
            audit_episode(read(destination / "results.json"), arm, family, seal["worlds"][str(name)], destination)
        if role == "trajectory":
            (root / "withholding").mkdir(exist_ok=True)
            command(root / "logs" / f"{name}-withhold.log", ["java", "-Xmx384m", "-jar", core, "conjecture-withhold",
                    root / "withholding" / str(name), prepared, name, learner, root / "episodes" / str(name)],
                    timeout=180)

    # At most two episodes overlap. Arms within each family are sequential.
    with ThreadPoolExecutor(max_workers=2) as workers:
        list(workers.map(run_family, families))


def validation_gate(root, plan, seal, role, arms):
    groups = {}
    seen = {}
    errors = 0
    for family in plan["families"]:
        if family["role"] != role:
            continue
        name = family["id"]
        groups[name] = {}
        for arm in arms:
            directory = root / "episodes" / str(name) / arm
            result = read(directory / "results.json")
            keys = audit_episode(result, arm, family, seal["worlds"][str(name)], directory)
            groups[name][arm] = len(keys)
            for key in keys:
                seen.setdefault(key, set()).add(name)
            errors += sum(a["outcome"] in {"NATIVE_ERROR", "NATIVE_INVALID_AUDIT", "NATIVE_REJECTED"}
                          for a in result["attempts"])
    collisions = sum(len(names) > 1 for names in seen.values())
    productive = sum(group["A"] > 0 for group in groups.values())
    return {"role": role, "groups": groups, "productiveReferenceGroups": productive, "nativeErrors": errors,
            "crossGroupCreditedCollisions": collisions, "passed": productive >= (4 if role == "validation" else 8)
            and not collisions and not errors}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    parser.add_argument("phase", choices=["learn", "evaluate", "trajectory"])
    args = parser.parse_args()
    root = args.run
    plan_path = root / "prepared/plan.json"
    plan = read(plan_path)
    seal_file = root / "prepared/seal.json"
    seal = read(seal_file)
    learner = root / "learner.jar"
    java = ["java", "-Xmx384m", "-jar"]
    if args.phase == "learn":
        frozen = root / "frozen"
        if not (frozen / "fit.json").exists():
            command(root / "logs/bootstrap.log", [*java, learner, "conjecture-fit", frozen, root / "prepared/bootstrap", plan_path])
        else:
            fit = read(frozen / "fit.json")
            assert fit["checkpoint"] == sha(frozen / "decoder.weights") and fit["profile"] == seal["plan"]
            assert fit["dataset"] == seal["bootstrap"] and fit["phase"] == "bootstrap"
        phase(root, "adapt", plan, seal)
        data = root / "adapt-data"
        command(root / "logs/adapt-data.log", [*java, root / "genesis.jar", "conjecture-adapt-data", data,
                root / "prepared", root / "episodes", learner, frozen / "decoder.weights"])
        command(root / "logs/adapt-fit.log", [*java, learner, "conjecture-fit", root / "updated", data,
                plan_path, frozen / "decoder.weights"])
        files = [seal_file, frozen / "decoder.weights", frozen / "fit.json", root / "updated/decoder.weights",
                 root / "updated/fit.json", data / "manifest.json", data / "exposed-targets.json"]
        write(root / "evaluation-lock.json", {str(path): sha(path) for path in files})
    else:
        for path, digest in read(root / "evaluation-lock.json").items():
            if sha(Path(path)) != digest:
                raise ValueError(f"Changed evaluation commitment {path}")
        if args.phase == "evaluate":
            phase(root, "validation", plan, seal)
            validation = validation_gate(root, plan, seal, "validation", ARMS)
            write(root / "validation-gate.json", validation)
            if validation["passed"]:
                phase(root, "test", plan, seal)
                write(root / "test-integrity.json", validation_gate(root, plan, seal, "test", ARMS))
        elif read(root / "validation-gate.json")["passed"]:
            phase(root, "trajectory", plan, seal)


if __name__ == "__main__":
    main()
