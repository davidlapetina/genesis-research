#!/usr/bin/env python3
"""Aggregate completed campaigns without reading either evaluation reserve."""
import html
import json
from collections import Counter
from pathlib import Path
import sys

run = Path(sys.argv[1]).resolve()

def read(path):
    return json.loads((run / path).read_text())

qualification=read("qualification.json")
audited=read("independent-audit/rechecks.json")
negatives=read("independent-audit/counterexamples.json")
controls=read("independent-audit/critic-control/full-controls.json")
root_only=sum(c["rootOnly"]["status"]=="VERIFIED" and c["restoredRoot"] in c["rootOnly"]["dependencies"] for c in controls)
critic=sum(c["episode"]["outcome"]=="VERIFIED" for c in controls)
escape=html.escape
campaigns=[]
sections=[]
all_outcomes=Counter()
for number in (1,2):
    campaign=read(f"campaign-{number}/campaign.json")
    outcomes=Counter(t["result"]["disposition"] for w in campaign["lineages"] for t in w["trials"])
    all_outcomes.update(outcomes)
    campaigns.append(dict(campaign=number,programs=len(campaign["lineages"]),activeMillis=campaign["millis"],
                          sourceAttempts=sum(len(w["attempts"]) for w in campaign["lineages"]),
                          verifiedSource=sum(w["verified"] for w in campaign["lineages"]),
                          inductiveSource=sum(w["inductive"] for w in campaign["lineages"]),
                          composites=sum(map(len,(w["trials"] for w in campaign["lineages"]))),
                          outcomes=outcomes))
    for world in campaign["lineages"]:
        for i, row in enumerate(world["trials"]):
            e=row["result"]
            status=e["disposition"]
            def term(t):
                return t["name"] if not t["args"] else "("+" ".join([t["name"],*(term(a) for a in t["args"])])+")"
            def show(eq):
                return escape(f'{term(eq["left"])} = {term(eq["right"])}')
            def certificate(record,label):
                if not record or record["status"]!="VERIFIED":
                    return ""
                relative=Path(record["source"]).relative_to(run).as_posix()
                return f'<a href="/{escape(relative,quote=True)}">{escape(label)}</a>'
            links=[link for link in (certificate(e["teacher"],"Teacher certificate"),
                                     certificate(e["reduced"],"Reduced-library proof"),
                                     certificate(e["restored"],"Restored certificate")) if link]
            if e["lemmaReceipt"]:
                route=f'/campaign-{number}/{world["world"]["id"]}/composition-{i}/withheld-lemma/Candidate.lean'
                links.append(f'<a href="{route}">Standalone lemma certificate</a>')
            article=[f'<details data-round="{number}" data-status="{status}"><summary>Campaign {number} · {world["world"]["id"]} · '
                     f'{status.replace("_"," ").lower()}</summary>',
                     f'<p><code>{show(row["candidate"]["goal"]["conclusion"])}</code></p>']
            if e["reduced"]:
                article.append(f'<p>Reduced search · {e["reduced"]["status"]} · {e["reduced"]["work"]} work units · '
                               f'{len(e["withheld"])} withheld declarations</p>')
                trace=[x for x in e["reduced"]["branches"] if x["disposition"]=="OPEN"][:5]
                if trace:
                    article.append("<ul>"+"".join(f'<li>Induction depth {b["depth"]} · <code>{show(b["reduced"])}</code></li>' for b in trace)+"</ul>")
            if e["proposedRepair"]:
                article.append(f'<p>Withheld and independently checked <code>{show(e["proposedRepair"]["conclusion"])}</code></p>')
            if links:
                article.append(f'<p>{" · ".join(links)}</p>')
            article.append("</details>")
            sections.append("".join(article))
summary=dict(campaigns=campaigns,outcomes=all_outcomes,qualification=qualification,
             rechecks=len(audited),verifiedRestorations=sum(r["restored"]["status"]=="VERIFIED" for r in audited),
             independentlyRefuted=sum(n["result"]["status"]=="REFUTED" for n in negatives),negativeAudits=len(negatives),
             rootOnlyVerified=root_only,symbolicCriticVerified=critic,controlCases=len(controls),
             neuralTrained=False,assessmentOpened=False)
(run/"analysis.json").write_text(json.dumps(summary,indent=2)+"\n")
table="".join(f'<tr><th scope="row">{c["campaign"]}</th><td>{c["sourceAttempts"]}</td><td>{c["verifiedSource"]}</td>'
              f'<td>{c["inductiveSource"]}</td><td>{c["composites"]}</td><td>{c["outcomes"].get("USEFUL",0)}</td></tr>' for c in campaigns)
options="".join(f'<option value="{k}">{k.replace("_"," ").lower()}</option>' for k in sorted(all_outcomes))
document=f"""<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Genesis Observatory · Mathematical Learning Factory</title>
<style>
body{{max-width:70rem;margin:auto;padding:2rem;color:#153a34;background:#eff6f2;font:1rem/1.5 system-ui}}
h1{{font-size:clamp(2rem,4vw,3.8rem);letter-spacing:-.04em;line-height:1.04}}
section{{margin:1rem 0;background:white;border:1px solid #becdca;border-radius:.65rem;padding:1.2rem}}
a{{color:#145957}} table{{width:100%;border-collapse:collapse}} th,td{{padding:.42rem;text-align:left;border-bottom:1px solid #dbe5e1}}
details{{margin:.6rem 0;padding:.45rem;background:#eef5f1;border-radius:.3rem}} code{{overflow-wrap:anywhere}} .table{{overflow:auto}}
</style>
<header><p>Genesis Observatory · v0.20</p><h1>Mathematical Learning Factory</h1>
<p><a href="/">Research Laboratory</a> · <a href="/analysis.json">Recorded metrics</a></p></header>
<section><h2>Bounded collection</h2><p>{qualification["useful"]} useful verified repairs across {qualification["lineages"]} contributing programs.</p>
<p>Root-only restoration proved {root_only}/{len(controls)} selected goals. The symbolic critic recovered {critic}/{len(controls)} from reduced knowledge.</p>
<div class="table"><table><thead><tr><th>Campaign</th><th>Source attempts</th><th>Verified sources</th><th>Induction sources</th><th>Composites</th><th>Useful repairs</th></tr></thead><tbody>{table}</tbody></table></div></section>
<section><h2>Counterfactual proof episodes</h2><label for="round">Campaign</label> <select id="round"><option value="">All</option><option>1</option><option>2</option></select>
<label for="status">Outcome</label> <select id="status"><option value="">All</option>{options}</select>
{''.join(sections)}</section>
<script>
const r=document.getElementById('round'),s=document.getElementById('status');
function update(){{document.querySelectorAll('details[data-round]').forEach(x=>{{
  x.hidden=!!(r.value&&r.value!==x.dataset.round || s.value&&s.value!==x.dataset.status);
}});}}
r.onchange=update;s.onchange=update;
</script></html>"""
(run/"observatory.html").write_text(document)
print(json.dumps(summary,indent=2))
