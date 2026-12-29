#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 2 || $2 != runs/v027-* ]]; then
  echo 'Usage: bash scripts/v027-calibration.sh {freeze|run} runs/v027-NAME' >&2
  exit 2
fi
root="$2"
upstream='runs/v024-landmarks/build/engine.jar:runs/v023-strategies/build/reproduction-runtime.jar:runs/v022-experience/build/assessment-runtime.jar:runs/v021-agent/engine.jar:runs/v020-factory/engine.jar:runs/v019-repair-corrected/engine.jar:runs/v018-theory/engine.jar:runs/v017-construction/build/core.jar:runs/v016-amplification/build/core.jar:runs/v015-multiverse/resumable-core.jar'
lean="${GENESIS_LEAN:-$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean}"
if [[ $1 == freeze ]]; then
  [[ ! -e $root ]]
  mkdir "$root"
  shasum -c runs/v024-landmarks/build/parent-inputs.sha256 > "$root/parent-attestation.txt"
  awk -v path="runs/v024-landmarks/build/engine.jar" '$2 == path { print; found=1 } END { if (!found) exit 1 }'     runs/v024-landmarks/evidence.sha256 | shasum -c >> "$root/parent-attestation.txt"
  git rev-parse HEAD > "$root/source-revision.txt"
  df -k "$root" > "$root/available-storage.txt"
  "$lean" --version > "$root/lean-version.txt"
  java -version > "$root/java-version.txt" 2>&1
  IFS=: read -r -a jars <<< "$upstream"
  mkdir "$root/classes"
  javac --release 21 -cp "$upstream" -d "$root/classes"     src/main/java/genesis/{CumulativeCalibration027,AgentEnvironment021,LandmarkProof024}.java
  jar --create --file "$root/calibration.jar" -C "$root/classes" genesis
  shasum -a 256 V027_PROSPECTIVE_REGISTRATION.md V027_CALIBRATION_REGISTRATION.md     scripts/v027-calibration.sh lean/{Foundation,StructuralAuditV2}.lean     src/main/java/genesis/{CumulativeCalibration027,AgentEnvironment021,LandmarkProof024}.java     "$root/calibration.jar" "$lean" "${jars[@]}" > "$root/frozen-inputs.sha256"
elif [[ $1 == run ]]; then
  [[ ! -e $root/measurements ]]
  shasum -c "$root/frozen-inputs.sha256" > "$root/freeze-verification.txt"
  protocol=$(awk '$2 == "V027_PROSPECTIVE_REGISTRATION.md" {print $1}' "$root/frozen-inputs.sha256")
  calibration=$(awk '$2 == "V027_CALIBRATION_REGISTRATION.md" {print $1}' "$root/frozen-inputs.sha256")
  GENESIS_LEAN="$lean" /usr/bin/time -lp java -XX:ActiveProcessorCount=2 -Xmx1g     -cp "$root/calibration.jar:$upstream" genesis.CumulativeCalibration027 "$root/measurements"     "$protocol" "$calibration" > "$root/calibration.stdout" 2> "$root/calibration.stderr"
else
  exit 2
fi
