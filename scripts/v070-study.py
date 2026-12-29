#!/usr/bin/env python3
"""Run the registered development arms and summarize the feasibility gates."""
import argparse
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import os
from pathlib import Path
import signal
import subprocess
import time


def load(path):
    return json.loads(path.read_text())


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write(path, value):
    pending = path.with_suffix(".pending")
    with pending.open("x") as handle:
        json.dump(value, handle, indent=2, sort_keys=True)
        handle.write(chr(10))
    pending.replace(path)


def command(log, args, timeout):
    with log.open("x") as out:
        start = time.monotonic()
        p = subprocess.Popen([str(a) for a in args], stdout=out, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            code = p.wait(timeout=timeout)
        except subprocess.TimeoutExpired:
            os.killpg(p.pid, signal.SIGKILL)
            p.wait()
            code = 124
    write(log.with_suffix(".status.json"), {"exit":code, "wallSeconds":time.monotonic()-start})
    if code:
        raise RuntimeError(f"Native study process {code}: {log}")


def run(root, worlds, role):
    learner = Path("runs/v066-confirmation/final/learner.jar")
    available = [world for world in worlds if world["family"]["role"] != "test"]
    if role == "direct":
        arms = lambda world: "A"
    else:
        arms = lambda world: "BC" if world["family"]["id"] in {7010,7011,7040,7041} else "B"

    def family(world):
        number = world["family"]["id"]
        destination = root / "episodes" / str(number)
        destination.mkdir(parents=True, exist_ok=True)
        for arm in arms(world):
            command(root / "logs" / f"{number}-{arm}.log",
                    ["java", "-Xmx384m", "-cp", root / "genesis.jar", "genesis.LemmaFeasibility",
                     "prospective", destination / arm, root / "prepared", number, arm, learner], 100)

    with ThreadPoolExecutor(max_workers=4) as threads:
        list(threads.map(family, available))


def audit(trial):
    if trial is None or trial["audit"] is None:
        return
    if sha(Path(trial["certificate"])) != trial["audit"]["sourceSha256"]:
        raise ValueError(f"Changed native artifact {trial['certificate']}")


def useful(outcome):
    return outcome in {"PROOF_ENABLING", "PROOF_ACCELERATING"}


def summarize(root, worlds):
    skeletons = defaultdict(set)
    keys = defaultdict(set)
    groups = {}
    exposure = {}
    for world in worlds:
        family = world["family"]
        for target in world["targets"]:
            skeletons[target["skeleton"]].add(family["role"])
            keys[target["key"]].add(family["id"])
            exposure[target["key"]] = target["skeleton"]
        groups[family["id"]] = {
            "role":family["role"], "enrolled":len(world["targets"]), "generated":world["generated"],
            "eligibleBeforeEnrollment":world["eligible"], "generationNanos":world["generationNanos"], "arms":{}}
    overlap = {s for s, roles in skeletons.items() if len(roles) > 1}
    totals = defaultdict(Counter)
    verdicts = defaultdict(Counter)
    proposal_outcomes = defaultdict(Counter)
    proposal_methods = defaultdict(Counter)
    independent = set()
    seen_positive = set()
    positive_examples = []
    useful_contexts = defaultdict(set)
    full_budget_recovered = []
    direct_by_target = {}
    known_arm_by_family = {}
    base_n = base_solved = 0

    # Load and verify the full-budget direct results first.
    for family, group in groups.items():
        if group["role"] == "test":
            if (root / "episodes" / str(family)).exists():
                raise ValueError("Reserved test role was opened")
            continue
        direct = load(root / "episodes" / str(family) / "A/episodes.json")
        direct_by_target.update({e["target"]:e for e in direct})
        base_n += len(direct)
        base_solved += sum(e["direct"]["status"] == "VERIFIED" for e in direct)
    for family, group in groups.items():
        if group["role"] == "test":
            continue
        arm_names = "ABC" if family in {7010,7011,7040,7041} else "AB"
        known_arm_by_family[family] = arm_names
        for arm in arm_names:
            location = root / "episodes" / str(family) / arm
            results = load(location / "episodes.json")
            if len(results) != group["enrolled"]:
                raise ValueError(f"Enrollment mismatch {family}-{arm}")
            stats = Counter()
            stats["processSeconds"] = load(root / "logs" / f"{family}-{arm}.status.json")["wallSeconds"]
            stats["prefixRecheckNanos"] = load(location / "context-cost.json")["recheckNanos"]
            for result in results:
                audit(result["direct"])
                audit(result["replay"])
                witness = result["counterexampleAudit"]
                if witness:
                    candidate = location / result["target"][:16] / "counterexample/Candidate.lean"
                    if sha(candidate) != witness["sourceSha256"]:
                        raise ValueError("Changed counterexample certificate")
                stats["targets"] += 1
                stats["solved"] += result["direct"]["status"] == "VERIFIED" or useful(result["outcome"])
                stats["work"] += result["proofWork"]
                stats["elapsedNanos"] += result["elapsedNanos"]
                stats["nativeCalls"] += result["nativeCalls"]
                stats["generationNanos"] += result["generationNanos"]
                stats["considered"] += result["candidateSpace"]
                stats["proposals"] += len(result["attempts"])
                stats["filterNanos"] += sum(a["filterNanos"] for a in result["attempts"])
                verdicts[arm][result["outcome"]] += 1
                for a in result["attempts"]:
                    audit(a["acquisition"])
                    audit(a["retry"])
                    proposal_outcomes[arm][a["outcome"]] += 1
                    proposal_methods[arm][a["method"]] += 1
                if arm == "B" and useful(result["outcome"]):
                    chosen = result["attempts"][-1]
                    example = {"family":family, "role":group["role"], "target":result["target"], "lemma":chosen["key"],
                               "kind":result["outcome"], "crossRoleSkeleton":exposure[result["target"]] in overlap,
                               "case":str(location / result["target"][:16] / "episode.json")}
                    if (result["target"], chosen["key"]) not in seen_positive:
                        positive_examples.append(example)
                        seen_positive.add((result["target"], chosen["key"]))
                        useful_contexts[group["role"]].add(family)
                    if direct_by_target[result["target"]]["direct"]["status"] != "VERIFIED" and result["outcome"] == "PROOF_ENABLING":
                        full_budget_recovered.append(example)
                if result["obstacle"]["status"] == "POTENTIALLY_RECOVERABLE":
                    stats["recoverableObstacles"] += 1
            if arm == "C":
                for left in load(root / "episodes" / str(family) / "A/episodes.json"):
                    stats["matchedASolved"] += left["direct"]["status"] == "VERIFIED"
            group["arms"][arm] = dict(stats)
            totals[arm].update(stats)
    withheld = load(root / "withholding/episodes.json")
    for e in withheld:
        for field in ("without", "acquisition", "with", "replay"):
            audit(e[field])
    withholding_counts = Counter(e["usefulness"] for e in withheld)
    for e in withheld:
        if useful(e["usefulness"]):
            independent.add((e["target"], e["lemma"]))
    positive_without_overlap = [e for e in positive_examples if not e["crossRoleSkeleton"]]
    eligible_roles = {role:[e for e in positive_without_overlap if e["role"] == role]
                      for role in ("train", "validation")}
    eligible_families = {role:len({e["family"] for e in rows}) for role,rows in eligible_roles.items()}
    for role, data in eligible_roles.items():
        rows = [load(Path(e["case"])) for e in data]
        write(root / f"prospective-{role}-eligible.json", rows)
    stage1 = len(positive_examples) >= 2 and len({e["family"] for e in positive_examples}) >= 2 and any(
        e["kind"] == "PROOF_ENABLING" for e in positive_examples)
    overlap_count = sum(key in overlap for key in exposure.values())
    overlap_rate = overlap_count / len(exposure) if exposure else 1
    test_coverage = sum(g["role"] == "test" and g["enrolled"] >= 3 for g in groups.values())
    base_fraction = base_solved / base_n if base_n else 0
    stage2 = (len(eligible_roles["train"]) >= 24 and eligible_families["train"] >= 8 and
              len(eligible_roles["validation"]) >= 8 and eligible_families["validation"] >= 4
              and test_coverage >= 8 and overlap_rate <= .20 and .15 <= base_fraction <= .75)
    result = {"stage1":stage1, "stage2":stage2, "trainingAuthorized":stage1 and stage2,
              "finalTestOpened":False, "productionPromotion":False,
              "totals":totals, "outcomes":verdicts, "proposalOutcomes":proposal_outcomes, "proposalMethods":proposal_methods,
              "groups":groups, "withholding":withholding_counts, "withholdingUsefulPairs":len(independent),
              "prospectivePositives":positive_examples, "eligiblePositives":{k:len(v) for k,v in eligible_roles.items()},
              "eligibleFamilies":eligible_families, "fullBudgetRecovered":full_budget_recovered,
              "directFraction":base_fraction, "testCoverage":test_coverage, "crossRoleSkeletonTargets":overlap_count,
              "crossRoleSkeletonRate":overlap_rate, "exactCrossFamilyKeys":sum(len(f)>1 for f in keys.values()),
              "withholdingProcessSeconds":load(root / "logs/withholding.status.json")["wallSeconds"]}
    write(root / "summary.json", result)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    parser.add_argument("phase", choices=["direct","invention","withholding","summary"])
    args = parser.parse_args()
    root = args.run
    sealed = root / "prepared"
    seal = load(sealed / "seal.json")
    worlds = []
    for family, digest in seal["worlds"].items():
        world = sealed / f"world-{family}" / "world.json"
        if sha(world) != digest:
            raise ValueError(f"Changed world {family}")
        worlds.append(load(world))
    (root / "logs").mkdir(exist_ok=True)
    if args.phase == "withholding":
        command(root / "logs/withholding.log",
                ["java","-Xmx512m","-cp",root / "genesis.jar","genesis.LemmaFeasibility",
                 "withholding",root / "withholding","runs/v066-confirmation"],180)
    elif args.phase == "summary":
        summarize(root, worlds)
    else:
        run(root, worlds, args.phase)


if __name__ == "__main__":
    main()
