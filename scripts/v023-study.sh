#!/usr/bin/env bash
set -euo pipefail

prior=runs/v021-agent
experience=runs/v022-experience
runtime=runs/v015-multiverse/final-learner.jar
[[ $(shasum -a 256 V023_RESEARCH_PROTOCOL.md | cut -d' ' -f1) == 068b65f602bdc601d094d29211565f5b17a1da47a13461e454eeeddc388b7b21 ]]
shasum -c "$prior/build-inputs.sha256" >/dev/null
awk -v path="$experience/build/assessment-runtime.jar" '$2 == path' "$experience/evidence.sha256" | shasum -c >/dev/null
awk -v path="$prior/engine.jar" '$2 == path' "$prior/evidence.sha256" | shasum -c >/dev/null
upstream="$runtime:$experience/build/assessment-runtime.jar:$prior/engine.jar:runs/v020-factory/engine.jar:runs/v019-repair-corrected/engine.jar:runs/v018-theory/engine.jar:runs/v017-construction/build/core.jar:runs/v016-amplification/build/core.jar:runs/v015-multiverse/resumable-core.jar"
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
if [[ $1 == build ]]; then
  classes=$(mktemp -d target/v023-XXXXXX)
  javac --release 21 -cp "$upstream" -d "$classes" src/main/java/genesis/*023.java
  if [[ -f genesis-learning/src/main/java/genesis/learning/StrategyLearn023.java ]]; then
    javac --release 21 -cp "$upstream" -d "$classes" genesis-learning/src/main/java/genesis/learning/StrategyLearn023.java
  fi
  jar --create --file "$classes/engine.jar" -C "$classes" genesis
  mv "$classes/engine.jar" target/v023-engine.jar
  exit
fi
exec java -Xmx2200m -cp "target/v023-engine.jar:$upstream" genesis.StrategyStudy023 "$@"
