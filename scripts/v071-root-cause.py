#!/usr/bin/env python3
"""Audit v0.7 candidate surfaces without accessing its sealed target proof outcomes."""
from collections import Counter, defaultdict
from pathlib import Path
import hashlib
import json
import random
import statistics
import sys


def load(path):
    if hashlib.sha256(path.read_bytes()).hexdigest() != inventory[str(path)]:
        raise ValueError(f"Changed archive member {path}")
    return json.loads(path.read_bytes())


def terms(term):
    yield term
    for child in term.get("args", []):
        yield from terms(child)


def nodes(statement):
    return [t for side in statement["goal"].values() for t in terms(side)]


def uses_all(statement):
    return len({t["index"] for t in nodes(statement) if t["node"] == "variable"}) == len(statement["sorts"])


def old_filter(candidate):
    return candidate["status"].startswith("PLAUSIBLE") and len(candidate["operations"]) >= 2 and candidate["nodes"] >= 6 and uses_all(candidate["statement"])


def select(pool, n=4):
    result, seen = [], set()
    for item in pool:
        if item["risk"] in seen:
            continue
        result.append(item)
        seen.add(item["risk"])
        if len(result) == n:
            break
    return result


def overlap(cohort):
    roles = defaultdict(set)
    for role, row in cohort:
        roles[row["risk"]].add(role)
    return sum(len(roles[row["risk"]]) > 1 for _, row in cohort)


def rollup(cohort):
    return {"targets":len(cohort), "crossRoleSkeletonTargets":overlap(cohort),
            "skeletons":len({r["risk"] for _,r in cohort}),
            "distinctExact":len({r["key"] for _,r in cohort}),
            "binders":dict(Counter(len(r["statement"]["sorts"]) for _,r in cohort)),
            "outerConstructor":sum(any(t["node"]=="constructor" for t in r["statement"]["goal"].values()) for _,r in cohort),
            "nominalOperationSlots":dict(Counter(t["function"] for _,r in cohort for t in nodes(r["statement"]) if t["node"]=="application"))}


archive, destination = map(Path, sys.argv[1:])
inventory = {line[66:]:line[:64] for line in (archive/"evidence.sha256").read_text().splitlines()}
worlds, historical, eligible, observed = [], [], [], []
bounds = Counter()
for folder in sorted((archive/"prepared").glob("world-*")):
    w = load(folder/"world.json")
    f = w["family"]
    role = f["role"]
    options = {}
    seen_raw = set()
    for surface in sorted(folder.glob("surface-*.json")):
        s = load(surface)
        bounds["surfaces"] += 1
        bounds["generationBound"] += s["generationBound"]
        bounds["evaluationBound"] += s["evaluationBound"]
        bounds["enumeratedTerms"] += s["terms"]
        bounds["observationClasses"] += s["classes"]
        bounds["representatives"] += s["representatives"]
        for item in s["candidates"]:
            bounds[item["status"]] += 1
            if item["key"] not in seen_raw and uses_all(item["statement"]):
                observed.append((role,item))
                seen_raw.add(item["key"])
            if old_filter(item):
                options.setdefault(item["key"],item)
    pool = list(options.values())
    worlds.append((f["id"],role,pool))
    ranked = select(sorted(pool,key=lambda row:(-len(nodes(row["statement"])),row["key"])))
    assert [r["key"] for r in ranked] == [r["key"] for r in w["targets"]]
    historical.extend((role,r) for r in ranked)
    eligible.extend((role,r) for r in pool)
ablation = {}
for key, order in {
    "small_first":lambda r:(len(nodes(r["statement"])),r["key"]),
    "fingerprint_first":lambda r:r["key"],
    "largest_one_binder":lambda r:(len(r["statement"]["sorts"])!=1,-len(nodes(r["statement"])),r["key"]),
    "largest_two_binders":lambda r:(len(r["statement"]["sorts"])!=2,-len(nodes(r["statement"])),r["key"]),
}.items():
    ablation[key]=rollup([(role,r) for _,role,pool in worlds for r in select(sorted(pool,key=order))])
random_counts=[]
for seed in range(128):
    cohort=[]
    for number,role,pool in worlds:
        draft=list(pool)
        random.Random(seed ^ (number << 16)).shuffle(draft)
        cohort.extend((role,r) for r in select(draft))
    random_counts.append(overlap(cohort))
mechanisms, induction, useful_bindings = Counter(), Counter(), Counter()
for _,role,_ in worlds:
    if role=="test":
        continue
for source in sorted((archive/"episodes").glob("*/B/episodes.json")):
    for e in load(source):
        constructors=tuple(f["constructor"] for f in e["obstacle"]["frames"] if f["constructor"] is not None)
        induction[str(constructors)] += 1
        if e["outcome"] in {"PROOF_ENABLING","PROOF_ACCELERATING"}:
            latest=e["attempts"][-1]
            mechanisms[latest["method"]] += 1
            useful_bindings[len(latest["statement"]["sorts"])] += 1
out={"selected":rollup(historical),"eligibleBeforeSelection":rollup(eligible),"observedCandidateSurface":rollup(observed),
     "selectorAblations":ablation,"randomSelection":{"mean":statistics.mean(random_counts),"range":[min(random_counts),max(random_counts)],"seedCount":128},
     "observationAndEnumeration":bounds,"devInductionCaseSequences":induction,"devUsefulMechanisms":mechanisms,"devUsefulBinders":useful_bindings,
     "sealedProofOutcomesRead":False,"archiveInventory":hashlib.sha256((archive/"evidence.sha256").read_bytes()).hexdigest()}
with destination.open("x") as f:
    json.dump(out,f,indent=2,sort_keys=True)
