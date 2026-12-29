#!/usr/bin/env bash
set -euo pipefail

pilot=${1:?Pass the v0.4a pilot directory with a frozen checkpoint selection}
py=${GENESIS_PYTHON:-python3.13}
lean=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
epoch=$(jq -er .selectedEpoch "$pilot/model-selection.json")
universe="$pilot/family-0-0"
out=$(mktemp -d "$pilot/engineering-XXXXXXXX")
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
shasum -a 256 "$universe/checkpoint.json" > "$out/parent-before.sha256"
first_request=
for request in "$pilot"/family-0-0-lab/state-*/frontier.json; do
  state=$(basename "$(dirname "$request")")
  if [[ -z "$first_request" ]]; then first_request=$request; fi
  "$py" model/policy.py choose "$pilot/checkpoint-$epoch" "$request" "$out/$state-choice.json"
  "${java_cmd[@]}" policy-apply "$universe" "$out/apply-$state" "$request" "$out/$state-choice.json" > "$out/$state-apply.json"
  replay="$out/apply-$state/$state/counterfactual.json"
  action=$(jq -er .action "$out/$state-choice.json")
  jq -e --arg action "$action" '
    [.outcomes[] | select(.explored) | .action] == [$action] and
    any(.outcomes[]; .action == "padding" and (.explored | not) and .primary == null)
  ' "$replay" > /dev/null
  for batch in "$(dirname "$request")/counterfactual.json" "$replay"; do
    jq -c --arg action "$action" '.outcomes[] | select(.action == $action) |
      del(.primary.millis, .downstream.millis)' "$batch"
  done | jq -se 'length == 2 and .[0] == .[1]' > /dev/null
  for phase in primary downstream; do
    trial=$(jq -r --arg phase "$phase" '.outcomes[] | select(.explored) | .[$phase] | select(.status == "VERIFIED") | .artifactDirectory' "$replay")
    if [[ -n "$trial" ]]; then
      "$lean" --trust=0 --json "$(dirname "$replay")/$trial/Candidate.lean" > "$out/$state-$phase-lean.jsonl"
      jq -se '[.[] | .data | select(startswith("GENESIS_AUDIT ")) | ltrimstr("GENESIS_AUDIT ") | fromjson]
        | length > 0 and all(.[]; .accepted and .axioms == [] and .forbidden == [])' "$out/$state-$phase-lean.jsonl" > /dev/null
    fi
  done
done
id=$(jq -er .id "$first_request")
jq -n --arg id "$id" '{version:1,request:$id,action:"padding"}' > "$out/masked.json"
if "${java_cmd[@]}" policy-apply "$universe" "$out/masked" "$first_request" "$out/masked.json" > "$out/masked.log" 2>&1; then
  exit 1
fi
rg -q 'Action is masked or not in the live frontier' "$out/masked.log"
jq '.snapshot = "invalid-snapshot"' "$first_request" > "$out/stale.json"
if "${java_cmd[@]}" policy-apply "$universe" "$out/stale" "$out/stale.json" "$out/masked.json" > "$out/stale.log" 2>&1; then
  exit 1
fi
rg -q 'Policy request does not match the live frozen state' "$out/stale.log"
shasum -a 256 -c "$out/parent-before.sha256"
jq -s '{runs: length, verifiedPrimary: [.[].outcomes[] | select(.primary.status == "VERIFIED")] | length,
    verifiedFollowup: [.[].outcomes[] | select(.downstream.status == "VERIFIED")] | length,
    maskedRejected:true, staleRejected:true, unchangedParent:true}' "$out"/apply-*/state-*/counterfactual.json > "$out/result.json"
jq -e '.verifiedPrimary > 0' "$out/result.json" > /dev/null
printf '%s\n' "$out"
