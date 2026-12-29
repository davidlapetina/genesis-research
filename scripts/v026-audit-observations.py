#!/usr/bin/env python3
"""Read-only summaries of previously opened Genesis training and evaluation inputs."""
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path


def authenticated(run, file):
    directory = Path("runs") / run
    path = directory / file
    data = path.read_bytes()
    matches = [
        line[:64] for line in (directory / "evidence.sha256").read_text().splitlines()
        if line[66:] == str(path)
    ]
    if matches != [hashlib.sha256(data).hexdigest()]:
        raise ValueError(f"Evidence manifest mismatch for {path}")
    return json.loads(data)


def prefix_summary(rows, task):
    groups = defaultdict(Counter)
    for row in rows:
        if row["task"] == task:
            tokens = row["tokens"]
            start = row["proofStart"]
            groups[tuple(tokens[:start])][tuple(tokens[start:])] += 1
    counts = tuple(groups.values())
    return {
        "rows": sum(sum(group.values()) for group in counts),
        "prefixes": len(counts),
        "prefixesWithMultipleLabels": sum(len(group) > 1 for group in counts),
    }


def nodes(term):
    return 1 + sum(nodes(child) for child in term["args"])


def strategy_prompts(rows):
    groups = defaultdict(Counter)
    for row in rows:
        goal = row["goal"]
        eq = goal["conclusion"]
        # Mirrors StrategyCodec023.prompt. The cohort has one focus sort per family.
        key = (row["world"]["family"], min(len(goal["binders"]), 5),
               min(5, (nodes(eq["left"]) + nodes(eq["right"])) // 6), min(len(goal["premises"]), 5))
        groups[key][row["mechanism"]] += 1
    return {
        "rows": len(rows),
        "prompts": len(groups),
        "crossMechanismPrompts": sum(len(bucket) > 1 for bucket in groups.values()),
        "groups": [{"features": key, "mechanisms": dict(bucket)} for key, bucket in sorted(groups.items())],
    }


def main():
    agent = {}
    for split in ("training", "validation"):
        rows = authenticated("v021-agent", f"{split}.json")
        agent[split] = {task: prefix_summary(rows, task) for task in ("value", "action", "successor")}
    prospective = authenticated("v024-landmarks", "analysis.json")["prospective"]
    horizon = Counter(
        (row["family"], row["horizon"], row["reference"], row["expressionNodes"])
        for row in prospective["targetShapes"]
    )
    print(json.dumps({
        "agent021": agent,
        "strategy023": strategy_prompts(authenticated("v023-strategies", "assessment.json")),
        "horizon024": [{"family": key[0], "horizon": key[1], "referenceLandmarks": key[2],
                        "expressionNodes": key[3], "targets": count} for key, count in sorted(horizon.items())],
    }, indent=2))


if __name__ == "__main__":
    main()
