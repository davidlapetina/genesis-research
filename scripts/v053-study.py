#!/usr/bin/env python3
"""Run the registered structural comparisons on the pinned local toolchain."""
import argparse
from collections import Counter
import importlib.util
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("monitor", HERE / "v052-experiment.py")
monitor = importlib.util.module_from_spec(spec)
spec.loader.exec_module(monitor)
ROOT = monitor.ROOT


def summarize(run, timing):
    study = json.loads((run / "evidence/study.json").read_text())
    outcomes, levels, phases, redundancy, categories = Counter(), Counter(), Counter(), Counter(), {}
    useful, states, empty, zero = 0, 0, 0, 0
    rows = []
    total_offered = total_execution = total_admissible = retrieval_nanos = proof_steps = redundancy_nanos = verification_ms = 0
    branch_nanos = generation_nanos = enabling = 0
    for state in study["states"]:
        attempts = state["attempts"]
        verified = [a for a in attempts if a["outcome"] == "VERIFIED"]
        math = [a for a in verified if a["achievement"] in {"M1", "M2", "M3_DIAGRAM", "M4"}]
        local_offers = len(state["offers"])
        local_admissible = sum(o["admissible"] for o in state["offers"])
        local_unresolved = sum(a["outcome"] in ("UNKNOWN", "UNRESOLVED") for a in attempts)
        local_counterexamples = sum(a["outcome"] == "COUNTEREXAMPLE" for a in attempts)
        rows.append({"stage": state["stage"], "phase": state["phase"], "snapshot": state["snapshot"],
                     "offered": local_offers, "admissible": local_admissible, "executed": len(attempts),
                     "nonredundantVerifiedProperty": len(math), "unresolved": local_unresolved,
                     "counterexamples": local_counterexamples, "productiveAlternatives": sum(a["action"] !=
                         state["committedAction"] for a in math), "unknownUnexecuted": local_offers - len(attempts)})
        empty += not local_offers
        zero += not verified
        states += bool(math)
        useful += len(math)
        total_offered += local_offers
        total_admissible += local_admissible
        total_execution += len(attempts)
        branch_nanos += state["branchNanos"]
        generation_nanos += state["generationNanos"]
        for offer in state["offers"]:
            redundancy_nanos += offer["eligibilityNanos"]
            if not offer["admissible"]:
                redundancy[offer["reason"]] += 1
        for a in attempts:
            outcomes[a["outcome"]] += 1
            phases[state["phase"]] += 1
            forms = categories.setdefault(state["phase"], Counter())
            forms[a["outcome"]] += 1
            proof_steps += a["costs"]["proofSteps"]
            retrieval_nanos += a["costs"]["retrievalNanos"]
            redundancy_nanos += a["costs"]["redundancyNanos"]
            if a["redundancy"]:
                redundancy[a["redundancy"]] += 1
            if a["achievement"]:
                levels[a["achievement"]] += 1
            if a["receipt"]:
                verification_ms += a["receipt"]["elapsedMillis"]
            if a["achievement"] == "M5_APPLICATION" and a["ablation"] in ("typed-unproved", "typed-proof-bound"):
                enabling += 1
            follow = a["continuation"]
            if follow:
                outcomes["continuation_" + follow["outcome"]] += 1
                proof_steps += follow["costs"]["proofSteps"]
                retrieval_nanos += follow["costs"]["retrievalNanos"]
                if follow["receipt"]:
                    verification_ms += follow["receipt"]["elapsedMillis"]
    return {"arm": study["arm"], "family": study["family"], "states": rows, "productive": states, "empty": empty,
            "noVerifiedOutcome": zero, "nonredundant": useful, "levels": levels, "outcomes": outcomes,
            "categories": categories, "offered": total_offered, "admissible": total_admissible,
            "executed": total_execution, "verificationMs": verification_ms, "proofSteps": proof_steps,
            "retrievalNanos": retrieval_nanos, "generationNanos": generation_nanos, "branchNanos": branch_nanos,
            "redundancyNanos": redundancy_nanos, "redundancy": redundancy, "enabling": enabling,
            "nativeReconstructionNanos": study["recheck"]["verifierNanos"], "monitor": timing}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--arms", default="SGHIJK")
    args = parser.parse_args()
    protocol_path = ROOT / "profiles/v053-study.json"
    plan = json.loads(protocol_path.read_text())
    limits = {"processSeconds": plan["commandSeconds"], "leanMiB": plan["leanRssMiB"],
              "storageMiBPerRun": plan["storageMiB"]}
    out = args.output.resolve()
    out.mkdir()
    jar = args.jar.resolve(strict=True)
    jvm = ["java", f'-Xmx{plan["javaHeapMiB"]}m', "-jar", jar]
    monitor.write(out / "registration.json", {"protocol": plan, "protocolSha256": monitor.digest(protocol_path),
        "engine": monitor.digest(jar), "baselineA": monitor.digest(ROOT / "runs/v053-reference/genesis-051.jar"),
        "baselineD": monitor.digest(ROOT / "runs/v053-reference/genesis-052.jar")})
    results = {}
    for arm in args.arms:
        if arm == "K" and not all(item in results for item in "SGHIJ"):
            raise ValueError("K must follow the factor arms")
        results[arm] = []
        for family in plan["activeFamilies"]:
            run = out / f"{arm}-{family}"
            run.mkdir()
            timing = monitor.command(run, "execute", jvm + ["structural-study", run / "evidence", protocol_path,
                str(family), arm], limits)
            monitor.write(run / "monitor.json", timing)
            result = summarize(run, timing) if timing["exit"] == 0 else {"arm": arm, "family": family, "monitor": timing}
            monitor.write(run / "summary.json", result)
            results[arm].append(result)
            print(arm, family, timing["exit"], result.get("productive"), result.get("levels"), flush=True)
    monitor.write(out / "results.json", {"arms": results,
        "baselineContext": "Frozen A and D four-epoch v0.5.2 reference results, separate from individual-state S–K estimands.",
        "combination": "Exploratory K uses alternation, early pruning, parameterization and alternative signature order."})


if __name__ == "__main__":
    main()
