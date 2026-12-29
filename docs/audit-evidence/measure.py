"""Read-only statistics on the measured dataset and mathematical cohorts."""

from collections import Counter
import hashlib
import json
from pathlib import Path
import re

RUNS = Path("runs")
PILOT = RUNS / "v05-autonomous-pilot"
PARTS = ("train", "validation", "test")


def load(path):
    return json.loads(path.read_text())


def rows(path):
    with path.open() as stream:
        return [json.loads(line) for line in stream if line.strip()]


def key(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(",", ":")).encode()).hexdigest()


def shape(encoding):
    symbols = {}
    return re.sub(r"[a-f0-9]{64}", lambda m: "F" + str(symbols.setdefault(m[0], len(symbols))), encoding)


def counterfactual(data):
    contexts, statuses, utilities, encodings, decisions = [], Counter(), [], [], []
    legal = explored = 0
    productive = set()
    max_reward_error = 0.0
    for row in data:
        req = row["request"]
        contexts.append((req["snapshot"], req["family"], req["universe"], req["id"]))
        for action, out in zip(req["actions"], row["outcomes"], strict=True):
            legal += action["valid"]
            if not out["explored"]:
                continue
            explored += 1
            encoding = action["encoding"]
            encodings.append(encoding)
            decisions.append((req["snapshot"], encoding))
            status = out["primary"]["status"]
            statuses[status] += 1
            if status == "VERIFIED":
                productive.add(req["snapshot"])
            if out["utility"] is not None:
                utilities.append(out["utility"])
                downstream = out["downstream"] or {}
                cost = out["primary"]["steps"] + downstream.get("steps", 0)
                expected = ((1 + 0.12 * min(action["concepts"], 3)) if status == "VERIFIED" else 0)
                expected += 0.30 * (downstream.get("status") == "VERIFIED") + 0.65 * out["reused"]
                expected -= 0.10 * cost / req["limits"]["proofWork"]
                max_reward_error = max(max_reward_error, abs(expected - out["utility"]))
    rewards = Counter("negative" if r < 0 else "positive" if r > 0 else "zero" for r in utilities)
    rewards["unscored"] = explored - len(utilities)
    return dict(rows=len(data), exactRows=len({key(r) for r in data}), requests=len({x[3] for x in contexts}),
                snapshots=len({x[0] for x in contexts}), fingerprints=len({x[1] for x in contexts}),
                universes=len({x[2] for x in contexts}), legal=legal, explored=explored,
                uniqueStateActions=len(set(decisions)), encodings=len(set(encodings)),
                shapes=len(set(map(shape, encodings))), productiveSnapshots=len(productive),
                primary=statuses, rewardCounts=rewards, maxRewardError=max_reward_error,
                rewardRange=[min(utilities), max(utilities)] if utilities else [])


def trajectory(data):
    return dict(rows=len(data), exactRows=len({key(r) for r in data}),
                eventKeys=len({(r["universe"], r["event"]) for r in data}),
                snapshots=len({r["state"] for r in data}), universes=len({r["universe"] for r in data}),
                encodings=len({r.get("encoding") for r in data}),
                action=Counter(r["action"] for r in data), status=Counter(r["status"] for r in data))


def main():
    report = {"datasets": {}, "pilot": {}, "exports": {}, "issues": []}
    for path in sorted(RUNS.rglob("*.json")):
        if path.name not in {"learning.json", "dataset.json"}:
            continue
        manifest = load(path)
        root = path.parent
        if not (root / "train.jsonl").is_file():
            training = root / "training.jsonl"
            if training.is_file():
                try:
                    data = rows(training)
                    report["exports"][str(root)] = dict(
                        rows=len(data), exactRows=len({key(r) for r in data}),
                        states=len({r["stateBefore"] for r in data}), status=Counter(r["result"] for r in data),
                        hashMatches=hashlib.sha256(training.read_bytes()).hexdigest() == manifest["rowsSha256"],
                    )
                except (KeyError, ValueError) as err:
                    report["issues"].append([str(training), str(err)])
            continue
        try:
            splits = {part: rows(root / (part + ".jsonl")) for part in PARTS}
            statistics = counterfactual if "splits" in manifest else trajectory
            result = {part: statistics(data) for part, data in splits.items()}
            result["all"] = statistics(sum(splits.values(), []))
            result["hashMatches"] = {}
            for part in PARTS:
                expected = (manifest["splits"][part]["sha256"] if "splits" in manifest
                            else manifest["partitionHashes"][part])
                result["hashMatches"][part] = hashlib.sha256((root / (part + ".jsonl")).read_bytes()).hexdigest() == expected
            report["datasets"][str(root)] = result
        except (KeyError, ValueError) as err:
            report["issues"].append([str(path), str(err)])
    accumulated = []
    for cycle in sorted(PILOT.glob("cycle-*")):
        observed, evaluated = [
            [load(path) for path in sorted((cycle / mode).glob("*-lab/*/counterfactual.json"))]
            for mode in ("observations", "evaluation")
        ]
        accumulated += observed
        lock = load(cycle / "lock.json")
        report["pilot"][cycle.name] = dict(
            observations=counterfactual(observed), cumulative=counterfactual(accumulated),
            evaluation=counterfactual(evaluated),
            lock=[dict(variants=x["variants"], included=x["included"], universes=x["universes"],
                       keys=len(x["overlapKeys"])) for x in lock["candidates"]]
        )
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
