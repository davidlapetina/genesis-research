#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply the v0.16 run directory}
destination=${2:?Supply the separate backup directory}
if [[ "${3:-}" == --when-sealed ]]; then
  until [[ -s "$run/evidence.sha256" && -s "$run-seal-audit/evidence.log" ]]; do
    if [[ -f "$run/cancel" ]]; then exit 0; fi
    sleep 30
  done
fi
[[ -d "$destination/.." ]] || mkdir -p "$destination/.."
mkdir -p "$destination"
stage=$(mktemp -d)
# The manifest covers closed mathematical evidence only. Active runs are copied by committed checkpoint.
manifest="$run/abstraction-evidence.sha256"
cp "$manifest" "$stage/abstraction-evidence.sha256"
awk '{ print $2 }' "$manifest" > "$stage/paths"
printf '%s\n' abstraction-evidence.sha256 dataset.json epoch-audit.json policy/registration.json \
  policy/familiar.json policy/composition.json scaling/registration.json scaling/summary.json scaling-qualification.json >> "$stage/paths"
for dir in scaling/objects scaling/commits scaling/attempts; do
  (cd "$run" && find "$dir" -type f) >> "$stage/paths"
done
cp "$run/fit-continued/progress.json" "$stage/progress-continued.json"
step=$(jq -er 'last.step' "$stage/progress-continued.json")
jq -r '.[] | "fit-continued/" + .weights' "$stage/progress-continued.json" >> "$stage/paths"
jq -r '.[] | .digest + "  fit-continued/" + .weights' "$stage/progress-continued.json" > "$stage/optimizers.sha256"
rsync -a --files-from="$stage/paths" "$run/" "$destination/"
cp "$stage/progress-continued.json" "$destination/progress-continued-$step.json"
cp "$stage/optimizers.sha256" "$destination/optimizers-$step.sha256"
(
  cd "$destination"
  shasum -a 256 -c abstraction-evidence.sha256 > verified-abstraction.log
  shasum -a 256 -c "optimizers-$step.sha256" > "verified-optimizers-$step.log"
)
(cd "$run" && find scaling/{objects,commits,attempts} -type f -print0 | sort -z | xargs -0 shasum -a 256) > "$stage/scaling.sha256"
cp "$stage/scaling.sha256" "$destination/"
(cd "$destination" && shasum -a 256 -c scaling.sha256 > verified-scaling.log)
if [[ -s "$run/evidence.sha256" ]]; then
  awk -v prefix="$run/" 'index($2,prefix)==1 {print substr($2,length(prefix)+1)}' "$run/evidence.sha256" > "$stage/final-paths"
  rsync -a --files-from="$stage/final-paths" "$run/" "$destination/"
  awk -v prefix="$run/" 'index($2,prefix)==1 {print $1 "  " substr($2,length(prefix)+1)}' \
    "$run/evidence.sha256" > "$destination/final-evidence.sha256"
  (cd "$destination" && shasum -a 256 -c final-evidence.sha256 > verified-final.log)
fi
wc -l "$destination"/verified-*.log
