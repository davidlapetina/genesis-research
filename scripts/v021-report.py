#!/usr/bin/env python3
"""Aggregate the frozen development comparison without opening the scientific reserve."""
from collections import Counter, defaultdict
from pathlib import Path
import html
import json
import random
import sys

run=Path(sys.argv[1]).resolve()

def read(path):
    return json.loads((run/path).read_text())

arms=("random","symbolic","untrained","trained","hybrid")
groups={arm:read(f"assessment/development-{arm}-frozen/trials.json") for arm in arms}
selected=read("model/selected.json")
history=read("model/progress.json")
knowledge=read("knowledge-withholding/results.json")
selfplay=read("self-play/results.json")
wide=read("model-larger/progress.json")
wide_selected=read("model-larger/selected.json")
wide_trials=read("assessment/development-trained-wide-frozen/trials.json")

def metrics(rows):
    results=[r["result"] for r in rows]
    outcomes=Counter(r["status"] for r in results)
    actions=Counter(a["kind"] for r in results for a in r["successfulPath"])
    return dict(targets=len(rows),verified=outcomes["VERIFIED"],outcomes=outcomes,usedActions=actions,
                expansions=sum(r["expansions"] for r in results),admitted=sum(r["admitted"] for r in results),
                work=sum(r["work"] for r in results),modelCalls=sum(r["modelCalls"] for r in results),
                fallback=sum(r["symbolicFallback"] for r in results),wallNanos=sum(r["nanos"] for r in results),
                maxPath=max(map(lambda r:len(r["successfulPath"]),results)),
                verifiedAuxiliaries=sum(a["outcome"]=="VERIFIED_AUXILIARY" for r in results for a in r["decisions"]))

def key(row):
    w=row["world"]
    return w["family"],w["seed"],row["slot"]

def paired(control,treatment):
    a={key(r):r["result"]["status"]=="VERIFIED" for r in groups[control]}
    b={key(r):r["result"]["status"]=="VERIFIED" for r in groups[treatment]}
    assert a.keys()==b.keys()
    gain,loss=[],[]
    blocks=defaultdict(list)
    for k in a:
        d=int(b[k])-int(a[k])
        if d>0: gain.append(k)
        if d<0: loss.append(k)
        blocks[k[:2]].append(d)
    rng=random.Random(216021)
    lineages=[(sum(v),len(v)) for v in blocks.values()]
    samples=[]
    for _ in range(5000):
        draws=rng.choices(lineages,k=len(lineages))
        samples.append(sum(x for x,_ in draws)/sum(y for _,y in draws))
    samples.sort()
    return dict(gains=gain,losses=loss,net=(len(gain)-len(loss))/len(a),lineages=len(blocks),
                descriptive95=[samples[125],samples[4874]])

stats={arm:metrics(rows) for arm,rows in groups.items()}
families=sorted({r["world"]["family"] for r in groups["trained"]})
by_family={f:{a:metrics([r for r in rows if r["world"]["family"]==f]) for a,rows in groups.items()} for f in families}
advance=[k for k in knowledge if k["access"]["status"]=="VERIFIED" and k["withheld"]["status"]!="VERIFIED"]
audited=sum("Genesis.acquiredInduction" in k["access"]["audit"]["decision"]["dependencies"] for k in advance)
summary=dict(data=read("data.json"),model=read("model/identity.json"),selected=selected,arms=stats,
             paired={f"{a}-vs-{b}":paired(b,a) for a,b in
                     (("trained","untrained"),("trained","random"),("hybrid","symbolic"),("hybrid","random"))},
             byFamily=by_family,knowledge=dict(targets=len(knowledge),access=sum(k["access"]["status"]=="VERIFIED" for k in knowledge),
                                              withheld=sum(k["withheld"]["status"]=="VERIFIED" for k in knowledge),gains=len(advance),audited=audited),
             capacity=dict(model=read("model-larger/identity.json"),selected=wide_selected,
                           development=metrics(wide_trials),sameExposure=all(a["labels"]==b["labels"] for a,b in zip(history,wide,strict=True))),
             objectives=read("model/diagnostics.json"),selfPlay=Counter(r["outcome"] for r in selfplay["trials"]),
             scientificReserveOpened=False)
(run/"analysis.json").write_text(json.dumps(summary,indent=2)+"\n")
knowledge_by_key={key(row):row for row in knowledge}
labels=[]
for world in read("corpus.json"):
    for row in world["examples"]:
        observation=knowledge_by_key.get(key(row))
        use=any(f["id"] in row["audit"]["dependencies"] for f in row["available"])
        later=observation is not None and observation["access"]["status"]=="VERIFIED" and observation["withheld"]["status"]!="VERIFIED"
        labels.append(dict(world=row["world"],slot=row["slot"],mechanism=row["mechanism"],
                           mathematicalValidity=row["audit"]["status"],proofCompletion="COMPLETE",
                           cost=dict(symbolicWork=sum(p["work"] for p in row["trace"]),steps=len(row["trace"])),
                           lemmaUsefulness="AUDITED_USE" if use else "UNMEASURED",
                           cumulativeKnowledgeLeverage="PAIRED_ADDITIONAL_CLOSURE" if later else "UNMEASURED",
                           counterfactualNecessity=dict(status="FIXED_ALLOWANCE_WITHHOLDING" if observation else "UNMEASURED",
                               access=observation["access"]["status"] if observation else None,
                               withheld=observation["withheld"]["status"] if observation else None)))
(run/"trajectory-labels.json").write_text(json.dumps(labels,indent=2)+"\n")
escape=html.escape

def term(t):
    return t["name"] if not t["args"] else "("+" ".join([t["name"],*(term(a) for a in t["args"])])+")"

def statement(goal):
    return escape(f'{term(goal["conclusion"]["left"])} = {term(goal["conclusion"]["right"])}')

comparison="".join(f'<tr><th scope="row">{a}</th><td>{m["verified"]}/{m["targets"]}</td><td>{m["expansions"]}</td>'
                   f'<td>{m["modelCalls"]}</td><td>{m["fallback"]}</td><td>{m["wallNanos"]/1e9:.2f}</td></tr>' for a,m in stats.items())
curve="".join(f'<tr><th scope="row">{p["step"]}</th><td>{p["verified"]}/34</td><td>{q["verified"]}/34</td><td>{p["labels"]:,}</td>'
              f'<td>{p["tokenValidation"]["proofLoss"]:.3f}</td></tr>' for p,q in zip(history,wide,strict=True))
details=[]
for arm,rows in groups.items():
    for row in rows:
        result=row["result"]
        w=row["world"]
        link=""
        if result["source"]:
            path=Path(result["source"]).relative_to(run).as_posix()
            link=f' · <a href="/{escape(path,quote=True)}">Lean certificate</a>'
        bullet="".join(f'<li>{escape(action["action"]["kind"])} · {escape(action["outcome"])}</li>' for action in result["decisions"])
        details.append(f'<details data-arm="{arm}" data-family="{w["family"]}"><summary>{w["family"]} · {arm} · '
                       f'{escape(row["mechanism"])} · {result["status"]}</summary>'
                       f'<p><code>{statement(row["target"])}</code>{link}</p><ol>{bullet}</ol></details>')
page=f"""<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Genesis Observatory · Mathematical Agent</title>
<style>
body{{max-width:70rem;margin:auto;padding:2rem;color:#153a34;background:#eff6f2;font:1rem/1.5 system-ui}}
h1{{font-size:clamp(2rem,4vw,3.8rem);letter-spacing:-.04em;line-height:1.04}}
section{{margin:1rem 0;background:white;border:1px solid #becdca;border-radius:.65rem;padding:1.2rem}}
a{{color:#145957}} table{{width:100%;border-collapse:collapse}} th,td{{padding:.42rem;text-align:left;border-bottom:1px solid #dbe5e1}}
details{{margin:.6rem 0;padding:.45rem;background:#eef5f1;border-radius:.3rem}} code{{overflow-wrap:anywhere}} .table{{overflow:auto}}
</style>
<header><p>Genesis Observatory · v0.21</p><h1>The Mathematical Agent</h1>
<p><a href="/">Research Laboratory</a> · <a href="/analysis.json">Recorded metrics</a></p></header>
<section><h2>Supervised training</h2><p>{summary["data"]["trainingRoots"]} Lean-verified fitting roots · {summary["data"]["distinctStateActionSuccessors"]} distinct encoded transitions · selected after {selected["step"]} updates.</p>
<div class="table"><table><thead><tr><th>Updates</th><th>Small validation proofs</th><th>Wider validation proofs</th><th>Emitted labels trained</th><th>Small token loss</th></tr></thead><tbody>{curve}</tbody></table></div></section>
<section><h2>Frozen development comparison</h2><div class="table"><table><thead><tr><th>Arm</th><th>Verified</th><th>Expansions</th><th>Model calls</th><th>Fallback actions</th><th>Seconds</th></tr></thead><tbody>{comparison}</tbody></table></div>
<p>Selected cross-task diagnostic · {summary["knowledge"]["access"]}/{summary["knowledge"]["targets"]} proofs with acquired knowledge · {summary["knowledge"]["withheld"]}/{summary["knowledge"]["targets"]} with it withheld.</p></section>
<section><h2>Proof trajectories</h2>
<label for="family">Family</label> <select id="family"><option value="">All families</option>{''.join(f'<option>{f}</option>' for f in families)}</select>
<label for="arm">Arm</label> <select id="arm"><option value="">All arms</option>{''.join(f'<option>{a}</option>' for a in arms)}</select>
{''.join(details)}</section>
<script>
const family=document.getElementById('family'),arm=document.getElementById('arm');
function filter(){{document.querySelectorAll('details[data-family]').forEach(x=>{{
  x.hidden=!!(family.value&&family.value!==x.dataset.family || arm.value&&arm.value!==x.dataset.arm);
}});}}
family.onchange=filter;arm.onchange=filter;
</script></html>"""
(run/"observatory.html").write_text(page)
print(json.dumps(summary,indent=2))
