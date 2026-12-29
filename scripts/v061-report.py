#!/usr/bin/env python3
"""Summarize development evidence and render its read-only Observatory."""

import argparse
from collections import Counter
from hashlib import sha256
from html import escape
import json
from pathlib import Path


def load(path):
    return json.loads(path.read_bytes())


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def measure(run):
    final = run / "final"
    gate = load(run / "gate.json")["minimumForNewTraining"]
    historical = load(final / "historical" / "results.json")["fixtures"]
    if len(historical) != 34:
        raise ValueError("Incomplete historical replay")
    history = Counter()
    for fixture in historical:
        history[fixture["check"]["outcome"]] += 1
        history.update(step["classification"] for step in fixture["decisions"])
    curriculum = Counter()
    for world in sorted((final / "curriculum-parameterized").glob("seed-*")):
        result = load(world / "results.json")
        if result["seal"] != digest(world / "seal.json"):
            raise ValueError("Curriculum seal mismatch")
        seal = load(world / "seal.json")
        curriculum["worlds"] += 1
        curriculum["attempted"] += len(seal["attempts"])
        curriculum["referenceCandidates"] += len(seal["references"])
        for exercise in result["results"]:
            category = exercise["exercise"]["kind"]
            curriculum["sealed"] += 1
            curriculum[f"sealed.{category}"] += 1
            curriculum[f"reference.{exercise['exercise']['referenceMethod']}"] += 1
            native = exercise["replay"]["check"]
            curriculum[f"replay.{native['outcome']}"] += 1
            if native["outcome"] == "VERIFIED":
                curriculum[f"verified.{category}"] += 1

    totals = Counter()
    fingerprints, shapes, informative, cost_sensitive = set(), set(), set(), set()
    informative_arms, cost_arms = set(), set()
    examples = []
    levels, native = Counter(), Counter()
    groups = {}
    protocol = load(run / "protocol.json")
    for family in protocol["unlockedPilot"]:
        directory = final / f"probe-{family}"
        manifest = load(directory / "manifest.json")
        source = run / f"discovery-{family}" / "study.json"
        result = load(directory / "results.json")
        if (result["family"] != family or manifest["family"] != family
                or manifest["source"] != digest(source) or manifest["engine"] != digest(final / "genesis.jar")
                or manifest["protocol"] != digest(run / "protocol.json")
                or manifest["gate"] != digest(run / "gate.json")
                or manifest["sampling"] != digest(run / "search.json") or result["productionPromotion"]):
            raise ValueError(f"Unmatched provenance for family {family}")
        counts = Counter()
        groups[manifest["arm"]] = counts
        for frontier, saved in zip(result["frontiers"], load(source)["states"], strict=True):
            if frontier["snapshot"] != saved["snapshot"]:
                raise ValueError(f"Unmatched context for family {family}")
            counts["frontiers"] += 1
            counts["emptyFrontiers"] += frontier["admissible"] == 0
            is_property = frontier["phase"] in {"property", "property-followup"}
            counts["propertyFrontiers"] += is_property
            counts["emptyPropertyFrontiers"] += is_property and frontier["admissible"] == 0
            counts["nativeErrors"] += frontier["nativeError"] is not None
            outcomes = {goal["search"]["check"]["outcome"] for goal in frontier["goals"] if not goal["duplicate"]}
            counts["mixedConjectureFrontiers"] += {"VERIFIED", "UNRESOLVED"}.issubset(outcomes)
            for kind in ("recheck", "certificates"):
                if receipt := frontier[kind]:
                    native[kind + "Calls"] += 1
                    native[kind + "Nanos"] += receipt["verifierNanos"]
            for goal in frontier["goals"]:
                counts["goals"] += 1
                counts["goalsWithPremises"] += bool(goal["statement"]["premises"])
                counts["duplicate"] += goal["duplicate"]
                fingerprints.add(goal["fingerprint"])
                shapes.add(goal["typedShape"])
                search = goal["search"]
                counts[f"search.{search['check']['outcome']}"] += 1
                counts[f"symbolic.{goal['symbolic']['outcome']}"] += 1
                counts["symbolicWork"] += goal["symbolicWork"]
                counts["symbolicNanos"] += goal["symbolicNanos"]
                for metric in ("reached", "expanded", "actions", "work", "nanos"):
                    counts[metric] += search[metric]
                counts.update(search["classifications"])
                verified_only = search["check"]["outcome"] == "VERIFIED" and goal["symbolic"]["outcome"] == "UNRESOLVED"
                counts["searchOnlyVerified"] += verified_only
                for probe in goal["probes"]:
                    counts["probes"] += 1
                    for branch in probe["branches"]:
                        continuation = branch["continuation"]
                        counts[f"branch.{continuation['check']['outcome']}"] += 1
                        counts["branchWork"] += continuation["work"]
                    costs = {b["continuation"]["work"] for b in probe["branches"]
                             if b["continuation"]["check"]["outcome"] == "VERIFIED"}
                    if len(costs) > 1 and not goal["duplicate"]:
                        cost_sensitive.add(goal["fingerprint"])
                        cost_arms.add(manifest["arm"])
                    if probe["classification"] != "E":
                        continue
                    counts["E"] += 1
                    if not goal["duplicate"]:
                        informative.add(goal["fingerprint"])
                        informative_arms.add(manifest["arm"])
                        levels["original-goal" if probe["depth"] == 0 else "inside-proof"] += 1
                        examples.append({"family": family, "frontier": frontier["index"], "offer": goal["offer"],
                                         "statement": goal["statement"], "branches": probe["branches"]})
        totals.update(counts)
    generous = informative | cost_sensitive
    recipes = informative_arms | cost_arms
    eligible = (len(generous) >= gate["distinctGoalFingerprints"] and len(recipes) >= gate["grammarArmsWithUsefulCompetition"])
    return {
        "historical": history, "curriculum": curriculum, "fresh": totals, "byRecipe": groups, "native": native,
        "structuralFingerprints": len(fingerprints), "typedShapes": len(shapes), "outcomeFingerprints": len(informative),
        "outcomeRecipes": sorted(informative_arms), "costOrOutcomeFingerprints": len(generous),
        "costOrOutcomeRecipes": sorted(recipes), "levels": levels, "gate": gate,
        "eligibleForSeparateReadinessAudit": eligible, "trained": False, "productionPromotion": False,
        "examples": examples,
    }, historical


def term(value):
    match value["node"]:
        case "variable":
            return f"v{value['index']}"
        case "application":
            head = f"c{value['function']}"
        case "constructor":
            head = f"c{value['sort']}.j{value['ordinal']}"
        case _:
            raise ValueError("Unknown typed term")
    args = " ".join(term(arg) for arg in value["args"])
    return f"({head} {args})" if args else head


def equality(eq):
    return f"{term(eq['left'])} = {term(eq['right'])}"


def tree(entry, steps):
    goal = entry["goal"]
    action = entry["action"]
    title = f"{action['kind'].replace('_', ' ').title()} · {equality(goal['statement']['goal'])}"
    if action["variable"] >= 0:
        title += f" · v{action['variable']}"
    locals_ = "".join(f"<li>Hypothesis {h['index']} from v{h['field']} in scope {h['scope']} "
                      f"<code>{escape(equality(h['equality']))}</code></li>" for h in goal["hypotheses"])
    cases = "".join(f"<li>Constructor {case['ordinal']} fields {case['fields']}<ul>"
                    + "".join(f"<li><code>{escape(equality(h['equality']))}</code></li>" for h in case["inductionHypotheses"])
                    + "</ul></li>" for case in action["cases"])
    children = "".join(tree(steps[child], steps) for child in entry["children"])
    return (f"<details{' open' if goal['id'] == 0 else ''}><summary>{escape(title)}</summary>"
            f"{('<ul>' + cases + '</ul>') if cases else ''}{('<ul>' + locals_ + '</ul>') if locals_ else ''}{children}</details>")


def render(summary, historical):
    example = min((f for f in historical if f["check"]["outcome"] == "VERIFIED"), key=lambda f: f["proofNodes"])
    steps = {step["goal"]["id"]: step for step in example["state"]["partial"]}
    historical_base = f"../final/historical/{example['family']:03}-{example['frontier']:03}"
    fresh_rows = "".join(f"<tr><td>{escape(name)}</td><td>{counts['goals']}</td><td>{counts['search.VERIFIED']}</td>"
                         f"<td>{counts['symbolic.VERIFIED']}</td><td>{counts['E']}</td></tr>"
                         for name, counts in summary["byRecipe"].items())
    decision = ""
    if summary["examples"]:
        case = summary["examples"][0]
        base = f"../final/probe-{case['family']}/frontier-{case['frontier']:03}"
        rows = ""
        for option in case["branches"]:
            branch = option["continuation"]
            outcome = branch["check"]["outcome"]
            root = branch["check"]["root"]
            evidence = f'<a href="{base}/certificates/Candidate.lean">{escape(root)}</a>' if root else "Search bound"
            rows += (f"<tr><td>{option['slot']}</td><td>{escape(option['action'])}</td><td>{outcome}</td>"
                     f"<td>{branch['expanded']}</td><td>{evidence}</td></tr>")
        decision = (f"<h2>Bounded choice in a fresh goal</h2><p><code>{escape(equality(case['statement']['goal']))}</code></p>"
                    f"<table><tr><th>Slot</th><th>Action</th><th>Outcome</th><th>Expanded states</th><th>Evidence</th></tr>{rows}</table>"
                    f'<p><a href="{base}/offer-{case["offer"]:02}-graph.json">Action graph with typed bindings</a></p>')
    c = summary["curriculum"]
    return f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<title>Genesis v0.6.1 induction Observatory</title>
<style>body{{margin:3rem auto;padding:0 1rem;max-width:65rem;font:1rem/1.5 system-ui;color:#172131}}
table{{border-collapse:collapse;width:100%}}td,th{{text-align:left;padding:.45rem;border-bottom:1px solid #d6dbe2}}
details{{margin:.55rem 0 .55rem 1rem;border-left:2px solid #d6dbe2;padding-left:.65rem}}
code,summary{{overflow-wrap:anywhere}}summary{{cursor:pointer}}</style>
<main><h1>Genesis v0.6.1 induction Observatory</h1>
<p>{summary["historical"]["VERIFIED"]} historical certificates rechecked and {summary["outcomeFingerprints"]} distinct fresh outcome-sensitive fingerprint.
Training remained closed. Production promotion remains prohibited.</p>
<h2>Proof obligations from an archived theorem</h2>
{tree(steps[0], steps)}
<p><a href="{historical_base}/certificates/Candidate.lean">Independently checked Lean certificate</a> ·
<a href="{historical_base}/graph.json">Constructor-state action graph</a></p>
<h2>Fresh development replay</h2>
<table><tr><th>Recipe</th><th>Offers</th><th>Multi-goal verified</th><th>Symbolic verified</th><th>Outcome-sensitive states</th></tr>{fresh_rows}</table>
{decision}
<h2>Curriculum feasibility</h2><p>{c["sealed"]} references verified and sealed across {c["worlds"]} generated contexts.
Independent bounded search verified {c["replay.VERIFIED"]} exercises.</p>
<p><a href="summary.json">Machine-readable evidence summary</a></p></main></html>"""


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    args = parser.parse_args()
    summary, historical = measure(args.run)
    output = args.run / "report"
    output.mkdir()
    for name, content in {"summary.json": json.dumps(summary, indent=2, sort_keys=True) + "\n",
                          "observatory.html": render(summary, historical)}.items():
        temporary = output / f"{name}.pending"
        temporary.write_text(content, encoding="utf-8")
        temporary.replace(output / name)


if __name__ == "__main__":
    main()
