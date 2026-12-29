#!/usr/bin/env bash
set -euo pipefail

mkdir -p runs
out=$(mktemp -d "$PWD/runs/universe-smoke-XXXXXXXX")
config=src/test/resources/universe-config.json
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
lean_bin=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
u="$out/resumed"
c="$out/continuous"
f="$out/fresh"

"${java_cmd[@]}" universe-create "$u" "$config" > "$out/create.json"
"${java_cmd[@]}" universe-run "$u" 17 > "$out/session-a.json"
jq -e '.sessionWork.status == "paused" and .sessionWork.theorems == 4 and .checkpoint.lastEvent == 17' "$out/session-a.json"
cp "$u/checkpoint.json" "$out/checkpoint-a.json"
a=$(jq -r '.session' "$out/session-a.json")
shasum -a 256 "$u"/ledger/*.json > "$out/committed-a.sha256"

# Simulate a process stopping with a typed false theorem and a torn journal write
# that have no committed decision.
cat > "$u/sessions/$a/pending-000018.json" <<'JSON'
{"id":999999,"equation":{"left":{"node":"zero"},"right":{"node":"successor","child":{"node":"zero"}}},"proof":{"node":"reflexivity","term":{"node":"zero"}}}
JSON
printf '{ "truncated": ' > "$u/ledger/000000000018.json.pending"
"${java_cmd[@]}" universe-resume "$u" > "$out/session-b.json"
b=$(jq -r '.session' "$out/session-b.json")
jq -e '.sessionWork.status == "complete" and .sessionWork.replayedEvents == 17 and
  .restoredDeclarations == 5 and .sessionWork.theorems == 6' "$out/session-b.json"
shasum -a 256 --check --status "$out/committed-a.sha256"
jq -es --arg a "$a" --arg b "$b" '
  . as $events | [
    .[] | select(.session == $b and .decision.outcomes.verified and .decision.action.theorem != null)
    | . as $proof | .decision.outcomes.usedLemmas[]
    | select(.session == $a and (.leanName as $name | $proof.decision.verification.decision.dependencies | index($name) != null))
    | . as $lemma | ($events[$lemma.discoveredAt - 1]) as $origin
    | select($origin.decision.outcomes.verified and $origin.decision.candidateId == $lemma.canonicalId)
    | {proofEvent: $proof.sequence, proofId: $proof.decision.candidateId, proof: $proof.decision.action.id,
       checkedInput: $proof.decision.artifacts.input, lemma: $lemma}
  ] | select(length > 0) | first
' "$u"/ledger/*.json > "$out/cross-session-edge.json"

# Restore a valid but stale checkpoint after the journal advanced.
cp "$out/checkpoint-a.json" "$u/checkpoint.json"
"${java_cmd[@]}" universe-checkpoint "$u" > "$out/recovered.json"
jq -S '.checkpoint' "$out/session-b.json" > "$out/checkpoint-b-semantic.json"
jq -S '.' "$out/recovered.json" | cmp "$out/checkpoint-b-semantic.json" -
"${java_cmd[@]}" universe-resume "$u" > "$out/already-complete.json"
jq -S '.' "$out/already-complete.json" | cmp "$out/checkpoint-b-semantic.json" -

# A fresh universe has a different identity and no admitted declarations.
"${java_cmd[@]}" universe-create "$f" "$config" > "$out/fresh.json"
jq -e --arg universe "$(jq -r .universe "$out/create.json")" '
  .universe != $universe and .lastEvent == 0 and (.declarations | length == 0)
' "$out/fresh.json"

"${java_cmd[@]}" universe-create "$c" "$config" > "$out/continuous-create.json"
"${java_cmd[@]}" universe-run "$c" > "$out/continuous-a.json"
"${java_cmd[@]}" universe-run "$c" 20 > "$out/continuous-b.json"
"${java_cmd[@]}" universe-run "$u" 20 > "$out/session-c.json"
jq -e '.epoch == 2 and .restoredDeclarations == 7 and .sessionWork.theorems > 6' "$out/session-c.json"
jq -es '
  . as $events | [
    .[] | select(.epoch == 2 and .decision.outcomes.verified and .decision.action.theorem != null)
    | . as $proof | .decision.outcomes.usedLemmas[]
    | . as $lemma | select($events[$lemma.discoveredAt - 1].epoch == 1)
    | {proofEvent: $proof.sequence, proofId: $proof.decision.candidateId, proof: $proof.decision.action.id, lemma: $lemma}
  ] | select(length > 0) | first
' "$u"/ledger/*.json > "$out/cross-epoch-edge.json"

for dir in continuous resumed; do
  jq -c 'del(.universe,.session,.parent,.decision.costs.decisionMillis,.decision.costs.verificationMillis,
    .decision.costs.proofNanos,.decision.costs.retrievalNanos,
    .decision.verification.elapsedMillis)
    | if .decision == null then . else
      .decision.outcomes.usedLemmas |= map(del(.session)) |
      .decision.outcomes.auditedGeneratedDependencies |= map(del(.session)) end' \
    "$out/$dir"/ledger/*.json > "$out/$dir-semantic.jsonl"
done
cmp "$out/continuous-semantic.jsonl" "$out/resumed-semantic.jsonl"

"${java_cmd[@]}" universe-export "$u" "$out/export" > "$out/exported.json"
"$lean_bin" --trust=0 "$out/export/Corpus.lean"
jq -es --arg universe "$(jq -r .universe "$out/create.json")" '
  . as $events
  | all(range(0;length); . as $i |
    $events[$i].schema == 2 and $events[$i].universe == $universe and $events[$i].sequence == ($i+1) and
    (if $i > 0 then $events[$i].inputSnapshot == $events[$i-1].outputSnapshot else true end))
  and (map(select(.decision != null)) | all(.decision.costs.proofSteps >= 0 and
    .decision.costs.decisionMillis >= 0 and (.decision.candidateId | length == 64)))
  and (map(select(.decision.outcomes.verified)) | map(.decision.candidateId) | length == (unique | length))
  and all(.[]; (.decision.retrieval.considered // [] | index(999999)) == null and .decision.action.theorem.id != 999999)
' "$out/export/experience.jsonl"
jq -es 'any(.[]; .score > 1 and (.credit | length > 0))' "$out/export/rewards.jsonl"

# Corrupt only disposable copies. Verify both checkpoint and committed object failures.
cp -R "$u" "$out/bad-checkpoint"
jq '.snapshot = "bad"' "$u/checkpoint.json" > "$out/bad-checkpoint/checkpoint.json"
if "${java_cmd[@]}" universe-resume "$out/bad-checkpoint" > "$out/bad-checkpoint.log" 2>&1; then exit 1; fi
rg -q 'Checkpoint differs' "$out/bad-checkpoint.log"
cp -R "$u" "$out/bad-object"
object=$(jq -r '.declarations[0].verificationInput' "$u/checkpoint.json")
printf 'corrupt\n' > "$out/bad-object/objects/$object"
if "${java_cmd[@]}" universe-resume "$out/bad-object" > "$out/bad-object.log" 2>&1; then exit 1; fi
rg -q 'artifact hash mismatch' "$out/bad-object.log"
cp -R "$f" "$out/bad-policy"
jq '.policy = "different"' "$f/universe.json" > "$out/bad-policy/universe.json"
if "${java_cmd[@]}" universe-run "$out/bad-policy" > "$out/bad-policy.log" 2>&1; then exit 1; fi
rg -q 'Incompatible universe' "$out/bad-policy.log"

# An executable that can report Lean's version is still unapproved. The native
# verifier timeout and absence of admission are exercised with real Lean in JUnit.
cat > "$out/slow-lean" <<'SH'
#!/bin/sh
case "$1" in
  --version|--print-libdir) exec "$GENESIS_TEST_LEAN" "$@" ;;
  *) exec sleep 15 ;;
esac
SH
chmod +x "$out/slow-lean"
if env "GENESIS_LEAN=$out/slow-lean" "GENESIS_TEST_LEAN=$lean_bin"     "${java_cmd[@]}" universe-create "$out/unapproved" "$config" > "$out/unapproved.log" 2>&1; then
  exit 1
fi
rg -q 'Unapproved Lean executable fingerprint' "$out/unapproved.log"
printf '%s\n' "$out"
