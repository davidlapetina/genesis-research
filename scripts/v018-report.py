#!/usr/bin/env python3
"""Aggregate the completed theory pilot without changing its prospective commitments."""
import collections
import html
import json
from pathlib import Path
import random
import sys

run = Path(sys.argv[1])
rows = json.loads((run / "outcomes.json").read_text())
arms = ("direct", "matched", "explore", "directed", "withheld")
territories = tuple(dict.fromkeys(r["territory"] for r in rows))
verified = {"PROVED", "REFUTED"}


def count(group):
    status = collections.Counter(r["result"]["status"] for r in group)
    attempts = [a for r in group for a in r["result"]["attempts"]]
    return dict(targets=len(group), proved=status["PROVED"], refuted=status["REFUTED"],
                unresolved=status["UNRESOLVED"], nativeCalls=sum(a["audit"] is not None for a in attempts),
                nativeMillis=sum(a["audit"]["elapsedMillis"] for a in attempts if a["audit"] is not None),
                wallMillis=sum(r["result"]["wallMillis"] for r in group),
                nativeOutcomes=collections.Counter(a["status"] for a in attempts if a["audit"] is not None),
                helperProofs=sum(a["role"] == "helper" and a["status"] == "VERIFIED" for a in attempts))


def identity(row):
    return row["territory"], row["seed"], row["slot"]


def result_type(row):
    return row["result"]["status"]

def canonical_probe(row):
    goal = row["result"]["goal"]
    territory = row["territory"]
    if territory == "logic" and goal["witness"] is None:
        territory = "arithmetic"
    def equation_key(eq):
        return tuple(sorted(json.dumps(eq[k],sort_keys=True) for k in ("left","right")))
    return (territory,tuple(goal["binders"]),goal["witness"],
            tuple(equation_key(p) for p in goal["premises"]),equation_key(goal["conclusion"]))


def compare(control, treatment):
    other = {identity(r): r for r in control}
    assert set(other) == {identity(r) for r in treatment}
    pairs = collections.defaultdict(list)
    gains, losses = [], []
    for row in treatment:
        key = identity(row)
        delta = int(result_type(row) == "PROVED") - int(result_type(other[key]) == "PROVED")
        pairs[key[:2]].append(delta)
        if delta:
            (gains if delta > 0 else losses).append(key)
    rng = random.Random(180113)
    blocks = [(sum(values), len(values)) for values in pairs.values()]
    distribution = []
    for _ in range(5000):
        chosen = rng.choices(blocks, k=len(blocks))
        distribution.append(sum(a for a, _ in chosen)/sum(b for _, b in chosen))
    distribution.sort()
    return dict(gains=gains, losses=losses, change=(len(gains)-len(losses))/len(other),
                descriptive95=[distribution[125],distribution[4874]], trajectoryBlocks=len(blocks))


def audited_graph(group):
    graph = []
    facts = {}
    acquisition = {(r["territory"], r["seed"]): [] for r in group}
    for r in rows:
        key = (r["territory"], r["seed"])
        if r["phase"] == "acquisition" and key in acquisition:
            acquisition[key].append(r)
    for r in group:
        world = (r["territory"], r["seed"])
        if world not in facts:
            facts[world] = {}
            for source in acquisition[world]:
                for a in source["result"]["attempts"]:
                    if a["status"] == "VERIFIED" and a["role"] != "skeptic":
                        receipt = source_directory(source, a) / "declaration.json"
                        name = json.loads(receipt.read_text())["name"]
                        facts[world][name] = dict(origin="acquisition",slot=source["slot"],certificate=str(receipt.relative_to(run)))
        for a in r["result"]["attempts"]:
            if a["status"] != "VERIFIED":
                continue
            receipt = source_directory(r,a) / "declaration.json"
            name = json.loads(receipt.read_text())["name"]
            parents = {n: facts[world][n] for n in a["used"]}
            prior = [n for n, value in parents.items() if value["origin"] == "acquisition" or value["slot"] < r["slot"]]
            graph.append(dict(territory=r["territory"],seed=r["seed"],slot=r["slot"],name=name,role=a["role"],
                              prior=prior, dependencies=parents,certificate=str(receipt.relative_to(run)),
                              kind="refutation" if a["role"]=="skeptic" else "theorem"))
            if a["role"] != "skeptic":
                facts[world].setdefault(name,dict(origin=a["role"],slot=r["slot"],certificate=str(receipt.relative_to(run))))
        if result_type(r) == "UNRESOLVED":
            graph.append(dict(territory=r["territory"],seed=r["seed"],slot=r["slot"],role="unresolved",
                              kind="unresolved",goal=r["result"]["goal"],prior=[],dependencies={}))
    return graph


def source_directory(row, attempt):
    phase = "acquisition" if row["phase"] == "acquisition" else row["arm"]
    return run / "trajectories" / row["territory"] / str(row["seed"]) / phase / str(row["slot"]) / attempt["source"]


calibration = {t:count([r for r in rows if r["territory"] == t and r["seed"] == 180113 and r["phase"] == "challenge"]) for t in territories}
groups = {a:[r for r in rows if r["seed"] != 180113 and r["phase"] == "challenge" and r["arm"] == a] for a in arms}
graph = audited_graph(groups["directed"])
used = [n for n in graph if n["role"] in ("proof","retry") and n["prior"]]
facts = len({n["name"] for n in graph if n["role"] == "helper"})
deduplicated = {}
for arm, group in groups.items():
    deduplicated[arm] = list({canonical_probe(r):r for r in reversed(group)}.values())
paired_keys = {identity(r) for r in deduplicated["directed"]}
independent_gains = [key for key in compare(groups["withheld"],groups["directed"])["gains"] if key in paired_keys]
summary = dict(calibration=calibration, arms={a:count(group) for a,group in groups.items()},
               acquisition=count([r for r in rows if r["phase"] == "acquisition" and r["seed"] != 180113]),
               byTerritory={t:{a:count([r for r in group if r["territory"] == t]) for a,group in groups.items()} for t in territories},
               paired={a:compare(groups[a],groups["directed"]) for a in ("direct","matched","explore","withheld")},
               crossChallengeProofs=len(used), multiplePriorProofs=sum(len(n["prior"])>=2 for n in used),
               directedDistinctHelperIds=facts, sourceHistory="endogenous only", trainingAuthorized=False,
               collapsedArms={a:count(group) for a,group in deduplicated.items()}, collapsedWithholdingGains=independent_gains,
               collapsedPaired=compare(deduplicated["withheld"],deduplicated["directed"]))
(run / "knowledge-graph.json").write_text(json.dumps(graph,indent=2)+"\n")
(run / "analysis.json").write_text(json.dumps(summary,indent=2)+"\n")

experiences = []
for row in deduplicated["directed"]:
    result = row["result"]
    attempts = result["attempts"]
    labels = []
    if attempts[0]["status"] == "SEARCH_EXHAUSTED":
        labels.append("direct certificate search exhausted")
    if result["status"] == "REFUTED":
        labels.append("independently verified refutation")
    if any(a["role"] == "helper" and a["status"] == "VERIFIED" for a in attempts):
        labels.append("independently proved auxiliary proposition")
    if any(a["role"] == "retry" and a["status"] == "VERIFIED" for a in attempts):
        labels.append("verified repair after search failure")
    if any(n["role"] in ("proof","retry") and n["prior"] and (n["territory"],n["seed"],n["slot"]) == identity(row) for n in graph):
        labels.append("verified proof with cross-challenge dependencies")
    if labels:
        experiences.append(dict(territory=row["territory"],seed=row["seed"],slot=row["slot"],
                                labels=labels,result=result))
(run / "experience-audit.json").write_text(json.dumps(dict(trainingEligible=False,
    reason="Pilot targets served in the reported comparison and require an independent prospective acquisition corpus.",
    trajectories=experiences),indent=2)+"\n")

escape = html.escape
paths = "".join(f'<option>{escape(t)}</option>' for t in territories)
table = []
for t in territories:
    for arm, metrics in summary["byTerritory"][t].items():
        table.append(f'<tr data-territory="{escape(t)}"><th scope="row">{escape(t)}</th><td>{escape(arm)}</td>'
                     f'<td>{metrics["proved"]}/{metrics["targets"]}</td><td>{metrics["refuted"]}</td>'
                     f'<td>{metrics["unresolved"]}</td><td>{metrics["nativeMillis"] / 1000:.2f}</td></tr>')
edges = []
for edge in used:
    source = escape(edge["certificate"].replace("declaration.json","Candidate.lean"),quote=True)
    links = []
    for name in edge["prior"]:
        parent = escape(edge["dependencies"][name]["certificate"].replace("declaration.json","Candidate.lean"),quote=True)
        links.append(f'<a href="{parent}">{escape(name)}</a>')
    edges.append(f'<li>{escape(edge["territory"])} · sequence {edge["seed"]}, goal {edge["slot"] + 1} · '
                 f'<a href="{source}">Lean proof</a> uses {", ".join(links)}</li>')
edge_list = "".join(edges) or "<li>No proof in this arm used an earlier-goal fact.</li>"
page = f"""<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Genesis Observatory · Autonomous Mathematician</title>
<style>
body{{max-width:70rem;margin:auto;padding:2rem;color:#173235;background:#eff6f2;font:1rem/1.5 system-ui}}
h1{{font-size:clamp(2rem,4vw,3.8rem);letter-spacing:-.04em;line-height:1.04}}
section{{background:white;border:1px solid #becdca;border-radius:.75rem;padding:1.15rem;margin:1rem 0}}
a{{color:#145957}} th,td{{padding:.42rem;text-align:left;border-bottom:1px solid #dbe5e1}} table{{border-collapse:collapse;width:100%}}
.table{{overflow:auto}} li{{padding:.3rem 0}}
</style>
<header><p>Genesis Observatory · v0.18</p><h1>The Autonomous Mathematician</h1>
<p><a href="http://127.0.0.1:8098/">Open the Theory Laboratory</a> · <a href="analysis.json">Recorded metrics</a> ·
<a href="knowledge-graph.json">Evidence graph</a></p></header>
<section><h2>Challenge outcomes</h2><label for="territory">Territory</label> <select id="territory"><option value="">All territories</option>{paths}</select>
<div class="table"><table><thead><tr><th>Territory</th><th>Reasoning arm</th><th>Proved</th><th>Refuted</th><th>Unresolved</th><th>Lean seconds</th></tr></thead>
<tbody>{''.join(table)}</tbody></table></div></section>
<section><h2>Proofs that use earlier discoveries</h2><ol>{edge_list}</ol></section>
<script>
document.getElementById('territory').addEventListener('change',e=>{{
  document.querySelectorAll('tr[data-territory]').forEach(row=>{{row.hidden=!!e.target.value && row.dataset.territory!==e.target.value}});
}});
</script></html>"""
(run / "observatory.html").write_text(page)
print(json.dumps(summary,indent=2))
