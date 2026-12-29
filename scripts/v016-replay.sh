#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply the v0.16 run directory}
stage=${2:?Supply scaling or scaling-million}
site=${3:?Supply the site name, for example scale-000}
[[ "$stage" == scaling || "$stage" == scaling-million ]]
[[ "$site" =~ ^scale-[0-9]+$ ]]
lean_bin=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
digest=$(jq -er '.files | to_entries | map(select(.key|endswith("/native-0/Candidate.lean"))) | if length == 1 then .[0].value.digest else error("Expected one primary certificate") end' \
  "$run/$stage/commits/$site.json")
[[ "$digest" =~ ^[0-9a-f]{64}$ ]]
mkdir -p "$run/archive-replay"
out=$(mktemp -d "$run/archive-replay/$stage-$site-XXXXXX")
gzip -dc "$run/$stage/objects/$digest.gz" > "$out/Candidate.lean"
actual=$(shasum -a 256 "$out/Candidate.lean")
[[ "${actual%% *}" == "$digest" ]]
"$lean_bin" --trust=0 --json "$out/Candidate.lean" > "$out/lean.jsonl"
expected=$(rg -c '^#genesis_audit ' "$out/Candidate.lean")
jq -es --argjson count "$expected" '
  map(select(.data | startswith("GENESIS_AUDIT ")) | .data | ltrimstr("GENESIS_AUDIT ") | fromjson)
  | length == $count and $count > 0 and all(.[]; .accepted and .axioms == [] and .forbidden == [])
' "$out/lean.jsonl" > "$out/status.log"
printf '%s audited entries replayed at %s\n' "$expected" "$out"
