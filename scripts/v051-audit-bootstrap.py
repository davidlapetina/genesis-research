"""Check the frozen historical bootstrap's observed labels against original Lean inputs."""

from collections import Counter
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys

ROOT = Path(sys.argv[1])
LEAN = Path(os.environ.get(
    "GENESIS_LEAN", ".lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"
)).resolve()
ENV = {key: value for key, value in os.environ.items() if not key.startswith(("LEAN_", "LD_", "DYLD_"))}
PREFIX = "GENESIS_AUDIT "


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def read_rows(path):
    return [json.loads(row) for row in path.read_text().splitlines() if row]


def check(job):
    source, trial = job
    assert sha(source) == trial["checkedSource"], source
    result = subprocess.run([str(LEAN), "--trust=0", "--json", "-j", "1", source.name], cwd=source.parent,
                            env=ENV, capture_output=True, text=True, timeout=30, check=True)
    records = [json.loads(line)["data"] for line in result.stdout.splitlines()]
    audits = [json.loads(row.removeprefix(PREFIX)) for row in records if row.startswith(PREFIX)]
    assert not result.stderr and len(audits) == 1, source
    audit = audits[0]
    assert audit["protocol"] == 1 and audit["accepted"] and audit["kind"] == "theorem", source
    assert audit["declaration"] == f'Genesis.t{trial["candidateTheorem"]}', source
    assert not audit["axioms"] and not audit["forbidden"], source
    assert audit["dependencies"] == trial["audit"]["dependencies"], source
    return {"source": str(source), "sha256": trial["checkedSource"], "declaration": audit["declaration"]}


def main():
    if sys.argv[1] == "--lock":
        audit_lock(Path(sys.argv[2]))
        return
    dataset = ROOT / "dataset"
    manifest = json.loads((dataset / "dataset.json").read_text())
    assert sha(dataset / "dataset.json") == "3590420cf6d91256ae5aa2eb1c1c5f4fc33f1bea8446231178a2b2287c4658ef"
    original = {}
    for branch in ROOT.glob("*-lab/state-*/counterfactual.json"):
        row = json.loads(branch.read_text())
        assert row["request"] == json.loads(branch.with_name("frontier.json").read_text()), branch
        original[row["request"]["id"]] = (branch, row)
    statuses = Counter()
    jobs = set()
    observations = []
    for part in ("train", "validation", "test"):
        path = dataset / (part + ".jsonl")
        assert sha(path) == manifest["splits"][part]["sha256"], path
        for row in read_rows(path):
            branch, expected = original[row["request"]["id"]]
            assert row == expected, branch
            observations.append(str(branch))
            for outcome in row["outcomes"]:
                for key in ("primary", "downstream"):
                    trial = outcome[key]
                    if trial is None:
                        continue
                    statuses[trial["status"]] += 1
                    if trial["status"] == "VERIFIED":
                        jobs.add(branch.parent / trial["artifactDirectory"] / "Candidate.lean")
    indexed = {}
    for branch, row in original.values():
        for outcome in row["outcomes"]:
            for key in ("primary", "downstream"):
                trial = outcome[key]
                if trial is not None and trial["status"] == "VERIFIED":
                    indexed[branch.parent / trial["artifactDirectory"] / "Candidate.lean"] = trial
    with ThreadPoolExecutor(max_workers=2) as pool:
        audited = list(pool.map(check, [(source, indexed[source]) for source in sorted(jobs)]))
    print(json.dumps({"observations": observations, "trialStatuses": statuses, "replayedLean": audited}, indent=2))


def audit_lock(path):
    branches = json.loads(path.read_text())["branches"]
    jobs = {}
    for source, digest in branches.items():
        branch = Path(source)
        assert sha(branch) == digest, branch
        row = json.loads(branch.read_text())
        assert row["request"] == json.loads(branch.with_name("frontier.json").read_text()), branch
        for outcome in row["outcomes"]:
            for phase in ("primary", "downstream"):
                trial = outcome[phase]
                if trial is not None and trial["status"] == "VERIFIED":
                    jobs[branch.parent / trial["artifactDirectory"] / "Candidate.lean"] = trial
    with ThreadPoolExecutor(max_workers=2) as pool:
        audited = list(pool.map(check, sorted(jobs.items())))
    print(json.dumps({"lock": str(path), "branches": len(branches), "replayedLean": audited}, indent=2))


if __name__ == "__main__":
    main()
