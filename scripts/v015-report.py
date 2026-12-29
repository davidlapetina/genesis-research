#!/usr/bin/env python3
"""Aggregate authenticated v0.15 proof, storage and optimizer evidence."""
from collections import Counter, defaultdict
from hashlib import file_digest
import json
from pathlib import Path
from random import Random
import sys


def read(path):
    return json.loads(path.read_text())


def sha(path):
    with path.open("rb") as stream:
        return file_digest(stream, "sha256").hexdigest()


def verified(root, relative, expected, cache):
    path = (root / relative).resolve()
    assert path.is_relative_to(root), path
    if path not in cache:
        cache[path] = sha(path)
    assert cache[path] == expected, path


def analyze(root):
    cache = {}
    manifest = read(root / "corpus" / "manifest.json")
    inventory = {key: value for key, value in manifest.items() if key != "shards"}
    corpus = defaultdict(Counter)
    for shard in manifest["shards"]:
        item = corpus[shard["version"] + "/" + shard["environment"]]
        for field in ("roots", "eligible", "proofTokens"):
            item[field] += shard[field]
    result = {"corpus": inventory, "corpusStrata": corpus, "finalOpened": False}
    fresh = root / "fresh" / "summary.json"
    if fresh.exists():
        result["fresh"] = read(fresh)
    status = root / "fit" / "status.json"
    result["modelStatus"] = read(status) if status.exists() else None
    fit = root / "fit" / "progress.json"
    if fit.exists():
        progress = read(fit)
        for point in progress:
            verified(root, "fit/" + point["weights"], point["digest"], cache)
        result["training"] = progress
    model = {}
    model_rows = {}
    for file in sorted(root.glob("policy/track-a-*/trials.json")):
        rows = read(file)
        outcomes = Counter(row["status"] for row in rows)
        proofs = []
        calls = inspections = 0
        for row in rows:
            if row["trace"]:
                calls += row["trace"]["calls"]
                inspections += row["trace"]["inspections"]
            if row["status"] == "VERIFIED":
                audit = row["audit"]
                assert audit["status"] == "VERIFIED" and not audit["axioms"] and not audit["forbidden"]
                verified(root, row["source"], row["digest"], cache)
                proofs.append(row["goal"]["id"])
        model[file.parent.name] = {"goals": len(rows), "statuses": outcomes, "calls": calls,
                                  "inspections": inspections, "verifiedIds": proofs}
        model_rows[file.parent.name] = rows
    result["modelProofs"] = model
    contrasts = {}
    for arm, rows in model_rows.items():
        if arm.startswith("track-a-v014"):
            continue
        reference = "track-a-v014-" + arm.rsplit("-", 1)[-1]
        if reference in model_rows:
            contrasts[arm] = paired_model(rows, model_rows[reference])
    result["modelPaired"] = contrasts
    multiverse = root / "multiverse.json"
    if not multiverse.exists():
        result["multiverse"] = None
        return result
    survey = read(multiverse)
    assert not survey["finalOpened"]
    families = {world["name"]: world["family"] for world in survey["universes"]}
    groups = defaultdict(Counter)
    paired = defaultdict(lambda: defaultdict(dict))
    for row in survey["withholding"]:
        verified(root, row["source"], row["digest"], cache)
        key = f'{families[row["environment"]]}/{row["arm"]}/{row["cap"]}'
        item = groups[key]
        item["targets"] += 1
        item[row["status"]] += 1
        item["chargedOnlineWork"] += row["work"]
        if row["status"] == "VERIFIED":
            item["matchedExpandedWork"] += row["expanded"]
            item["matchedOnlineWork"] += row["work"]
            item["macroInvocations"] += int(row["procedureInvoked"])
            if row["arm"] == "transferred" and row["procedureInvoked"]:
                required = "Genesis.mappedSchema015" if families[row["environment"]] == "relation-function" else "Genesis.pathSchema015"
                assert required in row["dependencies"], row["goal"]
        paired[(families[row["environment"]], row["cap"])][row["goal"]][row["arm"]] = row
    for row in survey["refutations"]:
        verified(root, row["source"], row["digest"], cache)
    deltas = {}
    for (family, cap), goals in paired.items():
        facts = Counter()
        by_environment = defaultdict(Counter)
        for cases in goals.values():
            if "transferred" not in cases or "primitive" not in cases:
                continue
            a, b = cases["transferred"], cases["primitive"]
            t = a["status"] == "VERIFIED"
            p = b["status"] == "VERIFIED"
            item = by_environment[a["environment"]]
            for destination in (facts, item):
                destination["transferOnly"] += int(t and not p)
                destination["primitiveOnly"] += int(p and not t)
                if p and t:
                    destination["pairedOnlineSaved"] += b["work"] - a["work"]
                    destination["pairedExpandedSaved"] += b["expanded"] - a["expanded"]
                destination["matched"] += 1
        deltas[f"{family}/{cap}"] = {"summary": facts, "independentLineages": by_environment}
    result["multiverse"] = {"withholding": groups, "paired": deltas, "archiveCells": len(survey["archive"]),
                            "sourceForests": len(survey["observedForests"]), "abstractions": survey["abstractions"],
                            "refutations": len(survey["refutations"]), "refinedVerified": sum(x["refinedVerified"] for x in survey["refutations"]),
                            "repairedRelations": sum(x["repairedRelationVerified"] for x in survey["refutations"]),
                            "heldOutFamily": survey["heldOutFamily"]}
    skeptic = root / "blind-skeptic.json"
    if skeptic.exists():
        sample = read(skeptic)
        verified(root, sample["source"], sample["digest"], cache)
        result["blindSkeptic"] = sample
    return result


def paired_model(candidate, reference):
    baseline = {row["goal"]["id"]: row["status"] == "VERIFIED" for row in reference}
    assert baseline.keys() == {row["goal"]["id"] for row in candidate}
    by_lineage = defaultdict(list)
    for row in candidate:
        goal = row["goal"]
        by_lineage[goal["lineage"]].append(int(row["status"] == "VERIFIED") - int(baseline[goal["id"]]))
    blocks = list(by_lineage.values())
    rng = Random(150971)
    samples = []
    for _ in range(5000):
        chosen = rng.choices(blocks, k=len(blocks))
        samples.append(100 * sum(map(sum, chosen)) / sum(map(len, chosen)))
    samples.sort()
    values = [x for block in blocks for x in block]
    return {"goals": len(values), "lineages": len(blocks), "candidateOnly": values.count(1),
            "referenceOnly": values.count(-1), "difference": sum(values),
            "descriptive95PercentInterval": [round(samples[125], 2), round(samples[4874], 2)]}


if __name__ == "__main__":
    print(json.dumps(analyze(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
