"""Split reported credit into direct and inherited Lean references."""

from collections import Counter
import hashlib
import json
from pathlib import Path
import sys

from measure import PILOT, load, rows

replayed = {r["sha256"]: r for r in rows(Path(sys.argv[1])) if r["scope"] == "corpus-audit"}
report = {}
for root in sorted((PILOT / "cycle-005/observations").glob("family-*-export")):
    corpus = root / "Corpus.lean"
    receipt = replayed[hashlib.sha256(corpus.read_bytes()).hexdigest()]
    assert receipt["ok"], root
    checked = {r["name"]: r for r in receipt["inspected"]}
    events = {r["sequence"]: r for r in rows(root / "experience.jsonl")}
    admissions = {
        event: row for event, row in events.items() if row["decision"] and row["decision"]["outcomes"]["verified"]
    }
    names = {event: "Genesis." + row["decision"]["action"]["id"] for event, row in admissions.items()}
    closure = {r["declaration"]: set(r["dependencies"]) for r in receipt["reports"]}
    retro = load(PILOT / "cycle-005/retrospective.json")["universes"][root.name.removesuffix("-export")]
    credits = [(a["event"], child) for a in retro["admissions"] for child in a["downstream"]
               if events[child]["epoch"] > events[a["event"]]["epoch"]]
    tally = Counter()
    edges = []
    reused = Counter()
    direct_reused = Counter()
    for origin, child in credits:
        before, after = names[origin], names[child]
        assert before in closure[after], (before, after)
        refs = checked[after]
        in_value, in_type = before in refs["valueRefs"], before in refs["typeRefs"]
        mode = "direct_body" if in_value else "direct_type_only" if in_type else "transitive_only"
        theorem = admissions[origin]["decision"]["category"] in {
            "EQUALITY", "EQUALITY_PROOF", "VERIFIED_EQUALITY", "GENERALIZATION",
            "ABSTRACTION_USE", "DERIVED_PROPOSITION",
        } or admissions[origin]["decision"]["action"]["theorem"] is not None
        tally[mode] += 1
        reused[before] += 1
        if theorem:
            tally["theorem_" + mode] += 1
            if in_value:
                direct_reused[before] += 1
        edges.append(dict(origin=before, originEvent=origin, child=after, childEvent=child,
                          mode=mode, theorem=theorem))

    raw = [e["decision"] for e in events.values() if e["decision"]]
    report[root.name] = dict(
        decisions=len(raw), statuses=Counter(d["action"]["status"] for d in raw),
        admissions=Counter(e["decision"]["category"] for e in admissions.values()),
        crossEpoch=len(credits), distinctEdges=len(set(credits)), creditsByKind=tally,
        predecessorFrequency=reused.most_common(), directTheoremPredecessorFrequency=direct_reused.most_common(),
        equality=[dict(event=event, epoch=row["epoch"],
                       method=row["decision"]["action"]["method"], proofSteps=row["decision"]["costs"]["proofSteps"],
                       proofNodes=row["decision"]["outcomes"]["proofNodes"],
                       exprNodes=row["decision"]["outcomes"]["expressionNodes"], **checked[names[event]])
                  for event, row in admissions.items() if row["decision"]["action"]["theorem"] is not None],
        edges=edges
    )
print(json.dumps(report, indent=2))
