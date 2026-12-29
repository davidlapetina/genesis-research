#!/usr/bin/env python3
"""Authenticate v0.25 forensic outcomes and summarize its registered paired comparison."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path


def verified(outcome):
    return outcome["status"] == "VERIFIED"


def authenticate(fact):
    if fact is None:
        raise ValueError("A verified result lacks an admitted fact")
    decision = fact["declaration"]["recorded"]
    if decision["status"] != "VERIFIED" or decision["forbidden"] or decision["axioms"]:
        raise ValueError("Invalid native audit")
    if hashlib.sha256(Path(fact["source"]).read_bytes()).hexdigest() != fact["digest"]:
        raise ValueError("Certificate changed")


def check_attempt(a):
    if a is not None and verified(a):
        authenticate(a["fact"])


def check_run(run):
    if run is None:
        return
    if verified(run):
        authenticate(run["root"])
    for event in run["events"]:
        check_attempt(event["attempt"])


def summarize(rows):
    if len(rows) != 8:
        raise ValueError("Unexpected forensic docket")
    output = {"cases": [], "pairedCosts": {}, "referenceStatements": {}}
    totals = {"archived": Counter(), "prerequisiteFirst": Counter()}
    counts = Counter()
    patch_counts = Counter()
    rebuilt = Counter()
    facts = {}
    for case in rows:
        world = case["problem"]["world"]
        record = {"family": world["family"], "seed": world["seed"], "graphId": case["graphId"]}
        for run in case["pairedRuns"]:
            check_run(run)
            label = "prerequisiteFirst" if run["reordered"] else "archived"
            totals[label]["trials"] += 1
            totals[label]["verified"] += verified(run)
            totals[label]["wallNanos"] += run["elapsedNanos"]
            for event in run["events"]:
                a = event["attempt"]
                if a:
                    totals[label]["attempts"] += 1
                    totals[label]["ruleTests"] += a["ruleTests"]
                    totals[label]["inferenceNanos"] += a["searchNanos"]
                    totals[label]["verificationNanos"] += a["verificationNanos"]
        base = [r["status"] for r in case["pairedRuns"] if not r["reordered"]]
        ordered = [r["status"] for r in case["pairedRuns"] if r["reordered"]]
        if len(base) != 2 or len(ordered) != 2:
            raise ValueError("An ordering is missing a repeat")
        record["archived"] = base
        record["prerequisiteFirst"] = ordered
        if ordered.count("VERIFIED") == 2 and "VERIFIED" not in base:
            counts["stableGains"] += 1
            counts["stableTreeGains"] += world["family"] == "tree"
        if base.count("VERIFIED") == 2 and "VERIFIED" not in ordered:
            counts["stableLosses"] += 1
        check_attempt(case["rebuiltTarget"])
        check_run(case["oracleEdge"])
        record["rebuiltTarget"] = case["rebuiltTarget"]["status"]
        rebuilt[case["rebuiltTarget"]["status"]] += 1
        patch = case["oracleEdge"]
        record["oracleEdge"] = None if patch is None else patch["status"]
        if patch:
            patch_counts["trials"] += 1
            patch_counts["finalVerified"] += verified(patch)
            patch_counts["flattenVerifiedThroughAddedEdge"] += any(
                event["plan"] == "diagnostic-flatten-prerequisite" and event["outcome"] == "VERIFIED"
                for event in patch["events"]
            )
            root_trials = [event["attempt"] for event in patch["events"] if event["node"] == "target" and event["attempt"]]
            patch_counts["finalAttempted"] += bool(root_trials)
            patch_counts["finalCensored"] += any(attempt["status"] == "CENSORED" for attempt in root_trials)
        for probe in case["probes"]:
            for key in ["alone", "withPrerequisites"]:
                check_attempt(probe[key])
            name = world["family"] + "/" + probe["lemma"]["name"]
            ledger = facts.setdefault(name, Counter())
            ledger["cases"] += 1
            ledger["inPool"] += probe["inPool"]
            ledger["inGraph"] += probe["graphNode"] is not None
            ledger["hasReferenceEdge"] += probe["graphHasRequiredEdge"]
            ledger["provedAlone"] += verified(probe["alone"])
            ledger["provedWithPrerequisites"] += bool(probe["withPrerequisites"] and verified(probe["withPrerequisites"]))
        output["cases"].append(record)
    output["oracleEdgeDiagnostic"] = patch_counts
    output["rebuiltTarget"] = rebuilt
    output["referenceStatements"] = facts
    output["pairedCosts"] = totals
    output["prospectiveSchedulingJustified"] = counts["stableGains"] >= 2 and counts["stableTreeGains"] >= 1 and counts["stableLosses"] == 0
    output["stablePairedOutcomes"] = {key: counts[key] for key in ("stableGains", "stableTreeGains", "stableLosses")}
    return output


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    folder = parser.parse_args().run
    rows = json.loads((folder / "cases.json").read_text())
    (folder / "analysis.json").write_text(json.dumps(summarize(rows), indent=2) + "\n")
