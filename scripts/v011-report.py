"""Authenticate native evidence and recompute paired development summaries."""
from collections import Counter, defaultdict
from hashlib import file_digest
from pathlib import Path
import json
import random
import sys


def load(path):
    return json.loads(path.read_text())


def sha(path):
    with path.open("rb") as file:
        return file_digest(file, "sha256").hexdigest()


def proof(root, source, digest, audit, cache):
    path = (root / source).resolve(strict=True)
    if not path.is_relative_to(root):
        raise ValueError(f"Proof outside study: {source}")
    if path not in cache:
        cache[path] = sha(path)
    if cache[path] != digest or audit["status"] != "VERIFIED" or audit["axioms"] or audit["forbidden"]:
        raise ValueError(f"Proof audit mismatch: {source}")


def paired(reference, contender):
    if reference.keys() != contender.keys():
        raise ValueError("Unpaired development panels")
    by_site = defaultdict(list)
    for key, (site, passed) in reference.items():
        by_site[site].append(int(contender[key][1]) - int(passed))
    changes = [diff for site in by_site.values() for diff in site]
    rng = random.Random(110769)
    blocks = list(by_site.values())
    samples = sorted(sum(sum(block) for block in selected) / sum(len(block) for block in selected)
                     for selected in (rng.choices(blocks, k=len(blocks)) for _ in range(10_000)))
    return {"wins": changes.count(1), "losses": changes.count(-1), "difference": sum(changes),
            "interval95": [samples[250], samples[9750]], "clusters": len(blocks)}


def run(root):
    cache = {}
    registration = load(root / "registration.json")
    if sha(root / "evaluation-reservation.json") != registration["cohort"] or sha(root / "protocol.md") != registration["protocol"]:
        raise ValueError("Registration has changed")
    roots = load(root / "library.json")
    val = load(root / "validation-library.json")
    for row in roots + val:
        proof(root, row["source"], row["digest"], row["audit"], cache)
    training = load(root / "training-positions.json")
    validation = load(root / "validation-positions.json")
    train_keys = {row["key"] for row in training}
    val_keys = {row["key"] for row in validation}
    if train_keys & val_keys or len(train_keys) != len(training) or len(val_keys) != len(validation):
        raise ValueError("Scoped state exposure escapes the split")
    gate = load(root / "dataset-gate.json")
    if (len(roots), len(training), len(validation)) != (gate["roots"], gate["trainingPositions"], gate["validationPositions"]):
        raise ValueError("Dataset accounting changed")

    knowledge = load(root / "knowledge-summary.json")
    k_wins = {}
    for arm, summary in knowledge.items():
        folder = root / ("comparison-" + arm)
        audited = load(folder / "roots.json")
        for row in audited:
            proof(root, row["source"], row["digest"], row["audit"], cache)
        candidates = {row["target"]["key"] for row in audited}
        trials = load(folder / "trials.json")
        k_wins[arm] = {row["target"]["key"]: (row["target"]["lineage"], row["audit"] is not None) for row in trials}
        if summary["verified"] != len(candidates) or candidates != {k for k, (_, passed) in k_wins[arm].items() if passed}:
            raise ValueError("Knowledge proof count changed")
    guide, g_wins = {}, {}
    for folder in sorted(root.glob("guidance-*")):
        path = folder / "trials.json"
        if not path.exists():
            continue
        trials = load(path)
        tally = Counter()
        wins = {}
        for row in trials:
            target = row["target"]
            certificates = []
            if row["audit"]:
                certificates.append((row["source"], row["audit"]))
            if row["archivedMethod"]:
                certificates.extend((s["certificate"], s["audit"]) for s in row["archivedMethod"]["submissions"] if s["status"] == "VERIFIED")
            certificates = [(source, audit) for source, audit in certificates if audit["decision"]["status"] == "VERIFIED"]
            for source, audit in certificates:
                proof(root, source, audit["sourceSha256"], audit["decision"], cache)
            if bool(certificates) != (row["status"] == "VERIFIED"):
                raise ValueError("Guided proof count changed")
            wins[target["key"]] = target["lineage"], bool(certificates)
            tally["goals"] += 1
            tally[row["status"]] += 1
            for key in ("work", "nanos", "modelCalls", "inferenceNanos", "invalidOperands"):
                tally[key] += row[key]
        key = folder.name.removeprefix("guidance-")
        guide[key], g_wins[key] = tally, wins

    checkpoints = []
    for folder in ("training", "training-extension"):
        if not (root / folder / "curves.json").exists():
            continue
        for checkpoint in load(root / folder / "curves.json"):
            if sha(root / folder / checkpoint["checkpoint"]) != checkpoint["hash"]:
                raise ValueError("Checkpoint changed")
            checkpoints.append(checkpoint)

    extension = load(root / "experience-extension/summary.json")
    for row in load(root / "experience-extension/receipts.json"):
        proof(root, row["source"], row["digest"], row["audit"], cache)
    procedure = load(root / "procedures/summary.json")
    for invocation in load(root / "procedures/validated-invocations.json"):
        path = invocation["verificationSource"]
        audit = load((root / path).parent / "audit.json")
        if invocation["audit"] not in audit["roots"].values():
            raise ValueError("Procedure does not match an independent native audit")
        proof(root, path, audit["batch"]["sourceSha256"], invocation["audit"], cache)
    return {
        "gate": gate, "trainingFamilies": Counter(r["target"]["family"] for r in roots),
        "trainingActions": Counter(r["state"]["action"] for r in training),
        "knowledge": knowledge,
        "knowledgePaired": {k: paired(k_wins["axioms-only"], v) for k, v in k_wins.items() if k != "axioms-only"},
        "guidance": guide,
        "guidancePaired": {k: paired(g_wins["grounded"], v) for k, v in g_wins.items() if k != "grounded"},
        "experience": extension, "procedures": procedure, "checkpoints": checkpoints,
        "verifiedSources": len(cache), "evaluationOpened": False,
    }


if __name__ == "__main__":
    print(json.dumps(run(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
