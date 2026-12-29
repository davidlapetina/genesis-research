#!/usr/bin/env bash
set -euo pipefail
p=runs/v021-agent
[[ $(shasum -a 256 "$p/model/step-128.bin" | cut -d' ' -f1) == ea557404ad74db6bdbdd3c0a1172c2576aa705e95dbb2959f583841cd58622af ]]
shasum -c "$p/build-inputs.sha256" >/dev/null
awk -v prefix="$p/" '$2 == prefix "engine.jar" || $2 == prefix "training.json" || $2 == prefix "corpus.json" {print}'   "$p/evidence.sha256" | shasum -c >/dev/null
[[ $(shasum -a 256 V022_RESEARCH_PROTOCOL.md | cut -d' ' -f1) == 3245cd60c604adc850c450cc628b9c3ced8ed6b76e7fb867de7b10b186351cd1 ]]
upstream="$p/engine.jar:runs/v020-factory/engine.jar:runs/v019-repair-corrected/engine.jar:runs/v018-theory/engine.jar:runs/v017-construction/build/core.jar:runs/v016-amplification/build/core.jar:runs/v015-multiverse/resumable-core.jar"
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
if [[ $1 == build ]]; then
  classes=$(mktemp -d target/v022-XXXXXX)
  prior=runs/v015-multiverse/final-learner.jar
  javac --release 21 -cp "$prior:$upstream" -d "$classes" src/main/java/genesis/*022.java genesis-learning/src/main/java/genesis/learning/*022.java
  jar --create --file "$classes/engine.jar" -C "$classes" genesis
  mv "$classes/engine.jar" target/v022-engine.jar
  exit
fi
run=${1:?Supply the v0.22 run directory}
stage=${2:?Supply prepare, controls, run or final}
classpath="target/v022-engine.jar:runs/v015-multiverse/final-learner.jar:$upstream"
if [[ $stage == prepare ]]; then
  java -Xmx2200m -cp "$classpath" genesis.Experience022 "$run" prepare
  if [[ ! -f "$run/cohorts.sha256" ]]; then
    temporary=$(mktemp "$run/cohorts-XXXXXX")
    shasum -a 256 "$run"/{control,acquisition,probe,validation,assessment,reserve}-commitment.json       "$run"/{control,acquisition,probe,validation,assessment}.json > "$temporary"
    mv "$temporary" "$run/cohorts.sha256"
  fi
  shasum -c "$run/cohorts.sha256" >/dev/null
  exit
fi
shasum -c "$run/cohorts.sha256" >/dev/null
exec java -Xmx2200m -cp "$classpath" genesis.learning.Replay022 "$run" "$stage"
