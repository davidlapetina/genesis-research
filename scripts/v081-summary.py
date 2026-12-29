#!/usr/bin/env python3
"""Verify diagnostic artifact linkage and summarize the blocked research gates."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys

root=Path(sys.argv[1]).resolve()

def read(path):
    return json.loads(path.read_text())

def checked(attempt):
    if not attempt or not attempt["certificate"]:
        return False
    source=Path(attempt["certificate"]).resolve()
    assert root in source.parents
    assert hashlib.sha256(source.read_bytes()).hexdigest()==attempt["audit"]["sourceSha256"]
    decision=attempt["audit"]["decision"]
    assert attempt["status"]==decision["status"]
    if decision["status"]=="VERIFIED":
        assert not decision["axioms"] and not decision["forbidden"]
        return True
    return False

rows=read(root/"oracle/oracle.json")
residuals=read(root/"residual/residuals.json")
assert len(rows)==14 and len(residuals)==28
assert {r["family"] for r in rows}=={80811,80827,80847}
assert {(r["family"],r["epoch"],i) for r in rows for i in range(len(r["sources"]))}=={
    (r["family"],r["epoch"],r["expression"]) for r in residuals}
attempts=[t for r in rows for t in r["sources"]]
original_attempts=sum(len(row["attempted"]) for row in rows)
assert original_attempts==106 and all(not a["branchClosed"] for row in rows for a in row["attempted"])
assert all(source["menuIndex"]==-1 for source in attempts)
matched=sum(checked(a["matched"]) for a in attempts)
extended=sum(checked(a["extended"]) for a in attempts)
portfolio=sum(checked(a) for a in residuals)
verified={
    (row["family"],row["epoch"])
    for row in rows if any(checked(t["matched"]) or checked(t["extended"]) for t in row["sources"])
} | {(t["family"],t["epoch"]) for t in residuals if checked(t)}
result={
    "scope":"historical v0.8 fixed-B development only",
    "targets":len(rows),
    "originalAttempts":original_attempts,
    "originalWork":sum(row["originalWork"] for row in rows),
    "originalWorkCutoff":sum(row["exhausted"] for row in rows),
    "menuLength":[min(len(r["menu"]) for r in rows),max(len(r["menu"]) for r in rows)],
    "duplicateTermsInMenu":sum(row["duplicates"] for row in rows),
    "omittedReasons":Counter(a["missed"] for a in attempts),
    "sourceDepth":Counter(a["depth"] for a in attempts),
    "oracleCandidates":len(attempts),
    "oracleMatchedWork":sum(a["matched"]["work"] for a in attempts),
    "oracleExtendedWork":sum(a["extended"]["work"] for a in attempts if a["extended"]),
    "nativeSubmissions":sum(bool(a["matched"]["certificate"])+bool(a["extended"] and a["extended"]["certificate"]) for a in attempts)
        +sum(bool(a["certificate"]) for a in residuals),
    "samplesRefutingSource":sum(a["sampledCounterexample"] is not None for a in attempts),
    "oracleMatchedVerified":matched,
    "oracleExtendedVerified":extended,
    "portfolioVerified":portfolio,
    "residualTypedWorkCap":sum(row["typed"]["cutoff"] for row in residuals),
    "residualTypedUnclosedBelowCap":sum(not row["typed"]["cutoff"] and not row["typed"]["found"] for row in residuals),
    "residualPortfolioCutoff":sum(bool(row["fallback"] and row["fallback"]["cutoff"]) for row in residuals),
    "residualPortfolioWork":sum(row["fallback"]["work"] for row in residuals if row["fallback"]),
    "verifiedTargets":len(verified),
    "scientificReadiness":"NO_GO_RESIDUAL_EQUALITY_PROOF_BOTTLENECK",
}
print(json.dumps(result,indent=2,sort_keys=True))
