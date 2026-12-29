#!/usr/bin/env python3
"""Verify and aggregate local v0.13 evidence without opening final evaluation."""
import collections
import hashlib
import json
from pathlib import Path
import random
import re
import sys


def read(path):
    return json.loads(path.read_text())


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def checked(root, path, expected, cache):
    source = (root / path).resolve()
    assert source.is_relative_to(root), source
    if source not in cache:
        cache[source] = digest(source)
    assert cache[source] == expected, source


def verdict(row):
    if row["status"] != "VERIFIED":
        return False
    audit = row["audit"]
    assert audit["status"] == "VERIFIED" and not audit["axioms"] and not audit["forbidden"]
    return True


def paired(rows, baseline, eligible):
    reference = {row["goal"]["id"]: row for row in baseline}
    by_lineage = collections.defaultdict(list)
    for row in rows:
        goal = row["goal"]
        if goal["id"] in reference and eligible(goal):
            by_lineage[goal["lineage"]].append(int(verdict(row)) - int(verdict(reference[goal["id"]])))
    if not by_lineage:
        return None
    clusters = list(by_lineage.values())
    rng = random.Random(130911)
    samples = []
    for _ in range(5000):
        sampled = rng.choices(clusters, k=len(clusters))
        samples.append(sum(map(sum, sampled)) / sum(map(len, sampled)))
    samples.sort()
    return {
        "lineages": len(clusters),
        "goals": sum(map(len, clusters)),
        "difference": sum(map(sum, clusters)),
        "exclusiveSuccesses": sum(value > 0 for cluster in clusters for value in cluster),
        "exclusiveReferenceSuccesses": sum(value < 0 for cluster in clusters for value in cluster),
        "intervalPercentagePoints": [round(100 * samples[i], 2) for i in (125, 4874)],
    }


def task_attributes(goal):
    if goal["environment"] != "mixed":
        return []
    proposition = goal["proposition"]
    while proposition.get("logical") == "universal":
        proposition = proposition["body"]
    edges = []
    while proposition.get("logical") == "implication":
        premise = proposition["premise"]
        if premise.get("logical") == "equality":
            sides = [premise["equality"][side] for side in ("left", "right")]
        else:
            sides = premise.get("arguments", [])
        if len(sides) == 2:
            edges.append(tuple(json.dumps(side, sort_keys=True) for side in sides))
        proposition = proposition["conclusion"]
    attributes = []
    if proposition.get("logical") == "existential":
        attributes.append("witness-bearing")
    if len(edges) >= 3:
        for start, _ in edges:
            connected = {start}
            for _ in edges:
                for left, right in edges:
                    if left in connected or right in connected:
                        connected.update((left, right))
            if len(connected) >= 4:
                attributes.append("long-premise-chain")
                break
    return attributes


def summarize_trials(root, all_rows, eligible, cache):
    rows = [row for row in all_rows if eligible(row["goal"])]
    result = {"goals": len(rows), "statuses": {}, "verified": 0, "calls": 0, "inspections": 0,
              "validSteps": 0, "symbolicWork": 0, "retrievalAttempts": 0, "retrievalVerified": 0,
              "symbolicProofs": 0, "proposalNanos": 0, "verificationNanos": 0,
              "environment": {}, "difficulty": {}, "attributes": {}, "proofs": [], "theoremDependent": 0}
    native_groups = {}
    for row in rows:
        status = row["status"]
        goal = row["goal"]
        result["statuses"][status] = result["statuses"].get(status, 0) + 1
        good = verdict(row)
        for key in ("environment", "difficulty"):
            pair = result[key].setdefault(str(goal[key]), {"goals": 0, "verified": 0})
            pair["goals"] += 1
            pair["verified"] += int(good)
        for attribute in task_attributes(goal):
            pair = result["attributes"].setdefault(attribute, {"goals": 0, "verified": 0})
            pair["goals"] += 1
            pair["verified"] += int(good)
        trace = row.get("trace")
        if trace:
            for field in ("calls", "inspections", "validSteps"):
                result[field] += trace[field]
            result["proposalNanos"] += trace["nanos"]
        result["symbolicWork"] += row["symbolicWork"]
        result["proposalNanos"] += row.get("symbolicNanos", 0)
        result["retrievalAttempts"] += int(row["retrievalAttempt"])
        result["retrievalVerified"] += int(good and not trace and row["retrievalAttempt"])
        result["symbolicProofs"] += int(good and not trace)
        if row.get("audit") is not None:
            checked(root, row["source"], row["digest"], cache)
            native_groups[row["source"]] = row["verificationGroupNanos"]
        if good:
            result["verified"] += 1
            result["theoremDependent"] += int("Genesis.c901002" in row["audit"]["dependencies"])
            result["proofs"].append({"id": goal["id"], "lineage": goal["lineage"],
                                     "unplanted": goal["unplanted"], "environment": goal["environment"],
                                     "statement": goal["proposition"], "source": row["source"],
                                     "digest": row["digest"], "dependencies": row["audit"]["dependencies"]})
    result["verificationNanos"] = sum(native_groups.values())
    return result


def report(root):
    factory = read(root / "factory-summary.json")
    assert not factory["scienceOpened"] and not read(root / "reserve.json")["opened"]
    cache, seen, statements = {}, set(), collections.defaultdict(set)
    growth, shapes, diversity = [], collections.defaultdict(set), {}
    totals = collections.Counter()
    for shard in factory["shards"]:
        site = shard["site"]
        role = site["role"]
        for filename, hash_key in (("rows", "digest"), ("keys", "keyDigest"), ("basis", "basisDigest"),
                                   ("dependencies", "dependencyDigest")):
            if filename in shard and hash_key in shard:
                checked(root, shard[filename], shard[hash_key], cache)
        entries = read(root / shard["rows"])
        assert len(entries) == shard["roots"]
        for row in entries:
            assert verdict({"status": row["audit"]["status"], "audit": row["audit"]})
            checked(root, row["source"], row["sourceHash"], cache)
            identity = row["key"]
            key = identity.split("/", 1)[1]
            assert identity not in seen, identity
            seen.add(identity)
            statements[role].add(key)
            if role == "train":
                shapes[row["mechanism"]].add(tuple(re.sub(r"(?<=_)[VHI][0-9]+$", "REF", token)
                                                    for token in row["program"]))
                cell = diversity.setdefault(row["mechanism"], {"roots": 0, "proofPositions": 0,
                                                               "primitives": 0, "maxBinders": 0, "lineages": set()})
                cell["roots"] += 1
                cell["proofPositions"] += row["positions"]
                cell["primitives"] += row["primitiveSteps"]
                cell["maxBinders"] = max(cell["maxBinders"], row["binderDepth"])
                cell["lineages"].add(site["id"])
        totals[role] += len(entries)
        growth.append({"lineage": site["id"], "role": role, "environment": site["environment"],
                       "roots": len(entries), "roleCumulative": totals[role], "nativeNanos": shard["oracleNanos"]})
    for mechanism, cell in diversity.items():
        cell["lineages"] = len(cell["lineages"])
        cell["programShapes"] = len(shapes[mechanism])

    fit = {}
    for path in sorted(root.glob("fit-*/progress.json")):
        folder = path.parent
        points = read(path)
        for point in points:
            checked(root, str((folder / point["checkpoint"]).relative_to(root)), point["hash"], cache)
        fit[folder.name[4:]] = {"points": points, "manifest": read(folder / "manifest.json"),
                               "complete": read(folder / "complete.json") if (folder / "complete.json").exists() else None}
    policy = root / "policy"
    progression = {}
    for path in sorted(policy.glob("update-*/progress.json")):
        points = read(path)
        arm = path.parent.name[7:]
        for point in points:
            checked(root, str((path.parent / point["weights"]).relative_to(root)), point["digest"], cache)
            trials = policy / (arm + "-round-" + str(point["round"])) / "trials.json"
            if trials.exists():
                work = summarize_trials(root, read(trials), lambda goal: True, cache)
                assert work["verified"] == point["verified"] and work["goals"] == point["attempted"]
                point["work"] = {key: work[key] for key in ("calls", "inspections", "proposalNanos", "verificationNanos", "statuses")}
        progression[arm] = points
    registration = policy / "registration.json"
    if registration.exists():
        for panel, expected in read(registration)["panels"].items():
            checked(root, str((policy / (panel + ".json")).relative_to(root)), expected, cache)
    training_free = lambda goal: goal["key"] not in seen
    evaluations = {}
    evaluation_rows = {}
    teacher_roots = 0
    for path in sorted(policy.glob("*/teachers.json")):
        for teacher in read(path):
            assert verdict({"status": teacher["audit"]["status"], "audit": teacher["audit"]})
            checked(root, teacher["source"], teacher["digest"], cache)
            teacher_roots += 1
    unplanted = []
    seen_statements = statements["train"] | statements["validation"]
    frozen = policy / "benchmark-typed/trials.json"
    baseline = read(frozen) if frozen.exists() else []
    for path in sorted(policy.glob("*/trials.json")):
        arm = path.parent.name
        if "-round-" in arm:
            continue
        rows = read(path)
        use = training_free if arm.startswith(("scaling-", "transfer-")) else lambda goal: True
        evaluation_rows[arm] = rows
        evaluations[arm] = summarize_trials(root, rows, use, cache)
        if arm == "benchmark-unplanted":
            unplanted = [{"id": row["goal"]["id"], "lineage": row["goal"]["lineage"], "status": row["status"],
                          "statement": row["goal"]["proposition"]} for row in rows]
        evaluations[arm]["originalGoals"] = len(rows)
        evaluations[arm]["exactV013Matches"] = sum(row["goal"]["key"] in seen for row in rows)
        evaluations[arm]["crossWorldStatementMatches"] = sum(
            row["goal"]["key"] not in seen and row["goal"]["key"].split("/", 1)[1] in seen_statements
            for row in rows
        )
        if arm.startswith(("scaling-", "assess-")) or arm in (
            "benchmark-lexical", "benchmark-beam", "benchmark-symbolic", "benchmark-retrieval", "benchmark-hybrid"
        ):
            evaluations[arm]["versusFrozenTyped"] = paired(rows, baseline, use)
    comparisons = {}
    for arm, reference in (
        ("assess-rl", "assess-synthetic"), ("assess-rl", "assess-expert"), ("assess-rl-replay", "assess-rl"),
        ("benchmark-retrieval", "benchmark-symbolic"), ("benchmark-hybrid", "benchmark-symbolic"),
        ("scaling-1m-100k-matched", "scaling-1m-10k-current-matched"),
        ("scaling-5m-100k-matched", "scaling-5m-10k-current-matched"),
        ("scaling-1m-100k-pass", "scaling-1m-10k-current-pass"),
        ("scaling-5m-100k-pass", "scaling-5m-10k-current-pass"),
        ("scaling-5m-100k-pass", "scaling-1m-100k-pass"),
        ("transfer-composition-5m", "transfer-composition-symbolic"),
        ("transfer-composition-5m", "transfer-composition-5m-10k-current"),
        ("transfer-composition-5m", "transfer-composition-1m-100k"),
    ):
        if arm in evaluation_rows and reference in evaluation_rows:
            compare_eligible = training_free if arm.startswith(("scaling-", "transfer-")) else lambda goal: True
            comparisons[arm + " vs " + reference] = paired(evaluation_rows[arm], evaluation_rows[reference], compare_eligible)
    gate = policy / "gate.json"
    return {"roles": factory["roles"], "targetReached": factory["targetReached"], "growth": growth, "diversity": diversity,
            "canonicalStatements": {role: len(keys) for role, keys in statements.items()},
            "statementOverlapAcrossRoles": len(statements["train"] & statements["validation"]),
            "fit": fit, "policy": progression, "gate": read(gate) if gate.exists() else None, "benchmark": evaluations,
            "teacherRoots": teacher_roots, "unplanted": unplanted, "comparisons": comparisons, "scienceOpened": False}


if __name__ == "__main__":
    print(json.dumps(report(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
