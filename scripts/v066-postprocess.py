#!/usr/bin/env python3
"""Describe typed novelty and hindsight scope without changing the registered endpoint."""
from collections import Counter
import json
from pathlib import Path
import sys


def load(path):
    return json.loads(path.read_text())


def terms(term):
    yield term
    for child in term.get("args", ()):
        yield from terms(child)


def tree(statement):
    return [t for side in ("left", "right") for t in terms(statement["goal"][side])]


def depth(term):
    return 1 + max((depth(child) for child in term.get("args", ())), default=0)


def exceeds_historical_bounds(statement):
    for side in ("left", "right"):
        root = statement["goal"][side]
        nodes = list(terms(root))
        if len(nodes) > 7 or depth(root) > 4 or sum(t["node"] == "application" for t in nodes) > 3:
            return True
    return False


def hindsight(root):
    classified = []
    for episode in load(root / "hindsight/results.json"):
        for checked in episode["cases"]:
            statement = checked["statement"]
            used = {t["index"] for t in tree(statement) if t["node"] == "variable"}
            all_used = used == set(range(len(statement["sorts"])))
            classified.append({"family": episode["family"], "original": episode["original"], "case": checked["target"],
                               "verified": checked["receipt"]["decision"]["status"] == "VERIFIED",
                               "preservedBinders": statement["sorts"], "premiseCount": len(statement["premises"]),
                               "allBindersOccur": all_used,
                               "originalStillUnresolved": episode["stillUnresolved"]})
    return classified


def describe(root):
    scenario = root / "final"
    counts = {arm: Counter() for arm in "ABCDE"}
    operations = {arm: set() for arm in "ABCDE"}
    plan = load(scenario / "prepared/plan.json")
    for family in plan["families"]:
        if family["role"] != "test":
            continue
        name = family["id"]
        world = load(scenario / "prepared" / f"family-{name}" / "world.json")
        mapping = {}
        for record in world["declarations"]:
            declaration = record["declaration"]
            node = declaration["shape"]
            if "output" in node and "inputs" in node:
                mapping[declaration["id"]] = node
        for arm in "ABCDE":
            result = load(scenario / "episodes" / str(name) / arm / "results.json")
            for attempt in result["attempts"]:
                deeper = attempt["statement"] is not None and exceeds_historical_bounds(attempt["statement"])
                counts[arm]["largerThanV065ProposalBounds"] += deeper
                if attempt["outcome"] != "USEFUL_VERIFIED":
                    continue
                counts[arm]["largerThanV065Credited"] += deeper
                shapes = [mapping[t["function"]] for t in tree(attempt["statement"]) if t["node"] == "application"]
                counts[arm]["crossCarrierOperations"] += any(
                    any(sort != shape["output"] for sort in shape["inputs"]) for shape in shapes)
                stored = attempt["operations"]
                operations[arm].update(stored)
    return {arm: {"crossCarrierOperations": counts[arm]["crossCarrierOperations"],
                  "largerThanV065ProposalBounds": counts[arm]["largerThanV065ProposalBounds"],
                  "largerThanV065Credited": counts[arm]["largerThanV065Credited"],
                  "distinctOperationAncestryKeys": len(operations[arm])} for arm in counts}


root = Path(sys.argv[1])
record = {"hindsight": hindsight(root)}
if (root / "final/summary.json").exists() and "totals" in load(root / "final/summary.json"):
    record["description"] = describe(root)
with (root / "descriptive-evidence.json").open("x") as handle:
    json.dump(record, handle, indent=2, sort_keys=True)
