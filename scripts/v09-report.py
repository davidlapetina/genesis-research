"""Summarize local v0.9 evidence without opening any historical reserved cohort."""
import collections
import hashlib
import json
from pathlib import Path
import statistics
import sys


def load(path):
    return json.loads(path.read_text())


def digest(path):
    with path.open("rb") as source:
        return hashlib.file_digest(source, "sha256").hexdigest()


def authenticate(root, row):
    receipt = row.get("audit")
    if receipt is None:
        return
    certificate = (root / row["certificate"]).resolve(strict=True)
    if not certificate.is_relative_to(root) or digest(certificate) != receipt["sourceSha256"]:
        raise ValueError(f"Unmatched certificate {certificate}")
    decision = receipt["decision"]
    if decision["status"] == "VERIFIED" and (decision["axioms"] or decision["forbidden"]):
        raise ValueError(f"Verified proof has unexplained dependencies: {certificate}")


def proof_size(node):
    if node is None:
        return 0
    return 1 + sum(proof_size(c) for c in node["children"])


def eq_variables(prop, terms):
    match prop["logical"]:
        case "equality":
            terms.extend((prop["equality"]["left"], prop["equality"]["right"]))
        case "implication":
            eq_variables(prop["premise"], terms)
            eq_variables(prop["conclusion"], terms)
        case "universal" | "existential":
            eq_variables(prop["body"], terms)
        case "conjunction":
            eq_variables(prop["left"], terms)
            eq_variables(prop["right"], terms)


def witness_proofs(proof):
    if not proof:
        return []
    if proof["rule"] == "WITNESS":
        return [proof["arguments"][0]]
    return [term for child in proof["children"] for term in witness_proofs(child)]


def subterms(term):
    yield term
    for argument in term.get("args", []):
        yield from subterms(argument)


def program_witnesses(program, operations):
    def parse(position):
        token = program[position]
        if token.startswith("I"):
            return {"node": "variable", "index": int(token[1:])}, position + 1
        if token == "ZERO":
            return {"node": "constructor", "sort": 0, "ordinal": 0, "args": []}, position + 1
        if token == "SUCC":
            child, next_position = parse(position + 1)
            return {"node": "constructor", "sort": 0, "ordinal": 1, "args": [child]}, next_position
        if token in operations:
            function, arity = operations[token]
            children = []
            position += 1
            for _ in range(arity):
                child, position = parse(position)
                children.append(child)
            return {"node": "application", "function": function, "args": children}, position
        raise ValueError(f"{token} is not a term token")

    for index, token in enumerate(program):
        if token == "EXISTS":
            try:
                term, _ = parse(index + 1)
            except (IndexError, ValueError):
                continue
            yield term


def witness_stats(statement, attempts, arm, operations, teacher_witness):
    terms = []
    eq_variables(statement, terms)
    visible = [sub for term in terms for sub in subterms(term)]
    counts = collections.Counter()
    for attempt in attempts:
        certified = witness_proofs(attempt["proof"])
        generated = certified
        if arm in {"trained-neural", "random-neural", "uniform"}:
            generated = list(program_witnesses(attempt["program"], operations))
        for witness in generated:
            if witness["node"] == "variable" or witness in visible:
                counts["visible_or_extracted"] += 1
            else:
                counts["constructed_outside_visible_subterms"] += 1
            counts["candidate_witnesses"] += 1
            if witness == teacher_witness:
                counts["exact_teacher_witness_matches"] += 1
        if attempt["status"] == "VERIFIED":
            counts["proof_closures"] += len(certified)
            counts["nonvisible_witness_closures"] += sum(
                term["node"] != "variable" and term not in visible for term in certified
            )
    return counts


def overlap(train, other, key):
    observed = {key(r) for r in train}
    return sum(key(r) in observed for r in other)


def describe_run(root):
    roles = ("train", "validation", "development", "unplanted")
    records = {role: load(root / role / "rows.json") for role in roles}
    included = {role: [row for row in rows if row["included"]] for role, rows in records.items()}
    keys = [row["key"] for rows in included.values() for row in rows]
    if len(keys) != len(set(keys)):
        raise ValueError("Repeated registered statement key in included cohorts")

    cohort = {}
    operation_grammars = {}
    for role in roles:
        entries = load(root / role / "basis.json")["entries"]
        operations = [entry["declaration"] for entry in entries[:2]]
        operation_grammars[role] = {
            f"OP{i}": (operation["id"], len(operation["shape"]["inputs"]))
            for i, operation in enumerate(operations)
        }
    for role, rows in records.items():
        by_level = collections.defaultdict(collections.Counter)
        flags = collections.Counter()
        for row in rows:
            authenticate(root, row)
            if row["included"] and role != "unplanted" and row["status"] != "VERIFIED":
                raise ValueError(f"Unverified demonstration in {role}")
            counts = by_level[row["level"]]
            counts["attempted"] += 1
            counts[row["status"]] += 1
            counts["included"] += row["included"]
            flags.update(row["quality"]["labels"])
        cohort[role] = {"levels": dict(by_level), "flags": dict(flags)}
        for path in [root / role / "basis-derivation.json"]:
            authenticate(root, load(path))
    train = included["train"]
    development = included["development"]
    all_curriculum = train + included["validation"] + development
    skeleton = lambda row: tuple(row["quality"]["skeleton"])
    composition = lambda row: tuple(row["quality"]["mechanisms"])
    dependencies = lambda row: tuple(row["audit"]["decision"]["dependencies"])
    screens = {
        "train_dev_statement_overlap": overlap(train, development, lambda r: r["key"]),
        "dev_with_training_skeleton": overlap(train, development, skeleton),
        "dev_with_training_composition": overlap(train, development, composition),
        "dev_with_training_family": overlap(train, development, lambda r: r["family"]),
        "dev_with_training_dependency_names": overlap(train, development, dependencies),
        "unique_curriculum_skeletons": len({skeleton(row) for row in all_curriculum}),
        "unique_curriculum_mechanism_combinations": len({composition(row) for row in all_curriculum}),
        "operation_fingerprints": {role: load(root / role / "basis.json")["operationAncestry"] for role in roles},
    }
    output = {"cohorts": cohort, "screening": screens}
    trials_file = root / "benchmark" / "trials.json"
    if not trials_file.exists():
        return output

    trials = load(trials_file)
    lookup = {(role, row["index"]): row for role, rows in included.items() for row in rows}
    arms = collections.defaultdict(dict)
    paired = collections.defaultdict(set)
    for trial in trials:
        role, arm = trial["lineage"], trial["arm"]
        row = lookup[(role, trial["index"])]
        label = f"{role}/{arm}"
        group = arms[label]
        counts = group.setdefault("counts", collections.Counter())
        counts["goals"] += 1
        counts["elapsed_nanos"] += trial["elapsedNanos"]
        counts["work"] += trial["work"]
        wins = []
        for attempt in trial["attempts"]:
            authenticate(root, attempt)
            counts["attempts_recorded"] += 1
            counts[attempt["status"]] += 1
            if attempt["status"] == "VERIFIED":
                wins.append(attempt)
                group.setdefault("proof_nodes", []).append(proof_size(attempt["proof"]))
                group.setdefault("proof_tokens", []).append(len(attempt["program"]))
        if wins:
            counts["goals_proved"] += 1
            paired[label].add(trial["key"])
        if row["witnessClass"] != "NONE":
            witness = witness_stats(row["statement"], trial["attempts"], arm, operation_grammars[role], row["witness"])
            witness["goals_with_exact_teacher_witness"] = int(witness["exact_teacher_witness_matches"] > 0)
            group.setdefault("witness", collections.Counter()).update(witness)
        levels = group.setdefault("levels", collections.defaultdict(collections.Counter))
        levels[row["level"]]["goals"] += 1
        levels[row["level"]]["proved"] += bool(wins)
    for group in arms.values():
        counts = group["counts"]
        proved = counts["goals_proved"]
        group["verified_attempt_fraction"] = counts["VERIFIED"] / counts["attempts_recorded"]
        group["elapsed_ms_per_verified_goal"] = counts["elapsed_nanos"] / (1e6 * proved) if proved else None
        for key in ("proof_nodes", "proof_tokens"):
            if key in group:
                group[f"median_{key}"] = statistics.median(group.pop(key))
    trained, direct = paired["development/trained-neural"], paired["development/direct"]
    output.update(arms=dict(arms), paired_trained_direct={
        "both": len(trained & direct), "trained_only": len(trained - direct), "direct_only": len(direct - trained),
        "neither": len(development) - len(trained | direct),
    })
    return output


if __name__ == "__main__":
    print(json.dumps(describe_run(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
