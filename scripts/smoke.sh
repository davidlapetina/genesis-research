#!/usr/bin/env bash
set -euo pipefail
mkdir -p runs
out=$(mktemp -d "$PWD/runs/smoke-XXXXXXXX")
lean_bin=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
"${java_cmd[@]}" run "$out/continuous" 731
"${java_cmd[@]}" run "$out/resumed" 731 25
jq -e '.status == "paused" and .eventCount == 25' "$out/resumed/summary.json"
"${java_cmd[@]}" resume "$out/resumed"
jq -e '.status == "complete" and .theorems > 0 and .replayedEvents == 25' "$out/resumed/summary.json"
cmp "$out/continuous/corpus.json" "$out/resumed/corpus.json"
cmp "$out/continuous/manifest.json" "$out/resumed/manifest.json"
for run in continuous resumed; do
  jq -c '.event' "$out/$run/events/"*.json > "$out/$run/events.jsonl"
done
cmp "$out/continuous/events.jsonl" "$out/resumed/events.jsonl"
"${java_cmd[@]}" inspect "$out/resumed" > "$out/inspection.txt"
"${java_cmd[@]}" export "$out/resumed" "$out/export"
"$lean_bin" --trust=0 "$out/export/Corpus.lean"
cmp "$out/continuous/Corpus.lean" "$out/export/Corpus.lean"
printf '%s\n' "$out"
