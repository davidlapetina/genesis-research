"""Audit and summarize the completed experiment-choice run without opening new experiments."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path


def load(path):
    return json.loads(path.read_text())


def check_native(root):
    entries = []
    for path in sorted(root.rglob("receipt.json")):
        row = load(path)
        source = path.with_name("Candidate.lean")
        digest = hashlib.sha256(source.read_bytes()).hexdigest()
        if "batch" in row:
            assert digest == row["batch"]["sourceSha256"], str(source)
            roots = row["roots"]
            assert all(
                r["status"] == "VERIFIED" and not r["axioms"] and not r["forbidden"]
                for r in roots.values()
            ), str(source)
            status = "VERIFIED"
            nanos = row["batch"]["verifierNanos"]
        else:
            assert digest == row["audit"]["sourceSha256"], str(source)
            result = row["audit"]["decision"]
            status = result["status"]
            roots = {row["name"]: result}
            if status == "VERIFIED":
                assert not result["axioms"] and not result["forbidden"], str(source)
            nanos = row["nativeNanos"]
        entries.append({
            "source": str(source), "digest": digest, "status": status, "rootCount": len(roots),
            "nativeMillis": round(nanos / 1e6, 3),
        })
    return entries


def summarize(run):
    root = run / "run"
    worlds = load(root / "study.json")
    decision = load(root / "decision.json")
    entries = check_native(root)
    assert len(entries) == decision["nativeSubmissions"]
    status_by_source = {e["source"]: e["status"] for e in entries}
    summary = []
    for w in worlds:
        item = {k: v for k, v in w.items() if k not in ("arms", "counterexample", "followup")}
        item["certifiedCounterexample"] = bool(
            w["counterexample"] and status_by_source[w["counterexample"]["source"]] == "VERIFIED"
        )
        item["arms"] = []
        for arm in w["arms"]:
            for cert in arm["certificates"]:
                receipt = cert["receipt"]
                if receipt:
                    assert receipt["audit"]["decision"]["status"] == status_by_source[receipt["source"]]
            obs = arm["observations"]
            utility = arm["utility"]
            if utility and utility["useful"]:
                assert status_by_source[str(Path(utility["source"]) / "Candidate.lean")] == "VERIFIED"
            item["arms"].append({
                "name": arm["name"], "survivors": arm["survivors"],
                "observationsLogged": len(obs), "trueReadoutsLogged": sum(o["actual"] for o in obs),
                "enumerated": arm["enumerated"], "exhausted": arm["exhausted"],
                "assignmentSpace": 2 ** w["width"],
                "evaluationNodes": arm["evaluationNodes"], "predictionNodes": arm["predictionNodes"],
                "observationNodes": arm["observationNodes"], "symbolicOperations": arm["symbolicOperations"],
                "symbolicMillis": round(arm["symbolicNanos"] / 1e6, 3),
                "symbolicResolved": arm["symbolicResolved"], "symbolicEquivalent": arm["symbolicEquivalent"],
                "certificatePlans": [
                    {"method": c["plan"]["method"], "constructionMillis": round(c["plan"]["constructionNanos"] / 1e6, 3),
                     "splitNodes": c["plan"]["splitNodes"], "savings": c["hypothesis"]["savings"],
                     "native": c["receipt"]["audit"]["decision"]["status"] if c["receipt"] else None}
                    for c in arm["certificates"]
                ],
                "utility": utility, "useful": bool(utility and utility["useful"]),
                "runStatus": arm["runStatus"], "wallMillis": round(arm["wallNanos"] / 1e6, 3),
            })
        item["followup"] = [
            {"access": s["access"], "choice": s["choice"], "observed": s["observation"] is not None,
             "totalVisits": s["totalVisits"], "hasCompactCertificate": s["hasCompactCertificate"]}
            for s in w["followup"]
        ]
        summary.append(item)
    return {
        "decision": decision, "worlds": summary, "nativeCounts": Counter(e["status"] for e in entries),
        "auditedRootInstances": sum(e["rootCount"] for e in entries if e["status"] == "VERIFIED"),
        "nativeReceipts": entries,
    }


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    print(json.dumps(summarize(parser.parse_args().run), indent=2))
