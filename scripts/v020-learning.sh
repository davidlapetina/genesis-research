#!/usr/bin/env bash
set -euo pipefail

prior=runs/v015-multiverse/final-learner.jar
expected=$(awk -v path="$prior" '$2 == path {print $1}' runs/v015-multiverse/evidence.sha256)
digest=$(shasum -a 256 "$prior")
[[ -n "$expected" && "${digest%% *}" == "$expected" ]]
classes=$(mktemp -d target/v020-learning-XXXXXX)
javac --release 21 -cp "$prior" -d "$classes" genesis-learning/src/main/java/genesis/learning/WorldModel020.java
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
exec java -Xmx1500m -cp "$classes:$prior" genesis.learning.WorldModel020 "$@"
