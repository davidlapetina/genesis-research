#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a run directory}
shift
archive=runs/v017-construction
prior=runs/v016-amplification
dependencies=("$archive/build/core.jar" "$prior/build/core.jar" "runs/v015-multiverse/resumable-core.jar")
manifests=("$archive/evidence.sha256" "$prior/evidence.sha256" "runs/v015-multiverse/evidence.sha256")
for i in 0 1 2; do
  file=${dependencies[$i]}
  expected=$(awk -v path="$file" '$2 == path {print $1}' "${manifests[$i]}")
  digest=$(shasum -a 256 "$file")
  [[ -n "$expected" && "${digest%% *}" == "$expected" ]]
done
upstream=$(IFS=:; echo "${dependencies[*]}")
output=target/v018
if [[ "${1:-}" == build ]]; then
  classes=$(mktemp -d "target/v018-XXXXXX")
  javac --release 21 -cp "$upstream" -d "$classes" \
    src/main/java/genesis/{Territory018,Deduction018,Theory018,Campaign018,TheoryLab018,OpenLaw018,Replay018}.java
  jar --create --file "$classes/engine.jar" -C "$classes" genesis
  mkdir -p "$output"
  mv "$classes/engine.jar" "$output/engine.jar"
  exit
fi
case "${1:-}" in
  algebra) main=OpenLaw018; shift ;;
  replay) main=Replay018; shift ;;
  *) main=Campaign018 ;;
esac
exec java -Xmx2200m -cp "$output/engine.jar:$upstream" "genesis.$main" "$run" "$@"
