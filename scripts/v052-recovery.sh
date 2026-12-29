#!/usr/bin/env bash
set -euo pipefail

jar=${1:?Supply the immutable v0.5.2 core JAR}
out=${2:?Supply a new output directory}
mkdir "$out"
core=(java -Xmx256m -jar "$jar")
jq '.version=2 | .familyPolicy=54' profiles/proof-guided.json > "$out/correction.json"
create() {
  "${core[@]}" correct-create "$1" profiles/bounded.json profiles/correction-concepts.json "$out/correction.json"
}
create "$out/recovery" > "$out/recovery-create.json"
"${core[@]}" universe-run "$out/recovery" 50 > "$out/paused.json"
jq -e '.sessionWork.status == "paused" and .sessionWork.eventCount == 50' "$out/paused.json"
shasum -a 256 "$out"/recovery/ledger/*.json > "$out/committed-prefix.sha256"
"${core[@]}" universe-resume "$out/recovery" > "$out/resumed.json"
shasum -a 256 -c "$out/committed-prefix.sha256" > "$out/confirmed-prefix.log"
jq -e '.sessionWork.status == "complete" and .sessionWork.replayedEvents == 50' "$out/resumed.json"
"${core[@]}" universe-run "$out/recovery" > "$out/second-epoch.json"
"${core[@]}" universe-export "$out/recovery" "$out/recovered-export" > "$out/export.json"
"${core[@]}" universe-audit-export "$out/recovered-export" "$out/replay" > "$out/replay.json"
jq -e '.verified' "$out/replay.json"
create "$out/control" > "$out/control-create.json"
"${core[@]}" universe-run "$out/control" > "$out/control-first.json"
"${core[@]}" universe-run "$out/control" > "$out/control-second.json"
"${core[@]}" universe-export "$out/control" "$out/control-export" > "$out/control-export.json"
for export_dir in recovered-export control-export; do
  jq -c 'select(.decision != null) | .decision.action' "$out/$export_dir/experience.jsonl" > "$out/$export_dir-actions.jsonl"
done
cmp "$out/recovered-export-actions.jsonl" "$out/control-export-actions.jsonl"
cmp "$out/recovered-export/Corpus.lean" "$out/control-export/Corpus.lean"
"${core[@]}" dataset-validate "$out/recovered-export" > "$out/validated.json"
if "${core[@]}" learning-build "$out/legacy-learning" "$out/recovered-export" > "$out/legacy-training.log" 2>&1; then
    echo "Unexpected legacy training eligibility" >&2
    exit 1
fi
rg 'raw experience only' "$out/legacy-training.log"
