#!/usr/bin/env python3
"""Audit registered whole-frontier evidence and render development results."""

import argparse
from collections import Counter, defaultdict
from hashlib import sha256
from html import escape
import json
from pathlib import Path
import random


FAILURES = {"UNRESOLVED", "CHECKED_COUNTEREXAMPLE"}
OBSERVED = FAILURES | {"VERIFIED"}


def load(path):
    return json.loads(path.read_bytes())


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def survey(run, curriculum):
    plan = load(run / "research.json")
    registered = load(run / "registration.json")
    protocol = load(run / "collector.json")
    roles = protocol["base"]["familyReservations"]
    if registered["profile"] != digest(run / "research.json"):
        raise ValueError("Research plan changed after registration")
    historical = set(load(run / "historical-exposure.json")["targets"])
    curriculum_risks = {item["targetDigest"] for surface in load(curriculum)["roles"].values() for item in surface}
    sealed = defaultdict(set)
    for family in registered["reserved"]:
        directory = run / "sealed" / str(family)
        seal = load(directory / "seal.json")
        if (seal["outcomesOpened"] or seal["productionPromotion"] or seal["family"] != family
                or seal["profile"] != registered["profile"] or seal["source"] != digest(directory / "study.json")):
            raise ValueError(f"Unmatched seal for {family}")
        sealed[seal["role"]].update(row["fingerprint"] for row in seal["targets"])
    reserved = set.union(*sealed.values())
    counts = defaultdict(Counter)
    targets = defaultdict(set)
    risks = defaultdict(set)
    verified_targets = defaultdict(set)
    relationship_counts = Counter()
    offers = []
    missing = []

    for family in registered["development"]:
        directory = run / "probes" / str(family) / "evidence"
        result_path = directory / "results.json"
        role = roles[str(family)]
        if not result_path.exists():
            missing.append(family)
            counts[role]["censoredTrajectories"] += 1
            continue
        manifest, result = load(directory / "manifest.json"), load(result_path)
        source = run / "collection" / str(family) / "study.json"
        if not source.exists():
            source = run / "collection-retry" / str(family) / "evidence" / "study.json"
        if (manifest["role"] != role or manifest["family"] != family or result["family"] != family
                or manifest["recipe"] != protocol["recipes"][str(family)] or result["productionPromotion"]
                or manifest["source"] != digest(source) or manifest["profile"] != registered["profile"]
                or manifest["protocol"] != digest(run / "collector.json") or manifest["collector"] != registered["collector"]
                or manifest["engine"] != digest(run / "genesis.jar")):
            raise ValueError(f"Unmatched probe provenance for {family}")
        counts[role]["trajectories"] += 1
        for frontier, saved in zip(result["frontiers"], load(source)["states"], strict=True):
            if frontier["snapshot"] != saved["snapshot"]:
                raise ValueError(f"Prefix mismatch in {family}")
            index = frontier["index"]
            counts[role]["frontiers"] += 1
            counts[role]["empty"] += not any(o["admissible"] for o in saved["offers"])
            counts[role]["propertyFrontiers"] += frontier["phase"] in {"property", "property-followup"}
            native = frontier["strategyNative"]
            if native and native["receipt"]:
                counts[role]["strategyNativeCalls"] += 1
                counts[role]["strategyNativeNanos"] += native["receipt"]["verifierNanos"]
            if native and native["error"]:
                counts[role]["strategyNativeErrors"] += 1
            counts[role]["totalElapsedNanos"] += frontier["elapsedNanos"]
            rows = []
            if frontier["rows"]:
                location = directory / f"frontier-{index:03}"
                seal = load(location / "seal.json")
                if seal["snapshot"] != frontier["snapshot"] or seal["offers"] != [r["offer"] for r in frontier["rows"]]:
                    raise ValueError(f"Changed frontier seal in {family}/{index}")
                counts[role]["frontiersWithOffers"] += 1
            for entry in frontier["rows"]:
                offer, outcome = entry["offer"], entry["conjecture"]
                input_path = location / offer["inputFile"]
                if offer["inputSha256"] != digest(input_path) or load(input_path)["eligible"] != offer["legal"]:
                    raise ValueError(f"Changed inference input in {family}/{index}")
                provisional = outcome["nativeReceipt"]
                if outcome["outcome"] == "VERIFIED" and (not provisional or provisional["decision"]["status"] != "VERIFIED"):
                    raise ValueError(f"Unverified completion in {family}/{index}")
                branch_decisions = native["decisions"] if native else {}
                for strategy in entry["strategies"]:
                    check = strategy["check"]
                    if check["outcome"] == "VERIFIED" and branch_decisions[check["root"]]["status"] != "VERIFIED":
                        raise ValueError(f"Unverified strategy in {family}/{index}")
                    counts[role][f"strategy.{check['outcome']}"] += 1
                    counts[role]["strategyWork"] += strategy["work"]
                counts[role][f"conjecture.{outcome['outcome']}"] += 1
                counts[role][f"utility.{outcome['utility']}"] += 1
                if useful(entry):
                    verified_targets[role].add(offer["target"])
                    relationship_counts[offer["relationship"]] += 1
                counts[role]["conjectureWork"] += outcome["proofWork"]
                if provisional:
                    counts[role]["conjectureNativeCalls"] += 1
                    counts[role]["conjectureNativeMs"] += provisional["elapsedMillis"]
                counts[role]["conjectureElapsedNanos"] += outcome["elapsedNanos"]
                if offer["legal"]:
                    targets[role].add(offer["target"])
                    risks[role].add(offer["risk"])
                    rows.append((entry, load(input_path)))
            if rows:
                offers.append((role, manifest["recipe"], family, index, frontier["decisionKey"], rows))

    cross = targets["train"] & targets["validation"]
    development = targets["train"] | targets["validation"]
    exclusion = historical | cross | reserved
    diversity = defaultdict(set)
    recipe_coverage = defaultdict(set)
    examples = []
    policies = defaultdict(Counter)
    candidate_sets = defaultdict(list)

    for role, recipe, family, index, decision, rows in offers:
        retained = [(row, public) for row, public in rows if row["offer"]["target"] not in exclusion
                    and row["offer"]["risk"] not in curriculum_risks]
        candidate_sets[role].append({row["offer"]["target"] for row, _ in retained})
        counts[role]["candidateFrontiers"] += 1
        counts[role]["quarantinedOffers"] += len(rows) - len(retained)
        counts[role]["screenedOffers"] += len(retained)
        if mixed(rows):
            counts[role]["rawConjectureInformative"] += 1
            counts[role]["rawCounterexampleMixed"] += any(r["conjecture"]["outcome"] == "CHECKED_COUNTEREXAMPLE" for r, _ in rows)
            counts[role]["rawUnresolvedMixed"] += any(r["conjecture"]["outcome"] == "UNRESOLVED" for r, _ in rows)
            if len(examples) < 3:
                examples.append({"family": family, "frontier": index, "role": role, "recipe": recipe,
                                 "rows": [row for row, _ in rows]})
        if mixed(retained):
            counts[role]["screenedConjectureInformative"] += 1
            diversity[role, "conjecture"].add(tuple(sorted({row["offer"]["target"] for row, _ in retained})))
            recipe_coverage[role, "conjecture"].add(recipe)
        for row, public in rows:
            legal = [s for s in row["strategies"] if s["slot"] >= 0]
            observed = {s["check"]["outcome"] for s in legal}
            informative = {"VERIFIED", "UNRESOLVED"}.issubset(observed) and row["conjecture"]["utility"] != "DEFINITIONAL"
            if informative:
                counts[role]["rawStrategyInformative"] += 1
                if (row, public) in retained:
                    counts[role]["screenedStrategyInformative"] += 1
                    diversity[role, "strategy"].add(row["offer"]["target"])
                    recipe_coverage[role, "strategy"].add(recipe)
            if legal:
                by_slot = {s["slot"]: s for s in legal}
                if by_slot.keys() != {option["slot"] for option in public["strategies"]}:
                    raise ValueError("Strategy results are incomplete for an investigated target")
                structural = min(public["strategies"], key=lambda p: (p["nodes"], p["obligations"], p["slot"]))
                choices = {"existingPortfolio": row["strategies"][0], "fixedOrder": legal[0],
                           "structuralHeuristic": by_slot[structural["slot"]]}
                if all(value["check"]["outcome"] in OBSERVED for value in choices.values()):
                    for name, value in choices.items():
                        item = policies[role, "B", name]
                        item["matchedInvestigations"] += 1
                        item["verified"] += value["check"]["outcome"] == "VERIFIED"
                        item["work"] += value["work"]
                        item["searchNanos"] += value["searchNanos"]

        chosen = {
            "random": random.Random(plan["observations"]["salt"] ^ (family << 12) ^ index).choice(rows),
            "typedInterest": min(rows, key=lambda x: (-x[1]["interest"], x[1]["nodes"], x[0]["offer"]["slot"])),
            "complexity": min(rows, key=lambda x: (x[1]["nodes"], x[1]["premises"], x[0]["offer"]["slot"])),
            "collectorOrder": rows[0],
        }
        common = all(row["conjecture"]["outcome"] in OBSERVED for row, _ in chosen.values())
        explored = {row["offer"]["target"] for row, _ in rows if useful(row)}
        counts[role]["exploredOracleProductiveFrontiers"] += bool(explored)
        for name, (entry, _) in chosen.items():
            record = policies[role, "A", name]
            record["offered"] += 1
            record["loggedOutcome"] += entry["conjecture"]["outcome"] in OBSERVED
            if not common:
                continue
            record["matchedInvestigations"] += 1
            observed = entry["conjecture"]
            record["verified"] += observed["outcome"] == "VERIFIED"
            record["useful"] += useful(entry)
            record["work"] += observed["proofWork"]
            record["elapsedNanos"] += observed["elapsedNanos"]
            record["nativeCalls"] += observed["nativeReceipt"] is not None
            if useful(entry):
                counts[(role, name, "unique")][entry["offer"]["target"]] += 1

    for role in ("train", "validation"):
        counts[role]["targetKeys"] = len(targets[role])
        counts[role]["distinctVerifiedProperties"] = len(verified_targets[role])
        counts[role]["riskKeys"] = len(risks[role])
        counts[role]["screenedComponents"] = components(candidate_sets[role])
        for objective in ("conjecture", "strategy"):
            counts[role][f"{objective}Distinct"] = len(diversity[role, objective])
            counts[role][f"{objective}Recipes"] = sorted(recipe_coverage[role, objective])
        for name in ("random", "typedInterest", "complexity", "collectorOrder"):
            policies[role, "A", name]["distinctUseful"] = len(counts[role, name, "unique"])

    threshold = plan["opportunity"]
    decisions = {}
    for objective, subject in (("conjecture", "Conjecture"), ("strategy", "Strategy")):
        criteria = {}
        for role in ("train", "validation"):
            suffix = role.title()
            criteria[role] = {
                "observations": counts[role][f"screened{subject}Informative"] >= threshold[objective + suffix],
                "distinct": counts[role][objective + "Distinct"] >= threshold[objective + "Distinct" + suffix],
                "recipes": len(recipe_coverage[role, objective]) >= threshold["recipesPerRole"]
            }
        decisions[objective] = {"criteria": criteria, "eligible": not missing and all(all(c.values()) for c in criteria.values())}

    return {
        "version": 1, "track": "B-mathematical-transfer", "partitions": {role: counts[role] for role in ("train", "validation")},
        "missingTrajectories": missing, "baseline": {"/".join(key): value for key, value in policies.items()},
        "distinctVerifiedProperties": len(verified_targets["train"] | verified_targets["validation"]),
        "verifiedRelationships": relationship_counts,
        "sealedTargets": {role: len(keys) for role, keys in sealed.items()},
        "overlap": {"trainValidation": len(cross), "historicalTargets": len(development & historical),
                    "v055Risk": len((risks["train"] | risks["validation"]) & curriculum_risks),
                    "reservedTargets": len(development & reserved), "reservedRoleOverlap": len(sealed["evaluation"] & sealed["test"]),
                    "trainValidationRisk": len(risks["train"] & risks["validation"])},
        "threshold": threshold, "opportunity": decisions, "evaluationOutcomesOpened": False,
        "trainingAuthorized": False, "trainingExecuted": False, "productionPromotion": False, "examples": examples
    }


def useful(row):
    return row["conjecture"]["utility"] == "USEFUL_CANDIDATE"


def mixed(rows):
    return any(useful(row) for row, _ in rows) and any(row["conjecture"]["outcome"] in FAILURES for row, _ in rows)


def components(sets):
    groups = []
    for keys in filter(None, sets):
        overlapping = [group for group in groups if group & keys]
        groups = [group for group in groups if not (group & keys)]
        groups.append(set.union(keys, *overlapping))
    return len(groups)


def term(node):
    kind = node["node"]
    if kind == "variable":
        return "v" + str(node["index"])
    head = f'c{node["function"]}' if kind == "application" else f'c{node["sort"]}.j{node["ordinal"]}'
    arguments = " ".join(term(child) for child in node["args"])
    return f"({head} {arguments})" if arguments else head


def render(summary):
    parts = ""
    for role, stats in summary["partitions"].items():
        parts += (f"<tr><td>{role}</td><td>{stats['frontiers']}</td><td>{stats['rawConjectureInformative']}</td>"
                  f"<td>{stats['screenedConjectureInformative']}</td><td>{stats['screenedStrategyInformative']}</td></tr>")
    examples = ""
    for sample in summary["examples"]:
        family, frontier = sample["family"], sample["frontier"]
        rows = ""
        for row in sample["rows"]:
            offer, outcome = row["offer"], row["conjecture"]
            goal = offer["statement"]["goal"]
            text = escape(f'{term(goal["left"])} = {term(goal["right"])}')
            root = outcome["root"]
            path = f'../probes/{family}/evidence/frontier-{frontier:03}/offer-{offer["slot"]:02}/Candidate.lean'
            evidence = f'<a href="{path}">{escape(root)}</a>' if root else "—"
            method = escape(outcome["method"] or "—")
            probability = offer["probability"]
            rows += (f"<tr><td><code>{text}</code></td><td>{probability['numerator']}/{probability['denominator']}</td>"
                     f"<td>{method}</td><td>{escape(outcome['outcome'])}</td><td>{escape(outcome['utility'])}</td>"
                     f"<td>{outcome['proofWork']}</td><td>{evidence}</td></tr>")
        examples += (f"<h3>Family {family}, frontier {frontier}</h3>"
                     f"<table><tr><th>Conjecture</th><th>Sampling probability</th><th>Proof method</th><th>Outcome</th>"
                     f"<th>Utility</th><th>Work</th><th>Lean</th></tr>{rows}</table>")
    baselines = "".join(f"<tr><td>{escape(name)}</td><td>{row.get('matchedInvestigations', 0)}</td>"
                        f"<td>{row.get('verified', 0)}</td><td>{row.get('work', 0)}</td></tr>"
                        for name, row in sorted(summary["baseline"].items()))
    return f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<title>Genesis v0.6.2 research Observatory</title>
<style>body{{margin:3rem auto;padding:0 1rem;max-width:75rem;font:1rem/1.5 system-ui;color:#172131}}
table{{border-collapse:collapse;width:100%;margin-bottom:1.75rem}}td,th{{text-align:left;padding:.45rem;border-bottom:1px solid #d6dbe2}}
code{{overflow-wrap:anywhere}}th{{vertical-align:bottom}}</style>
<main><h1>Genesis v0.6.2 research Observatory</h1>
<p>Development observations. Completion and cost are observed for symbolic investigations. Model predictions, learned checkpoints and cycle comparisons are unavailable.</p>
<h2>Exposure screening</h2><table><tr><th>Role</th><th>Frontiers</th><th>Raw informative</th><th>Screened conjecture</th><th>Screened strategy</th></tr>{parts}</table>
<h2>Competing conjectures and checked outcomes</h2>{examples}
<h2>Matched development baselines</h2><table><tr><th>Role, objective and policy</th><th>Investigations</th><th>Verified</th><th>Search work</th></tr>{baselines}</table>
<p><a href="summary.json">Machine-readable evidence and gate decisions</a></p></main></html>"""


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    parser.add_argument("curriculum_seal", type=Path)
    args = parser.parse_args()
    result = survey(args.run, args.curriculum_seal)
    output = args.run / "report"
    output.mkdir()
    for filename, content in {"summary.json": json.dumps(result, indent=2, sort_keys=True) + "\n",
                              "observatory.html": render(result)}.items():
        pending = output / f"{filename}.pending"
        pending.write_text(content, encoding="utf-8")
        pending.replace(output / filename)


if __name__ == "__main__":
    main()
