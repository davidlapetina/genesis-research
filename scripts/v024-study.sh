#!/usr/bin/env bash
set -euo pipefail

prior=runs/v023-strategies
agent=runs/v021-agent
experience=runs/v022-experience
shasum -c "$agent/build-inputs.sha256" >/dev/null
shasum -c "$prior/build/parent-inputs.sha256" >/dev/null
awk -v prefix="$prior/" '$2 == prefix "build/reproduction-runtime.jar" || $2 == prefix "assessment.json" || $2 ~ /assessment-.*-explicit\/(audit.json|Candidate.lean)$/'     "$prior/evidence.sha256" | shasum -c >/dev/null
upstream="$prior/build/reproduction-runtime.jar:$experience/build/assessment-runtime.jar:$agent/engine.jar:runs/v020-factory/engine.jar:runs/v019-repair-corrected/engine.jar:runs/v018-theory/engine.jar:runs/v017-construction/build/core.jar:runs/v016-amplification/build/core.jar:runs/v015-multiverse/resumable-core.jar"
if [[ $1 == build ]]; then
  classes=$(mktemp -d target/v024-XXXXXX)
  javac --release 21 -cp "$upstream" -d "$classes" src/main/java/genesis/*024.java
  jar --create --file "$classes/engine.jar" -C "$classes" genesis
  mv "$classes/engine.jar" target/v024-engine.jar
  exit
fi
exec java -Xmx2200m -cp "target/v024-engine.jar:$upstream" genesis.LandmarkStudy024 "$@"
