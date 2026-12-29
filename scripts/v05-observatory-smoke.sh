#!/usr/bin/env bash
set -euo pipefail

export_dir=${1:?Pass a verified universe export containing generated addition commutativity}
lean=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
out=$(mktemp -d "$PWD/runs/v05-observatory-smoke-XXXXXXXX")
observe=(java -jar "${GENESIS_OBSERVATORY_JAR:-genesis-observatory/target/genesis-observatory.jar}")
shasum -a 256 "$export_dir/Corpus.lean" "$export_dir/experience.jsonl" "$export_dir/checkpoint.json" > "$out/read-only.sha256"
"${observe[@]}" compare "$out/comparison" "$lean" "$export_dir"
jq -e 'any(.matches[].witness?; .verified == true and all(.audits[]; .axioms == [] and .unsafeOrPartial == []))'   "$out/comparison/comparison.json" > /dev/null
"${observe[@]}" annotated "$out/report.html" - "$out/comparison/comparison.json" "$export_dir"
"${observe[@]}" annotated "$out/replay.html" - "$out/comparison/comparison.json" "$export_dir"
cmp "$out/report.html" "$out/replay.html"
if "${observe[@]}" report "$export_dir/refused.html" - "$export_dir" > "$out/refused.log" 2>&1; then exit 1; fi
rg -q 'Output cannot be inside the read-only export' "$out/refused.log"
shasum -a 256 -c "$out/read-only.sha256"
printf '%s\n' "$out"
