"""Replay the two included historical proof inputs with the pinned Lean verifier."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
EXAMPLES = ROOT / "examples" / "verified"
DEFAULT = ROOT / ".lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"
PIN = "commit 6caaee842e94"


def main():
    lean = os.environ.get("GENESIS_LEAN", str(DEFAULT))
    version = subprocess.run([lean, "--version"], check=True, capture_output=True, text=True, timeout=10).stdout
    if "version 4.19.0," not in version or PIN not in version:
        raise SystemExit("Expected the pinned Lean 4.19.0 toolchain")
    for item in json.loads((EXAMPLES / "manifest.json").read_text()):
        path = EXAMPLES / item["file"]
        if hashlib.sha256(path.read_bytes()).hexdigest() != item["sha256"]:
            raise SystemExit(f"Proof input hash mismatch: {path.name}")
        process = subprocess.run([lean, "--trust=0", "--json", "-j", "1", path.name],
                                 cwd=EXAMPLES, capture_output=True, text=True, timeout=20)
        if process.returncode or process.stderr.strip():
            print(process.stdout, file=sys.stderr)
            print(process.stderr, file=sys.stderr)
            raise SystemExit(f"Native check failed: {path.name}")
        messages = [json.loads(line) for line in process.stdout.splitlines()]
        audits = [json.loads(m["data"].removeprefix("GENESIS_AUDIT ")) for m in messages
                  if isinstance(m.get("data"), str) and m["data"].startswith("GENESIS_AUDIT ")]
        roots = [r for r in audits if r["declaration"] == item["root"]]
        if (len(roots) != 1 or not roots[0]["accepted"] or roots[0]["axioms"] or roots[0]["forbidden"]
                or any(m["severity"] == "error" for m in messages)):
            raise SystemExit(f"Unexpected dependency audit: {path.name}")
        print(f"VERIFIED {path.name} {item['root']}")


if __name__ == "__main__":
    main()
