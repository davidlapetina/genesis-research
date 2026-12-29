#!/usr/bin/env python3
"""Run the registered feasibility waves and export features separately from labels."""
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import time

root = Path(sys.argv[1])
wave1 = [*range(7110, 7116), *range(7140, 7143)]
wave2 = [*range(7116, 7120), *range(7143, 7146)]
useful = {"PROOF_ENABLING", "PROOF_ACCELERATING"}


def load(path):
    return json.loads(path.read_text())


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write(path, value):
    pending = path.with_suffix(".pending")
    pending.write_text(json.dumps(value, indent=2, sort_keys=True) + "\n")
    pending.replace(path)


def execute(stage, ids):
    base = root / stage
    base.mkdir(exist_ok=True)

    def run(key):
        dest = base / str(key)
        with (base / f"{key}.log").open("x") as log:
            subprocess.run(
                ["java", "-Xmx384m", "-cp", str(root / "genesis.jar"), "genesis.Curriculum071",
                 stage, str(dest), str(root / "prepared"), str(key)],
                check=True, stdout=log, stderr=subprocess.STDOUT, timeout=360,
            )

    with ThreadPoolExecutor(max_workers=4) as pool:
        list(pool.map(run, ids))


def shape(value, symbols):
    if isinstance(value, list):
        return [shape(item, symbols) for item in value]
    if not isinstance(value, dict):
        return value
    result = {}
    for key, child in sorted(value.items()):
        if key in {"function", "sort"} and isinstance(child, int) and child >= 100:
            child = symbols.setdefault((key, child), len(symbols))
        if key == "sorts":
            child = [symbols.setdefault(("sort", item), len(symbols)) if item >= 100 else item for item in child]
        result[key] = shape(child, symbols)
    return result


def instance(pair):
    def orientation(value, flip):
        goal = value["goal"]
        return value | {"goal": goal | ({"left": goal["right"], "right": goal["left"]} if flip else {})}

    return min(json.dumps(shape([orientation(pair["target"], a), orientation(pair["hidden"], b)], {}),
                          sort_keys=True) for a in (False, True) for b in (False, True))


def summarize(ids):
    collections = [load(root / "collect" / str(key) / "collection.json") for key in ids]
    pairs = [p for c in collections for p in c["pairs"]]
    eligible = [p for p in pairs if p["status"] in useful]
    seen = set()
    seen_training_shapes = {instance(p) for p in eligible if p["role"] == "train"}
    seen_training_helpers = {p["helperKey"] for p in eligible if p["role"] == "train"}
    seen_training_targets = {p["key"] for p in eligible if p["role"] == "train"}
    independent = []
    rejected = Counter()
    for p in eligible:
        if p["role"] == "validation" and (
            instance(p) in seen_training_shapes or p["helperKey"] in seen_training_helpers
            or p["key"] in seen_training_targets or p["helperKey"] in seen_training_targets
            or p["key"] in seen_training_helpers
        ):
            rejected["cross_role_exposure"] += 1
            continue
        signatures = (("target", p["key"]), ("helper", p["helperKey"]),
                      ("family-helper", p["family"], p["helperKey"]))
        if any(s in seen for s in signatures):
            rejected["correlated_or_duplicate"] += 1
            continue
        seen.update(signatures)
        independent.append(p)

    def by_role(role):
        group = [p for p in independent if p["role"] == role]
        clusters = Counter(p["family"] for p in group)
        proposed = [p for p in pairs if p["role"] == role]
        return {
            "unique": len(group), "families": len(clusters), "clusters": clusters,
            "kish_equal_family_proxy": len(group) ** 2 / sum(v**2 for v in clusters.values()) if clusters else 0,
            "indirect": sum(p["descriptor"]["construction"] in {"one-sided-unfold", "two-lemma-chain"} for p in group),
            "construction": Counter(p["descriptor"]["construction"] for p in group),
            "all_constructions": Counter(p["descriptor"]["construction"] for p in proposed),
            "target_skeletons": len({p["skeleton"] for p in group}),
            "helper_skeletons": len({p["helperSkeleton"] for p in group}),
            "statuses": Counter(p["status"] for p in proposed),
            "first_prover_cleared": sum((p["without"] or {}).get("status") == "VERIFIED" for p in proposed),
            "portfolio_cleared": sum((p["portfolio"] or {}).get("status") == "VERIFIED" for p in proposed),
        }

    train, validation = by_role("train"), by_role("validation")
    total = sum(c["elapsedNanos"] for c in collections) / 1e9
    return {
        "train": train, "validation": validation, "rejected": rejected, "proposal_total": len(pairs),
        "bank_statuses": Counter(b["status"] for c in collections for b in c["bank"]),
        "seconds_sum": total, "unique_per_worker_hour": len(independent) * 3600 / total if total else 0,
        "wave2": enough(train, 12, 4) and enough(validation, 6, 2),
        "a_training_gate": (enough(train, 36, 8) and enough(validation, 12, 4)
                            and train["indirect"] >= 8 and len(train["construction"]) >= 2),
    }, independent


def enough(role, minimum, families):
    return role["unique"] >= minimum and role["families"] >= families


def export(pairs):
    path = root / "dataset"
    path.mkdir()
    with (path / "features.jsonl").open("x") as inputs, (path / "labels.jsonl").open("x") as labels:
        for index, pair in enumerate(pairs):
            visible = []
            for entry in pair["visible"]:
                declaration = entry["declaration"]
                shape = {k: v for k, v in declaration["shape"].items() if k != "proof"}
                visible.append({"id": declaration["id"], "shape": shape})
            inputs.write(json.dumps({"target": pair["target"], "context": visible,
                                     "obstacle": pair["obstacle"]}) + "\n")
            labels.write(json.dumps({"row": index, "role": pair["role"], "family": pair["family"],
                                     "key": pair["key"], "helperKey": pair["helperKey"], "label": pair["hidden"],
                                     "verdict": pair["status"], "descriptor": pair["descriptor"]}) + "\n")
    write(path / "seal.json", {p.name: digest(p) for p in sorted(path.glob("*.jsonl"))})


def memory(ids):
    rows = []
    for context in ids:
        trajectories = [load(root / "memory" / str(context) / role / "trajectory.json")
                        for role in ("direct", "memory")]
        direct, persistent = [t["turns"] for t in trajectories]
        assert [x["key"] for x in direct] == [x["key"] for x in persistent]
        reuses = [t for t in persistent if t["reused"] and t["replay"] and t["replay"]["status"] == "VERIFIED"]
        rows.append({
            "family": context, "targets": len(direct),
            "solved": [sum(t["verified"] for t in seq) for seq in (direct, persistent)],
            "work": [sum(t["work"] for t in seq) for seq in (direct, persistent)],
            "trajectorySeconds": [t["wallNanos"] / 1e9 for t in trajectories],
            "acquired": len(trajectories[1]["acquired"]), "reused": len(reuses),
            "reuseEnabled": sum(t["withheld"]["status"] == "BOUNDED_UNRESOLVED" for t in reuses),
            "reuseAcceleration": sum(t["withheld"]["status"] == "VERIFIED"
                                     and t["replay"]["work"] <= 0.8 * t["withheld"]["work"] for t in reuses),
            "acquisitionAttemptWork": sum((o["acquisition"] or {}).get("work", 0)
                                          for t in persistent for o in t["offers"]),
            "independentReplayWork": sum(t["replay"]["work"] + t["withheld"]["work"] for t in reuses),
        })
    return rows


def preflight():
    prepared = root / "prepared"
    seal = load(prepared / "seal.json")
    assert seal["engine"] == digest(root / "genesis.jar")
    reservations = {}
    prior_keys = set()
    for key, expected in seal["worlds"].items():
        path = prepared / f"world-{key}" / "world.json"
        assert digest(path) == expected
        world = load(path)
        keys = {t["key"] for t in world["unplanted"]}
        assert not keys & prior_keys
        prior_keys.update(keys)
        reservations[key] = {"role": world["family"]["role"], "plan": world["family"]["plan"],
                             "operations": len(world["operationKeys"]), "targets": len(keys)}
    return reservations


if __name__ == "__main__":
    start = time.monotonic()
    reservations = preflight()
    execute("collect", wave1)
    first, pairs = summarize(wave1)
    final = first
    if first["wave2"]:
        execute("collect", wave2)
        final, pairs = summarize(wave1 + wave2)
    export(pairs)
    write(root / "collection-summary.json", {"wave1": first, "final": final, "reservations": reservations})
    execute("memory", wave1[:6])
    write(root / "summary.json", {"wave1": first, "final": final, "reservations": reservations,
                                  "memory": memory(wave1[:6]), "driverSeconds": time.monotonic() - start})
