#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 2 || $2 != runs/genesis2-experiments-* ]]; then
  echo 'Usage: bash scripts/genesis2-experiments.sh {freeze|fixture|run} runs/genesis2-experiments-NAME' >&2
  exit 2
fi
root="$2"
parent=runs/genesis2-first
upstream="$parent/genesis2.jar:runs/v028-opportunity/qualification.jar:runs/v027-calibration-checked/calibration.jar:runs/v024-landmarks/build/engine.jar:runs/v023-strategies/build/reproduction-runtime.jar:runs/v022-experience/build/assessment-runtime.jar:runs/v021-agent/engine.jar:runs/v020-factory/engine.jar:runs/v019-repair-corrected/engine.jar:runs/v018-theory/engine.jar:runs/v017-construction/build/core.jar:runs/v016-amplification/build/core.jar:runs/v015-multiverse/resumable-core.jar"
lean="${GENESIS_LEAN:-$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean}"
if [[ $1 == freeze ]]; then
  [[ ! -e $root ]]
  mkdir "$root"
  shasum -c "$parent/frozen-inputs.sha256" > "$root/parent-attestation.txt"
  awk -v path="$parent/genesis2.jar" '$2 == path { print; found=1 } END { if (!found) exit 1 }'     "$parent/evidence.sha256" | shasum -c >> "$root/parent-attestation.txt"
  git rev-parse HEAD > "$root/source-revision.txt"
  git branch --show-current > "$root/branch.txt"
  df -k "$root" > "$root/storage.txt"
  "$lean" --version > "$root/lean-version.txt"
  java -version > "$root/java-version.txt" 2>&1
  IFS=: read -r -a jars <<< "$upstream"
  mkdir "$root/classes"
  javac --release 21 -cp "$upstream" -d "$root/classes" src/main/java/genesis/{G2ExperimentTerms,G2ExperimentProof,G2ExperimentStudy}.java
  jar --create --file "$root/experiments.jar" -C "$root/classes" genesis
  shasum -a 256 GENESIS2_EXPERIMENTATION_PROTOCOL.md scripts/genesis2-experiments.sh lean/{Foundation,StructuralAuditV2}.lean     src/main/java/genesis/{G2ExperimentTerms,G2ExperimentProof,G2ExperimentStudy}.java "$root/experiments.jar" "$lean"     "${jars[@]}" > "$root/frozen-inputs.sha256"
elif [[ $1 == run || $1 == fixture ]]; then
  mode=$1
  [[ ! -e $root/$mode ]]
  shasum -c "$root/frozen-inputs.sha256" > "$root/$mode-freeze-verification.txt"
  protocol=$(awk '$2 == "GENESIS2_EXPERIMENTATION_PROTOCOL.md" {print $1}' "$root/frozen-inputs.sha256")
  GENESIS_LEAN="$lean" python3 - "$root" "$upstream" "$protocol" "$mode" <<'PY'
import os
from pathlib import Path
import signal
import subprocess
import sys
import time

root, upstream, protocol, mode = sys.argv[1:]
directory = Path(root)
command = ["/usr/bin/time", "-p", "java", "-XX:ActiveProcessorCount=2", "-Xmx1g",
           "-cp", f"{root}/experiments.jar:{upstream}", "genesis.G2ExperimentStudy", mode, f"{root}/{mode}", protocol]
deadline = time.monotonic() + 300
with (directory / f"{mode}.stdout").open("x") as stdout, (directory / f"{mode}.stderr").open("x") as stderr:
    process = subprocess.Popen(command, stdout=stdout, stderr=stderr, start_new_session=True)
    while process.poll() is None:
        size = sum(p.stat().st_size for p in directory.rglob("*") if p.is_file())
        if size >= 128 * 1024**2 or time.monotonic() >= deadline:
            os.killpg(process.pid, signal.SIGKILL)
            process.wait()
            raise SystemExit("Genesis 2 resource ceiling reached")
        time.sleep(1)
    raise SystemExit(process.returncode)
PY
else
  exit 2
fi
