"""Recheck immutable local artifacts with pinned Lean. Run from repository root."""

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

PILOT = Path("runs/v05-autonomous-pilot")
DECLARATION = re.compile(r"^(?:noncomputable )?(def|theorem|inductive) (\w+)", re.M)
AUDIT = "GENESIS_AUDIT "
INSPECT = "AUDIT_INSPECT "


def digest(data):
    return hashlib.sha256(data).hexdigest()


def diagnostics(stdout, prefix):
    return [
        json.loads(value.removeprefix(prefix))
        for line in stdout.splitlines()
        if (value := json.loads(line).get("data", "")).startswith(prefix)
    ]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--jobs", type=int, default=3)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    lean = Path(os.environ.get(
        "GENESIS_LEAN", ".lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"
    )).resolve()
    env = {k: v for k, v in os.environ.items() if not k.startswith(("LEAN_", "DYLD_", "LD_"))}
    auditor = Path("lean/ConceptAudit.lean").read_text()
    inspector = Path("docs/audit-evidence/Inspect.lean").read_text()

    def invoke(path):
        return subprocess.run(
            [str(lean), "--trust=0", "--json", "-j", "1", path.name],
            cwd=path.parent, env=env, capture_output=True, text=True, timeout=30
        )

    def replay(item):
        path, data, scope, expected = item
        name = digest(data)
        source = data.decode()
        declarations = []
        if scope == "corpus-audit":
            prior = []
            for kind, label in DECLARATION.findall(source):
                if label == "U":
                    continue
                target = "Genesis." + label
                kind = "definition" if kind == "def" else kind
                declarations.append(f'#genesis_audit 1 {target} expect "{kind}" [{", ".join(prior)}]')
                declarations.append(f"#inspect_genesis {target}")
                prior.append(target)
            assert prior and source.startswith("import Init\n"), path
            source = auditor + "\n" + inspector + "\n" + source.removeprefix("import Init\n")
            source += "\n" + "\n".join(declarations) + "\n"
        with tempfile.TemporaryDirectory(prefix="genesis-recheck-") as work:
            copied = Path(work) / "AuditInput.lean"
            copied.write_text(source)
            result = invoke(copied)
        reports = diagnostics(result.stdout, "OBSERVATORY_AUDIT " if scope == "external-witness" else AUDIT)
        inspected = diagnostics(result.stdout, INSPECT)
        ok = result.returncode == 0 and not result.stderr
        if scope == "corpus-audit":
            ok = ok and len(reports) == len(inspected) == len(declarations) // 2
            ok = ok and all(r["accepted"] and not r["axioms"] and not r["forbidden"] for r in reports)
            ok = ok and all(not r["unsafe"] and not r["axioms"] for r in inspected)
        if scope == "external-witness":
            ok = ok and len(reports) == 7 and all(not r["axioms"] and not r["unsafeOrPartial"] for r in reports)
        if expected is not None:
            ok = ok and reports == expected
        if not ok:
            (args.output / (name + ".log")).write_text(result.stdout + result.stderr)
        return dict(path=str(path), sha256=name, scope=scope, ok=ok, returncode=result.returncode,
                    reports=reports if scope != "kernel-only" else [], inspected=inspected)

    jobs = {}
    for path in sorted(Path("runs").rglob("Corpus.lean")):
        data = path.read_bytes()
        scope = "corpus-audit" if PILOT in path.parents else "kernel-only"
        jobs.setdefault((scope, digest(data)), (path, data, scope, None))
    for path in sorted(PILOT.rglob("Corpus.*representation.lean")):
        data = path.read_bytes()
        jobs.setdefault(("kernel-only", digest(data)), (path, data, "kernel-only", None))
    for path in sorted(PILOT.rglob("Candidate.lean")):
        log = path.with_name("lean.jsonl")
        if not log.is_file():
            continue
        try:
            expected = diagnostics(log.read_text(), AUDIT)
        except (ValueError, AttributeError):
            continue
        if expected and all(row["accepted"] for row in expected):
            data = path.read_bytes()
            jobs.setdefault(("recorded-audit", digest(data)), (path, data, "recorded-audit", expected))
    for path in sorted(Path("runs/v05-observatory/final-formal").rglob("*.lean")):
        data = path.read_bytes()
        jobs[("external-witness", digest(data))] = (path, data, "external-witness", None)
    failed = []
    with ThreadPoolExecutor(max_workers=args.jobs) as pool, (args.output / "replay.jsonl").open("w") as out:
        for record in pool.map(replay, jobs.values()):
            print(json.dumps(record), file=out, flush=True)
            if not record["ok"]:
                failed.append(record["path"])
    if failed:
        raise SystemExit("Failed replay inputs: " + ", ".join(failed))


if __name__ == "__main__":
    main()
