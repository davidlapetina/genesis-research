"""Provenance and conservative grouping for Genesis counterfactual data."""
from __future__ import annotations

import argparse
from collections import Counter, defaultdict
from hashlib import sha256
import itertools
import json
from pathlib import Path
import re

PARTITIONS = ("train", "validation", "test")
SCHEMA = 1


def digest(path: Path) -> str:
    with path.open("rb") as stream:
        return __import__("hashlib").file_digest(stream, "sha256").hexdigest()


def read(path: Path):
    return json.loads(path.read_text())


def rows(path: Path):
    with path.open() as stream:
        for line in stream:
            yield json.loads(line)


def write(path: Path, value):
    path.write_text(json.dumps(value, indent=2, sort_keys=True, allow_nan=False) + "\n")


def jsonl(path: Path, values):
    with path.open("w") as stream:
        for value in values:
            stream.write(json.dumps(value, sort_keys=True, separators=(",", ":"), allow_nan=False) + "\n")


class Components:
    def __init__(self, names):
        self.parents = {key: key for key in names}

    def root(self, key):
        current = key
        while self.parents[current] != current:
            current = self.parents[current]
        self.parents[key] = current
        return current

    def link(self, a, b):
        a, b = sorted((self.root(a), self.root(b)))
        self.parents[b] = a

    def groups(self):
        groups = defaultdict(list)
        for key in sorted(self.parents):
            groups[self.root(key)].append(key)
        return sorted(groups.values())


def checked_trajectory(directory: Path):
    manifest = read(directory / "learning.json")
    for split in PARTITIONS:
        path = directory / f"{split}.jsonl"
        if digest(path) != manifest["partitionHashes"][split]:
            raise ValueError(f"Modified trajectory partition: {path}")
    if digest(directory / "states.jsonl") != manifest["stateHash"]:
        raise ValueError("Modified trajectory states")
    return [row for part in PARTITIONS for row in rows(directory / f"{part}.jsonl")]


def raw_formula(entry):
    action = entry["decision"]["action"]
    definition, concept, conjecture = (action.get(name) for name in ("definition", "concept", "conjecture"))
    if definition is not None:
        return json.dumps([definition["base"], definition["step"]], sort_keys=True)
    if concept is not None:
        shape = {k: v for k, v in concept["shape"].items() if k != "proof"}
        return json.dumps(shape, sort_keys=True)
    if conjecture is not None:
        return json.dumps(conjecture["equation"], sort_keys=True)
    raise ValueError("Missing chosen mathematical expression")


def binder_normalized_equation(equation):
    variables = {}

    def normalize(term):
        if term["node"] == "variable":
            name = term["variable"]
            return {**term, "variable": variables.setdefault(name, len(variables))}
        return {key: normalize(value) if isinstance(value, dict) else value for key, value in term.items()}

    return json.dumps([normalize(equation["left"]), normalize(equation["right"])], sort_keys=True)


def diagnose(directory: Path, output: Path, exports: list[Path]):
    data = checked_trajectory(directory)
    source = {}
    raw = {}
    binder_classes = defaultdict(set)
    equation_rows = 0
    signatures = defaultdict(set)
    for path in exports:
        manifest = read(path / "universe.json")
        key = manifest["id"]
        source[key] = {
            "directory": path.name, "seed": manifest["profile"]["budget"]["seed"],
            "recursivePolicy": manifest["correction"]["familyPolicy"],
            "foundation": manifest["setup"]["foundation"],
        }
        for entry in rows(path / "experience.jsonl"):
            if entry["decision"] is None:
                continue
            key_entry = key, entry["sequence"]
            raw[key_entry] = raw_formula(entry)
            conjecture = entry["decision"]["action"].get("conjecture")
            if conjecture is not None:
                equation_rows += 1
                binder_classes[binder_normalized_equation(conjecture["equation"])].add(raw[key_entry])
            if entry["decision"]["outcomes"]["verified"]:
                signatures[key].add(entry["decision"]["candidateId"])
    exact = defaultdict(set)
    family = defaultdict(lambda: defaultdict(set))
    verified = defaultdict(set)
    proof_edges = defaultdict(set)
    selected_dependencies = defaultdict(set)
    sequences = defaultdict(list)
    alpha = defaultdict(set)
    for row in data:
        universe, encoding = row["universe"], row["encoding"]
        sequences[universe].append(encoding)
        exact[encoding].add(universe)
        key = universe, row["event"]
        if key in raw:
            alpha[encoding].add(raw[key])
        for family_key in row["family"]:
            family[family_key][universe].add((row["action"], row["status"]))
        if row["status"] == "VERIFIED":
            verified[encoding].add(universe)
            for dependency in row["dependencies"]:
                proof_edges[(encoding, dependency)].add(universe)
                selected_dependencies[dependency].add(universe)
    names = {row["universe"] for row in data}
    components = Components(names)
    connections = defaultdict(list)
    for key, owners in family.items():
        for first, second in itertools.combinations(sorted(owners), 2):
            components.link(first, second)
            connections[first, second].append({
                "key": key, "first": sorted(owners[first]), "second": sorted(owners[second])
            })
    edges = []
    for (first, second), reasons in sorted(connections.items()):
        verified_both = sum(any(status == "VERIFIED" for _, status in reason["first"])
                            and any(status == "VERIFIED" for _, status in reason["second"]) for reason in reasons)
        edges.append({"first": first, "second": second, "sharedKeys": len(reasons),
                      "verifiedBoth": verified_both, "relationships": sorted(reasons, key=lambda x: x["key"])})
    coarse = {re.sub(r"[a-f0-9]{64}", "symbol", row["encoding"]) for row in data}
    result = {
        "version": SCHEMA, "sourceLearningHash": digest(directory / "learning.json"), "rows": len(data),
        "exactCanonicalRepeats": len(data) - len(exact),
        "exactRawAstRepeats": len(raw) - len(set(raw.values())),
        "binderOnlyEquationRows": equation_rows,
        "binderOnlyClassesWithDistinctRawEquations": sum(len(variants) > 1 for variants in binder_classes.values()),
        "binderOnlyExtraRawEquations": sum(len(variants) - 1 for variants in binder_classes.values()),
        "canonicalClassesWithDifferentRawTrees": sum(len(variants) > 1 for variants in alpha.values()),
        "operatorCoarsenedRepeats": len(data) - len(coarse),
        "independentlyVerifiedEquivalentEncodings": sum(len(group) > 1 for group in verified.values()),
        "independentlyVerifiedCanonicalDeclarations": sum(sum(key in s for s in signatures.values()) > 1
                                                           for key in set().union(*signatures.values())),
        "sharedAuditedProofEdges": sum(len(group) > 1 for group in proof_edges.values()),
        "sharedAuditedDependencies": sum(len(group) > 1 for group in selected_dependencies.values()),
        "distinctActionSequences": len({tuple(sequence) for sequence in sequences.values()}),
        "repeatedActionSequences": len(sequences) - len({tuple(sequence) for sequence in sequences.values()}),
        "actionTypes": Counter(row["action"] for row in data), "outcomes": Counter(row["status"] for row in data),
        "universes": source, "components": components.groups(), "edges": edges,
    }
    write(output, result)
    print(json.dumps({k: v for k, v in result.items() if k not in {"edges", "universes"}}, sort_keys=True))


def read_batch(path: Path):
    record = read(path)
    request = record["request"]
    if request["version"] != SCHEMA or request != read(path.with_name("frontier.json")):
        raise ValueError(f"Counterfactual does not match request: {path}")
    ids = {action["id"]: action["valid"] for action in request["actions"]}
    if len(ids) != len(request["actions"]):
        raise ValueError("Duplicate action in Java mask")
    if [o["action"] for o in record["outcomes"]] != list(ids):
        raise ValueError("Outcome order does not match the Java frontier")
    for outcome in record["outcomes"]:
        if not outcome["explored"]:
            if outcome["utility"] is not None or outcome["primary"] is not None or outcome["downstream"] is not None:
                raise ValueError("Unexplored action was assigned an outcome")
            continue
        if not ids[outcome["action"]]:
            raise ValueError("Masked action was explored")
        for trial in (outcome["primary"], outcome["downstream"]):
            if trial is None:
                continue
            audit, artifact = trial["audit"], trial["artifactDirectory"]
            if artifact is not None and digest(path.parent / artifact / "Candidate.lean") != trial["checkedSource"]:
                raise ValueError("Changed Lean proof input")
            if trial["status"] == "VERIFIED" and (artifact is None or audit is None
                 or audit["status"] != "VERIFIED" or audit["forbidden"] or audit["axioms"]):
                raise ValueError("Verified branch is missing its independent audit")
    return record


def build(pilot: Path, output: Path):
    trajectory = checked_trajectory(pilot / "trajectory-learning")
    sources = {}
    all_records = []
    for lab in sorted(pilot.glob("family-*-lab")):
        name = lab.name.removesuffix("-lab")
        universe = read(pilot / f"{name}-export" / "universe.json")
        sources[universe["id"]] = {
            "manifest": digest(pilot / f"{name}-export" / "universe.json"),
            "dataset": digest(pilot / f"{name}-export" / "dataset.json"),
            "family": universe["family"]["fingerprint"],
            "variant": universe["family"]["structure"]["variant"],
            "provenance": universe["family"]["provenance"],
            "seed": universe["profile"]["budget"]["seed"],
        }
        for path in sorted(lab.glob("state-*/counterfactual.json")):
            record = read_batch(path)
            if record["request"]["universe"] != universe["id"]:
                raise ValueError("Counterfactual belongs to a different universe")
            all_records.append((path.relative_to(pilot).as_posix(), digest(path), record))
    if not all_records or not sources:
        raise ValueError("No counterfactual states")
    if len({record["request"]["id"] for _, _, record in all_records}) != len(all_records):
        raise ValueError("Duplicate request")
    components = Components(sources)
    owner = {}
    def observe(key, universe):
        components.link(owner.setdefault(key, universe), universe)

    for universe, manifest in sources.items():
        observe("family:" + manifest["family"], universe)
    for row in trajectory:
        if row["universe"] not in sources:
            continue
        for key in row["family"]:
            observe("key:" + key, row["universe"])
    for _, _, record in all_records:
        request = record["request"]
        observe("snapshot:" + request["snapshot"], request["universe"])
        for option in request["actions"] + ([request["followup"]] if request["followup"] else []):
            if option["valid"]:
                observe("key:" + option["encoding"], request["universe"])
        for edge in request["dependencies"]:
            for key in edge.split(">"):
                observe("key:" + key, request["universe"])

    # Assignment is fixed by the structural variant signatures, before labels are used.
    groups = sorted(components.groups(), key=lambda group: sorted(sources[u]["variant"] for u in group))
    by_universe = {}
    assignments = defaultdict(list)
    for i, group in enumerate(groups):
        split = PARTITIONS[i] if i < 3 else ("validation" if i % 7 == 0 else "train")
        assignments[split].append(group)
        by_universe.update({universe: split for universe in group})
    data = {part: [] for part in PARTITIONS}
    for _, _, record in all_records:
        data[by_universe[record["request"]["universe"]]].append(record)
    output.mkdir()
    index = {path: fingerprint for path, fingerprint, _ in all_records}
    counts = {}
    for part in PARTITIONS:
        path = output / f"{part}.jsonl"
        jsonl(path, data[part])
        observed = [o for b in data[part] for o in b["outcomes"] if o["explored"]]
        counts[part] = {"states": len(data[part]), "groups": len(assignments[part]), "sha256": digest(path),
                        "actions": len(observed), "statuses": Counter(o["primary"]["status"] for o in observed),
                        "distinctActions": len({o["action"] for o in observed}),
                        "variants": sorted({sources[b["request"]["universe"]]["variant"] for b in data[part]})}
    manifest = {"version": SCHEMA, "sources": sources, "sourceBranches": index, "splits": counts,
                "assignment": dict(assignments), "trajectoryHash": digest(pilot / "trajectory-learning/learning.json"),
                "uniqueSnapshots": len({r["request"]["snapshot"] for _, _, r in all_records}),
                "distinctActions": len({a["id"] for _, _, r in all_records for a in r["request"]["actions"] if a["valid"]}),
                "partitionRule": "whole universe + structural family + trajectory equivalence keys + action keys + dependencies"}
    write(output / "dataset.json", manifest)
    print(json.dumps({"splits": counts, "uniqueSnapshots": manifest["uniqueSnapshots"], "distinctActions": manifest["distinctActions"]}, sort_keys=True))


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    dia = commands.add_parser("diagnose")
    dia.add_argument("learning", type=Path)
    dia.add_argument("output", type=Path)
    dia.add_argument("exports", type=Path, nargs="+")
    builder = commands.add_parser("build")
    builder.add_argument("pilot", type=Path)
    builder.add_argument("output", type=Path)
    args = parser.parse_args()
    if args.command == "diagnose":
        diagnose(args.learning, args.output, args.exports)
    else:
        build(args.pilot, args.output)


if __name__ == "__main__":
    main()
