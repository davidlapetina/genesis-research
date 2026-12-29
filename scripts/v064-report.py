#!/usr/bin/env python3
"""Verify and summarize the sealed behavior pilot; export only training-role outcomes to the learner."""

import argparse
from collections import Counter, defaultdict
from hashlib import sha256
from html import escape
import json
from pathlib import Path


OBSERVED = {"VERIFIED", "UNRESOLVED"}


def load(path):
    return json.loads(path.read_bytes())


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def write(path, value):
    pending = path.with_suffix(path.suffix + ".pending")
    pending.write_text(value, encoding="utf-8")
    pending.replace(path)


def signature(fingerprint, panel, take=None):
    rows = [sample for sample in fingerprint["samples"] if sample["panel"] == panel]
    if take is not None:
        rows = rows[:take]
    if not rows or any(row["output"] is None for row in rows):
        return None
    return json.dumps([fingerprint["inputSorts"], fingerprint["outputSort"], rows], sort_keys=True)


def collect(run):
    very_old = load(Path("runs/v063-observation/report/summary.json"))
    prepared = run / "prepared"
    plan = load(prepared / "profile.json")
    seal = load(prepared / "seal.json")
    if (seal["profile"] != digest(prepared / "profile.json") or seal["engine"] != digest(run / "genesis.jar")
            or seal["reference"] != digest(prepared / "reference.json") or seal["exposure"] != digest(prepared / "exposure.json")
            or seal["testOutcomesOpened"]):
        raise ValueError("Broken behavior seal")
    arms = defaultdict(Counter)
    identities, ideal, classes, operations, vectors = (defaultdict(set) for _ in range(5))
    sensitivity = Counter()
    partitions = []
    examples = []
    missing = []
    repeated = defaultdict(set)
    counts_by_role = defaultdict(Counter)

    for enrollment in seal["worlds"]:
        family, role = enrollment["family"], enrollment["role"]
        world_path = prepared / f"world-{family}" / "world.json"
        world = load(world_path)
        if enrollment["source"] != digest(world_path) or world["family"]["role"] != role:
            raise ValueError(f"Changed world {family}")
        grouped = defaultdict(set)
        first_four = defaultdict(set)
        for variant in ("reference", "behavioral"):
            for operation in world[variant]["operations"]:
                if operation["receipt"]["decision"]["status"] != "VERIFIED":
                    raise ValueError("Operation lacks native approval")
                for proposal in operation["candidates"]:
                    fp = proposal["fingerprint"]
                    initial, challenge = signature(fp, "discovery"), signature(fp, "challenge")
                    if initial and challenge:
                        grouped[initial].add(challenge)
                        short = signature(fp, "discovery", 4)
                        if short:
                            first_four[short].add(initial)
        sensitivity["fourInputClasses"] += len(first_four)
        sensitivity["fourInputClassesSplitBySix"] += sum(len(values) > 1 for values in first_four.values())
        sensitivity["initialClassesWithChallengeData"] += len(grouped)
        sensitivity["initialClassesSplitByChallenge"] += sum(len(values) > 1 for values in grouped.values())
        sensitivity["additionalCounterexamples"] += sum(
            row["stress"]["status"] == "COUNTEREXAMPLE" for variant in ("reference", "behavioral")
            for row in world[variant]["surfaces"])
        root = run / "formal" / str(family) / "evidence"
        result = None
        if role == "test":
            if (root / "results.json").exists():
                raise ValueError("Reserved outcomes opened")
        elif (root / "results.json").exists():
            result = load(root / "results.json")
            if result["source"] != enrollment["source"] or result["productionPromotion"] or result["role"] != role:
                raise ValueError("Invalid formal receipt")
        else:
            missing.append(family)

        for arm in "ABCD":
            key = role, arm
            counts = arms[key]
            prefix = world["reference" if arm in "AC" else "behavioral"]
            counts["families"] += 1
            counts["constructionAndFilterNanos"] += prefix["elapsedNanos"]
            counts["rawTargets"] += sum(len(e["candidates"]) for e in prefix["evidence"])
            counts["plausibleBeforeStress"] += len(prefix["surfaces"])
            counts["stressCounterexamples"] += sum(row["stress"]["status"] == "COUNTEREXAMPLE" for row in prefix["surfaces"])
            counts["stressUnknown"] += sum(row["stress"]["status"] == "UNKNOWN" for row in prefix["surfaces"])
            counts["stressWork"] += sum(row["stress"]["work"] for row in prefix["surfaces"])
            counts["operationProbeWork"] += sum(p["fingerprint"]["work"] for o in prefix["operations"] for p in o["candidates"])
            for operation in prefix["operations"]:
                chosen = operation["candidates"][operation["selected"]]
                operations[key].add(chosen["key"])
                fp = chosen["fingerprint"]
                complete = signature(fp, "discovery")
                if complete:
                    vectors[key].add((family, complete))
                counts["selectedUnknownValues"] += fp["descriptor"]["unknown"]
                counts["selectedRepeatedOutputs"] += fp["descriptor"]["repeatedOutputs"]
                counts["sameDiscoveryAsEarlier"] += chosen["novelty"] == 0
                if len(examples) < 4 and arm == "D" and operation["selected"] != 0:
                    examples.append({"family":family, "operation":operation["id"], "definition":chosen["operation"],
                                     "novelty":chosen["novelty"], "fingerprint":fp, "selected":operation["selected"]})
            menus = [m for m in enrollment["menus"] if m["arm"] == arm]
            counts["menus"] += len(menus)
            counts["emptyMenus"] += sum(not m["options"] for m in menus)
            for code, count in enrollment["excluded"].items():
                if code.startswith(arm + "/"):
                    counts[code.split("/", 1)[1]] += count
            mapping = {(m["scope"], m["band"]):m for m in menus}
            for menu in menus:
                counts["eligible"] += len(menu["options"])
                counts["multiClassMenus"] += len({s["behaviorClass"] for s in menu["options"]}) > 1
                counts["prospectiveCompetition"] += len(menu["options"]) >= 2
                for surface in menu["options"]:
                    identities[key].add(surface["candidate"]["key"])
                    repeated[role, surface["candidate"]["key"]].add(arm)
                    classes[key].add((family, surface["behaviorClass"]))
            if not result:
                continue
            for formal in result["frontiers"]:
                if formal["arm"] != arm:
                    continue
                menu = mapping[formal["scope"], formal["band"]]
                if [o["key"] for o in formal["offers"]] != [s["candidate"]["key"] for s in menu["options"]]:
                    raise ValueError("Formal offers differ from sealed frontier")
                path = root / f"{arm}-{menu['scope']}-{menu['band']}"
                contexts = []
                labels = []
                keys = []
                receipt = formal["nativeCheck"]
                counts["formalNanos"] += formal["elapsedNanos"]
                counts["nativeErrors"] += receipt["error"] is not None
                if receipt["receipt"]:
                    counts["nativeNanos"] += receipt["receipt"]["verifierNanos"]
                for offer, surface in zip(formal["offers"], menu["options"], strict=True):
                    input_path = path / offer["inputFile"]
                    if digest(input_path) != offer["inputSha256"]:
                        raise ValueError("Altered learner inputs")
                    row = offer["formal"]
                    status = row["outcome"]
                    counts[f"outcome.{status}"] += 1
                    counts["proofWork"] += row["proofWork"]
                    if status == "VERIFIED":
                        if receipt["decisions"][row["check"]["root"]]["status"] != "VERIFIED":
                            raise ValueError("Missing Lean acceptance")
                        ideal[key].add(offer["key"])
                        counts["multiOperationVerified"] += len(surface["candidate"]["operations"]) > 1
                        eq = surface["candidate"]["statement"]["goal"]
                        counts["crossSortInputsVerified"] += len(set(surface["candidate"]["statement"]["sorts"])) > 1
                        if arm == "D" and not any("proof" in sample for sample in examples):
                            examples.append({"family": family, "proof": row["check"]["root"], "equation": eq,
                                             "certificate": f"../formal/{family}/evidence/{path.name}/certificates/Candidate.lean",
                                             "class": surface["behaviorClass"], "observations": surface["candidate"]["observations"]})
                    if status not in OBSERVED:
                        continue
                    exhausted = row["method"] == "typed-proof-bound"
                    counts["exhausted" if exhausted else "completedInvestigation"] += 1
                    keys.append(offer["key"])
                    contexts.append(load(input_path))
                    labels.append({"status":status, "work":row["proofWork"], "variation":offer["diversity"],
                                   "costKind":"VERIFIED" if status == "VERIFIED" else "EXHAUSTED" if exhausted else "UNRESOLVED"})
                mixed = {label["status"] for label in labels} == OBSERVED
                counts["informative"] += mixed
                if arm == "D":
                    counts_by_role[role]["informative"] += mixed
                    counts_by_role[role].update(label["costKind"] for label in labels)
                if role == "train" and keys and (arm == "D" or (arm == "B" and family not in plan["readiness"]["checkFamilies"])):
                    partitions.append({"family":family, "role":role, "keys":keys, "inputs":contexts, "outcomes":labels,
                                       "rankingEligible":arm == "D"})

    for key, counts in arms.items():
        counts["operationKeys"] = len(operations[key])
        counts["behaviorKeys"] = len(vectors[key])
        counts["eligibleKeys"] = len(identities[key])
        counts["verifiedKeys"] = len(ideal[key])
        counts["classes"] = len(classes[key])
    ready = plan["readiness"]
    fit, check = [], []
    seen = set()
    for row in sorted(partitions, key=lambda row: (row["family"] not in ready["checkFamilies"], not row["rankingEligible"])):
        kept = [i for i, key in enumerate(row["keys"]) if key not in seen]
        if not kept:
            continue
        sliced = row | {name:[row[name][i] for i in kept] for name in ("keys", "inputs", "outcomes")}
        seen.update(sliced["keys"])
        (check if row["family"] in ready["checkFamilies"] else fit).append(sliced)
    mixed = sum(row["rankingEligible"] and {label["status"] for label in row["outcomes"]} == OBSERVED for row in fit)
    authorized = len(fit) >= 2 and bool(check) and mixed > 0 and not missing
    group_support = sum(w["role"] == "validation" for w in seal["worlds"]) >= ready["validationGroups"]
    volume = all(sum(counts_by_role[role][kind] for kind in ("VERIFIED", "UNRESOLVED", "EXHAUSTED")) >= ready[limit]
                 for role, limit in (("train", "pointTrain"), ("validation", "pointValidation")))
    sealed_viable = (seal["scientificCollectionReady"] and group_support and not missing
                     and sum(w["role"] == "test" for w in seal["worlds"]) >= ready["testGroups"])
    completion_labels = all(counts_by_role[role]["VERIFIED"] >= ready["minimumEachCompletionLabel"] and
                            counts_by_role[role]["UNRESOLVED"] + counts_by_role[role]["EXHAUSTED"] >= ready["minimumEachCompletionLabel"]
                            for role in ("train", "validation"))
    cost_support = all(counts_by_role[role]["VERIFIED"] + counts_by_role[role]["UNRESOLVED"] >= ready["minimumCompletedCosts"]
                       and counts_by_role[role]["EXHAUSTED"] >= ready["minimumExhaustedCosts"] for role in ("train", "validation"))
    ranking_support = (counts_by_role["train"]["informative"] >= ready["rankingTrain"]
                       and counts_by_role["validation"]["informative"] >= ready["rankingValidation"])
    summary = {"sealed":{k:v for k,v in seal.items() if k != "worlds"}, "arms":{"/".join(key):dict(value) for key,value in arms.items()},
               "historicalReference":{role:very_old["arms"][role + "/B"] for role in ("train", "validation")},
               "panelSensitivity":sensitivity, "overlapAcrossArms":sum(len(v) > 1 for v in repeated.values()),
               "censoredFamilies":missing, "scientific":{"completion":sealed_viable and volume and completion_labels,
                   "cost":sealed_viable and volume and cost_support,"ranking":sealed_viable and ranking_support,
                   "validationGroupsSufficient":group_support,"pointwiseVolumeSufficient":volume,
                   "completionLabelsSufficient":completion_labels,"costStrataSufficient":cost_support,
                   "rankingVolumeSufficient":ranking_support,"D":counts_by_role},
               "development":{"authorized":authorized,"fitGroups":len({row["family"] for row in fit}),"checkGroups":len(check),"mixedFitMenus":mixed,
                              "auxiliaryMenus":sum(not row["rankingEligible"] for row in fit),
                              "fitRows":sum(len(row["keys"]) for row in fit),"checkRows":sum(len(row["keys"]) for row in check)},
               "examples":examples,"productionPromotion":False,"testOutcomesOpened":False}
    return summary, fit, check


def render(summary, fit):
    rows = "".join(f"<tr><td>{escape(key)}</td><td>{v['behaviorKeys']}</td><td>{v['classes']}</td><td>{v['eligibleKeys']}</td>"
                   f"<td>{v.get('verifiedKeys', 0)}</td><td>{v.get('outcome.UNRESOLVED', 0)}</td><td>{v.get('informative', 0)}</td></tr>"
                   for key, v in summary["arms"].items())
    examples = []
    for entry in summary["examples"]:
        if "proof" in entry:
            examples.append(f'<p>Class {escape(entry["class"][:12])} · <a href="{entry["certificate"]}">{escape(entry["proof"])}</a> · '
                            f'<a href="../formal/{entry["family"]}/evidence/results.json">Competing conjectures and outcomes</a></p>'
                            f'<details><summary>Conjecture and matched observations</summary><pre>{escape(json.dumps(entry["equation"], indent=2))}'
                            f'\n{escape(json.dumps(entry["observations"], indent=2))}</pre></details>')
        else:
            examples.append(f'<details><summary>Family {entry["family"]} · c{entry["operation"]} · novelty {entry["novelty"]}</summary>'
                            f'<p><a href="../prepared/world-{entry["family"]}/world.json">Construction ancestry and panel evaluations</a></p>'
                            f'<pre>{escape(json.dumps(entry["definition"], indent=2))}\n{escape(json.dumps(entry["fingerprint"], indent=2))}</pre></details>')
    checks = ""
    if fit:
        rows_ = []
        for model in ("joint", "jointSame", "pairwise", "linear"):
            for group in fit["variants"][model]["check"]:
                choice = group["predictions"][group["selected"]]
                estimate = choice["predicted"]
                rows_.append(f"<tr><td>{model}</td><td>{group['family']}</td><td>{estimate['completion']:.3f}</td>"
                             f"<td>{estimate['searchWork']:.1f}</td><td>{choice['work']}</td><td>{choice['costKind']}</td></tr>")
        checks = ("<h2>Training-side check · DEVELOPMENT-ONLY</h2><table><tr><th>Variant</th><th>Family</th>"
                  "<th>Predicted completion</th><th>Predicted work</th><th>Observed work</th><th>Outcome</th></tr>"
                  + "".join(rows_) + '</table><p><a href="../development-fit/results.json">Predictions for every internal-check candidate</a></p>')
    return ("<!doctype html><meta charset=utf-8><title>Genesis v0.6.4 Observatory</title>"
            "<style>body{font:1rem/1.5 system-ui;max-width:70rem;margin:3rem auto;padding:0 1rem}"
            "td,th{padding:.35rem;text-align:left;border-bottom:1px solid #ccc}pre{white-space:pre-wrap}</style>"
            "<h1>Genesis v0.6.4 Observatory</h1><p>Empirical observations and bounded outcomes are recorded separately from Lean certificates.</p>"
            "<table><tr><th>Role/arm</th><th>Behavior keys</th><th>Classes</th><th>Eligible</th><th>Verified</th><th>Unresolved</th>"
            f"<th>Informative menus</th></tr>{rows}</table><h2>Construction and conjecture evidence</h2>{''.join(examples)}{checks}"
            '<p>Subsequent theorem reuse was outside the fixed-frontier experiment.</p>'
            '<p><a href="summary.json">Machine-readable evidence</a></p>')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    parser.add_argument("--report-only", action="store_true")
    args = parser.parse_args()
    report, fit, check = collect(args.run)
    output = args.run / "report"
    output.mkdir()
    learned = args.run / "development-fit" / "results.json"
    write(output / "summary.json", json.dumps(report, indent=2, sort_keys=True) + "\n")
    write(output / "observatory.html", render(report, load(learned) if learned.exists() else None))
    if report["development"]["authorized"] and not args.report_only:
        data = args.run / "development"
        data.mkdir()
        for split, rows in (("fit", fit), ("check", check)):
            write(data / f"{split}.jsonl", "".join(json.dumps(row, sort_keys=True) + "\n" for row in rows))
        write(data / "manifest.json", json.dumps({"protocol":"v064-development-1","authorized":True,"productionPromotion":False,
              "profile":digest(args.run / "prepared" / "profile.json"),"seal":digest(args.run / "prepared" / "seal.json"),
              "fit":digest(data / "fit.jsonl"),"check":digest(data / "check.jsonl")}, indent=2) + "\n")


if __name__ == "__main__":
    main()
