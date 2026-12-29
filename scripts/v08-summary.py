#!/usr/bin/env python3
"""Authenticate completed trial receipts and summarize pre-registered development outcomes."""
from collections import Counter, defaultdict
from pathlib import Path
import hashlib
import json
import sys

root = Path(sys.argv[1]).resolve()

def read(path):
    return json.loads(path.read_text())

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def verified(item):
    return item and item["status"] == "VERIFIED"

def check(item):
    path = Path(item["certificate"]).resolve()
    assert root in path.parents and sha(path) == item["audit"]["sourceSha256"]
    decision = item["audit"]["decision"]
    assert item["status"] == decision["status"]
    if decision["status"] == "VERIFIED":
        assert not decision["axioms"] and not decision["forbidden"]

def walk(value, key):
    if isinstance(value, dict):
        if key in value:
            yield value[key]
        for child in value.values():
            yield from walk(child, key)
    elif isinstance(value, list):
        for child in value:
            yield from walk(child, key)

def depth(admissions):
    names = {f"Genesis.c{item['declaration']['id']}":item["declaration"]["shape"] for item in admissions}
    result = {}
    for item in admissions:
        name = f"Genesis.c{item['declaration']['id']}"
        if item["declaration"]["shape"]["form"] not in {"typedClaim","constructiveTheorem"}:
            continue
        form = names[name]["form"]
        theorem_dependencies = [d for d in item["audit"]["dependencies"] if d in result]
        if form == "constructiveTheorem":
            refs = theorem_refs(names[name]["certificate"])
            theorem_dependencies = [d for d in theorem_dependencies if d in refs]
        # The registered combined wrapper is retained as a result but excluded from substantive depth.
        prop = names[name].get("proposition",{})
        if prop.get("logical") == "conjunction" and prop["left"]["logical"] == "universal":
            continue
        result[name] = max((result[d]+1 for d in theorem_dependencies),default=0)
    return max(result.values(),default=0)

def theorem_refs(p):
    refs = {f"Genesis.c{p['first']}"} if p["rule"] == "VERIFIED" else set()
    for c in p["children"]:
        refs.update(theorem_refs(c))
    return refs

seal=read(root/"prepared/seal.json")
worlds={}
for seed, fingerprint in seal["worlds"].items():
    path=root/"prepared"/seed/"world.json"
    assert sha(path)==fingerprint
    worlds[seed]=read(path)
    assert worlds[seed]["family"]["role"]!="reserved" or not list((root/"trajectories").glob(seed+"-*"))
assert seal["engine"]==sha(root/"genesis.jar")
stats=defaultdict(Counter)
rows=[]
procedure=[]
replays=[]
labels={}
witness_profile=Counter()
stream_keys={}
witness_worlds=set()
conditional_worlds=set()
theorems=set()
for path in sorted((root/"trajectories").glob("*/trajectory.json")):
    trajectory=read(path)
    arm,mode=trajectory["arm"],trajectory["mode"]
    family = trajectory["family"]
    group=stats[f"{mode}-{arm}"]
    local=Counter()
    keys=[t["key"] for e in trajectory["epochs"] for t in e["turns"] if t["lane"]=="common"]
    marker=(mode,family)
    assert marker not in stream_keys or stream_keys[marker]==keys
    stream_keys[marker]=keys
    for epoch in trajectory["epochs"]:
        version=epoch["epoch"]
        local["recoverNanos"]+=epoch["recoveryNanos"]
        local["extractionNanos"]+=epoch["extractionNanos"]
        local["maxActivePatterns"]=max(local["maxActivePatterns"],len(epoch["procedures"]))
        if epoch["concept"]:
            local["observationWork"]+=epoch["concept"]["observationWork"]
        if epoch["conceptAudit"]:
            audit=epoch["conceptAudit"]
            local["conceptVerified"]+=audit["decision"]["status"]=="VERIFIED"
            local["conceptNativeMillis"]+=audit["elapsedMillis"]
            source = path.parent / f"epoch-{version}" / f"c{880000+20*version}" / "Candidate.lean"
            assert sha(source) == audit["sourceSha256"]
        for turn in epoch["turns"]:
            trial,lane = turn["trial"],turn["lane"]
            local[lane+"Offers"]+=1
            local[trial["status"]]+=1
            local["work"]+=trial["work"]
            local["nativeNanos"]+=trial["nativeNanos"]
            local["searchNanos"]+=trial["searchNanos"]
            local["auxiliaryAttempts"]+=turn["auxiliary"] is not None
            local["auxiliaryVerified"]+=bool(verified(turn["auxiliary"]))
            for auxiliary in (turn["auxiliary"],turn["afterAuxiliary"]):
                if auxiliary:
                    local["work"]+=auxiliary["work"]
                    local["nativeNanos"]+=auxiliary["nativeNanos"]
                    local["searchNanos"]+=auxiliary["searchNanos"]
            local["sampledCounterexample"]+=turn["empirical"] is not None
            for receipt in [trial,turn["withoutProcedure"],turn["auxiliary"],turn["afterAuxiliary"],
                            turn["withholding"]["outcome"] if turn["withholding"] else None]:
                if receipt and receipt["certificate"]:
                    check(receipt)
            if turn["afterAuxiliary"] and verified(turn["afterAuxiliary"]):
                local["auxiliaryRetryVerified"]+=1
            if verified(trial):
                local[lane+"Solved"]+=1
                theorems.add((family,turn["key"]))
            if trial["result"]:
                outcome=trial["result"]
                local["branches"]+=outcome["branches"]
                certificate=outcome["certificate"]
                if arm=="B" and mode=="fixed" and lane=="witness":
                    goal=turn["statement"]["logical"]
                    while goal["logical"]=="universal":
                        goal=goal["body"]
                    body=goal["body"]
                    representatives=[body[side]["equality"]["right"] for side in ("left","right")]
                    tries=outcome["witnesses"]
                    witness_profile["goals"]+=1
                    witness_profile["termsTried"]+=len(tries)
                    witness_profile["exhaustedGoals"]+=outcome["exhausted"]
                    witness_profile["goalsWhereRepresentativeTried"]+=any(t["term"] in representatives for t in tries)
                    witness_profile.update(t["pattern"]["head"] for t in tries)
                if certificate and verified(trial):
                    rules=set(walk(certificate,"rule"))
                    for rule in rules:
                        local["rule_"+rule]+=1
                    if lane=="conditional" and "transitivity" in set(walk(certificate,"proof")):
                        conditional_worlds.add(family)
                    if lane=="witness" and "WITNESS" in rules:
                        witness_worlds.add(family)
                    attempts=outcome["witnesses"]
                    if lane=="witness" and "WITNESS" in rules and {a["branchClosed"] for a in attempts}=={True,False}:
                        labels[(family,turn["key"])]=len(attempts)
                if turn["withoutProcedure"]:
                    alternative=turn["withoutProcedure"]
                    procedure.append({"family":family,"mode":mode,"epoch":version,"key":turn["key"],"lane":lane,
                                      "with":trial["status"],"without":alternative["status"],
                                      "workSaved":alternative["work"]-trial["work"]})
            if turn["withholding"]:
                alt=turn["withholding"]["outcome"]
                replays.append({"family":family,"arm":arm,"mode":mode,"epoch":version,"lane":lane,"key":turn["key"],
                                "removed":turn["withholding"]["removed"],"without":alt["status"],
                                "workSaved":alt["work"]-trial["work"]})
    local["wallNanos"]=trajectory["elapsedNanos"]
    local["dependencyDepth"]=depth(read(path.parent/"corpus.json"))
    group.update(local)
    rows.append({"family":family,"arm":arm,"mode":mode,"counts":local})
assert len(rows)==24
print(json.dumps({"arms":stats,"trajectories":rows,"procedure":procedure,"withholding":replays,
                  "distinctCheckedTargets":len(theorems),
                  "distinctWitnessChoiceUpperBound":len(labels),"witnessWorlds":sorted(witness_worlds),
                  "fixedConstructiveWitnessProfile":witness_profile,
                  "conditionalWorlds":sorted(conditional_worlds)},indent=2,sort_keys=True))
