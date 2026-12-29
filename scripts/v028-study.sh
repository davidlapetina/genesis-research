#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 2 || $2 != runs/v028-* ]]; then
  echo 'Usage: bash scripts/v028-study.sh {freeze|run} runs/v028-NAME' >&2
  exit 2
fi
root="$2"
parent=runs/v027-calibration-checked
upstream="$parent/calibration.jar:runs/v024-landmarks/build/engine.jar:runs/v023-strategies/build/reproduction-runtime.jar:runs/v022-experience/build/assessment-runtime.jar:runs/v021-agent/engine.jar:runs/v020-factory/engine.jar:runs/v019-repair-corrected/engine.jar:runs/v018-theory/engine.jar:runs/v017-construction/build/core.jar:runs/v016-amplification/build/core.jar:runs/v015-multiverse/resumable-core.jar"
lean="${GENESIS_LEAN:-$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean}"
if [[ $1 == freeze ]]; then
  [[ ! -e $root ]]
  mkdir "$root"
  shasum -c "$parent/frozen-inputs.sha256" > "$root/parent-attestation.txt"
  awk -v path="$parent/calibration.jar" '$2 == path { print; found=1 } END { if (!found) exit 1 }'     "$parent/evidence.sha256" | shasum -c >> "$root/parent-attestation.txt"
  git rev-parse HEAD > "$root/source-revision.txt"
  df -k "$root" > "$root/available-storage.txt"
  "$lean" --version > "$root/lean-version.txt"
  java -version > "$root/java-version.txt" 2>&1
  IFS=: read -r -a jars <<< "$upstream"
  mkdir "$root/classes"
  javac --release 21 -cp "$upstream" -d "$root/classes" src/main/java/genesis/OpportunityBench028.java
  jar --create --file "$root/qualification.jar" -C "$root/classes" genesis
  shasum -a 256 V028_RESEARCH_PROTOCOL.md scripts/v028-study.sh lean/{Foundation,StructuralAuditV2}.lean     src/main/java/genesis/OpportunityBench028.java "$root/qualification.jar" "$lean" "${jars[@]}" > "$root/frozen-inputs.sha256"
elif [[ $1 == run ]]; then
  [[ ! -e $root/measurements ]]
  shasum -c "$root/frozen-inputs.sha256" > "$root/freeze-verification.txt"
  protocol=$(awk '$2 == "V028_RESEARCH_PROTOCOL.md" {print $1}' "$root/frozen-inputs.sha256")
  GENESIS_LEAN="$lean" python3 - "$root" "$upstream" "$protocol" <<'PY'
import os
from pathlib import Path
import signal
import subprocess
import sys
import time

root, upstream, protocol = sys.argv[1:]
directory = Path(root)
command = ["/usr/bin/time", "-lp", "java", "-XX:ActiveProcessorCount=2", "-Xmx1g",
           "-cp", f"{root}/qualification.jar:{upstream}", "genesis.OpportunityBench028",
           f"{root}/measurements", protocol]
deadline = time.monotonic() + 1800
with (directory / "study.stdout").open("x") as stdout, (directory / "study.stderr").open("x") as stderr:
    process = subprocess.Popen(command, stdout=stdout, stderr=stderr, start_new_session=True)
    while process.poll() is None:
        size = sum(p.stat().st_size for p in directory.rglob("*") if p.is_file())
        if size >= 1024**3 or time.monotonic() >= deadline:
            os.killpg(process.pid, signal.SIGKILL)
            process.wait()
            raise SystemExit("V028 resource ceiling reached")
        time.sleep(1)
    raise SystemExit(process.returncode)
PY
else
  exit 2
fi
