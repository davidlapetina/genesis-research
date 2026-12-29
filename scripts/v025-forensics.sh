#!/usr/bin/env bash
set -euo pipefail

prior=runs/v024-landmarks
shasum -c "$prior/build/parent-inputs.sha256" >/dev/null
shasum -c runs/v021-agent/build-inputs.sha256 >/dev/null
awk -v path="$prior/build/engine.jar" '$2 == path' "$prior/evidence.sha256" | shasum -c >/dev/null
upstream="$prior/build/engine.jar:runs/v023-strategies/build/reproduction-runtime.jar:runs/v022-experience/build/assessment-runtime.jar:runs/v021-agent/engine.jar:runs/v020-factory/engine.jar:runs/v019-repair-corrected/engine.jar:runs/v018-theory/engine.jar:runs/v017-construction/build/core.jar:runs/v016-amplification/build/core.jar:runs/v015-multiverse/resumable-core.jar"
if [[ $1 == build ]]; then
  classes=$(mktemp -d target/v025-XXXXXX)
  javac --release 21 -cp "$upstream" -d "$classes" src/main/java/genesis/LandmarkForensics025.java
  jar --create --file "$classes/engine.jar" -C "$classes" genesis
  mv "$classes/engine.jar" target/v025-forensics.jar
  exit
fi
exec java -Xmx2200m -cp "target/v025-forensics.jar:$upstream" genesis.LandmarkForensics025 "$@"
