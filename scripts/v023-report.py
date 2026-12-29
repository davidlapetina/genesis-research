#!/usr/bin/env python3
"""Authenticate v0.23 proof receipts and summarize paired strategy comparisons."""
import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path
import random


def read(path):
    return json.loads(path.read_text())


def authentic(audit, source):
    decision = audit["decision"]
    if decision["status"] != "VERIFIED" or decision["forbidden"] or decision["axioms"]:
        raise ValueError(f"{source} has an invalid proof receipt")
    if hashlib.sha256(Path(source).read_bytes()).hexdigest() != audit["sourceSha256"]:
        raise ValueError(f"{source} changed")


def check_row(row):
    if row["status"] != "VERIFIED":
        return
    if row["fallback"]:
        result = row["fallback"]
        authentic(result["audits"][-1], result["certificates"][-1])
    elif row["induction"]:
        result = row["induction"]
        authentic(result["audit"], result["source"])
    else:
        result = row["strategies"][-1]
        authentic(result["audit"], result["certificate"])


def cell(row):
    p = row["problem"]
    return p["world"]["family"], p["world"]["seed"], p["slot"]


def proved(row):
    return row["status"] == "VERIFIED"


def summary(rows):
    for row in rows:
        check_row(row)
    checked = [row for row in rows if proved(row)]
    successful_programs = Counter(row["solvedBy"] for row in checked if row["strategies"] and not row["fallback"])
    reuse = defaultdict(set)
    for row in checked:
        if row["strategies"] and not row["fallback"]:
            reuse[row["solvedBy"]].add(cell(row)[:2])
    return {
        "targets": len(rows),
        "verified": len(checked),
        "programSolves": sum(successful_programs.values()),
        "successfulPrograms": successful_programs,
        "distinctDefinitionProgramsByStrategy": {key: len(worlds) for key, worlds in reuse.items()},
        "calledOnSuccessfulProgram": sum(bool(row["strategies"][-1]["calls"]) for row in checked
                                         if row["strategies"] and not row["fallback"]),
        "learnedFactsInAuditedProofs": sum(len(trace["acquiredDependencies"]) for row in rows for trace in row["strategies"]),
        "statuses": Counter(row["status"] for row in rows),
        "families": Counter(row["problem"]["world"]["family"] for row in checked),
        "mechanisms": Counter(row["problem"]["mechanism"] for row in checked),
        "attemptedActions": sum(len(t["actions"]) for r in rows for t in r["strategies"])
        + sum(len(r["fallback"]["visits"]) for r in rows if r["fallback"]),
        "dslInstructions": sum(t["instructions"] for r in rows for t in r["strategies"]),
        "logicalWork": sum(t["work"] for r in rows for t in r["strategies"])
        + sum(r["fallback"]["work"] for r in rows if r["fallback"])
        + sum(r["induction"]["work"] for r in rows if r["induction"]),
        "wallSeconds": sum(r["nanos"] for r in rows) / 1e9,
        "terminalLeanSeconds": (
            sum(t["audit"]["elapsedMillis"] for r in rows for t in r["strategies"] if t["audit"])
            + sum(a["elapsedMillis"] for r in rows if r["fallback"] for a in r["fallback"]["audits"])
            + sum(r["induction"]["audit"]["elapsedMillis"] for r in rows if r["induction"] and r["induction"]["audit"])
        ) / 1000,
    }


def paired(left, right):
    left = {cell(r): int(proved(r)) for r in left}
    right = {cell(r): int(proved(r)) for r in right}
    if left.keys() != right.keys():
        raise ValueError("Unpaired goals")
    blocks = defaultdict(list)
    for k in sorted(left):
        blocks[k[:2]].append(left[k] - right[k])
    values = [(sum(block), len(block)) for block in blocks.values()]
    rng = random.Random(231991)
    samples = []
    for _ in range(12000):
        selection = rng.choices(values, k=len(values))
        samples.append(100 * sum(s[0] for s in selection) / sum(s[1] for s in selection))
    samples.sort()
    gain = sum(left[k] > right[k] for k in left)
    loss = sum(left[k] < right[k] for k in left)
    return {
        "gain": gain, "loss": loss, "blocks": len(blocks),
        "differencePP": round(100 * (gain - loss) / len(left), 2),
        "interval95PP": [round(samples[299], 2), round(samples[11699], 2)],
    }



def java_node(node):
    address = node["address"] or "null"
    children = ", ".join(java_node(child) for child in node["children"])
    return f'Node[code={node["code"]}, argument={node["argument"]}, address={address}, children=[{children}]]'

def analyze(root):
    controls = {p.parent.name: read(p) for p in (root / "assessment-controls").glob("*/runs.json")}
    strongest = max(sorted(controls), key=lambda k: (sum(map(proved, controls[k])), -sum(r["nanos"] for r in controls[k])))
    report = {"controls": {k: summary(v) for k, v in controls.items()}, "strongest": strongest, "seeds": {}}
    source = read(root / "strategy-source.json")
    report["source"] = {"macros": len(source["macros"]), "verifiedRows": len(source["training"]),
                        "sourceSeconds": source["nanos"] / 1e9}
    for seed in ["41", "173"]:
        trials = {p.parent.name: read(p) for p in (root / "assessment" / seed).glob("*/runs.json")}
        results = {arm: summary(rows) for arm, rows in trials.items()}
        contrasts = {f"{arm}-vs-{strongest}": paired(rows, controls[strongest]) for arm, rows in trials.items()}
        for arm, control in [("neural-evolution", "flat-evolution"), ("hierarchical", "hierarchy-withheld")]:
            contrasts[f"{arm}-vs-{control}"] = paired(trials[arm], trials[control])
        directory = root / "development" / seed
        neural = read(directory / "neural" / "training.json") if (directory / "neural" / "training.json").exists() else None
        growth = {}
        for file in sorted(directory.glob("*/selected.json")):
            selected = read(file)
            histories = []
            origins = {}
            for generation in selected["evolution"]:
                attempts = generation["attempts"]
                for attempt in attempts:
                    candidate = attempt["proposal"]
                    text = java_node(candidate["node"])
                    identifier = hashlib.sha256(text.encode()).hexdigest()[:24]
                    origins[identifier] = candidate["origin"]
                    for result in attempt["attempts"]:
                        if result["status"] == "VERIFIED":
                            authentic(result["audit"], result["certificate"])
                histories.append({
                    "generation": generation["generation"], "candidates": len(attempts), "archiveCells": len(generation["archive"]),
                    "verifiedPrograms": sum(a["verified"] > 0 for a in attempts),
                    "crossFamilyPrograms": sum(len(a["solvedFamilies"]) > 1 for a in attempts),
                    "modelProposals": sum(a["proposal"]["modelCalls"] > 0 for a in attempts),
                    "modelCalls": sum(a["proposal"]["modelCalls"] for a in attempts),
                    "verifiedModelProposals": sum(a["proposal"]["modelCalls"] > 0 and a["verified"] > 0 for a in attempts),
                    "ancestorProposals": sum(a["proposal"]["origin"] == "ancestral-call" for a in attempts),
                    "verifiedAncestorProposals": sum(a["proposal"]["origin"] == "ancestral-call" and a["verified"] > 0 for a in attempts),
                    "verifiedProposalsExecutingAncestralCalls": sum(any(t["calls"] and t["status"] == "VERIFIED"
                                                                       for t in a["attempts"]) for a in attempts),
                    "verificationAttempts": sum(t["verificationAttempts"] for a in attempts for t in a["attempts"]),
                    "nanos": generation["elapsedNanos"],
                })
            seconds = selected["acquisitionNanos"] / 1e9
            if selected["arm"] != "random-programs":
                seconds += report["source"]["sourceSeconds"]
            if file.parent.name == "neural-evolution" and neural:
                seconds += neural["nanos"] / 1e9
            arm = selected["arm"]
            by_origin = Counter()
            for identifier, count in results[arm]["successfulPrograms"].items():
                by_origin[origins.get(identifier, "unknown")] += count
            results[arm]["programSolvesByOrigin"] = by_origin
            growth[arm] = {"selectedPrograms": [str(n) for n in selected["programs"]],
                           "canonicalLibraryBytes": len(json.dumps(selected["library"], separators=(",", ":")).encode()),
                           "canonicalProgramBytes": len(json.dumps(selected["programs"], separators=(",", ":")).encode()),
                           "developmentStorageBytes": sum(p.stat().st_size for p in file.parent.rglob("*") if p.is_file()),
                           "retainedCallablePrograms": len(selected["library"]), "acquisitionSeconds": seconds,
                           "generation": histories,
                           "onlinePlusAcquisitionSeconds": seconds + results[arm]["wallSeconds"]}
        strongest_result = report["controls"][strongest]
        decisions = {}
        for arm, result in results.items():
            difference = contrasts[f"{arm}-vs-{strongest}"]
            decisions[arm] = {
                "coverageGate": difference["differencePP"] >= 10 and difference["interval95PP"][0] > 0,
                "timeGateAtEqualCoverage": arm in growth and result["verified"] == strongest_result["verified"]
                and growth[arm]["onlinePlusAcquisitionSeconds"] <= .8 * strongest_result["wallSeconds"],
            }
        report["seeds"][seed] = {"results": results, "contrasts": contrasts, "evolution": growth, "neural": neural, "gates": decisions}
    diagnostic = root / "induction-motive" / "results.json"
    if diagnostic.exists():
        rows = read(diagnostic)
        report["inductionMotive"] = {}
        for arm in ("fixed", "generalized", "portfolio"):
            proofs = [row[arm] for row in rows if row[arm]["status"] == "VERIFIED"]
            for proof in proofs:
                if arm == "portfolio":
                    authentic(proof["audits"][-1], proof["certificates"][-1])
                else:
                    authentic(proof["audit"], proof["certificate"])
            report["inductionMotive"][arm] = {"verified": len(proofs), "targets": len(rows)}
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    folder = parser.parse_args().run
    (folder / "analysis.json").write_text(json.dumps(analyze(folder), indent=2) + "\n")
