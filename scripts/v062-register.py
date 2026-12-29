#!/usr/bin/env python3
"""Expand the prospective v0.6.2 recipe/seed registration without opening outcomes."""

import argparse
from hashlib import sha256
import json
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("profile", type=Path)
    parser.add_argument("collector", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    raw = args.profile.read_bytes()
    plan = json.loads(raw)
    if plan["version"] != 1 or plan["track"] != "B-mathematical-transfer":
        raise ValueError("Unsupported research registration")
    families, seeds, recipes = {}, {}, {}
    for role, reservation in plan["reservation"].items():
        for i in range(reservation["count"]):
            family = reservation["firstFamily"] + i
            if family in families:
                raise ValueError("Overlapping family IDs")
            families[family] = role
            seeds[family] = plan["seedStart"] + (family - 6210) * plan["seedStride"]
            recipes[family] = plan["recipeOrder"][i % len(plan["recipeOrder"])]
    development = [family for family, role in families.items() if role in {"train", "validation"}]
    collector = {
        "version": 1,
        "base": {
            "version": 1, "familyReservations": families, "activeFamilies": development,
            "seeds": seeds, "stages": plan["stages"],
            **{name: plan["collector"][name] for name in ("commandSeconds", "javaHeapMiB", "leanRssMiB", "storageMiB")},
            "budgets": {"types": 1, "objects": 5, "conjectures": plan["collector"]["conjecturesPerPhase"],
                        "proofWork": 384, "generalizations": 1, "reuse": 2, "sharedOffers": 12,
                        "executionPerState": 3, "continuation": 0},
            "arms": {"I": "existing coverage collector"},
            "endpoints": ["all recorded frontiers including empty"],
            "baselineComparability": "registered symbolic trajectory; controller outcomes run later on fixed prefixes",
            "sampling": "existing seeded coverage selects symbolic corpus updates"
        },
        "recipes": recipes,
        "seededCoverage": {"enumerateThrough": 3, "largeSample": 2, "salt": plan["observations"]["salt"], "continuationSteps": 0},
        "guestLimits": {"wallMillis": 45000, "decisionCap": 80, "proofCap": 1536, "leanCap": 40},
        "comparisons": {mode: [] for mode in ("wall", "decisions", "proof", "lean")},
        "unlockedPilot": development,
        "partitionRules": {"scope": "development trajectories and metadata-only future reservations"},
        "endpoints": ["whole-frontier conjecture and strategy opportunities"]
    }
    args.output.mkdir()
    (args.output / "research.json").write_bytes(raw)
    (args.output / "collector.json").write_text(json.dumps(collector, sort_keys=True, indent=2) + "\n")
    (args.output / "registration.json").write_text(json.dumps({
        "version": 1, "profile": sha256(raw).hexdigest(),
        "collector": sha256(args.collector.read_bytes()).hexdigest(),
        "development": development,
        "reserved": [family for family in families if family not in development],
        "trainingAuthorized": False,
    }, sort_keys=True, indent=2) + "\n")


if __name__ == "__main__":
    main()
