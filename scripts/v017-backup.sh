#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply the v0.17 run directory}
destination=${2:?Supply the separate backup directory}
until [[ -s "$run/evidence.sha256" && -s "$run-seal-audit/evidence.log" ]]; do
  if [[ -f "$run/cancel" ]]; then exit 0; fi
  sleep 30
done
mkdir -p "$destination"
stage=$(mktemp -d)
awk -v prefix="$run/" 'index($2,prefix)==1 {print substr($2,length(prefix)+1)}' "$run/evidence.sha256" > "$stage/paths"
[[ "$(wc -l < "$stage/paths")" == "$(wc -l < "$run/evidence.sha256")" ]]
rsync -a --files-from="$stage/paths" "$run/" "$destination/"
awk -v prefix="$run/" 'index($2,prefix)==1 {print $1 "  " substr($2,length(prefix)+1)}' "$run/evidence.sha256" > "$destination/evidence.sha256"
(cd "$destination" && shasum -a 256 -c evidence.sha256 > verified.log)
wc -l "$destination/verified.log"
