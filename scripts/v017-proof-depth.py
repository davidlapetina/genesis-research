#!/usr/bin/env python3
"""Measure certificate and typed equality proof heights for the complete admitted corpus."""
from collections import Counter
import gzip
from hashlib import sha256
import json
from pathlib import Path
import sys


def equality_height(node):
    if not node:
        return 0
    children = [node.get(k) for k in ("first","second","inner")]
    children += node.get("premises",[])
    children += [v.get("proof") for v in node.get("branches",[])]
    return 1 + max(map(equality_height,children),default=0)


def height(cert):
    if not cert:
        return 0
    return 1 + max([equality_height(cert.get("equality")), *map(height,cert.get("children",[]))])


root=Path(sys.argv[1])
data=json.loads((root/"dataset.json").read_text())
buckets=Counter()
roots=0
for shard in data["shards"]:
    raw=gzip.decompress(Path(shard["rows"]).read_bytes())
    if sha256(raw).hexdigest()!=shard["digest"]:
        raise ValueError(f"Unchanged row digest required: {shard['rows']}")
    omitted=set(shard["omitted"])
    for i, row in enumerate(json.loads(raw)):
        if i not in omitted:
            buckets[height(row["certificate"])]+=1
            roots+=1
if roots!=data["roots"]:
    raise ValueError("Incomplete depth census")
print(json.dumps(dict(roots=roots,depths=buckets,exactArchiveSha=sha256((root/"dataset.json").read_bytes()).hexdigest()),
                 indent=2,sort_keys=True))
