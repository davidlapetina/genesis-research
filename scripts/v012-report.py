"""Authenticate the v0.12 corpus, checkpoint and proof evidence."""
from collections import Counter, defaultdict
from hashlib import file_digest
from pathlib import Path
import json
import random
import sys


def load(path):
    return json.loads(path.read_text())


def sha(path):
    with path.open("rb") as stream:
        return file_digest(stream, "sha256").hexdigest()


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def verified(root, source, digest, audit, cache):
    name = (root / source).resolve(strict=True)
    require(name.is_relative_to(root), "Certificate escapes run")
    if name not in cache:
        cache[name] = sha(name)
    require(cache[name] == digest, f"Native source drift: {source}")
    require(audit["status"] == "VERIFIED" and not audit["axioms"] and not audit["forbidden"], f"Native audit did not pass: {source}")


def skeleton(proof):
    eq = proof["equality"]
    return (proof["rule"], eq["proof"] if eq else "", tuple(skeleton(child) for child in proof["children"]))


def run(root):
    cache = {}
    registration = load(root / "registration.json")
    require(sha(root / "protocol.md") == registration["protocol"], "Protocol changed")
    for artifact, key in (("schedule.json", "schedule"), ("vocabulary.json", "vocabulary"),
                          ("evaluation-commitment.json", "evaluation")):
        require(sha(root / artifact) == registration[key], f"{artifact} changed")
    summary = load(root / "factory-summary.json")
    roles, namespaces = defaultdict(Counter), defaultdict(set)
    mechanisms, outlines = defaultdict(Counter), defaultdict(Counter)
    growth, corpus_bytes, symbols = [], 0, set()
    for shard in summary["shards"]:
        spec = shard["schedule"]
        role, environment = spec["role"], spec["environment"]
        path = root / shard["rows"]
        commit = load(root / "lineages" / spec["id"] / "commit.json")
        require(commit == shard, f"Shard commitment changed: {spec['id']}")
        for artifact, digest in (("rows", "digest"), ("basis", "basisDigest"), ("dependencies", "dependencyDigest")):
            require(sha(root / shard[artifact]) == shard[digest], f"Shard digest mismatch: {artifact}")
        corpus_bytes += sum(f.stat().st_size for f in path.parent.rglob("*") if f.is_file())
        rows = load(path)
        require(len(rows) == shard["roots"], "Shard size disagrees")
        dependency = load(root / shard["dependencies"])
        for row in rows:
            verified(root, row["source"], row["sourceHash"], row["audit"], cache)
            require(dependency[row["id"]] == row["audit"]["dependencies"], "Dependency index disagrees with native receipt")
            require(row["key"] not in namespaces[role], "Duplicate rooted statement in role")
            namespaces[role].add(row["key"])
            symbols.add(row["key"].split("/", 1)[0])
            roles[role]["roots"] += 1
            roles[role][environment] += 1
            roles[role]["positions"] += row["positions"]
            roles[role]["targets"] += len(row["program"]) + 1
            roles[role]["contextTokens"] += len(row["context"])
            mechanisms[role][row["mechanism"]] += 1
            outlines[role][str(skeleton(row["certificate"]))] += 1
        roles[role]["candidateDraws"] += shard["draws"]
        roles[role]["deduplicated"] += shard["duplicates"]
        roles[role]["rejected"] += shard["rejected"]
        growth.append({"lineage": spec["id"], "role": role, "environment": environment, "roots": len(rows),
                       "roleCumulative": roles[role]["roots"], "nativeNanos": shard["nativeNanos"]})
    require(not namespaces["train"].intersection(namespaces["validation"]), "Train/validation root overlap")
    progress = {}
    for folder in ("fit/small", "fit/full", "capacity-5m", "capacity-20m-profile"):
        path = root / folder / "progress.json"
        if path.exists():
            progress[folder] = load(path)
            for record in progress[folder]:
                require(sha(root / folder / record["checkpoint"]) == record["hash"], "Checkpoint digest drift")
    development, targets, goal_lineages = {}, {}, {}
    for path in sorted(root.glob("development-*/trials.json")):
        mode = path.parent.name.removeprefix("development-")
        results = load(path)
        totals, by_environment, passed = Counter(), defaultdict(Counter), set()
        for row in results:
            goal_lineages[row["goal"]["id"]] = row["goal"]["lineage"]
            if row["status"] == "VERIFIED":
                verified(root, row["source"], row["digest"], row["audit"], cache)
                passed.add(row["goal"]["id"])
            totals[row["status"]] += 1
            by_environment[row["goal"]["environment"]][row["status"]] += 1
            for key in ("work", "calls", "validSteps", "generated", "elapsedNanos"):
                totals[key] += row[key]
            totals["storedLemmaUses"] += bool(row["acquiredDependencies"])
        if mode != "unplanted-rollout":
            targets[mode] = {row["goal"]["id"] for row in results}
        development[mode] = {"goals": len(results), "counts": totals, "environment": by_environment, "proved": sorted(passed)}
    require(len({frozenset(values) for values in targets.values()}) <= 1, "Unpaired development controls")
    paired = {}
    if "pretrained" in development:
        baseline = set(development["pretrained"]["proved"])
        for mode, keys in targets.items():
            if mode == "pretrained":
                continue
            contender = set(development[mode]["proved"])
            blocks = defaultdict(list)
            for key in sorted(keys):
                blocks[goal_lineages[key]].append(int(key in contender) - int(key in baseline))
            clusters = list(blocks.values())
            rng = random.Random(120679)
            choices = (rng.choices(clusters, k=len(clusters)) for _ in range(10_000))
            samples = sorted(sum(sum(block) for block in selected) / sum(len(block) for block in selected)
                             for selected in choices)
            paired[mode] = {"gained": len(contender - baseline), "lost": len(baseline - contender),
                            "lineages": len(blocks), "interval95": [samples[250], samples[9750]]}
    reward_path = root / "reinforcement/gate.json"
    capacity = {}
    for name in ("5m", "20m-profile"):
        record = root / f"capacity-{name}/outcome.json"
        if record.exists():
            capacity[name] = load(record)
    sample_path = root / "neural-statement-samples.json"
    samples = Counter(row["status"] for row in load(sample_path)) if sample_path.exists() else {}
    return {"roles": roles, "mechanisms": mechanisms,
            "skeletons": {role: len(templates) for role, templates in outlines.items()},
            "growth": growth, "corpusBytes": corpus_bytes, "environmentProfiles": len(symbols), "fit": progress, "capacity": capacity,
            "development": development, "pairedVersusPrimary": paired, "genStatements": samples, "nativeSources": len(cache),
            "reward": load(reward_path) if reward_path.exists() else {}, "evaluationOpened": False}


if __name__ == "__main__":
    print(json.dumps(run(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
