"""Evaluate the frozen policy on independently collected replication states."""
from __future__ import annotations

import argparse
from collections import Counter
from copy import deepcopy
import json
from pathlib import Path

from data import checked_trajectory, digest, read, read_batch, write
from policy import BASELINES, checkpoint, deterministic, measures, ranker, read_split, ridge

SEEDS = (17, 71, 443)


def benchmark(records, model, linear):
    result = {}
    for name in BASELINES:
        result[name] = []
        for seed in SEEDS:
            choices = [record["outcomes"][ranker(name, model, linear, record["request"], seed)] for record in records]
            if not all(outcome["explored"] for outcome in choices):
                raise ValueError("Matched branch outcomes unavailable")
            result[name].append({"seed": seed, **measures(choices)})
    return result


def signatures(records):
    keys = set()
    for record in records:
        request = record["request"]
        for option in request["actions"] + ([request["followup"]] if request["followup"] else []):
            if option["valid"]:
                keys.add(option["encoding"])
        for edge in request["dependencies"]:
            keys.update(edge.split(">"))
    return keys


def batches(directory):
    return [read_batch(path) for path in sorted(directory.glob("state-*/counterfactual.json"))]


def marginal(records, prior=()):
    traversed = 0
    discovered = signatures(prior)
    snapshots = {record["request"]["snapshot"] for record in prior}
    initial_keys = len(discovered)
    reports = []
    grouped = {}
    for record in records:
        grouped.setdefault(record["request"]["family"], []).append(record)
    for family, arm in grouped.items():
        keys = signatures(arm)
        cost = sum(t["steps"] for record in arm for outcome in record["outcomes"] if outcome["explored"]
                   for t in (outcome["primary"], outcome["downstream"]) if t is not None)
        evaluations = sum(t["evaluated"] for record in arm for outcome in record["outcomes"] if outcome["explored"]
                          for t in (outcome["primary"], outcome["downstream"]) if t is not None)
        elapsed = sum(t["millis"] for record in arm for outcome in record["outcomes"] if outcome["explored"]
                      for t in (outcome["primary"], outcome["downstream"]) if t is not None)
        fresh = len(keys - discovered)
        states = {b["request"]["snapshot"] for b in arm}
        reports.append({"family": family, "newStructuralKeys": fresh, "newSnapshots": len(states - snapshots),
                        "actionTrials": sum(o["explored"] for b in arm for o in b["outcomes"]),
                        "proofSteps": cost, "finiteEvaluations": evaluations, "branchMillis": elapsed,
                        "keysPerThousandProofSteps": 1000 * fresh / cost if cost else None})
        discovered.update(keys)
        snapshots.update(states)
        traversed += cost
    return {"byFamily": reports, "totalProofSteps": traversed, "newStructuralKeys": len(discovered) - initial_keys}


def run(pilot, replication, selected, output, familiar_lab=None):
    deterministic(0)
    dataset = pilot / "dataset"
    selection = read(pilot / "model-selection.json")
    model, _, saved = checkpoint(selected)
    if saved["dataset"]["sha256"] != digest(dataset / "dataset.json") or saved["weightsSha256"] != selection["selectedWeights"]:
        raise ValueError("The checkpoint is not the frozen validation selection")
    train, validation, test = (read_split(dataset, part) for part in ("train", "validation", "test"))
    linear = ridge(train)
    source = read(dataset / "dataset.json")["sources"]
    old_rows = checked_trajectory(pilot / "trajectory-learning")
    new_rows = checked_trajectory(replication / "trajectory-learning")
    known_ids = {b["request"]["universe"] for b in train + validation}
    blocked = signatures(train + validation)
    for row in old_rows:
        if row["universe"] in known_ids:
            blocked.update(row["family"])
    test_family = {b["request"]["family"] for b in test}
    train_family = {b["request"]["family"] for b in train}

    out_family = batches(replication / "family-4-1-lab")
    out_ids = {b["request"]["universe"] for b in out_family}
    out_keys = signatures(out_family)
    for row in new_rows:
        if row["universe"] in out_ids:
            out_keys.update(row["family"])
    overlaps = out_keys & blocked
    known_snapshots = {b["request"]["snapshot"] for b in train + validation}
    out_snapshots = {b["request"]["snapshot"] for b in out_family}
    extra_c = {"states": len(out_family), "overlapKeys": len(overlaps),
               "overlapSnapshots": len(known_snapshots & out_snapshots),
               "familyAlreadyLocked": {b["request"]["family"] for b in out_family} <= test_family
               and not ({b["request"]["family"] for b in out_family} & train_family)}
    if out_family and not overlaps and not extra_c["overlapSnapshots"] and extra_c["familyAlreadyLocked"]:
        extra_c["baselines"] = benchmark(out_family, model, linear)
    else:
        extra_c["status"] = "UNAVAILABLE"

    seen_states = {b["request"]["snapshot"] for b in train + validation + test}
    seen_actions = blocked
    familiar = batches(replication / "family-0-1-lab")
    familiar_evaluation = familiar if familiar_lab is None else batches(familiar_lab)
    retained = []
    exclusions = {"sharedState": 0, "tooFewNovelActions": 0, "unfamiliarFamily": 0, "equivalentActionsMasked": 0}
    for b in familiar_evaluation:
        request = b["request"]
        if request["family"] not in train_family:
            exclusions["unfamiliarFamily"] += 1
            continue
        if request["snapshot"] in seen_states:
            exclusions["sharedState"] += 1
            continue
        filtered = deepcopy(b)
        for option, observed in zip(filtered["request"]["actions"], filtered["outcomes"], strict=True):
            if option["valid"] and option["encoding"] in seen_actions:
                option["valid"] = False
                exclusions["equivalentActionsMasked"] += 1
            if not option["valid"]:
                continue
            trial = observed["primary"]
            # Familiar-family replication compares the primary action only.
            # Its continuation can be a previously observed goal.
            observed["downstream"] = None
            observed["reused"] = 0
            observed["utility"] = None if trial["status"] == "UNKNOWN" else (
                ((1.0 + 0.12 * min(option["concepts"], 3)) if trial["status"] == "VERIFIED" else 0)
                - 0.10 * trial["steps"] / request["limits"]["proofWork"])
        if sum(a["valid"] for a in filtered["request"]["actions"]) < 2:
            exclusions["tooFewNovelActions"] += 1
            continue
        retained.append(filtered)
    outcomes = Counter(o["primary"]["status"] for b in retained
                       for a, o in zip(b["request"]["actions"], b["outcomes"], strict=True) if a["valid"])
    level_b = {"states": len(retained), "sourceStates": len(familiar_evaluation), "exclusions": exclusions,
               "eligibleOutcomes": outcomes,
               "frontierWidths": sorted({b["request"]["width"] for b in familiar_evaluation}),
               "boundary": "New seed and snapshots in one familiar family; prior goal encodings masked; primary action only"}
    if retained:
        level_b["baselines"] = benchmark(retained, model, linear)
    else:
        level_b["status"] = "UNAVAILABLE"
    write(output, {"version": 1, "checkpoint": saved["weightsSha256"], "seededRandom": SEEDS,
                   "corpusContextSources": len(source), "withinFamily": level_b, "secondTestSeed": extra_c,
                   "marginalPilot": marginal(train + validation + test),
                   "marginalReplication": marginal(familiar + out_family, train + validation + test),
                   "marginalWiderFrontier": None if familiar_lab is None else
                   marginal(familiar_evaluation, train + validation + test + familiar + out_family)})
    print(json.dumps({"withinFamilyStates": len(retained), "secondTestSeedStates": extra_c["states"],
                      "crossFamilyOverlap": len(overlaps)}, sort_keys=True))


def main():
    parser = argparse.ArgumentParser()
    for name in ("pilot", "replication", "checkpoint", "output"):
        parser.add_argument(name, type=Path)
    parser.add_argument("--familiar-lab", type=Path)
    args = parser.parse_args()
    run(args.pilot, args.replication, args.checkpoint, args.output, args.familiar_lab)


if __name__ == "__main__":
    main()
