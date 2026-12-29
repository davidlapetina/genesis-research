"""Syntactic inventory over the frozen replay index. Lean proofs are replayed separately."""

from collections import Counter
import json
from pathlib import Path
import re
import sys

from measure import rows

groups = {}
for item in rows(Path(sys.argv[1])):
    path = Path(item["path"])
    if path.name != "Corpus.lean" or not item["ok"]:
        continue
    stage = path.parts[1]
    if stage.startswith(("java-", "reference-", "smoke-", "universe-", "v01-")):
        stage = "v0.1 and early runs"
    else:
        stage = re.split(r"-(?=[A-Za-z0-9])", stage, maxsplit=1)[0]
    source = path.read_text()
    inventory = groups.setdefault(stage, dict(files=0, declarations=Counter(), proofForms=Counter(),
        statements=set(), theoremBodies=set()))
    inventory["files"] += 1
    matches = list(re.finditer(r"^(?:(?:noncomputable )?(def)|((?:theorem)|(?:lemma))|(inductive))\s+(\w+)\b", source, re.M))
    for index, match in enumerate(matches):
        kind = next(value for value in match.groups()[:-1] if value)
        name = match[4]
        if kind == "inductive" and name == "U":
            continue
        if kind == "lemma":
            kind = "theorem"
        inventory["declarations"][kind] += 1
        if kind != "theorem":
            continue
        end = matches[index + 1].start() if index + 1 < len(matches) else len(source)
        header, body = source[match.end():end].split(":=", 1)
        header = " ".join(header.split())
        inventory["statements"].add(header)
        first = body.split("\n\n", 1)[0].strip()
        inventory["theoremBodies"].add(" ".join(first.split()))
        if first.startswith("(U.rec"):
            form = "recursor"
        elif first.startswith(("t", "fun", "c", "congrArg")):
            form = "applicationOrTransport"
        else:
            form = "other"
        inventory["proofForms"][form] += 1

for inventory in groups.values():
    for field in ("statements", "theoremBodies"):
        inventory[field] = len(inventory[field])
print(json.dumps(groups, indent=2))
