"""Independently reconstruct the five archived v0.5 equality-cohort locks."""

import json
from pathlib import Path

from measure import PARTS, PILOT, load, rows

profile = load(Path("profiles/v05-pilot.json"))


def cohort(root):
    trajectory = {}
    for part in PARTS:
        for record in rows(root / "trajectory-learning" / (part + ".jsonl")):
            trajectory.setdefault(record["universe"], set()).update(record["family"])
    found = []
    for lab in sorted(root.glob("family-*-lab")):
        export = lab.with_name(lab.name.removesuffix("-lab") + "-export")
        manifest = load(export / "universe.json")
        keys = set(trajectory[manifest["id"]])
        for batch in sorted(lab.glob("state-*/counterfactual.json")):
            request = load(batch)["request"]
            keys.update(("snapshot:" + request["snapshot"], "family:" + request["family"]))
            keys.update(a["encoding"] for a in request["actions"] if a["valid"])
            if request["followup"] is not None:
                keys.add(request["followup"]["encoding"])
            for edge in request["dependencies"]:
                keys.update(edge.split(">"))
        found.append((manifest["family"]["structure"]["variant"], keys))
    return found


def components(cohorts):
    # Compute graph reachability from the smallest remaining variant.
    unvisited = set(range(len(cohorts)))
    while unvisited:
        pending = [min(unvisited)]
        own = []
        while pending:
            member = pending.pop()
            if member in unvisited:
                unvisited.remove(member)
                own.append(member)
                pending.extend(i for i in unvisited if cohorts[i][1] & cohorts[member][1])
        yield [cohorts[i] for i in own]


baseline = set()
for path in [profile["bootstrap"], *profile["protectedPilots"]]:
    baseline.update(*[group[1] for group in cohort(Path(path))])
result = {}
for path in sorted(PILOT.glob("cycle-*")):
    baseline.update(*[group[1] for group in cohort(path / "observations")])
    current = cohort(path / "evaluation")
    reconstructed = []
    for component in components(current):
        keys = set().union(*(member[1] for member in component)) & baseline
        reconstructed.append(dict(variants=sorted(member[0] for member in component),
                                  overlapKeys=sorted(keys), included=not keys, universes=len(component)))
    expected = load(path / "lock.json")["candidates"]
    sort_key = lambda record: record["variants"]
    assert sorted(reconstructed, key=sort_key) == sorted(expected, key=sort_key), path
    result[path.name] = reconstructed
    baseline.update(*[group[1] for group in current])
print(json.dumps(result, indent=2))
