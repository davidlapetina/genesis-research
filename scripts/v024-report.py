#!/usr/bin/env python3
"""Verify v0.24 receipt hashes and summarize its isolated interventions."""
import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path
import random


def read(path):
    return json.loads(path.read_text())


def proof(audit, file):
    decision = audit["decision"]
    if decision["status"] != "VERIFIED" or decision["forbidden"] or decision["axioms"]:
        raise ValueError(f"Unverified result {file}")
    authenticate(file, audit["sourceSha256"])


def authenticate(file, digest):
    if hashlib.sha256(Path(file).read_bytes()).hexdigest() != digest:
        raise ValueError(f"Fingerprint mismatch {file}")


def status(attempt):
    return attempt["status"] == "VERIFIED"


def native_portfolio(result):
    if status(result):
        proof(result["audits"][-1], result["certificates"][-1])
    return {"proofs": int(status(result)), "ruleWork": result["work"],
            "expanded": len(result["visits"]), "searchNanos": max(0, result["nanos"] -
                sum(a["elapsedMillis"] * 1_000_000 for a in result["audits"])),
            "leanNanos": sum(a["elapsedMillis"] * 1_000_000 for a in result["audits"]), "wallNanos": result["nanos"]}


def expanded_attempt(attempt):
    if status(attempt):
        proof(attempt["audit"], attempt["source"])
    return {"proofs": int(status(attempt)), "ruleWork": attempt["ruleTests"], "expanded": attempt["expanded"],
            "searchNanos": attempt["searchNanos"], "leanNanos": attempt["verificationNanos"],
            "wallNanos": attempt["searchNanos"] + attempt["verificationNanos"], "inductionAttempts": attempt["inductions"]}


def graph_attempt(graph):
    costs = Counter()
    for event in graph["events"]:
        if event["attempt"]:
            costs.update(expanded_attempt(event["attempt"]))
    costs["proofs"] = int(status(graph))
    costs["cacheHits"] = graph["cacheHits"]
    costs["individuallyCertifiedSteps"] = graph["independentFacts"]
    costs["wallNanos"] = graph["elapsedNanos"]
    return costs


def forensic(path):
    aggregate = defaultdict(Counter)
    families = defaultdict(Counter)
    ablations = defaultdict(Counter)
    for row in read(path / "forensics.json"):
        case = row["problem"]
        name = f'{case["world"]["family"]}-{case["world"]["seed"]}-{case["slot"]}'
        family = case["world"]["family"]
        receipt = row["replay"]
        authenticate(path / "retrospective" / name / "reference-replay" / "Candidate.lean",
                     receipt["batch"]["sourceSha256"])
        target = receipt["roots"]["Genesis.oracleTarget"]
        if not status(target) or target["axioms"] or target["forbidden"]:
            raise ValueError("Reference did not replay")
        aggregate["referenceReplay"].update({"proofs": 1, "leanNanos": receipt["batch"]["verifierNanos"],
                                             "searchNanos": receipt["batch"]["sourceNanos"]})
        families[family]["referenceReplay"] += 1
        for arm in ("standard", "extended", "suppliedLegacy"):
            stats = native_portfolio(row[arm])
            aggregate[arm].update(stats)
            families[family][arm] += stats["proofs"]
        aggregate["suppliedExecutor"].update(expanded_attempt(row["suppliedExecutor"]))
        families[family]["suppliedExecutor"] += status(row["suppliedExecutor"])
        statements = row["statements"]
        cost = Counter()
        for attempt in [*statements["attempts"], statements["finalProof"]]:
            cost.update(expanded_attempt(attempt))
        cost["intermediateProofs"] = sum(status(x) for x in statements["attempts"])
        cost["proofs"] = int(status(statements["finalProof"]))
        cost["wallNanos"] = statements["nanos"]
        aggregate["statements"].update(cost)
        families[family]["statements"] += cost["proofs"]
        graph = graph_attempt(row["decomposition"])
        aggregate["decomposition"].update(graph)
        families[family]["decomposition"] += graph["proofs"]
        for item in row["withholding"]:
            stats = expanded_attempt(item["attempt"])
            key = family + "/" + item["removed"]
            ablations[key]["recovered"] += stats["proofs"]
            ablations[key]["unresolved"] += not stats["proofs"]
    return {"interventions": aggregate, "byFamily": families, "withholding": ablations}


def key(row):
    p = row["problem"]
    return p["world"]["family"], p["world"]["seed"], p["horizon"]


def paired(left, right):
    left = {key(r): int(status(r)) for r in left}
    right = {key(r): int(status(r)) for r in right}
    if left.keys() != right.keys():
        raise ValueError("Unpaired prospective goals")
    blocks = defaultdict(list)
    for k in sorted(left):
        blocks[k[:2]].append(left[k] - right[k])
    block_values = [(sum(row), len(row)) for row in blocks.values()]
    rand = random.Random(240991)
    samples = []
    for _ in range(12000):
        selection = rand.choices(block_values, k=len(block_values))
        samples.append(100 * sum(a for a, _ in selection) / sum(n for _, n in selection))
    samples.sort()
    gain = sum(left[k] > right[k] for k in left)
    loss = sum(left[k] < right[k] for k in left)
    return {"gain": gain, "loss": loss, "net": gain - loss, "interval95PP": [samples[299], samples[11699]]}


def prospective(path):
    results = {}
    arms = {p.parent.name: read(p) for p in (path / "qualified-prospective").glob("*/trials.json")}
    if not arms:
        return None
    for arm, rows in arms.items():
        bucket = defaultdict(Counter)
        costs = Counter()
        for row in rows:
            costs["proofs"] += status(row)
            costs["wallNanos"] += row["elapsedNanos"]
            p = row["problem"]
            horizon = f'{p["world"]["family"]}/{p["horizon"]}'
            bucket[horizon]["proved"] += status(row)
            bucket[horizon]["targets"] += 1
            acquired = len(row["acquiredUsed"])
            costs["targetsUsingNewFacts"] += acquired > 0
            costs["targetsUsingMultipleFacts"] += acquired >= 2
            bucket[horizon]["multipleFacts"] += acquired >= 2
            if row["frozen"]:
                steps = native_portfolio(row["frozen"])
                for key_name in ("searchNanos", "leanNanos", "ruleWork", "expanded"):
                    costs[key_name] += steps[key_name]
                continue
            if status(row):
                fact = row["verified"]
                authenticate(fact["source"], fact["digest"])
            if row["hypotheses"]:
                costs["candidatesSampled"] += row["hypotheses"]["considered"]
                costs["sampleCounterexamples"] += row["hypotheses"]["refuted"]
            if row["generated"]:
                costs["planningNanos"] += row["generated"]["nanos"]
                costs["planningRuleTests"] += row["generated"]["ruleTests"]
                costs["alternativePlans"] += sum(len(n["alternatives"]) > 1 for n in row["generated"]["nodes"]
                                                  if n["id"] == "target")
            if row["graph"]:
                work = graph_attempt(row["graph"])
                for name in ("searchNanos", "leanNanos", "expanded", "ruleWork", "cacheHits", "individuallyCertifiedSteps"):
                    costs[name] += work[name]
            for attempt in [row["direct"], *row["forwardAttempts"]]:
                work = expanded_attempt(attempt)
                for name in ("searchNanos", "leanNanos", "expanded", "ruleWork"):
                    costs[name] += work[name]
            costs["proposalAndOverheadNanos"] = costs["wallNanos"] - costs["searchNanos"] - costs["leanNanos"] - costs["planningNanos"]
        results[arm] = {"cost": costs, "byHorizon": bucket}
    control = max(("frozen", "direct"), key=lambda k: results[k]["cost"]["proofs"])
    comparisons = {arm: paired(rows, arms[control]) for arm, rows in arms.items()}
    multi_families = sorted({row["problem"]["world"]["family"] for row in arms.get("bidirectional", [])
                             if status(row) and len(row["acquiredUsed"]) >= 2})
    memo = paired(arms["bidirectional"], arms["memo-withheld"]) if {"bidirectional", "memo-withheld"} <= arms.keys() else None
    target_shapes = [{"family": r["problem"]["world"]["family"], "horizon": r["problem"]["horizon"],
                      "reference": r["problem"]["referenceLandmarks"], "expressionNodes":
                          term_size(r["problem"]["goal"]["conclusion"]["left"]) +
                          term_size(r["problem"]["goal"]["conclusion"]["right"])} for r in arms["frozen"]]
    return {"controls": control, "arms": results, "paired": comparisons, "memoization": memo,
            "familiesWithMultiFactProofs": multi_families, "targetShapes": target_shapes}


def term_size(term):
    return 1 + sum(term_size(t) for t in term["args"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    root = parser.parse_args().run
    result = {"forensics": forensic(root), "prospective": prospective(root)}
    (root / "analysis.json").write_text(json.dumps(result, indent=2) + "\n")
