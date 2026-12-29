#!/usr/bin/env bash
set -euo pipefail

learner=${1:?Supply the v0.5.1 learner JAR}
plan=${2:?Supply the registered bounded plan}
run=${3:?Supply a disposable completed run using that plan}
out=$(mktemp -d "$PWD/runs/v051-restart-XXXXXXXX")
last=$(jq -er .cycles "$plan")
cycle=$(printf '%s/cycle-%03d' "$run" "$last")
java_cmd=(java -Xmx512m -jar "$learner")
printf '%s\n' "$out"

# Model a crash after a phase publishes outputs and before its phase receipt is
# visible. The same receipt must be reconstructed from authenticated products.
for phase in explore experience screen train evaluate report; do
  marker="$cycle/$phase.done.json"
  saved="$out/$phase.original.json"
  mv "$marker" "$saved"
  if ! "${java_cmd[@]}" research "$plan" "$run" 1 > "$out/$phase-before-receipt.log" 2>&1; then
    mv "$saved" "$marker"
    exit 1
  fi
  cmp "$marker" "$saved"
  "${java_cmd[@]}" research "$plan" "$run" 1 > "$out/$phase-after-receipt.log" 2>&1
done

# These copies are from a disposable acceptance run, with the original bytes
# restored after each negative check.
for file in dataset/dataset.json lock.json training-status.json evaluation.json decision.json; do
  marker="$cycle/$file"
  name=${file//\//-}
  cp "$marker" "$out/$name.original"
  jq '. + {"changedForAudit": true}' "$out/$name.original" > "$marker"
  if "${java_cmd[@]}" research "$plan" "$run" 1 > "$out/$name-corrupt.log" 2>&1; then
    cp "$out/$name.original" "$marker"
    exit 1
  fi
  cp "$out/$name.original" "$marker"
  rg -q 'Research phase integrity error' "$out/$name-corrupt.log"
done
"${java_cmd[@]}" research "$plan" "$run" 1 > "$out/restored.log" 2>&1
printf 'Six before/after receipt transitions and five corruption rejections passed\n'
