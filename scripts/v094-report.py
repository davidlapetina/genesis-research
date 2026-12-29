"""Recompute the sealed v0.9.4 acquisition and matched-learning record."""
from collections import Counter, defaultdict
from pathlib import Path
import json
import random
import runpy
import statistics
import sys

shared = runpy.run_path(str(Path(__file__).with_name("v093-report.py")))
load, sha = shared["load"], shared["sha"]
authenticate, summarize = shared["authenticate"], shared["summarize"]


def sealed(root, filename, digest):
    path = root / filename
    if sha(path) != digest:
        raise ValueError(f"Changed sealed artifact {filename}")
    return load(path)


def verify_trials(rows, expectations):
    expected = {(target["key"], arm, budget): target for target, arm, budget in expectations}
    for row in rows:
        target = row["target"]
        identity = (target["key"], row["arm"], row["budget"])
        if expected.pop(identity, None) != target:
            raise ValueError(f"Unexpected or duplicated trial {identity}")
    if expected:
        raise ValueError("Missing registered trials")


def interval(reference, contender):
    if reference.keys() != contender.keys():
        raise ValueError("Incomplete paired evaluation")
    clusters = defaultdict(list)
    for key, (site, passed) in reference.items():
        clusters[site].append(int(contender[key][1]) - int(passed))
    sites = sorted(clusters)
    rng = random.Random(944821)
    samples = sorted(statistics.mean(v for site in rng.choices(sites, k=len(sites)) for v in clusters[site])
                     for _ in range(10_000))

    def quantile(p):
        point = p * (len(samples) - 1)
        low = int(point)
        return samples[low] + (samples[min(low + 1, len(samples)-1)] - samples[low]) * (point - low)

    lo, hi = quantile(.025), quantile(.975)
    values = [change for site in sites for change in clusters[site]]
    effect = statistics.mean(values)
    return {
        "difference": effect, "interval95": [lo, hi], "criterionMet": effect >= .08 and lo > 0,
        "wins": values.count(1), "losses": values.count(-1),
        "lineages": {s: {"goals": len(clusters[s]), "net": sum(clusters[s])} for s in sites},
    }


def pairs_report(rows):
    by_reason = Counter(row["failure"]["kind"] for row in rows)
    sites = {row["site"] for row in rows}
    states = {(row["key"], row["offset"]) for row in rows}
    if len(states) != len(rows):
        raise ValueError("Duplicated exact pair position")
    signatures = defaultdict(set)
    good, bad = defaultdict(set), defaultdict(set)
    for pair in rows:
        decision = pair["decision"]
        p = decision["probabilities"]
        if set((pair["positive"], pair["negative"])) - p.keys() or abs(sum(p.values()) - 1.0) > 1e-6:
            raise ValueError("Pair escapes exact state decoder mask")
        if pair["failure"]["offset"] != pair["offset"]:
            raise ValueError("Pair is not first locally rejected at the compared position")
        key = tuple(decision["features"])
        signatures[key].add((pair["key"], pair["offset"]))
        good[key].add(pair["positive"])
        bad[key].add(pair["negative"])
    return {
        "pairs": len(rows), "proofs": len({row["key"] for row in rows}), "sites": len(sites),
        "reasons": by_reason, "alreadyExplored": sum(row["seenInSearch"] for row in rows),
        "featureAliasGroups": sum(len(values) > 1 for values in signatures.values()),
        "featureConflictGroups": sum(bool(good[key] & bad[key]) for key in signatures),
    }


def run_report(root):
    registration = load(root / "registration.json")
    if sha(root / "protocol.md") != registration["protocol"] or sha(root / "frozen.weights") != registration["checkpoint"]:
        raise ValueError("Registration does not match the retained protocol or frozen weights")
    cohorts = {role: sealed(root, role + ".json", digest)
               for role, digest in load(root / "cohort-seals.json").items()}
    gate = load(root / "acquisition-gate.json")
    allocation = load(root / "allocation.json")
    frontier = load(root / "frontier.json")
    acquired = sealed(root, "acquired.json", gate["acquiredSeal"])
    sealed(root, "teacher-control.json", gate["teacherSeal"])
    registered_targets = [row["target"]["key"] for row in frontier]
    reserved_targets = [target["key"] for panel in cohorts.values() for target in panel]
    if len(set(registered_targets + reserved_targets)) != len(registered_targets + reserved_targets):
        raise ValueError("Overlapping scoped statement identities")
    proof_sets = defaultdict(Counter)
    footprint = defaultdict(Counter)
    categories = defaultdict(Counter)
    diagnostic = []
    actual = []
    teacher_records = {}
    teacher_cost = Counter()
    fingerprints = load(root / "operation-bases.json")
    draw_accounting = defaultdict(Counter)
    for site in sorted(root.iterdir()):
        proposal = site / "proposal-accounting.json"
        if proposal.is_file():
            for family, metrics in load(proposal).items():
                draw_accounting[site.name.split("-", 1)[0] + "/" + family].update(metrics)
        teacher_root = site / "teacher-only"
        batch = teacher_root / "batch-receipt.json"
        if batch.is_file():
            receipt = load(batch)["batch"]
            teacher_cost[site.name.split("-", 1)[0]] += receipt["verifierNanos"] + receipt["sourceNanos"]
        for teacher in teacher_root.glob("candidate-*.json"):
            detail = load(teacher)
            authenticate(root, detail["receipt"], detail["audit"])
            if detail["audit"]["decision"]["status"] == "VERIFIED":
                teacher_records[detail["target"]["key"]] = detail
            teacher_cost[site.name.split("-", 1)[0]] += detail["audit"]["elapsedMillis"] * 10**6
    raw_programs = defaultdict(set)
    accepted_trace = {}
    for row in frontier:
        target = row["target"]
        key = target["role"] + "/" + target["family"]
        categories[key][row["category"]] += 1
        if len(row["runs"]) == 4:
            diagnostic.extend(row["runs"])
        actual.extend(row["runs"])
        for attempt in row["runs"]:
            totals = footprint[key]
            totals["elapsedNanos"] += attempt["nanos"]
            totals["runs"] += 1
            totals.update(attempt["counters"])
            if attempt["status"] == "VERIFIED" and target["key"] not in accepted_trace:
                accepted_trace[target["key"]] = attempt
    summarize(root, actual)
    diagnostic_stats = defaultdict(Counter)
    for trial in diagnostic:
        stats = diagnostic_stats[trial["budget"]]
        stats["goals"] += 1
        stats["proved"] += trial["status"] == "VERIFIED"
        stats["nanos"] += trial["nanos"]
        stats.update(trial["counters"])
    for row in acquired:
        target = row["target"]
        key = target["key"]
        trial = accepted_trace[key]
        result = load(root / trial["trace"])
        submitted = next(x for x in result["submissions"] if x["status"] == "VERIFIED")
        if submitted["certificate"] != row["receipt"] or "teacher-only" in row["receipt"]:
            raise ValueError("Acquired training detached from generated proof")
        category = row["category"]
        metrics = proof_sets[category]
        metrics["proofs"] += 1
        metrics["positions"] += len(row["lesson"]["positions"])
        metrics["literalTeacherMatches"] += submitted["program"] == teacher_records[key]["program"]
        raw_programs[category].add(tuple(submitted["program"]))
    frontier_pairs = pairs_report(sealed(root, "contrast.json", gate["contrastSeal"]))
    general_pairs = pairs_report(sealed(root, "general-contrast.json", gate["generalSeal"]))
    evaluations = load(root / "evaluation-search/summary.json")
    selected_file = root / "update/selected.json"
    selected = load(selected_file) if selected_file.exists() else None
    arms = ["frozen"] + ([checkpoint["arm"] for checkpoint in selected["checkpoints"]] if selected else [])
    curve_sites = set()
    expected = []
    for role in ("evaluation", "preservation", "unplanted"):
        for target in cohorts[role]:
            cell = (target["site"], target["family"])
            curve = role == "evaluation" and cell not in curve_sites
            curve_sites.add(cell)
            for arm in arms:
                budgets = registration["budgets"] if curve and arm in ("frozen", "frontier", "contrast", "general") else [768]
                expected.extend((target, arm, budget) for budget in budgets)
    verify_trials(evaluations, expected)
    stats, levels, wins = summarize(root, evaluations)
    invalid_by_reason = defaultdict(Counter)
    compared_states = Counter()
    for trial in evaluations:
        if trial["target"]["role"] != "evaluation" or trial["budget"] != 768:
            continue
        arm = trial["arm"]
        compared_states[arm] += trial["counters"]["states"]
        for event in load(root / trial["trace"])["trace"]:
            if event["status"] == "INVALID":
                invalid_by_reason[arm][event["failure"]] += 1
    invalidity = {
        arm: {"byReason": invalid_by_reason[arm], "states": states,
              "perState": sum(invalid_by_reason[arm].values()) / states}
        for arm, states in compared_states.items()
    }
    comparison = {}
    comparisons = {"frontier": ["frozen", "replay", "ordinary", "teacher"],
                   "contrast": ["frontier"], "general": ["ordinary"]}
    for arm, controls in comparisons.items():
        experiment = wins.get(f"evaluation/{arm}/768")
        if experiment:
            comparison[arm] = {c: interval(wins[f"evaluation/{c}/768"], experiment)
                               for c in controls if f"evaluation/{c}/768" in wins}
    fit_costs = {}
    if selected:
        fit_nanos = Counter()
        validations = Counter()
        validation_nanos = 0
        checkpoints = load(root / "update/checkpoints.json")
        for model in checkpoints:
            fit_nanos[model["arm"]] = max(fit_nanos[model["arm"]], model["trainNanos"])
            if sha(root / "update" / model["weights"]) != model["sha256"]:
                raise ValueError("Saved checkpoint changed")
            label = model["weights"].removesuffix(".weights")
            commands = load(root / "update-validation" / label / "summary.json")
            verify_trials(commands, ((target, label, 768) for target in cohorts["validation"]))
            validation_nanos += sum(trial["nanos"] for trial in commands)
            validation, _, _ = summarize(root, commands)
            if validation["validation/" + label + "/768"]["proved"] != model["validationProved"]:
                raise ValueError("Checkpoint selection diverges from native outcomes")
            validations[model["step"]] += model["validationProved"]
        best_step = min(validations, key=lambda step: (-validations[step], step))
        if selected["step"] != best_step or selected["checkpoints"] != [c for c in checkpoints if c["step"] == best_step]:
            raise ValueError("Selected weights differ from the registered validation rule")
        rate_checks = load(root / "rate-calibration/selection.json")
        calibration_nanos = 0
        calibration_training = 0
        for arm in ("low", "high"):
            checkpoint = rate_checks[arm]
            if sha(root / "rate-calibration" / checkpoint["weights"]) != checkpoint["sha256"]:
                raise ValueError("Rate-calibration checkpoint changed")
            score = checkpoint["weights"].removesuffix(".weights")
            commands = load(root / "update-validation" / score / "summary.json")
            verify_trials(commands, ((target, score, 768) for target in cohorts["calibration"]))
            calibration, _, _ = summarize(root, commands)
            if calibration["calibration/" + score + "/768"]["proved"] != checkpoint["validationProved"]:
                raise ValueError("Rate calibration diverges from native outcomes")
            calibration_training += checkpoint["trainNanos"]
            calibration_nanos += sum(trial["nanos"] for trial in commands)
        best_rate = .00070 if rate_checks["high"]["validationProved"] > rate_checks["low"]["validationProved"] else .00035
        if rate_checks["chosenRate"] != best_rate or selected["rate"] != best_rate:
            raise ValueError("Selected learning rate differs from the registered calibration rule")
        fit_costs = {"actualGradientNanos": fit_nanos, "validationSearchNanos": validation_nanos,
                     "rateCalibrationSearchNanos": calibration_nanos, "rateCalibrationGradientNanos": calibration_training}

    # Restrict the ordinary run to exactly the registered higher-budget slice.
    efficiency = {}
    frozen_strong = wins.get("evaluation/frozen/3200", {})
    frozen_ordinary = wins["evaluation/frozen/768"]
    frozen_high_time = sum(row["nanos"] for row in evaluations
                           if row["target"]["role"] == "evaluation" and row["arm"] == "frozen" and row["budget"] == 3200)
    extra = {key for key, (_, passed) in frozen_strong.items() if passed and not frozen_ordinary[key][1]}
    qualified_cost = gate["acquisitionNanos"]
    for arm in ("frontier", "contrast", "general", "ordinary", "replay", "teacher"):
        result = wins.get(f"evaluation/{arm}/768")
        if not result:
            continue
        slice_time = sum(row["nanos"] for row in evaluations if row["target"]["role"] == "evaluation"
                         and row["target"]["key"] in frozen_strong and row["arm"] == arm and row["budget"] == 768)
        covers = all(not success or result[key][1] for key, (_, success) in frozen_strong.items())
        training = next(c["trainNanos"] for c in selected["checkpoints"] if c["arm"] == arm)
        savings = frozen_high_time - slice_time
        crosses = covers and savings > 0 and bool(frozen_strong)
        efficiency[arm] = {
            "slice": len(frozen_strong), "modelOrdinaryInSlice": sum(result[key][1] for key in frozen_strong),
            "frozenHighInSlice": sum(value[1] for value in frozen_strong.values()),
            "recoveredFrozenExtra": sum(result[key][1] for key in extra), "frozenExtra": len(extra),
            "coversFrozenHighProofSet": covers, "modelOrdinaryNanos": slice_time, "frozenHighNanos": frozen_high_time,
            "amortizationTargets": (qualified_cost+training)*len(frozen_strong)/savings if crosses else None,
        }

    return {
        "gate": gate, "allocation": allocation, "qualification": load(root / "qualification.json"),
        "acquisition": {"categories": categories, "work": footprint, "diagnostic": diagnostic_stats,
                        "lessons": proof_sets, "distinctPrograms": {k: len(v) for k, v in raw_programs.items()},
                        "proposals": draw_accounting, "teacherNanos": teacher_cost,
                        "frontierPerMinute": gate["frontier"]["proofs"] * 60e9 / gate["acquisitionNanos"],
                        "operationBases": len(set(fingerprints.values()))},
        "contrast": {"frontier": frontier_pairs, "general": general_pairs},
        "calibration": load(root / "rate-calibration/selection.json") if selected else None,
        "selection": selected, "fitCosts": fit_costs, "evaluation": stats, "invalidity": invalidity, "levels": levels, "comparisons": comparison, "efficiency": efficiency,
    }


if __name__ == "__main__":
    print(json.dumps(run_report(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
