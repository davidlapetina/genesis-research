#!/usr/bin/env python3
"""Summarize v0.22 proof outcomes and paired uncertainty by definition program."""
import argparse
import gzip
import hashlib
from collections import Counter, defaultdict
import json
from pathlib import Path
import random


def read(path):
    return json.loads(path.read_text())


def target(row):
    world = row["world"]
    return world["family"], world["seed"], row["slot"]


def verified(row):
    return row["result"]["status"] == "VERIFIED"



def authenticate(result):
    if result["status"] != "VERIFIED":
        return
    receipt = result["audits"][-1]
    decision = receipt["decision"]
    if decision["status"] != "VERIFIED" or decision["axioms"] or decision["forbidden"]:
        raise ValueError(f"Unqualified proof receipt: {decision}")
    if hashlib.sha256(Path(result["certificates"][-1]).read_bytes()).hexdigest() != receipt["sourceSha256"]:
        raise ValueError("Verified candidate source changed")


def acquired_dependencies(result):
    if result["status"] != "VERIFIED":
        return []
    learned = (result["proof"][-1]["after"] or {}).get("learned", [])
    used = set(result["audits"][-1]["decision"]["dependencies"])
    return [fact["id"] for fact in learned if fact["id"] in used]

def summarize(rows):
    results = [row["result"] for row in rows]
    solved = [row for row in rows if verified(row)]
    slices = defaultdict(Counter)
    for row in rows:
        key = row["world"]["family"] + "/" + row["mechanism"]
        slices[key]["targets"] += 1
        slices[key]["verified"] += int(verified(row))
    return {
        "targets": len(rows),
        "verified": len(solved),
        "statuses": dict(Counter(r["status"] for r in results)),
        "elapsedSeconds": round(sum(r["nanos"] for r in results) / 1e9, 3),
        "verificationSeconds": sum(a["elapsedMillis"] for r in results for a in r["audits"]) / 1000,
        "verificationAttempts": sum(len(r["audits"]) for r in results),
        "inferenceCalls": sum(r["forwards"] for r in results),
        "attemptedActions": sum(r["actions"] for r in results),
        "primitiveWork": sum(r["work"] for r in results),
        "fallbacks": sum(r["fallback"] for r in results),
        "longProofs": sum(r["result"]["depth"] >= 5 for r in solved),
        "proofsWithInventedLemmasInScope": sum(bool(r["result"].get("usedInvented")) for r in solved),
        "proofsUsingInventedLemmas": sum(bool(r["result"]["acquiredDependencies"]) for r in solved),
        "mechanisms": slices,
    }


def paired(left, right):
    left = {target(r): int(verified(r)) for r in left}
    right = {target(r): int(verified(r)) for r in right}
    if left.keys() != right.keys():
        raise ValueError("Unpaired evaluation rows")
    blocks = defaultdict(list)
    for key in left:
        blocks[key[:2]].append(left[key] - right[key])
    summarized = [(sum(values), len(values)) for values in blocks.values()]
    rng = random.Random(226799)
    bootstrap = []
    for _ in range(12000):
        sample = rng.choices(summarized, k=len(summarized))
        bootstrap.append(100 * sum(item[0] for item in sample) / sum(item[1] for item in sample))
    bootstrap.sort()
    gain = sum(left[k] > right[k] for k in left)
    loss = sum(left[k] < right[k] for k in left)
    return {
        "gain": gain, "loss": loss, "programs": len(blocks),
        "differencePP": round(100 * (gain - loss) / len(left), 2),
        "interval95PP": [round(bootstrap[299], 2), round(bootstrap[11699], 2)],
    }


def evaluate(root):
    trials = {}
    summaries = {}
    controls = root / "comparisons"
    for role in sorted(controls.iterdir()):
        outcomes, metrics = {}, {}
        for index in sorted(role.glob("*/trials.json")):
            tag = index.parent.name
            paths = sorted(index.parent.glob("*/trial.json"))
            rows = []
            for path in paths:
                row = read(path)
                result = row["result"]
                authenticate(result)
                result["actions"] = len(result["visits"])
                result["acquiredDependencies"] = acquired_dependencies(result)
                result["visits"] = None
                if result["proof"]:
                    result["usedInvented"] = bool((result["proof"][-1]["after"] or {}).get("learned"))
                result["depth"] = len(result["proof"])
                result["proof"] = None
                rows.append(row)
            metrics[tag] = summarize(rows)
            outcomes[tag] = rows
        trials[role.name] = outcomes
        summaries[role.name] = metrics
    comparisons = summaries
    contrasts = {}
    for role, pairs in {
        "control": [("neural-hybrid", f"random-hybrid-{seed}") for seed in [31, 83, 149]]
        + [("neural", "symbolic"), ("neural-hybrid", "symbolic")],
        "assessment": [(arm, "frozen") for arm in ["teacher", "experience", "adaptive"]]
        + [("experience", "teacher"), ("adaptive", "teacher"), ("adaptive", "experience")]
        + [(arm, control) for arm in ["teacher", "experience", "adaptive"]
           for control in ["symbolic", "random-hybrid-31", "random-hybrid-83", "random-hybrid-149"]],
        "retention": [(arm, "frozen") for arm in ["teacher", "experience", "adaptive"]],
    }.items():
        for left, right in pairs:
            if left in trials.get(role, {}) and right in trials[role]:
                contrasts[f"{role}/{left}-minus-{right}"] = paired(trials[role][left], trials[role][right])
    output = {"comparisons": comparisons, "contrasts": contrasts}
    if (root / "acquisition-gate.json").exists():
        output["acquisition"] = read(root / "acquisition-gate.json")
        encounters = read(root / "encounters.json")
        output["acquisition"].update(
            rollouts=dict(Counter(row["rollout"] for row in encounters)),
            alternatives=dict(Counter(value for row in encounters for value in row["alternatives"])),
            intermediates=dict(Counter(row["intermediate"] for row in encounters)),
        )
        aggregate = Counter()
        for row in encounters:
            with gzip.open(row["trace"], "rt") as stream:
                episode = json.load(stream)
            rollout = episode["rollout"]
            alternatives = episode["alternatives"]
            for result in [rollout, *alternatives]:
                authenticate(result)
                if acquired_dependencies(result):
                    aggregate["completedWithInventedAuxiliary"] += 1
                aggregate["rolloutNanos"] += result["nanos"]
                aggregate["actions"] += len(result["visits"])
                aggregate["inferenceCalls"] += result["forwards"]
                for visit in result["visits"]:
                    transition = visit["transition"]
                    if visit["action"]["kind"] in {"INDUCT", "GENERALIZE"} and not transition["admitted"]:
                        aggregate["rejectedInductionActions"] += 1
                    if transition["outcome"] == "VERIFIED_AUXILIARY":
                        aggregate["auditedAuxiliarySteps"] += 1
                    if visit["action"]["kind"] == "INVENT":
                        aggregate["inventionAttempts"] += 1
            intermediate = episode.get("intermediate")
            if intermediate and intermediate["audit"]["decision"]["status"] == "VERIFIED":
                if hashlib.sha256(Path(intermediate["certificate"]).read_bytes()).hexdigest() != intermediate["audit"]["sourceSha256"]:
                    raise ValueError("Verified intermediate source changed")
                if rollout["status"] != "VERIFIED":
                    aggregate["verifiedIntermediateFromUnclosedRollout"] += 1
            if rollout["status"] == "VERIFIED":
                for alternative in alternatives:
                    if alternative["status"] == "VERIFIED" and alternative["work"] < rollout["work"]:
                        aggregate["alternativeBeatsRolloutWork"] += 1
        output["acquisition"]["work"] = dict(aggregate)
    if (root / "unplanted-assessment-skeptic.json").exists():
        output["unplantedAssessmentSkeptic"] = dict(Counter(
            row["result"]["status"] for row in read(root / "unplanted-assessment-skeptic.json")))
    if "probe" in trials and "frozen" in trials["probe"]:
        groups = defaultdict(list)
        for row in trials["probe"]["frozen"]:
            groups[row["world"]["family"] + "/" + row["mechanism"]].append(verified(row))
        output["probeDifficulty"] = {
            group: {"solved": sum(results), "eligible": len(results),
                    "category": "mastered" if all(results) else "frontier" if any(results) else "difficult-feasible"}
            for group, results in sorted(groups.items())
        }
    if (root / "unplanted-training-probe.json").exists():
        output["unplantedTrainingProbe"] = dict(Counter(row["status"] for row in read(root / "unplanted-training-probe.json")))
    primary = contrasts.get("assessment/experience-minus-frozen")
    teacher = contrasts.get("assessment/experience-minus-teacher")
    if primary and teacher:
        output["decisions"] = {
            "primaryQualified": primary["differencePP"] >= 10 and primary["interval95PP"][0] > 0,
            "distinctiveBenefitQualified": primary["differencePP"] >= 10 and primary["interval95PP"][0] > 0
            and teacher["interval95PP"][0] > 0,
        }
    output["models"] = {
        file.parent.name: {"selected": read(file), "progress": read(file.parent / "progress.json"),
                           "exposure": read(file.parent / "exposure.json")}
        for file in sorted(root.glob("models/*/selected.json"))
    }
    return output


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    args = parser.parse_args()
    output = evaluate(args.run)
    path = args.run / "analysis.json"
    path.write_text(json.dumps(output, indent=2) + "\n")
