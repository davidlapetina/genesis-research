#!/usr/bin/env python3
"""Aggregate the proof-repair pilot without reading the evaluation reserve."""
import html
import json
from collections import Counter
from pathlib import Path
import random
import sys

run = Path(sys.argv[1]).resolve()
rows = json.loads((run / "outcomes.json").read_text())
arms = ("direct", "untargeted", "critic-withheld", "persistent")
territories = ("arithmetic", "lists", "trees")
validation = [r for r in rows if r["track"]["partition"] == "validation"]


def group(section, arm=None, territory=None):
    return [r for r in rows if r["track"]["partition"] == section
            and (arm is None or r["arm"] == arm)
            and (territory is None or r["track"]["territory"] == territory)]


def verified(row):
    return int(row["episode"]["outcome"] == "VERIFIED")


def receipts(e):
    return [p for p in (e["first"],e["last"],*(x["proof"] for x in e["interventions"])) if p and p["audit"]]


def metrics(items):
    trials=[r["episode"] for r in items]
    interventions=[x for e in trials for x in e["interventions"]]
    audits=[a for e in trials for a in receipts(e)]
    return dict(targets=len(items),proved=sum(map(verified,items)),
                outcomes=Counter(r["outcome"] for r in trials),work=sum(r["work"] for r in trials),
                wallMillis=sum(r["millis"] for r in trials),
                nativeMillis=sum(a["audit"]["elapsedMillis"] for a in audits),nativeChecks=len(audits),
                maxCertifiedInductionDepth=max((a["depth"] for a in audits if a["status"]=="VERIFIED"),default=0),
                proposals=len(interventions),
                finiteCounters=sum(x["screening"] is not None and x["screening"]["status"]=="FINITE_COUNTEREXAMPLE" for x in interventions),
                admitted=sum(x["proof"] is not None and x["proof"]["status"]=="VERIFIED" for x in interventions),
                repairUsed=sum(bool(r["repairUsed"]) for r in trials),priorUsed=sum(bool(r["priorUsed"]) for r in trials),
                usedRepairLineages=sorted({x["track"]["id"] for x in items if x["episode"]["repairUsed"]}))


def compare(treatment,control):
    a={(r["track"]["id"],r["slot"]):verified(r) for r in validation if r["arm"]==treatment}
    b={(r["track"]["id"],r["slot"]):verified(r) for r in validation if r["arm"]==control}
    assert a.keys()==b.keys()
    keys=sorted(a)
    blocks=sorted({k[0] for k in keys})
    delta={g:sum(a[k]-b[k] for k in keys if k[0]==g) for g in blocks}
    rng=random.Random(196201)
    resamples=sorted(sum(delta[g] for g in rng.choices(blocks,k=len(blocks)))/len(keys) for _ in range(5000))
    return dict(gains=[k for k in keys if a[k]>b[k]],losses=[k for k in keys if a[k]<b[k]],targets=len(keys),
                net=(sum(a.values())-sum(b.values()))/len(keys),descriptive95=[resamples[125],resamples[4874]],lineages=len(blocks))


calibration={t:metrics(group("calibration",territory=t)) for t in territories}
m={a:metrics(group("validation",arm=a)) for a in arms}
comparison={a:compare("persistent",a) for a in arms[:-1]}
crit=compare("critic-withheld","untargeted")
minimum=sum(x["proved"] for x in calibration.values())
calibration_pass=all(x["proved"]>0 for x in calibration.values()) and .20<=minimum/sum(x["targets"] for x in calibration.values())<=.80
h1=crit["net"]>=.10 and m["critic-withheld"]["repairUsed"]>=3 and len(m["critic-withheld"]["usedRepairLineages"])>=2
withholding=comparison["critic-withheld"]
h2=len(withholding["gains"])-len(withholding["losses"])>=3 and len({k[0] for k in withholding["gains"]})>=2
summary=dict(calibration=calibration,calibrationQualified=calibration_pass,acquisition=metrics(group("acquisition")),
             validation=m,byTerritory={t:{a:metrics(group("validation",a,t)) for a in arms} for t in territories},
             paired=comparison,criticVsUntargeted=crit,developmentH1=h1,developmentCoverageGateH2=h2,
             evaluationOpened=False,trainingAuthorized=False)
(run/"analysis.json").write_text(json.dumps(summary,indent=2)+"\n")

escape=html.escape

def text(t):
    return t["name"] if not t["args"] else "("+" ".join([t["name"],*(text(x) for x in t["args"])])+")"


def equation(eq):
    return f'{text(eq["left"])} = {text(eq["right"])}'


def eproof(proof,title):
    if not proof or proof["status"]!="VERIFIED":
        return ""
    proof_path=Path(proof["source"]).relative_to(run)
    return f' <a href="{escape(proof_path.as_posix(),quote=True)}">{escape(title)}</a>'


table=[]
for a in arms:
    item=m[a]
    table.append(f'<tr><th scope="row">{a}</th><td>{item["proved"]}/{item["targets"]}</td>'
                 f'<td>{item["repairUsed"]}</td><td>{item["priorUsed"]}</td><td>{item["work"]:,}</td>'
                 f'<td>{item["nativeMillis"]/1000:.2f}</td></tr>')
details=[]
catalog={}
for r in validation:
    e=r["episode"]
    group_id=(r["track"]["id"],r["arm"])
    library=catalog.setdefault(group_id,{})
    episodes=f'lineages/{group_id[0]}/{group_id[1]}/{r["slot"]}/episode.json'
    facts=[]
    diagnoses=[]
    for i in e["interventions"]:
        proposal=i["proposal"]
        proof=i["proof"]
        state=proof["status"] if proof else i["screening"]["status"] if i["screening"] else "Induction order changed"
        candidate=f'<code>{escape(equation(proposal["candidate"]["conclusion"]))}</code>' if proposal["candidate"] else ""
        diagnoses.append(f'<li><strong>{escape(proposal["diagnosis"].replace("_"," ").lower())}</strong>'
                         f' · {escape(proposal["intervention"])} · {escape(state)} {candidate}'
                         f'{eproof(proof,"Lean repair")}</li>')
        if proof and proof["fact"]:
            library.setdefault(proof["fact"]["id"],proof)
    for dependency in e["priorUsed"]+e["repairUsed"]:
        facts.append(f'<li>{escape(dependency)}{eproof(library.get(dependency),"Lean dependency")}</li>')
    proof=e["last"] or e["first"]
    if proof["fact"]:
        library.setdefault(proof["fact"]["id"],proof)
    branches=[]
    for b in e["first"]["branches"][:12]:
        branches.append(f'<li style="margin-left:{b["depth"]}rem">Branch {b["id"]} · {escape(b["constructor"] or "root")}'
                        f' · {escape(b["disposition"])}<br><code>{escape(equation(b["reduced"]))}</code></li>')
    branch_display="".join(branches)
    diagnosis_display="".join(diagnoses)
    fact_display="".join(facts)
    territory=escape(r["track"]["territory"])
    arm=escape(r["arm"])
    details.append(f'<details data-territory="{territory}" data-arm="{arm}"><summary>{territory} · {arm} · '
                   f'goal {r["slot"]+1} · {escape(e["outcome"])}</summary><p><code>{escape(equation(e["goal"]["conclusion"]))}</code>'
                   f'{eproof(proof,"Verified goal")}</p>'
                   + (f"<h3>Initial proof states</h3><ol>{branch_display}</ol>" if branch_display else "")
                   + (f"<h3>Repairs</h3><ol>{diagnosis_display}</ol>" if diagnosis_display else "")
                   + (f"<h3>Audited dependencies</h3><ul>{fact_display}</ul>" if fact_display else "")
                   + f'<p><a href="{episodes}">Complete episode record</a></p></details>')
page=f"""<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Genesis Observatory · Proof Repair</title>
<style>
body{{max-width:70rem;margin:auto;padding:2rem;color:#153533;background:#eff6f2;font:1rem/1.5 system-ui}}
h1{{font-size:clamp(2rem,4vw,3.8rem);line-height:1.04;letter-spacing:-.04em}}
section{{margin:1rem 0;background:white;border:1px solid #becdca;border-radius:.65rem;padding:1.2rem}}
a{{color:#145957}} table{{width:100%;border-collapse:collapse}} th,td{{padding:.42rem;text-align:left;border-bottom:1px solid #dbe5e1}}
details{{margin:.6rem 0;padding:.45rem;background:#eef5f1;border-radius:.3rem}} code{{overflow-wrap:anywhere}} .table{{overflow:auto}}
</style>
<header><p>Genesis Observatory · v0.19</p><h1>Learning from mathematical failure</h1>
<p><a href="http://127.0.0.1:8098/">Open the Theory Laboratory</a> · <a href="analysis.json">Recorded metrics</a></p></header>
<section><h2>Validation comparison</h2><div class="table"><table><thead><tr><th>Arm</th><th>Verified</th><th>Used repair</th><th>Used prior fact</th><th>Search work</th><th>Lean seconds</th></tr></thead>
<tbody>{''.join(table)}</tbody></table></div></section>
<section><h2>Proof and repair episodes</h2>
<label for="territory">Territory</label> <select id="territory"><option value="">All territories</option>{''.join(f'<option>{t}</option>' for t in territories)}</select>
<label for="arm">Arm</label> <select id="arm"><option value="">All arms</option>{''.join(f'<option>{a}</option>' for a in arms)}</select>
{''.join(details)}</section>
<script>
const territory=document.getElementById('territory'), arm=document.getElementById('arm');
function filter(){{document.querySelectorAll('details[data-territory]').forEach(x=>{{
  x.hidden=!!(territory.value && x.dataset.territory!==territory.value || arm.value && x.dataset.arm!==arm.value);
}});}}
territory.onchange=filter; arm.onchange=filter;
</script></html>"""
(run/"observatory.html").write_text(page)
print(json.dumps(summary,indent=2))
