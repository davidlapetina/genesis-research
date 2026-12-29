#!/usr/bin/env bash
set -euo pipefail

prior=runs/v015-multiverse/final-learner.jar
expected=$(awk -v path="$prior" '$2 == path {print $1}' runs/v015-multiverse/evidence.sha256)
digest=$(shasum -a 256 "$prior")
[[ -n "$expected" && "${digest%% *}" == "$expected" ]]
classes=$(mktemp -d target/v021-learning-XXXXXX)
javac --release 21 -cp "$prior" -d "$classes" genesis-learning/src/main/java/genesis/learning/AgentLearn021.java
upstream=target/v021-engine.jar:runs/v020-factory/engine.jar:runs/v019-repair-corrected/engine.jar:runs/v018-theory/engine.jar:runs/v017-construction/build/core.jar:runs/v016-amplification/build/core.jar:runs/v015-multiverse/resumable-core.jar
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
exec java -Xmx2200m -cp "$classes:$prior:$upstream" genesis.learning.AgentLearn021 "$@"
