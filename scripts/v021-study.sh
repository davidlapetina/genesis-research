#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply the v0.21 run directory}
shift
paths=(runs/v020-factory/engine.jar runs/v019-repair-corrected/engine.jar runs/v018-theory/engine.jar runs/v017-construction/build/core.jar runs/v016-amplification/build/core.jar runs/v015-multiverse/resumable-core.jar)
manifests=(runs/v020-factory/evidence.sha256 runs/v019-repair-corrected/evidence.sha256 runs/v018-theory/evidence.sha256 runs/v017-construction/evidence.sha256 runs/v016-amplification/evidence.sha256 runs/v015-multiverse/evidence.sha256)
for i in 0 1 2 3 4 5; do
  file=${paths[$i]}
  expected=$(awk -v path="$file" '$2 == path {print $1}' "${manifests[$i]}")
  digest=$(shasum -a 256 "$file")
  [[ -n "$expected" && "${digest%% *}" == "$expected" ]]
done
upstream=$(IFS=:; echo "${paths[*]}")
engine=target/v021-engine.jar
if [[ "${1:-}" == build ]]; then
  classes=$(mktemp -d "target/v021-XXXXXX")
  javac --release 21 -cp "$upstream" -d "$classes" src/main/java/genesis/*021.java
  jar --create --file "$classes/engine.jar" -C "$classes" genesis
  mv "$classes/engine.jar" "$engine"
  exit
fi
exec java -Xmx2200m -cp "$engine:$upstream" genesis.Agent021 "$run" "$@"
