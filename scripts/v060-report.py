#!/usr/bin/env python3
"""Render verified development diagnostics after the isolated engine exits."""

import argparse
from collections import Counter
from hashlib import sha256
from html import escape
import json
from pathlib import Path


PROPERTY_PHASES = {"property", "property-followup"}


def load(path):
    return json.loads(path.read_bytes())


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def summarize(run, gate):
    protocol = load(run / "protocol.json")
    combined = Counter()
    arms = {}
    targets = set()
    competitive = {"legacy": set(), "expanded": set()}
    competitive_arms = {"legacy": set(), "expanded": set()}
    work = {}
    examples = []

    for family in protocol["activeFamilies"]:
        directory = run / "replay" / f"diagnostic-{family}"
        manifest_path = directory / "manifest.json"
        result_path = directory / "results.json"
        study = run / f"discovery-{family}" / "study.json"
        manifest, result = load(manifest_path), load(result_path)
        if (result["family"] != family or manifest["family"] != family
                or manifest["engine"] != digest(run / "replay" / "genesis.jar")
                or manifest["protocol"] != digest(run / "protocol.json")
                or manifest["source"] != digest(study) or result["productionPromotion"]):
            raise ValueError(f"Provenance mismatch in family {family}")
        source = load(study)
        if len(result["frontiers"]) != len(source["states"]):
            raise ValueError(f"Incomplete replay in family {family}")

        arm = manifest["arm"]
        counts = arms.setdefault(arm, Counter())
        counts["trajectories"] += 1
        for frontier, saved in zip(result["frontiers"], source["states"], strict=True):
            if frontier["snapshot"] != saved["snapshot"] or frontier["phase"] != saved["phase"]:
                raise ValueError(f"Frontier mismatch in family {family}")
            counts["frontiers"] += 1
            counts["emptyFrontiers"] += frontier["admissible"] == 0
            if frontier["phase"] not in PROPERTY_PHASES:
                continue
            counts["propertyFrontiers"] += 1
            counts["emptyPropertyFrontiers"] += frontier["admissible"] == 0
            counts["unsupportedPropertyOffers"] += frontier["admissible"] - len(frontier["goals"])
            counts["nativeBatchErrors"] += frontier["verificationError"] is not None
            for name in ("recheck", "certificateBatch"):
                if receipt := frontier[name]:
                    totals = work.setdefault(name, Counter())
                    totals.update(calls=1, nanos=receipt["verifierNanos"], preparationNanos=receipt["sourceNanos"],
                                  declarations=receipt["declarations"])
            theorem_names = {f'Genesis.c{entry["declaration"]["id"]}'
                             for entry in saved["context"] if entry["declaration"]["shape"]["form"] == "typedClaim"}
            prior_statements = [entry["declaration"]["shape"]["statement"] for entry in saved["context"]
                                if entry["declaration"]["shape"]["form"] == "typedClaim"]
            for goal in frontier["goals"]:
                statement = goal["statement"]
                reverse = statement | {"goal": {"left": statement["goal"]["right"], "right": statement["goal"]["left"]}}
                duplicate = statement in prior_statements or reverse in prior_statements
                targets.add(goal["fingerprint"])
                counts["goals"] += 1
                counts["goalsWithoutPremises"] += not statement["premises"]
                counts["goalsAlreadyVerifiedInContext"] += duplicate
                counts["eligibleFrozenSlots"] += 0 < goal["legacyActions"] <= 8
                counts["expandedOfferCutoffs"] += goal["expandedOfferCutoff"]
                counts["goalsWithVerifiedTypedContext"] += bool(theorem_names)
                trials = {trial["condition"]: trial for trial in goal["trials"]}
                verified = {name for name, trial in trials.items() if trial["outcome"] == "VERIFIED"}
                for name, trial in trials.items():
                    counts[f"{name}.{trial['outcome']}"] += 1
                    totals = work.setdefault(name, Counter())
                    totals.update(calls=1, work=trial["work"], nanos=trial["elapsedNanos"],
                                  retrievalNanos=trial["retrievalNanos"], expansions=trial["expansions"] or 0)
                counts["verifiedInduction"] += "oracle" in verified and trials["oracle"]["method"] == "typed-structural-induction"
                counts["oracleWithVerifiedTheoremDependency"] += bool(theorem_names.intersection(trials["oracle"]["dependencies"]))
                counts["corpusAblationOpportunity"] += "oracle" in verified and trials["oracle-without-corpus"]["outcome"] == "UNRESOLVED"
                counts["symbolicBudgetOpportunity"] += "oracle" in verified and trials["symbolic"]["outcome"] == "UNRESOLVED"
                counts["primitiveOnlyProof"] += "primitive-breadth-first" in verified and trials["oracle"]["outcome"] == "UNRESOLVED"
                counts["oracleButNoPrimitiveProof"] += "oracle" in verified and trials["primitive-breadth-first"]["outcome"] == "UNRESOLVED"
                for interface in ("legacy", "expanded"):
                    offered = goal[interface + "Actions"]
                    counts[interface + "Actions"] += offered
                    counts[interface + "Coverage"] += offered > 0
                    counts[interface + "Multiple"] += offered > 1
                    counts[interface + "BranchLimitReached"] += offered > 8
                    branches = [b for b in goal["branches"] if b["interfaceName"] == interface]
                    successful = [b for b in branches if b["trial"]["outcome"] == "VERIFIED"]
                    unresolved = [b for b in branches if b["trial"]["outcome"] == "UNRESOLVED"]
                    counts[interface + "VerifiedFirstAction"] += bool(successful)
                    counts[interface + "VerifiedFirstActionForNewTarget"] += bool(successful) and not duplicate
                    counts[interface + "VerifiedBranches"] += len(successful)
                    counts[interface + "UnresolvedBranches"] += len(unresolved)
                    counts[interface + "UnknownBranches"] += len(branches) - len(successful) - len(unresolved)
                    counts[interface + "ApplicableLemma"] += any(b["kind"] == "LEMMA" for b in branches)
                    counts[interface + "OracleProofWithoutAction"] += "oracle" in verified and offered == 0
                    differs = any(success["residual"] != unfinished["residual"]
                                  for success in successful for unfinished in unresolved)
                    if differs and trials["conversion-only"]["outcome"] == "UNRESOLVED":
                        counts[interface + "UsefulCompetition"] += 1
                        competitive[interface].add(goal["fingerprint"])
                        competitive_arms[interface].add(arm)
                    if successful and interface == "expanded":
                        branch = successful[0]
                        examples.append({
                            "family": family, "frontier": frontier["index"], "offer": goal["offer"],
                            "action": branch["kind"], "side": branch["side"], "path": branch["path"],
                            "rule": branch["rule"], "reverse": branch["reverse"], "residual": branch["residual"],
                            "dependencies": branch["trial"]["dependencies"], "root": branch["trial"]["root"],
                            "definitional": "conversion-only" in verified,
                            "alreadyVerifiedInContext": duplicate,
                            "source": f'../replay/diagnostic-{family}/frontier-{frontier["index"]:03}/certificates/Candidate.lean',
                        })
    for counts in arms.values():
        combined.update(counts)
    ticket = gate["minimumForNewTraining"]
    eligible = (len(competitive["expanded"]) >= ticket["distinctGoalFingerprints"]
                and len(competitive_arms["expanded"]) >= ticket["grammarArmsWithUsefulCompetition"])
    examples.sort(key=lambda row: (row["definitional"], row["action"] != "LEMMA"))
    for example in examples[:5]:
        artifact = run / example["source"].removeprefix("../")
        name = example["root"].removeprefix("Genesis.")
        example["statement"] = next(line for line in artifact.read_text().splitlines() if line.startswith(f"theorem {name} "))
    return {
        "scope": "development-diagnostic", "counts": combined, "byArm": arms, "work": work,
        "structuralFingerprints": len(targets),
        "competitionFingerprints": {name: len(keys) for name, keys in competitive.items()},
        "competitionArms": {name: sorted(values) for name, values in competitive_arms.items()},
        "minimumForNewTraining": ticket, "eligibleForSeparateTrainingStudy": eligible,
        "modelInferenceUsed": False, "heldOutFamiliesOpened": [],
        "experimentalCycles": 0, "productionPromotion": False, "examples": examples[:5],
    }


def render(summary, historical):
    counts = summary["counts"]
    history = "".join(f"<tr><td>{escape(name)}</td><td>{row['verified']} / {row['starts']}</td></tr>"
                      for name, row in historical.items())
    comparisons = "".join(f"<tr><td>{escape(label)}</td><td>{counts[key]}</td></tr>" for label, key in [
        ("Discovery goals replayed", "goals"), ("Goals with legacy actions", "legacyCoverage"),
        ("Goals with expanded actions", "expandedCoverage"), ("Expanded action followed by a verified proof", "expandedVerifiedFirstAction"),
        ("Expanded action followed by a verified proof of a target absent from context", "expandedVerifiedFirstActionForNewTarget"),
        ("Non-definitional goals with useful action competition", "expandedUsefulCompetition"),
        ("Production symbolic search verified", "symbolic.VERIFIED"),
        ("Higher-budget oracle verified", "oracle.VERIFIED"),
        ("Primitive breadth-first verified", "primitive-breadth-first.VERIFIED"),
    ])
    examples = "".join(
        f'<li><code>{escape(row["statement"])}</code> '
        f'{escape(row["side"].lower())} {escape(row["action"].lower())}, path {row["path"]}. '
        f'{"Target already present in context. " if row["alreadyVerifiedInContext"] else ""}'
        f'Dependencies <code>{escape(", ".join(row["dependencies"]))}</code>. '
        f'<a href="{escape(row["source"], quote=True)}">Lean certificate</a></li>'
        for row in summary["examples"]
    )
    return f"""<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width">
<title>Genesis v0.6 transfer diagnostics</title>
<style>body{{margin:3rem auto;padding:0 1rem;max-width:52rem;font:1rem/1.5 system-ui;color:#172131}}
h1,h2{{line-height:1.15}}table{{border-collapse:collapse;width:100%;margin-bottom:2rem}}
td,th{{text-align:left;padding:.45rem;border-bottom:1px solid #d6dbe2}}code{{overflow-wrap:anywhere}}
li{{margin-bottom:1rem}}</style>
<main><h1>Genesis v0.6 transfer diagnostics</h1>
<p>Replay of {counts["frontiers"]} autonomous development frontiers.
Research training qualified: {"yes" if summary["eligibleForSeparateTrainingStudy"] else "no"}.
Production promotion: NO-GO.</p>
<h2>Frozen v0.5.5 curriculum results</h2>
<p>Historical locked evaluation. These targets stayed closed to v0.6.</p>
<table><thead><tr><th>Policy</th><th>Lean-verified exercises</th></tr></thead><tbody>{history}</tbody></table>
<h2>Autonomous discovery development replay</h2>
<table><thead><tr><th>Measurement</th><th>Goals</th></tr></thead><tbody>{comparisons}</tbody></table>
<p>The replay executed no model inference and no learning cycles. The symbolic and breadth-first work counters use different units.</p>
<h2>Independently checked action examples</h2>
<p>These are counterfactual action replays. The oracle attempted to finish each resulting goal.</p>
<ul>{examples}</ul><p><a href="summary.json">Machine-readable results</a></p></main>
</html>"""


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("run", type=Path)
    parser.add_argument("gate", type=Path)
    parser.add_argument("historical_summary", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    summary = summarize(args.run, load(args.gate))
    historical = load(args.historical_summary)["summary"]
    output = args.output or args.run / "report"
    output.mkdir()
    for name, text in [("observatory.html", render(summary, historical)),
                       ("summary.json", json.dumps(summary, indent=2, sort_keys=True) + "\n")]:
        pending = output / (name + ".pending")
        pending.write_text(text, encoding="utf-8")
        pending.replace(output / name)


if __name__ == "__main__":
    main()
