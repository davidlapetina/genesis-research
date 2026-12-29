#!/usr/bin/env python3
"""Read immutable v0.16 receipts and compute paired outcomes without opening older reserves."""

from collections import Counter, defaultdict
from hashlib import file_digest
import json
from pathlib import Path
import random
from statistics import median
import sys


def load(path, default=None):
    if not path.is_file():
        return default
    return json.loads(path.read_text())


def sha(path):
    with path.open("rb") as stream:
        return file_digest(stream, "sha256").hexdigest()


def paired(before, after, key, solved, lineage, stratum):
    control = {x[key]: x for x in before}
    treatment = {x[key]: x for x in after}
    if not control or control.keys() != treatment.keys():
        return None
    lineages = defaultdict(lambda: defaultdict(list))
    for k, item in control.items():
        new = treatment[k]
        if lineage(item) != lineage(new) or stratum(item) != stratum(new):
            raise ValueError(f"Unpaired exposure for {k}")
        lineages[stratum(item)][lineage(item)].append(int(solved(new)) - int(solved(item)))
    clusters = [[(sum(values), len(values)) for values in group.values()] for group in lineages.values()]
    sampler = random.Random(160921)
    boot = []
    for _ in range(5000):
        draws = [row for group in clusters for row in sampler.choices(group, k=len(group))]
        boot.append(sum(d[0] for d in draws) / sum(d[1] for d in draws))
    boot.sort()
    differences = [n for group in lineages.values() for site in group.values() for n in site]
    return dict(targets=len(control), lineages=sum(map(len, clusters)), gains=differences.count(1),
                losses=differences.count(-1), difference=sum(differences) / len(differences),
                confidence95=[boot[125], boot[4874]])


def abstraction(run):
    model = load(run / "amplification.json", {})
    trials = model.get("trials", [])
    if not trials:
        return {}
    verify = lambda item: item["outcome"] == "VERIFIED"
    arms = defaultdict(list)
    for row in trials:
        arms[row["arm"]].append(row)
    result = {}
    for arm, cohort in arms.items():
        combined = {}
        for domain in ["all"] + sorted({t["family"] for t in cohort}):
            selected = [r for r in cohort if domain == "all" or r["family"] == domain]
            groups = {r["certificate"]: r["verificationGroupNanos"] for r in selected if r["certificate"]}
            combined[domain] = dict(
                targets=len(selected), verified=sum(map(verify, selected)),
                statuses=Counter(r["outcome"] for r in selected), attributed=sum(bool(t["inferredMapping"]) for t in selected),
                inspections=sum(t["inspections"] for t in selected), expanded=sum(t["expanded"] for t in selected),
                cpuNanos=sum(t["cpuNanos"] for t in selected), searchWallNanos=sum(t["elapsedNanos"] for t in selected),
                nativeGroupWallNanos=sum(groups.values()), medianCpuNanos=median(t["cpuNanos"] for t in selected),
                mechanisms={m: dict(targets=len(ss), verified=sum(map(verify, ss)))
                            for m in sorted({s["mechanism"] for s in selected})
                            if (ss := [s for s in selected if s["mechanism"] == m])})
        result[arm] = combined
    procedures = model["source"]["procedures"]
    depths = {p["id"]: p["generation"] for p in procedures}
    use = Counter()
    for trial in arms["transfer"]:
        for mapping in trial["inferredMapping"]:
            proc = mapping.split(" ", 1)[0]
            use[depths[proc]] += 1
    return dict(arms=result, sourceCounts=Counter(p["generation"] for p in procedures), sourceUse=use,
                sourceAcquisitionWallNanos=model["source"]["wallNanos"],
                localAcquisitionWallNanos={family: v["wallNanos"] for family, v in model["local"].items()},
                transferVsPrimitive=paired(arms["primitive"], arms["transfer"], "id", verify,
                                           lambda t: t["lineage"], lambda t: t["family"]),
                transferVsLocal=paired(arms["local"], arms["transfer"], "id", verify,
                                       lambda t: t["lineage"], lambda t: t["family"]))


def neural(run):
    registry = load(run / "selector/qualification.json", {})
    results = load(run / "selector/assessment.json", {})
    arms = defaultdict(list)
    for item in results.get("results", []):
        arms[item["policy"]].append(item)
    # Secondary replay uses the same already authenticated candidate dockets. It reads no new outcome.
    exhausted = {}
    if arms:
        order = load(run / "selector/evaluate-queries.json", [])
        answers = {(a["key"], a["address"]): a for a in load(run / "selector/evaluate-answers.json", [])}
        assessed = {r["key"] for r in arms["specificity"]}
        succeeded = checks = match = 0
        for task in order:
            if task["key"] not in assessed:
                continue
            choices = sorted(task["candidates"], key=lambda c: (-c["acquiredSupport"], -c["work"], c["address"]))
            used = 0
            for candidate in choices:
                outcome = answers[(task["key"], candidate["address"])]
                checks += 1
                used += outcome["nanos"]
                if used > registry["matchingAndScoringCpuNanos"]:
                    break
                if outcome["status"] == "VERIFIED":
                    succeeded += 1
                    break
            match += used
        exhausted = dict(targets=len(assessed), verified=succeeded, checks=checks, replayedMatchWallNanos=match)
    return dict(qualification=registry, checkpoint=results.get("checkpoint"),
                screened=results.get("screenedGoals"),
                exhaustiveSymbolicReplay=exhausted,
                arms={k: dict(targets=len(rows), verified=sum(r["verified"] for r in rows),
                              attempts=sum(r["checks"] for r in rows),
                              calls=sum(r["neuralCalls"] for r in rows),
                              scoreCpuNanos=sum(r["measuredScoreCpu"] for r in rows),
                              matchWallNanos=sum(r["recordedMatchNanos"] for r in rows))
                      for k, rows in arms.items()},
                contrast=paired(arms["specificity"], arms["neural"], "key", lambda t: t["verified"],
                                lambda t: t["lineage"], lambda t: "selector"))


def fit(run):
    observations = []
    endpoints = {}
    for arm in ("continued", "random"):
        root = run / f"fit-{arm}"
        progress = load(root / "progress.json", [])
        observations.append(dict(arm=arm, progress=progress, status=load(root / "status.json", {"stop": "ACTIVE_OR_PAUSED"})))
        for p in progress:
            if not p["assess"]:
                continue
            for cohort in ["familiar", "composition"]:
                if rows := load(run / f"policy/{arm}-{p['step']}-{cohort}/trials.json", []):
                    endpoints[(arm, p["step"], cohort)] = rows
    result = []
    for (arm, step, cohort), rows in endpoints.items():
        verify = lambda row: row["status"] == "VERIFIED"
        before = endpoints.get(("continued", 0, cohort), [])
        mechanisms = defaultdict(list)
        for goal in rows:
            tokens = set(goal["goal"]["context"])
            key = "witness" if tokens & {"SOME_U", "SOME_T"} else "conditional" if "IMP" in tokens else "other"
            mechanisms[goal["goal"]["environment"] + "/" + key].append(goal)
        traces = [r["trace"] for r in rows if r.get("trace") is not None]
        native = {r["source"]: r["verificationGroupNanos"] for r in rows if r.get("source")}
        result.append(dict(arm=arm, step=step, cohort=cohort, total=len(rows), verified=sum(map(verify, rows)),
                           statuses=Counter(r["status"] for r in rows),
                           diagnostics={m: dict(targets=len(group), verified=sum(map(verify, group)))
                                        for m, group in mechanisms.items()},
                           totalInspections=sum(t["inspections"] for t in traces), totalModelCalls=sum(t["calls"] for t in traces),
                           totalProofSearchNanos=sum(t["nanos"] for t in traces), groupedLeanNanos=sum(native.values()),
                           paired=paired([{**r, "id": r["goal"]["id"]} for r in before],
                                         [{**r, "id": r["goal"]["id"]} for r in rows],
                                         "id", verify, lambda r: r["goal"]["lineage"], lambda r: r["goal"]["environment"])))
    recheck = []
    for step in (0, 10732):
        for panel in ("familiar", "composition"):
            name = f"budget-recheck-{step}-{panel}"
            observed = load(run / f"policy/{name}/trials.json", [])
            original = endpoints.get(("continued", step, panel), [])
            if not observed or not original:
                continue
            old = {r["goal"]["id"]: r["status"] for r in original}
            new = {r["goal"]["id"]: r["status"] for r in observed}
            recheck.append(dict(step=step, panel=panel, statuses=Counter(new.values()),
                                identicalTargetOutcomes=old == new, expansions=sum((r.get("trace") or {}).get("inspections", 0) for r in observed)))
    return dict(arms=observations, endpoints=result, firstQuarterResourceRecheck=recheck)


def write_final_reports(data):
    model = data["model"]
    index = {(r["arm"], r["step"], r["cohort"]): r for r in model["endpoints"]}
    rows = ["\n## Realized complete-corpus campaign\n",
            "| Arm and step | Distinct roots | Proof targets | Elapsed hours | Familiar | Composition |",
            "|---|---:|---:|---:|---:|---:|"]
    dispositions = []
    for arm in model["arms"]:
        for p in arm["progress"]:
            if not p["assess"]:
                continue
            counts = []
            for cohort in ("familiar", "composition"):
                assessment = index.get((arm["arm"], p["step"], cohort))
                if assessment is None or assessment["total"] != 64:
                    raise ValueError(f"Incomplete registered proof assessment at {arm['arm']} {p['step']}")
                counts.append(f"{assessment['verified']}/64")
            rows.append(f"| {arm['arm']} {p['step']:,} | {p['roots']:,} | {p['proofTokens']:,} | "
                        f"{p['elapsedNanos'] / 3.6e12:.2f} | {counts[0]} | {counts[1]} |")
        if arm["progress"]:
            label = arm["status"]["stop"].replace("_", " ").lower()
            dispositions.append(f"The {arm['arm']} training arm finished with status **{label}**.")
    continued = model["arms"][0]
    final = continued["progress"][-1]
    conclusions = []
    for track in ("familiar", "composition"):
        result = index.get(("continued", final["step"], track))
        if result is None:
            continue
        pair = result["paired"]
        low, high = pair["confidence95"]
        conclusions.append(f"The continued {track} endpoint gained {pair['gains']} and lost {pair['losses']} goals relative "
                           f"to the frozen start, a net change of {pair['difference'] * 100:+.2f} points "
                           f"with a descriptive paired lineage interval of {low * 100:+.2f} to {high * 100:+.2f} points.")
    rows.extend(["", *dispositions, "", *conclusions])
    extension = data["extension"]
    scale = ["\n## Realized extension\n",
             f"The extension ended with status **{extension['status'].replace('_', ' ').lower()}**. It committed "
             f"{extension['roots']:,} additional verified roots in {extension['wallNanos'] / 3.6e12:.2f} measured hours, "
             f"or {extension['rootsPerSecond']:.1f} roots per elapsed second.",
             f"The combined admitted corpus contains {data['confirmedCombinedRoots']:,} proof roots."]
    final_composition = index.get(("continued", final["step"], "composition"))
    final_familiar = index.get(("continued", final["step"], "familiar"))
    qualified = final_composition and final_familiar and final_composition["paired"]["difference"] >= .10 and \
        final_composition["paired"]["confidence95"][0] > 0 and final_familiar["paired"]["difference"] >= -.05
    result = ["\n## Foundation-model and collection disposition\n",
              f"The full-pass foundation-model improvement gate {'passed' if qualified else 'did not pass'}.",
              *conclusions,
              f"The scaling archive contains {data['confirmedCombinedRoots']:,} admitted verified proof roots.",
              "No production or reinforcement-learning gate was opened."]
    for filename, tag, body in [("V016_FOUNDATION_MODEL_TRAINING.md", "## Realized complete-corpus campaign", rows),
                                ("V016_MILLION_ROOT_SCALING.md", "## Realized extension", scale),
                                ("V016_SCIENTIFIC_VALIDATION.md", "## Foundation-model and collection disposition", result),
                                ("docs/RESEARCH_LOG.md", "### v0.16 final measurements",
                                 ["\n### v0.16 final measurements\n", *result[1:],
                                  "\n[Complete outcome table](../V016_FOUNDATION_MODEL_TRAINING.md) · "
                                  "[Scientific validation](../V016_SCIENTIFIC_VALIDATION.md)"])]:
        path = Path(filename)
        current = path.read_text().split(tag, 1)[0].rstrip()
        path.write_text(current + "\n" + "\n".join(body) + "\n")


def main():
    run = Path(sys.argv[1])
    dataset = load(run / "dataset.json", {})
    initial = load(run / "scaling/summary.json", {})
    million = load(run / "scaling-million/summary.json", {})
    data = dict(protocolHash=sha(Path("V016_RESEARCH_PROTOCOL.md")),
                historicalReservesOpened=False, datasetRoots=dataset.get("roots"),
                confirmedCombinedRoots=(dataset.get("roots") or 0) + initial.get("roots", 0) + million.get("roots", 0),
                initialScaling=initial, extension=million, scalingGate=load(run / "scaling-qualification.json", {}),
                model=fit(run), abstraction=abstraction(run), neural=neural(run))
    r = load(run / "counterexamples.json", {})
    if r:
        data["counterexamples"] = dict(selected=r["selected"], random=r["random"], originalRefutations=len(r["evaluation"]),
            controls={arm: dict(verified=sum(t["verified"] for t in r["outcomes"] if t["arm"] == arm),
                                nonvacuous=sum(t["nonvacuous"] for t in r["outcomes"] if t["arm"] == arm))
                      for arm in ("selected", "random")})
    data["guardTransport"] = load(run / "guard-transport.json", {})
    data["refactoring"] = load(run / "refactoring.json", {})
    data["millionIndexAudit"] = load(run / "million-index-audit.json", {})
    closed = load(run / "closed-transfer.json", {})
    if closed:
        attempts = [item for world in closed["worlds"] for item in world["outcomes"]]
        data["closedTransfer"] = {
            arm: dict(targets=len(group), verified=sum(t["verified"] for t in group),
                      attributed=sum(bool(t["mappings"]) for t in group), inspections=sum(t["inspections"] for t in group))
            for arm in ("primitive", "transfer") if (group := [t for t in attempts if t["arm"] == arm])}
    if len(sys.argv) > 2 and sys.argv[2] == "--finalize":
        write_final_reports(data)
    print(json.dumps(data, indent=2, sort_keys=True))


if __name__ == "__main__":
    main()
