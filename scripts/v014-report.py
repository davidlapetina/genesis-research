#!/usr/bin/env python3
"""Authenticate development evidence and report separated v0.14 outcomes."""
import argparse
from collections import Counter, defaultdict
from hashlib import file_digest
import json
from pathlib import Path
import random
import re
import shutil


def read(path):
    return json.loads(path.read_text())


def sha(path):
    with path.open("rb") as stream:
        return file_digest(stream, "sha256").hexdigest()


def authenticate(root, relative, expected, cache):
    path = (root / relative).resolve()
    assert path.is_relative_to(root), path
    if path not in cache:
        cache[path] = sha(path)
    assert cache[path] == expected, path


def verify_audit(row):
    audit = row["audit"]
    assert audit["status"] == "VERIFIED" and not audit["axioms"] and not audit["forbidden"]


def skeleton(program):
    return tuple(re.sub(r"(?<=_)[VHI]\d+$", "REF", token) for token in program)


def certificate_depth(certificate):
    return 1 + max((certificate_depth(child) for child in certificate["children"]), default=0)


def scaling(root, cache, prior=None):
    summary = read(root / "factory-summary.json")
    assert not summary["finalOpened"]
    distinct = set()
    declarations = set()
    families = Counter()
    environments = Counter()
    structures = defaultdict(set)
    depths = defaultdict(Counter)
    new_structure_roots = 0
    tokens = 0
    for shard in summary["shards"]:
        for field, stamp in (("rows", "digest"), ("keys", "keyDigest"), ("basis", "basisDigest"),
                             ("dependencies", "dependencyDigest")):
            authenticate(root, shard[field], shard[stamp], cache)
        entries = read(root / shard["rows"])
        assert len(entries) == shard["roots"]
        for row in entries:
            verify_audit(row)
            authenticate(root, row["source"], row["sourceHash"], cache)
            key = row["key"]
            assert key not in declarations
            declarations.add(key)
            distinct.add(key.split("/", 1)[1])
            family = row["mechanism"]
            shape = skeleton(row["program"])
            families[family] += 1
            structures[family].add(shape)
            depths[family][certificate_depth(row["certificate"])] += 1
            environments[shard["site"]["environment"]] += 1
            tokens += len(row["program"]) + 1
            if family == "partitioned-branching" and (prior is None or shape not in prior):
                new_structure_roots += 1
    assert len(declarations) == summary["roots"]
    free = shutil.disk_usage(root).free
    roots = summary["roots"]
    seconds = summary["wallNanos"] / 1e9
    bytes_per = summary["bytes"] / max(1, roots)
    required_bytes = round((1_000_000 - roots) * bytes_per) + 5 * (1 << 30)
    checks = {"throughput": roots / max(1, seconds) >= 55, "families": len(families) >= 8 and len(environments) >= 2,
              "normalizedNovelty": len(distinct) >= .95 * roots, "newMechanisms": new_structure_roots >= .05 * roots,
              "storage": free >= required_bytes, "aggregateTime": seconds * 1_000_000 / max(1, roots) <= 150 * 60,
              "firstTranche": roots >= 100000}
    local_bytes = round(max(0, 250_000 - roots) * bytes_per) + 5 * (1 << 30)
    local_ok = all(value for name, value in checks.items() if name not in ("storage", "aggregateTime")) and (
        free >= local_bytes and seconds * 250_000 / max(1, roots) <= 150 * 60)
    return {"roots": roots, "seconds": seconds, "bytes": summary["bytes"], "rootRate": roots / max(1, seconds),
            "normalizedStatements": len(distinct), "families": families, "environments": environments,
            "skeletonsByFamily": {family: len(keys) for family, keys in structures.items()}, "proofTokens": tokens,
            "certificateDepths": depths,
            "newSkeletonMechanismRoots": new_structure_roots, "headroomBytes": free, "remainingRequiredBytes": required_bytes,
            "checks": checks, "approved": all(checks.values()), "localApproved": local_ok,
            "localRequiredBytes": local_bytes}, declarations


def prior_shapes():
    root = Path("runs/v013-scale").resolve()
    cache = {}
    shapes = set()
    for shard in read(root / "factory-summary.json")["shards"]:
        if shard["site"]["role"] != "train":
            continue
        authenticate(root, shard["rows"], shard["digest"], cache)
        for row in read(root / shard["rows"]):
            shapes.add(skeleton(row["program"]))
    return shapes


def summarize(rows, root, cache):
    verified = set()
    states = Counter()
    env = defaultdict(Counter)
    calls = work = nanos = 0
    verification = {}
    proofs = []
    for row in rows:
        goal = row["goal"]
        status = row["status"]
        states[status] += 1
        env[goal["environment"]][status] += 1
        if status == "VERIFIED":
            verify_audit(row)
            authenticate(root, row["source"], row["digest"], cache)
            verified.add(goal["id"])
            proofs.append({"id": goal["id"], "source": row["source"], "digest": row["digest"],
                           "environment": goal["environment"], "dependencies": row["audit"]["dependencies"]})
        if row.get("audit") is not None:
            verification[row["source"]] = row["verificationGroupNanos"]
        if row["trace"]:
            calls += row["trace"]["calls"]
            work += row["trace"]["inspections"]
            nanos += row["trace"]["nanos"]
    return {"goals": len(rows), "verified": len(verified), "statuses": states, "environments": env,
            "calls": calls, "prefixInspections": work, "wallNanos": nanos, "nativeNanos": sum(verification.values()),
            "proofs": proofs}, verified


def paired(rows, baseline, first, second):
    groups = defaultdict(list)
    other = {r["goal"]["id"] for r in baseline}
    for row in rows:
        goal = row["goal"]
        if goal["id"] in other:
            groups[goal["lineage"]].append(int(goal["id"] in first) - int(goal["id"] in second))
    blocks = list(groups.values())
    if not blocks:
        return None
    randomizer = random.Random(140719)
    samples = []
    for _ in range(5000):
        sampled = randomizer.choices(blocks, k=len(blocks))
        samples.append(100 * sum(map(sum, sampled)) / sum(map(len, sampled)))
    samples.sort()
    points = [value for block in blocks for value in block]
    return {"goals": len(points), "lineages": len(blocks), "exclusive": points.count(1), "referenceExclusive": points.count(-1),
            "intervalPercentagePoints": [round(samples[125], 2), round(samples[4874], 2)]}


def inspect(root, prior):
    cache = {}
    scale, new_keys = scaling(root, cache, prior)
    for transient in ("approved", "localApproved", "checks", "headroomBytes", "remainingRequiredBytes", "localRequiredBytes"):
        scale.pop(transient)
    registration = read(root / "policy/registration.json")
    assert not registration["finalOpened"]
    panels = {}
    for name, digest in registration["panels"].items():
        path = f"policy/{name}.json"
        authenticate(root, path, digest, cache)
        panels[name] = {goal["key"] for goal in read(root / path)}
    for name in ("rl-familiar", "rl-composition", "rl-monitor"):
        if name in panels:
            assert panels[name].isdisjoint(panels["rl-courses"]), name
    teacher_roots = 0
    for file in sorted((root / "policy").rglob("teachers.json")):
        for teacher in read(file):
            verify_audit({"audit": teacher["audit"]})
            authenticate(root, teacher["source"], teacher["digest"], cache)
            teacher_roots += 1
    fits = {}
    for file in sorted(root.glob("fit-*/progress.json")):
        progress = read(file)
        for step in progress:
            authenticate(root, str((file.parent / step["checkpoint"]).relative_to(root)), step["hash"], cache)
        fits[file.parent.name] = {"manifest": read(file.parent / "manifest.json"), "progress": progress}
    arms = {}
    raw = {}
    solved = {}
    for path in sorted(root.glob("policy/*/trials.json")):
        key = path.parent.name
        if key.startswith("rl14-") and "-round-" in key:
            continue
        rows = read(path)
        raw[key] = rows
        arms[key], solved[key] = summarize(rows, root, cache)
        arms[key]["freshFactoryExposure"] = sum(row["goal"]["key"] in new_keys for row in rows)
    comparisons = {}
    for arm, rows in raw.items():
        track = arm.rsplit("-", 1)[-1]
        baseline = "historical-" + track if arm.startswith("fit-") else "search-policy" if arm.startswith("search-") else None
        if baseline in raw and arm != baseline:
            comparisons[arm] = paired(rows, raw[baseline], solved[arm], solved[baseline])
        current = "current-" + track
        if arm.startswith("fit-E-") and current in raw:
            comparisons[f"{arm} vs {current}"] = paired(rows, raw[current], solved[arm], solved[current])
    if "search-value" in arms and "search-policy" in arms:
        val, policy = (arms[key] for key in ("search-value", "search-policy"))
        value_gate = val["verified"] > policy["verified"] or (
            val["verified"] == policy["verified"] and val["prefixInspections"] <= .9 * policy["prefixInspections"])
    else:
        value_gate = None
    forward = {}
    forward_keys = {}
    for path in sorted(root.glob("forward-*/trials.json")):
        rows = read(path)
        counts = Counter()
        shapes = Counter()
        keys = set()
        for row in rows:
            counts[row["status"]] += 1
            if row["status"] == "VERIFIED":
                verify_audit(row)
                authenticate(root, row["source"], row["digest"], cache)
                counts["archivalNovel"] += int(row["novel"])
                counts["freshFactoryOverlap"] += int(row["key"] in new_keys)
                shapes[skeleton(row["program"])] += 1
                keys.add(row["key"])
            counts["steps"] += row["steps"]
            counts["alternativeActions"] += row["alternatives"]
            counts["modelCalls"] += row["modelCalls"]
        counts["proposals"] = len(rows)
        counts["nativeNanos"] = sum(read(receipt)["batch"]["verifierNanos"] for receipt in path.parent.glob("site-*/audit.json"))
        counts["programShapes"] = len(shapes)
        counts["largestShape"] = max(shapes.values(), default=0)
        forward[path.parent.name] = counts
        forward_keys[path.parent.name] = keys
    forward_overlap = {}
    for cycle in (1, 2):
        neural_arm, random_arm = (f"forward-{cycle}-{arm}" for arm in ("neural", "random"))
        if neural_arm in forward_keys and random_arm in forward_keys:
            forward_overlap[cycle] = len(forward_keys[neural_arm] & forward_keys[random_arm])
    def optional(name):
        path = root / name
        return read(path) if path.exists() else None
    updates = {}
    for path in sorted(root.glob("policy-update-*/progress.json")):
        arm = path.parent.name.removeprefix("policy-update-")
        rounds = read(path)
        total = Counter()
        distinct = set()
        for step in rounds:
            for name in ("episodes", "verified", "learnedExamples", "trainingTokens", "updates"):
                total[name] += step[name]
            if step["checkpoint"]:
                authenticate(root, str((path.parent / step["checkpoint"]).relative_to(root)), step["hash"], cache)
            if step["episodes"]:
                rows = read(root / "policy" / f"rl14-{arm}-round-{step['round']}" / "trials.json")
                evidence, proved = summarize(rows, root, cache)
                assert evidence["verified"] == step["verified"] and evidence["goals"] == step["episodes"]
                distinct.update(proved)
                for name in ("calls", "prefixInspections", "wallNanos", "nativeNanos"):
                    total[name] += evidence[name]
        total["distinctVerified"] = len(distinct)
        total["rounds"] = len(rounds)
        total["elapsedNanos"] = rounds[-1]["elapsedNanos"]
        updates[arm] = {"total": total, "progress": rounds}
    decision = None
    expected = ("rl", "rl-replay", "expert", "synthetic")
    if "rl14-frozen-rl-familiar" in arms and all(f"rl14-{arm}-100-rl-composition" in arms for arm in expected):
        baseline = arms["rl14-frozen-rl-familiar"]["verified"]
        composition = {arm: arms[f"rl14-{arm}-100-rl-composition"]["verified"] for arm in expected}
        familiar = {arm: arms[f"rl14-{arm}-100-rl-familiar"]["verified"] for arm in expected}
        for track in ("familiar", "composition"):
            for arm in expected:
                key = f"rl14-{arm}-100-rl-{track}"
                for label in ("frozen", "expert-100", "synthetic-100"):
                    other = f"rl14-{label}-rl-{track}"
                    if key != other:
                        comparisons[f"{key} vs {other}"] = paired(raw[key], raw[other], solved[key], solved[other])
        decision = {"familiar": familiar, "composition": composition, "frozenFamiliar": baseline,
                    "frozenComposition": arms["rl14-frozen-rl-composition"]["verified"],
                    "thousandEligible": all(composition["rl"] >= composition[arm] + 4 for arm in ("expert", "synthetic"))
                        and familiar["rl"] >= baseline - 2}
        for track in ("familiar", "composition"):
            for arm in expected:
                key = f"rl14-{arm}-100-rl-{track}"
                for label in ("v012", "v013"):
                    reference = f"policy-reference-{label}-rl-{track}"
                    if reference in raw:
                        comparisons[f"{key} vs {reference}"] = paired(raw[key], raw[reference], solved[key], solved[reference])
    counterexamples = {}
    for file in sorted(root.glob("*-counterexamples.json")):
        counterexamples[file.name] = Counter(row["status"] for row in read(file))
    reuse = optional("reuse/probes.json") or []
    for probe in reuse:
        if probe["source"]:
            authenticate(root, probe["source"], probe["digest"], cache)
    useful = [probe for probe in reuse if probe["used"] and probe["with"] == "VERIFIED" and
              (probe["without"] != "VERIFIED" or probe["withWork"] < probe["withoutWork"])]
    useful_lineages = {Path(probe["source"]).parent.name for probe in useful}
    return {"scaling": scale, "continuation": optional("continuation-qualified.json"),
            "mixture": optional("mixture-calibration.json"), "roles": optional("role-calibration.json"),
            "fit": fits, "competenceGate": optional("competence-gate.json"), "proof": arms, "paired": comparisons,
            "valueGate": value_gate, "forward": forward, "forwardNeuralRandomOverlap": forward_overlap,
            "counterexamples": counterexamples, "reuse": reuse,
            "verifiedTeacherRoots": teacher_roots, "cycleTwoTrainingEligible": len(useful) >= 20 and len(useful_lineages) >= 4,
            "usefulForwardRoots": len(useful), "usefulForwardLineages": len(useful_lineages),
            "policy": updates, "policyDecision": decision, "finalOpened": False}


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path)
    parser.add_argument("--scale-only", action="store_true")
    args = parser.parse_args()
    prior = prior_shapes()
    root = args.root.resolve()
    result = scaling(root, {}, prior)[0] if args.scale_only else inspect(root, prior)
    print(json.dumps(result, indent=2, sort_keys=True))
