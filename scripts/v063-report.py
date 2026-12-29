#!/usr/bin/env python3
"""Verify observational stage bindings, report feasibility, and optionally authorize a training-side fit."""

import argparse
from collections import Counter, defaultdict
from hashlib import sha256
from html import escape
import json
from pathlib import Path
import random


OBSERVED = {"VERIFIED", "UNRESOLVED"}


def load(path):
    return json.loads(path.read_bytes())


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def mixed(offers):
    return {offer["formal"]["outcome"] for offer in offers} >= OBSERVED


def collect(run):
    prepared = run / "prepared-corrected"
    seal = load(prepared / "target-seal.json")
    plan = load(prepared / "profile.json")
    registry = load(prepared / "exposure.json")
    registration = load(prepared / "registration.json")
    if (seal["testOutcomesOpened"] or seal["registration"] != digest(prepared / "registration.json")
            or registration["profile"] != digest(prepared / "profile.json")
            or registration["registry"] != digest(prepared / "exposure.json")
            or registration["engine"] != digest(run / "observational-engine.jar")
            or plan["productionPromotion"]):
        raise ValueError("Broken observational registration")
    stages = defaultdict(Counter)
    identities = defaultdict(set)
    operations = defaultdict(set)
    role_keys = defaultdict(set)
    role_operations = defaultdict(set)
    proof_keys = defaultdict(set)
    informative_keys = defaultdict(set)
    informative_lineages = defaultdict(set)
    menu_signatures = defaultdict(set)
    comparisons = defaultdict(Counter)
    baseline_keys = defaultdict(set)
    reasons = Counter()
    fixtures = []
    seen_examples = set()
    development = []
    processed = []
    censored = []

    for enrollment in seal["worlds"]:
        family, role = enrollment["family"], enrollment["role"]
        world_path = prepared / f"world-{family}" / "world.json"
        world = load(world_path)
        if enrollment["sha256"] != digest(world_path) or world["family"]["role"] != role:
            raise ValueError(f"Unmatched observational world {family}")
        role_keys[role].update(item["key"] for e in world["evidence"] for item in e["candidates"]
                               if item["status"] in {"PLAUSIBLE", "PLAUSIBLE_OUTSIDE_MENU"})
        role_operations[role].update(line["key"] for line in world["lineages"] if line["receipt"])
        for arm in "ABC":
            key = (role, arm)
            for operation in world["lineages"]:
                if operation["receipt"] is None or (arm != "C" and operation["stage"] != "BASE"):
                    continue
                if operation["receipt"]["decision"]["status"] != "VERIFIED":
                    raise ValueError(f"Unverified operation {family}/{operation['id']}")
                operations[key].add(operation["key"])
                stages[key]["constructionNativeMs"] += operation["receipt"]["elapsedMillis"]
                stages[key]["operationAdmissions"] += 1
                stages[key]["compositions"] += operation["composition"]
                stages[key]["operationEdges"] += len(operation["parents"])
        for evidence in world["evidence"]:
            key = (role, evidence["arm"])
            counts = stages[key]
            counts["scopes"] += 1
            counts["sealedFrontiers"] += 4
            counts["emptyGeneratedBands"] += 4 - len({min(3, (c["nodes"] - 2) // 4) for c in evidence["candidates"]
                                                    if c["status"] == "PLAUSIBLE"})
            for name in ("terms", "classes", "representatives", "generationWork", "evaluationWork", "conversionWork",
                         "incompleteEvaluations", "generationNanos", "evaluationNanos"):
                counts[name] += evidence[name]
            counts["generationBound"] += evidence["generationBound"]
            counts["evaluationBound"] += evidence["evaluationBound"]
            for candidate in evidence["candidates"]:
                counts["rawTargets"] += 1
                counts[candidate["status"]] += 1
                identities[key].add(candidate["key"])
                if candidate["status"] != "CHALLENGE_COUNTEREXAMPLE" or evidence["arm"] in seen_examples:
                    continue
                seen_examples.add(evidence["arm"])
                fixtures.append({"kind": "challenge", "family": family, "role": role, "arm": evidence["arm"],
                                 "goal": candidate["statement"], "observations": candidate["observations"], "inputs": evidence["inputs"]})
        for item in enrollment["screening"]:
            key = (role, item["arm"])
            if item["reasons"]:
                stages[key]["quarantined"] += 1
                reasons.update(item["reasons"])
            else:
                stages[key]["screenedOffers"] += 1
        location = run / "formal" / str(family) / "evidence"
        if role == "test":
            if (location / "results.json").exists():
                raise ValueError("Reserved observational outcomes were opened")
            continue
        if not (location / "results.json").is_file():
            censored.append(family)
            continue
        result = load(location / "results.json")
        if (result["source"] != enrollment["sha256"] or result["productionPromotion"]
                or result["family"] != family or len(result["frontiers"]) != len(world["evidence"]) * 4):
            raise ValueError(f"Unmatched formal result {family}")
        processed.append(family)
        for frontier in result["frontiers"]:
            arm = frontier["arm"]
            key = (role, arm)
            counts = stages[key]
            counts["investigatedFrontiers"] += 1
            counts["emptyScreenedFrontiers"] += not frontier["offers"]
            counts["formalElapsedNanos"] += frontier["elapsedNanos"]
            counts["featuresNanos"] += frontier["featureNanos"]
            batch = frontier["nativeCheck"]
            counts["nativeBatchErrors"] += batch["error"] is not None
            if batch["receipt"]:
                counts["nativeBatches"] += 1
                counts["nativeNanos"] += batch["receipt"]["verifierNanos"]
            offers = frontier["offers"]
            label = f"{arm}-{frontier['scope']}-{frontier['band']}"
            evidence = world["evidence"][frontier["scope"] * 3 + "ABC".index(arm)]
            by_key = {c["key"]: c for c in evidence["candidates"] if c["status"] == "PLAUSIBLE"}
            inputs = []
            for offer in offers:
                row = offer["formal"]
                path = location / label / offer["inputFile"]
                if digest(path) != offer["inputSha256"] or offer["key"] not in by_key:
                    raise ValueError("Changed mathematical input")
                inputs.append(load(path))
                counts[f"formal.{row['outcome']}"] += 1
                counts["proofWork"] += row["proofWork"]
                counts["proofNanos"] += row["searchNanos"]
                if row["outcome"] == "VERIFIED":
                    if batch["decisions"][row["check"]["root"]]["status"] != "VERIFIED":
                        raise ValueError("Missing Lean proof evidence")
                    proof_keys[key].add(offer["key"])
                    if ("verified", arm) not in seen_examples:
                        seen_examples.add(("verified", arm))
                        candidate = by_key[offer["key"]]
                        fixtures.append({"kind": "verified", "family": family, "role": role, "arm": arm, "goal": candidate["statement"],
                                         "observations": candidate["observations"], "inputs": evidence["inputs"], "operations": offer["operations"],
                                         "root": row["check"]["root"], "source": f"../formal/{family}/evidence/{label}/certificates/Candidate.lean"})
            if mixed(offers):
                counts["informative"] += 1
                informative_lineages[key].add(family)
                informative_keys[key].update(row["key"] for row in offers if row["formal"]["outcome"] in OBSERVED)
                menu_signatures[key].add(tuple(sorted(row["key"] for row in offers)))
                if role == "train" and arm == "C":
                    development.append({"role": role, "family": family, "keys": [row["key"] for row in offers],
                                        "scope": frontier["scope"], "band": frontier["band"],
                                        "observedVariation": [row["diversity"] for row in offers],
                                        "inputs": inputs, "observations": [
                                            {"row": i, "outcome": row["formal"]["outcome"], "work": row["formal"]["proofWork"]}
                                            for i, row in enumerate(offers) if row["formal"]["outcome"] in OBSERVED]})
            if offers:
                picked = {
                    "random": random.Random(plan["investigation"]["salt"] ^ family ^ frontier["scope"] ^ frontier["band"]).choice(offers),
                    "interest": min(offers, key=lambda a: (-a["interest"], a["nodes"], a["index"])),
                    "complexity": min(offers, key=lambda a: (a["nodes"], a["index"])),
                    "observedVariation": min(offers, key=lambda a: (-a["diversity"], a["nodes"], a["index"])),
                }
                if all(row["formal"]["outcome"] in OBSERVED for row in picked.values()):
                    for comparator, offer in picked.items():
                        result_row = offer["formal"]
                        count = comparisons[role, arm, comparator]
                        count["matched"] += 1
                        count["verified"] += result_row["outcome"] == "VERIFIED"
                        count["proofWork"] += result_row["proofWork"]
                        count["proofNanos"] += result_row["searchNanos"]
                        if result_row["outcome"] == "VERIFIED":
                            baseline_keys[role, arm, comparator].add(offer["key"])

    for key, counts in stages.items():
        counts["operationKeys"] = len(operations[key])
        counts["rawTargetKeys"] = len(identities[key])
        counts["verifiedKeys"] = len(proof_keys[key])
        counts["informativeKeys"] = len(informative_keys[key])
        counts["informativeLineages"] = len(informative_lineages[key])
        counts["distinctInformativeMenus"] = len(menu_signatures[key])
    for key, counts in comparisons.items():
        counts["distinctVerified"] = len(baseline_keys[key])

    config = plan["readiness"]
    scientific = seal["scientificCollectionReady"] and not censored and all(
        stages[role, "C"]["informative"] >= config[role]
        and stages[role, "C"]["informativeKeys"] >= config["distinct" + role.title()]
        and stages[role, "C"]["informativeLineages"] >= config["lineagesPerRole"] for role in ("train", "validation"))
    fit, check = training_side(development, config["developmentCheckFamily"])
    authorized = bool(not scientific and len(fit) >= config["developmentTrain"] and len(check) >= config["developmentCheck"]
                      and len({row["family"] for row in fit}) >= 2)

    report = {
        "version": 1, "scope": "bounded feasibility", "processed": processed, "censored": censored,
        "preflight": {k: v for k, v in seal.items() if k != "worlds"},
        "arms": {"/".join(key): value for key, value in stages.items()},
        "baselines": {"/".join(key): value for key, value in comparisons.items()},
        "historicalTargetKeys": len(registry["historical"]), "screeningReasons": reasons,
        "roleTargets": {role: len(keys) for role, keys in role_keys.items()},
        "roleOperations": {role: len(keys) for role, keys in role_operations.items()},
        "scientificallyQualified": scientific, "evaluationOutcomesOpened": False,
        "development": {"authorized": authorized, "fit": len(fit), "check": len(check), "checkFamily": config["developmentCheckFamily"]},
        "productionPromotion": False, "examples": fixtures,
    }
    return report, fit, check


def training_side(rows, check_family):
    fit, check = [], []
    seen = set()
    for row in rows:
        if row["family"] != check_family:
            continue
        if len(row["observations"]) == len(row["inputs"]):
            key = tuple(sorted(row["keys"]))
            if key not in seen:
                check.append(row)
                seen.add(key)
    check_keys = {key for row in check for key in row["keys"]}
    for row in rows:
        key = tuple(sorted(row["keys"]))
        if row["family"] != check_family and not check_keys.intersection(key) and key not in seen:
            fit.append(row)
            seen.add(key)
    return fit, check


def term(node):
    if node is None:
        return "bounded"
    if node["node"] == "variable":
        return f'v{node["index"]}'
    head = f'c{node["function"]}' if node["node"] == "application" else f'c{node["sort"]}.j{node["ordinal"]}'
    args = " ".join(term(argument) for argument in node["args"])
    return f"({head} {args})" if args else head


def render(summary):
    rows = ""
    for key, arm in sorted(summary["arms"].items()):
        rows += (f"<tr><td>{escape(key)}</td><td>{arm.get('rawTargets', 0)}</td><td>{arm.get('screenedOffers', 0)}</td>"
                 f"<td>{arm.get('formal.VERIFIED', 0)}</td><td>{arm.get('formal.UNRESOLVED', 0)}</td>"
                 f"<td>{arm.get('informative', 0)}</td></tr>")
    stories = ""
    for story in summary["examples"]:
        goal = story["goal"]["goal"]
        statement = escape(f'{term(goal["left"])} = {term(goal["right"])}')
        outcomes = ""
        for sample in story["observations"]:
            args = story["inputs"][sample["panel"]][sample["index"]]
            values = escape(", ".join(term(value) for value in args))
            outcomes += (f"<tr><td>{sample['panel']}</td><td><code>{values}</code></td>"
                         f"<td><code>{escape(term(sample['left']))}</code></td><td><code>{escape(term(sample['right']))}</code></td></tr>")
        evidence = f'<a href="{story["source"]}">{escape(story["root"])}</a>' if "root" in story else "Challenge counterexample"
        world = f'../prepared-corrected/world-{story["family"]}/world.json'
        stories += (f"<h3>Family {story['family']}, generator {story['arm']}</h3>"
                    f"<p><code>{statement}</code> · {evidence} · <a href=\"{world}\">Verified construction lineage</a></p>"
                    f"<table><tr><th>Panel</th><th>Input</th><th>Left value</th><th>Right value</th></tr>{outcomes}</table>")
    development = ""
    if "predictions" in summary:
        rows_ = ""
        for name, result in summary["predictions"]["models"].items():
            for frontier in result["forecasts"]:
                for option in frontier:
                    estimate = option["estimate"]
                    outcome = "Lean-verified" if option["observedCompletion"] else "Bounded unresolved"
                    rows_ += (f"<tr><td>{name}</td><td>{estimate['action']}</td><td>{estimate['completion']:.3f}</td>"
                              f"<td>{estimate['searchWork']:.1f}</td><td>{option['observedWork']}</td>"
                              f"<td>{outcome}</td><td>{'Yes' if option['selected'] else ''}</td></tr>")
        development = ("<h2>Single training-side check · DEVELOPMENT-ONLY</h2>"
                       "<table><tr><th>Controller</th><th>Slot</th><th>Predicted completion</th><th>Predicted work</th>"
                       f"<th>Observed work</th><th>Observed outcome</th><th>Selected</th></tr>{rows_}</table>"
                       "<p>The saved check contains five alternatives. Final-test proof outcomes remain sealed.</p>")
    return f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<title>Genesis v0.6.3 observational Observatory</title>
<style>body{{margin:3rem auto;padding:0 1rem;max-width:70rem;font:1rem/1.5 system-ui;color:#172131}}
table{{border-collapse:collapse;width:100%;margin-bottom:1.75rem}}td,th{{text-align:left;padding:.45rem;border-bottom:1px solid #d6dbe2}}
code{{overflow-wrap:anywhere}}</style>
<main><h1>Genesis v0.6.3 observational Observatory</h1>
<p>Bounded empirical agreement proposes a conjecture. A reported theorem carries its independent Lean certificate.</p>
<h2>Matched generator feasibility</h2>
<table><tr><th>Role and arm</th><th>Raw</th><th>Screened</th><th>Lean verified</th><th>Unresolved</th><th>Informative</th></tr>{rows}</table>
<h2>From generated operations to observed and checked conclusions</h2>{stories}
{development}
<p><a href="summary.json">Machine-readable costs, roles and readiness</a></p></main></html>"""


def put(path, text):
    pending = path.with_suffix(path.suffix + ".pending")
    pending.write_text(text, encoding="utf-8")
    pending.replace(path)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    parser.add_argument("--report-only", action="store_true")
    args = parser.parse_args()
    summary, fit, check = collect(args.run)
    predictions = args.run / "development-predictions.json"
    if predictions.exists():
        prediction_rows = load(predictions)
        if prediction_rows["productionPromotion"] or prediction_rows["type"] != "DEVELOPMENT-ONLY":
            raise ValueError("Invalid development predictions")
        for model in prediction_rows["models"].values():
            for expected, forecast in zip(check, model["forecasts"], strict=True):
                if expected["keys"] != [item["target"] for item in forecast]:
                    raise ValueError("Prediction target sequence changed")
        summary["predictions"] = prediction_rows
        checks = []
        for item in check:
            inputs = item["inputs"]
            n = len(inputs)
            choices = {
                "random": random.Random(6302718 ^ item["family"] ^ item["scope"] ^ item["band"]).randrange(n),
                "interest": min(range(n), key=lambda i: (-inputs[i]["interest"], inputs[i]["nodes"], i)),
                "complexity": min(range(n), key=lambda i: (inputs[i]["nodes"], i)),
                "observedVariation": min(range(n), key=lambda i: (-item["observedVariation"][i], inputs[i]["nodes"], i))
            }
            checks.append({name: item["observations"][row] for name, row in choices.items()})
        summary["developmentBaselines"] = checks
    out = args.run / "report"
    out.mkdir()
    put(out / "summary.json", json.dumps(summary, indent=2, sort_keys=True) + "\n")
    put(out / "observatory.html", render(summary))
    if summary["development"]["authorized"] and not args.report_only:
        data = args.run / "development"
        data.mkdir()
        for name, rows in (("fit", fit), ("check", check)):
            put(data / f"{name}.jsonl", "".join(json.dumps(row, sort_keys=True) + "\n" for row in rows))
        put(data / "manifest.json", json.dumps({
            "protocol": "v063-development-only-1", "developmentAuthorized": True, "productionPromotion": False,
            "profile": digest(args.run / "prepared-corrected" / "profile.json"),
            "targetSeal": digest(args.run / "prepared-corrected" / "target-seal.json"),
            "fit": digest(data / "fit.jsonl"), "check": digest(data / "check.jsonl")
        }, indent=2, sort_keys=True) + "\n")


if __name__ == "__main__":
    main()
