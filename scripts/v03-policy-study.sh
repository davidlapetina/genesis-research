#!/usr/bin/env bash
set -euo pipefail

out=${1:?Pass the completed v03-smoke run directory}
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
mkdir "$out/policies"
study="$out/policies"
jq '.strategy="NORMALIZE"' "$out/seed-0.json" > "$study/normalize.json"
jq '.initialExpressionSize=4 | .budget.termSize=5' "$out/seed-0.json" > "$study/complexity.json"
jq '.baseSize=2 | .stepSize=3' "$out/seed-0.json" > "$study/definition-grammar.json"
cp "$out/seed-0.json" "$study/window.json"
jq '.window=4' "$out/full.json" > "$study/window-options.json"

run_profile() {
  local name=$1 options=$2
  "${java_cmd[@]}" concept-create "$study/$name" "$study/$name.json" "$options" > "$study/$name-create.json"
  "${java_cmd[@]}" universe-run "$study/$name" > "$study/$name-epoch-1.json"
  "${java_cmd[@]}" universe-run "$study/$name" > "$study/$name-epoch-2.json"
  "${java_cmd[@]}" universe-export "$study/$name" "$study/$name-export" > "$study/$name-checkpoint.json"
  "${java_cmd[@]}" concept-compare "$out/full-export" "$study/$name-export" > "$study/$name-comparison.json"
}
pids=()
for name in normalize complexity definition-grammar window; do
  options="$out/full.json"
  if [[ $name == window ]]; then options="$study/window-options.json"; fi
  (run_profile "$name" "$options") > "$study/$name.log" 2>&1 &
  pids+=("$!")
done
for pid in "${pids[@]}"; do wait "$pid"; done
printf '%s\n' "$study"
