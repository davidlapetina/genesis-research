#!/usr/bin/env python3
"""Separate the model-visible obstacle from optional supervised labels and audit exclusions."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import random
import sys


def load(path):
    return json.loads(path.read_bytes())


def hashed(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write(path, value):
    with path.open("x") as out:
        json.dump(value, out, sort_keys=True, indent=2)
        out.write(chr(10))


def jsonl(path, rows):
    with path.open("x") as out:
        for record in rows:
            json.dump(record, out, sort_keys=True, separators=(",", ":"))
            out.write(chr(10))


def context(records, visible_ids=None):
    rows = []
    for record in records:
        decl = record["declaration"]
        if visible_ids is not None and decl["id"] not in visible_ids:
            continue
        shape = dict(decl["shape"])
        shape.pop("proof", None)
        rows.append({"slot": decl["id"], "shape": shape})
    return rows


def terms(root):
    yield root
    for child in root.get("args", ()):
        yield from terms(child)


def depth(root):
    return 1 + max((depth(child) for child in root.get("args", ())), default=0)


def in_fragment(statement):
    sorts = statement["sorts"]
    if not 1 <= len(sorts) <= 2 or not set(sorts) <= {100, 101} or statement["premises"] or statement["relation"]:
        return False
    for side in statement["goal"].values():
        flat = list(terms(side))
        if len(flat) > 9 or depth(side) > 5 or sum(t["node"] == "application" for t in flat) > 4:
            return False
    seen = {t["index"] for side in statement["goal"].values() for t in terms(side) if t["node"] == "variable"}
    return seen == set(range(len(sorts)))


def rounded_ci(sample, n, seed):
    if not sample:
        return None
    rng = random.Random(seed)
    values = sorted(sum(rng.choices(sample, k=n)) / n for _ in range(20_000))
    return [values[int((len(values) - 1) * q)] for q in (0.025, 0.975)]


root = Path(sys.argv[1])
summary = load(root / "summary.json")
output = root / "dataset"
output.mkdir()
inputs, labels, ledger = [], [], []
sources = {str(root / name): hashed(root / name) for name in ("summary.json", "prepared/seal.json", "withholding/episodes.json")}
counts = Counter()
for example in summary["prospectivePositives"]:
    path = Path(example["case"])
    episode = load(path)
    chosen = episode["attempts"][-1]
    classification = "cross_role_skeleton" if example["crossRoleSkeleton"] else "eligible"
    if not in_fragment(chosen["statement"]):
        classification += "_outside_decoder"
    counts[f"prospective_{example['role']}_{classification}"] += 1
    if classification != "eligible":
        continue
    world = root / "prepared" / f"world-{example['family']}" / "world.json"
    d = load(world)
    sources[str(world)] = hashed(world)
    sources[str(path)] = hashed(path)
    inputs.append({"obstacle": episode["obstacle"], "verifiedContext":context(d["declarations"])})
    labels.append({"lemma":chosen["statement"], "usefulness":chosen["outcome"]})
    ledger.append({"row":len(ledger), "family":example["family"], "role":example["role"], "origin":path.as_posix(),
                   "targetKey":example["target"], "lemmaKey":example["lemma"],
                   "certificate":chosen["acquisition"]["certificate"]})
prospective_rows = len(inputs)
for example in load(root / "withholding/episodes.json"):
    if example["usefulness"] not in {"PROOF_ENABLING","PROOF_ACCELERATING"}:
        continue
    if not in_fragment(example["lemmaStatement"]):
        counts["withholding_outside_decoder"] += 1
        continue
    counts["withholding_curriculum_only"] += 1
    source = Path(example["source"])
    prefix = source.parent / "corpus-0.json"
    sources[str(prefix)] = hashed(prefix)
    retained = set(example["availableClaims"])
    removed = set(example["removed"])
    if removed & retained or any(str(row["id"]) in {name.removeprefix("Genesis.c") for name in removed}
            for row in example["obstacle"]["available"] if row["kind"] == "theorem"):
        raise ValueError("Hidden dependency in the observation view")
    visible = {x["declaration"]["id"] for x in load(prefix)
               if f"Genesis.c{x['declaration']['id']}" in retained or x["declaration"]["shape"]["form"] != "typedClaim"}
    inputs.append({"obstacle":example["obstacle"], "verifiedContext":context(load(prefix), visible)})
    labels.append({"lemma":example["lemmaStatement"], "usefulness":example["usefulness"]})
    ledger.append({"row":len(ledger), "family":example["family"], "role":"historical-training-diagnostic",
                   "origin":str(source), "targetKey":example["target"], "lemmaKey":example["lemma"],
                   "certificate":example["acquisition"]["certificate"]})
jsonl(output / "inputs.jsonl", inputs)
jsonl(output / "labels.jsonl", labels)
jsonl(output / "ledger.jsonl", ledger)

groups = [g["arms"] for g in summary["groups"].values() if g["role"] != "test"]
differences = [g["B"]["solved"] - g["A"]["solved"] for g in groups]
common = [g for g in groups if "C" in g]
subset = {arm:sum(g[arm]["solved"] for g in common) for arm in "ABC"}
obs = Counter()
for f in (root / "episodes").glob("*/B/episodes.json"):
    for e in load(f):
        frames = e["obstacle"]["frames"]
        obs[e["obstacle"]["status"]] += 1
        obs["frames"] += len(frames)
        obs["constructorFrames"] += sum(frame["constructor"] is not None for frame in frames)
        obs["inductionHypotheses"] += sum(len(frame["inductionHypotheses"]) for frame in frames)
        obs["recordedRewrites"] += sum(len(frame["reachable"]) for frame in frames)
        obs["unresolvedFrames"] += sum(frame["disposition"] == "UNRESOLVED" for frame in frames)
write(output / "manifest.json", {"trainingAuthorized": False, "modelFit": False, "closedTest": True,
    "counts": counts, "rows":len(inputs), "prospectiveEligibleRows":prospective_rows,
    "historicalWithholdingRows":len(inputs)-prospective_rows, "sources":sources,
    "hashes":{f.name:hashed(f) for f in output.glob("*.jsonl")}})
write(root / "descriptive.json", {"obstacles":obs, "a_b_family_count_delta95":rounded_ci(differences,len(groups),700117),
    "a_b_mean_solved_difference":sum(differences)/len(groups), "subsetTargets":sum(g["C"]["targets"] for g in common),
    "frozen_subset_matched_solved":subset, "dataset":counts})
