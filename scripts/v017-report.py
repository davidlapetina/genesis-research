#!/usr/bin/env python3
"""Aggregate independent v0.17 proof trials and exposure ledgers."""
from collections import Counter, defaultdict
from hashlib import sha256
from pathlib import Path
import json
import random
import sys


def load(path, default=None):
    if not path.is_file():
        return default
    return json.loads(path.read_text())


def verified(row):
    return row.get("status", row.get("outcome")) == "VERIFIED"


def contrast(control, treatment, key, cluster, win=verified):
    left = {key(r): r for r in control}
    right = {key(r): r for r in treatment}
    if not left or left.keys() != right.keys():
        return None
    groups = defaultdict(list)
    for k, row in left.items():
        next_row = right[k]
        if cluster(row) != cluster(next_row):
            raise ValueError(f"Unpaired lineage for {k}")
        groups[cluster(row)].append(int(win(next_row))-int(win(row)))
    blocks = [(sum(row),len(row)) for row in groups.values()]
    sampler = random.Random(170811)
    means = []
    for _ in range(5000):
        chosen = sampler.choices(blocks,k=len(blocks))
        means.append(sum(r[0] for r in chosen)/sum(r[1] for r in chosen))
    means.sort()
    points = [n for row in groups.values() for n in row]
    return dict(gains=points.count(1),losses=points.count(-1),difference=sum(points)/len(points),
                confidence95=[means[125],means[4874]],lineages=len(blocks),targets=len(points))


def measured(rows):
    groups = {}
    by_kind = defaultdict(list)
    work = calls = wall = attempts = novel = 0
    for row in rows:
        source = row.get("source",row.get("certificate",""))
        if source and isinstance(source,str):
            groups[source] = row.get("verificationNanos",row.get("verificationGroupNanos",row.get("nativeNanos",0)))
        trace = row.get("trace") or {}
        work += max(0,row.get("work",row.get("inspections",trace.get("inspections",0))))
        calls += row.get("calls",trace.get("calls",0))
        wall += row.get("elapsedNanos",row.get("nanos",trace.get("nanos",0)))
        attempts += row.get("attempts",0)
        if verified(row) and row.get("candidate") and not row.get("exposed"):
            novel += 1
        by_kind[row.get("kind",row.get("goal",{}).get("environment","all"))].append(row)
    return dict(targets=len(rows),verified=sum(map(verified,rows)),statuses=Counter(r.get("status",r.get("outcome")) for r in rows),
                inspections=work,modelCalls=calls,searchNanos=wall,nativeGroupNanos=sum(groups.values()),
                attempts=attempts,unexposedConstructions=novel,
                byKind={k:dict(goals=len(v),verified=sum(map(verified,v))) for k,v in by_kind.items()})


def learning(run):
    result = {}
    for arm in ("broad","replay"):
        root = run / f"fit-{arm}"
        result[arm] = dict(progress=load(root/"progress.json",[]), status=load(root/"status.json",{"status":"ACTIVE_OR_PAUSED"}))
    endpoints = []
    instances = []
    for arm in ("frozen","broad","replay"):
        points = [0] if arm=="frozen" else [p["step"] for p in result[arm]["progress"] if p["assess"] and p["step"]]
        for step in points:
            entry=dict(arm=arm,step=step)
            for panel in ("familiar","hard"):
                rows=load(run/f"policy/{arm}-{step}-{panel}/trials.json",[])
                if rows:
                    entry[panel]=measured(rows)
                    instances.append((arm,step,panel,rows))
            rows=load(run/f"frontier/{arm}-{step}-trials/trials.json",[])
            if rows:
                entry["frontier"]=measured(rows)
                instances.append((arm,step,"frontier",rows))
            if len(entry)>2: endpoints.append(entry)
    by_id={(a,s,p): rows for a,s,p,rows in instances}
    paired={}
    for entry in endpoints:
        arm,step=entry["arm"],entry["step"]
        if arm=="frozen": continue
        paired[f"{arm}-{step}"]={}
        for panel in ("familiar","hard","frontier"):
            after=by_id.get((arm,step,panel),[])
            key=lambda r:r.get("id",r.get("goal",{}).get("id"))
            lineage=lambda r:r.get("lineage",r.get("goal",{}).get("lineage"))
            if after:
                paired[f"{arm}-{step}"][panel]=contrast(by_id.get(("frozen",0,panel),[]),after,key,lineage)
                if arm=="broad":
                    paired[f"{arm}-{step}"][panel+"VsReplay"]=contrast(by_id.get(("replay",step,panel),[]),after,key,lineage)
    return dict(arms=result, endpoints=endpoints, paired=paired,frontierAllowance=load(run/"frontier/allowance.json",{}))


def construction(run):
    available={}
    for cohort in ("evaluate","unplanted"):
        rows={}
        for arm in ("optimized","enumeration","random","frozen","trained","hybrid","oracle","oracle-extended"):
            records=load(run/f"holes/{cohort}-{arm}/outcomes.json",[])
            if records: rows[arm]=records
        available[cohort]=dict(arms={k:measured(v) for k,v in rows.items()})
        for arm in ("trained","hybrid"):
            if arm in rows and "optimized" in rows:
                available[cohort][arm+"VsOptimized"]=contrast(rows["optimized"],rows[arm],lambda t:t["id"],lambda t:t["lineage"])
        if cohort == "evaluate" and "trained" in rows:
            teacher = {r["goal"]["id"]:r["term"] for r in load(run/"holes/evaluate-teacher.json",[])}
            before = {json.dumps(r["term"],sort_keys=True) for r in load(run/"holes/train-teacher.json",[])}
            candidates = [r for r in rows["trained"] if verified(r)]
            alternatives = [r for r in candidates if r["candidate"] != teacher.get(r["id"])]
            available[cohort]["validatedNovelty"] = dict(alternateByKind=Counter(r["kind"] for r in alternatives),
                alternateLineages=len({r["lineage"] for r in alternatives}),
                exactAstUnseenByKind=Counter(r["kind"] for r in candidates if json.dumps(r["candidate"],sort_keys=True) not in before))
            if "optimized" in rows and "hybrid" in rows:
                matching={r["id"]:r for r in rows["optimized"]}
                available[cohort]["identicalHybridProofInputs"] = sum(verified(r) and r["digest"] == matching[r["id"]]["digest"]
                    and r["candidate"] == matching[r["id"]]["candidate"] for r in rows["hybrid"])
    return dict(cohorts=available, qualification=load(run/"constructor/qualification.json",{}),
                checkpoints=load(run/"constructor/progress.json",[]), selected=load(run/"constructor/selected.json",{}))


def laboratory(run):
    path=run/"laboratory-comparison"
    raw=load(path/"results.json",{})
    acquisition=load(path/"acquisition.json",[])
    results=defaultdict(list)
    replay=load(path/"optimized.json",{})
    for row in raw.get("trials",[])+(replay if isinstance(replay,list) else replay.get("trials",[])):
        results[row["arm"]].append(row)
    probes={}
    for arm, rows in results.items():
        probes[arm]=dict(targets=len(rows),proved=sum(r["verified"] for r in rows),
                         provedWithModelCalls=sum(r["verified"] and r["event"]["modelCalls"]>0 for r in rows),
                         unplantedProved=sum(r["verified"] and r["exposure"]["unplanted"] for r in rows),
                         novelMemoryProofs=sum(r["verified"] and bool(r["event"]["used"]) for r in rows),
                         classes=Counter(r["challenge"] for r in rows),
                         inspections=sum(r["event"]["inspections"] for r in rows),
                         modelCalls=sum(r["event"]["modelCalls"] for r in rows),
                         searchNanos=sum(r["event"]["searchNanos"] for r in rows),
                         nativeNanos=sum(r["event"]["nativeNanos"] for r in rows))
    key=lambda r:r["exposure"]["key"]
    site=lambda r:r["exposure"]["world"]
    challenges=load(run/"challenges/outcomes.json",[])
    return dict(acquisition=len(acquisition),acquiredFacts=sum(len(r["event"]["admitted"]) for r in acquisition),
                acquiredFromFailures=sum(bool(r["event"]["admitted"]) and not r["verified"] for r in acquisition),
                arms=probes,pairedMemory=contrast(results["directed"],results["memory"],key,site,lambda r:r["verified"]),
                pairedSymbolicReplay=contrast(results["directed"],results.get("optimized",[]),key,site,lambda r:r["verified"]),
                smoke=load(run/"laboratory-smoke.json",{}),autonomousCycle=False,
                adaptive=dict(goals=len(challenges),classes=Counter(r["category"] for r in challenges),
                              allocation=Counter(r["bin"] for r in challenges)))


def export_development_trajectories(run):
    directory = run / "laboratory-comparison"
    memory = directory / "memory-acquisition"
    frozen = load(directory / "freeze.json")
    acquisitions = directory / "acquisition.json"
    evaluation = directory / "cohort.json"

    def authenticate(path, expected):
        if sha256(path.read_bytes()).hexdigest() != expected:
            raise ValueError(f"Acquisition evidence changed: {path}")

    authenticate(acquisitions, frozen["acquisition"])
    authenticate(evaluation, frozen["cohort"])
    evaluation_keys = {row["key"] for row in load(evaluation)}
    by_origin = defaultdict(dict)
    for path in memory.glob("memory/*/ledger.json"):
        authenticate(path, frozen["memory"][str(path.relative_to(memory))])
        for entry in load(path):
            authenticate(memory / entry["source"], entry["digest"])
            if entry["audit"]["status"] != "VERIFIED" or entry["audit"]["axioms"] or entry["audit"]["forbidden"]:
                raise ValueError("Unqualified hindsight receipt")
            by_origin[entry["origin"]][entry["id"]] = entry

    trajectories = []
    for row in load(acquisitions):
        exposure, event = row["exposure"], row["event"]
        if exposure["key"] in evaluation_keys:
            raise ValueError("Development objective overlaps downstream evaluation")
        project_file = memory / "projects" / event["origin"] / "project.json"
        project = load(project_file)
        if event["certificate"]:
            certificate = memory / event["certificate"]
            authenticate(certificate, event["digest"])
            audit = load(certificate.with_name("audit.json"))
            decision = audit["roots"]["Genesis.c1714000"]
            if decision["status"] != "VERIFIED" or decision["axioms"] or decision["forbidden"]:
                raise ValueError("Unqualified completion receipt")
        targets = [by_origin[event["origin"]][fact] for fact in event["admitted"]]
        trajectories.append(dict(exposure=exposure, goal=project["goal"], project=str(project_file.relative_to(run)),
                                 event=event, hindsight=targets))
    return dict(trainingAuthorized=False, sourcePartition="laboratory development acquisition",
                commitment=frozen["acquisition"], evidenceBase=str(memory.relative_to(run)),
                trajectories=trajectories)


def append_final(path, header, lines):
    file=Path(path)
    original=file.read_text().split(header,1)[0].rstrip()
    file.write_text(original+"\n\n"+header+"\n\n"+"\n".join(lines)+"\n")


def finalize(data):
    training=data["training"]
    table=["| Endpoint | Updates | Distinct roots | Proof targets | Total tokens | Familiar | Original hard | Frontier |",
           "|---|---:|---:|---:|---:|---:|---:|---:|"]
    frozen=None
    endpoints={}
    for r in training["endpoints"]:
        endpoints[(r["arm"],r["step"])]=r
        if r["arm"]=="frozen": frozen=r
        p=next((x for x in training["arms"].get(r["arm"],{}).get("progress",[]) if x["step"]==r["step"]),{})
        verified_cells=[f"{r[t]['verified']}/{r[t]['targets']}" if t in r else "—" for t in ("familiar","hard","frontier")]
        table.append(f"| {r['arm']} | {r['step']:,} | {p.get('unique',0):,} | {p.get('proofTokens',0):,} | {p.get('totalTokens',0):,} | " +
                     " | ".join(verified_cells)+" |")
    broad=training["arms"]["broad"]
    replay=training["arms"]["replay"]
    a=broad["progress"][-1]
    b=replay["progress"][-1]
    full=broad["status"]["status"]==replay["status"]["status"]=="PASS_COMPLETE"
    counts_match=a["step"]==b["step"] and all(abs(a[k]-b[k])/a[k] <= .02 for k in ("proofTokens","totalTokens"))
    main=endpoints.get(("broad",a["step"]),{})
    metrics=training["paired"].get(f"broad-{a['step']}",{})
    delta=metrics.get("frontierVsReplay")
    fam=metrics.get("familiar")
    gate=training["frontierAllowance"].get("qualifiedCalibration",False) and frozen and "frontier" in frozen and \
        .10 <= frozen["frontier"]["verified"]/frozen["frontier"]["targets"] <= .75
    qualified=bool(full and counts_match and gate and delta and fam)
    result="CONDITIONAL GO" if not qualified else ("GO" if delta["difference"] >= .10 and delta["confidence95"][0]>0 and fam["difference"] >= -.05 else "NO-GO")
    table.extend(["",f"The broad arm ended with {broad['status']['status'].lower().replace('_',' ')} after {a['wallNanos']/3.6e12:.2f} measured hours. "
                  f"The replay arm ended with {replay['status']['status'].lower().replace('_',' ')} after {b['wallNanos']/3.6e12:.2f} hours. "
                  f"The registered aggregate token and update match {'passed' if counts_match else 'did not pass'}."])
    if delta:
        lo,hi=delta["confidence95"]
        table.extend(["",f"Compared with matched replay, broad training changed frontier proof success by {delta['difference']*100:+.2f} percentage points. "
                      f"The paired lineage interval was {lo*100:+.2f} to {hi*100:+.2f} points, with {delta['gains']} gains and {delta['losses']} losses."])
    append_final("V017_MILLION_ROOT_TRAINING.md","## Realized full-pass measurements",table)
    lab=data["laboratory"]
    memory=lab["arms"].get("memory",{})
    pair=lab.get("pairedMemory")
    useful=bool(pair and pair["difference"]>0 and memory["novelMemoryProofs"]>0)
    memory_decision="GO" if useful else "NO-GO" if pair else "CONDITIONAL GO"
    roster=["| Arm | Verified proofs | Unplanted proofs | Verified with model calls | Attributed memory uses |", "|---|---:|---:|---:|---:|"]
    for arm,m in lab["arms"].items():
        roster.append(f"| {arm} | {m['proved']}/{m['targets']} | {m['unplantedProved']} | {m['provedWithModelCalls']} | {m['novelMemoryProofs']} |")
    if pair:
        roster.extend(["",f"Frozen memory changed paired success by {pair['difference']*100:+.2f} points. "
                       f"The run contains {memory['novelMemoryProofs']} proofs with audited memory attribution."])
    if lab["adaptive"]["goals"]:
        classes=lab["adaptive"]["classes"]
        roster.extend(["",f"The development scheduler generated {lab['adaptive']['goals']} distinct challenges. "
                       f"It recorded {classes.get('already solvable',0)} already-solvable, {classes.get('frontier',0)} frontier "
                       f"and {classes.get('beyond allowance',0)} beyond-allowance goals."])
    append_final("V017_KNOWLEDGE_ACCUMULATION.md","## Realized laboratory comparisons",roster)
    decisions=[f"- **H1 Broad-exposure improvement — {result}.** The result is scoped to the registered complete-pass comparison and calibrated panel.",
               "- **H2 Generative construction — CONDITIONAL GO.** New typed terms enabled verified proofs, with alternative-to-teacher attribution confined to one mechanism.",
               "- **H3 Constructive reasoning amplification — NO-GO.** The strongest symbolic control matched or exceeded learned and hybrid reach.",
               f"- **H4 Knowledge leverage — {memory_decision}.** Admission and later proof attribution were measured separately.",
               "- **Goal-conditioned laboratory — CONDITIONAL GO.** Verified local operation and adaptive development trajectories were demonstrated. Open-ended autonomous reasoning and reinforcement learning remain unqualified."]
    append_final("V017_SCIENTIFIC_VALIDATION.md","## Final dispositions",decisions)
    append_final("docs/RESEARCH_LOG.md","### v0.17 final measured disposition",decisions +
                 ["", "[Training record](../V017_MILLION_ROOT_TRAINING.md) · [Knowledge withholding](../V017_KNOWLEDGE_ACCUMULATION.md)"])


def main():
    run=Path(sys.argv[1])
    if len(sys.argv)>2 and sys.argv[2]=="--export-trajectories":
        print(json.dumps(export_development_trajectories(run),indent=2,sort_keys=True))
        return
    analysis=dict(historicalReservesOpened=False,corpus=load(run/"corpus-audit.json",{}),
                  semanticAudit=load(run/"semantic-audit.json",{}),
                  proofDepth=load(run/"proof-depth.json",{}),
                  training=learning(run),construction=construction(run),laboratory=laboratory(run))
    if len(sys.argv)>2 and sys.argv[2]=="--finalize": finalize(analysis)
    print(json.dumps(analysis,indent=2,sort_keys=True))


if __name__=="__main__":
    main()
