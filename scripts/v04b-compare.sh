#!/usr/bin/env bash
set -euo pipefail

historical=${1:?Pass the v0.4a pilot directory}
reference=${2:?Pass the archived migration fixture directory}
out=${3:?Pass a new output directory}
shift 3
if (( $# < 1 )); then
  printf '%s\n' 'Pass fresh Java pilot directories after the output directory.' >&2
  exit 1
fi

learn=(java -Xmx512m -jar "${GENESIS_LEARNING_JAR:-genesis-learning/target/genesis-learning.jar}")
dataset="$historical/dataset"
mkdir "$out"
"${learn[@]}" transfer "$historical/checkpoint-12/weights.pt" "$reference" "$out/historical-weights.bin"
"${learn[@]}" migration "$reference" "$out/migration.json"
"${learn[@]}" lock "$historical" "$out/heldout.json" "$@"
candidates=()
for architecture in linear mlp reference typed; do
  "${learn[@]}" train "$dataset" "$out/$architecture" "$architecture" 12 404
  candidates+=("$out/$architecture")
done
"${learn[@]}" train "$dataset" "$out/resume-6" reference 6 404
"${learn[@]}" train "$dataset" "$out/resumed-reference" reference 6 404 "$out/resume-6"
cmp "$out/reference/weights.bin" "$out/resumed-reference/weights.bin"
jq -en --slurpfile a "$out/reference/checkpoint.json" --slurpfile b "$out/resumed-reference/checkpoint.json"   '$a[0].history == $b[0].history' > "$out/replay.json"
"${learn[@]}" select "$dataset" "$out/selection.json" "${candidates[@]}"
"${learn[@]}" evaluate "$dataset" "$out/heldout.json" "$reference" "$out/selection.json"   "$out/heldout-results.json" "${candidates[@]}"
"${learn[@]}" profile "$reference" "$out/java-profile.json"
