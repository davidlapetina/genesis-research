#!/usr/bin/env bash
set -euo pipefail

mkdir -p runs
out=$(mktemp -d "$PWD/runs/v03-XXXXXXXX")
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
lean_bin=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
jq '.budget.proofsPerRound = 5 | .budget.candidatesPerRound = 35' profiles/bounded.json > "$out/seed-0.json"
jq '.budget.seed = 731' "$out/seed-0.json" > "$out/seed-731.json"
jq '.functionArities=[] | .predicates=false | .relations=false | .quantified=false |
    .conditional=false | .inductive=false | .generalize=false' profiles/concepts.json > "$out/control.json"
cp profiles/concepts.json "$out/full.json"
for arm in unary binary ternary predicate relation quantified conditional inductive generalize; do
  case "$arm" in
    unary) edit='.functionArities=[1]' ;;
    binary) edit='.functionArities=[2]' ;;
    ternary) edit='.functionArities=[3]' ;;
    predicate) edit='.predicates=true' ;;
    relation) edit='.relations=true' ;;
    quantified) edit='.quantified=true' ;;
    conditional) edit='.relations=true | .conditional=true' ;;
    inductive) edit='.inductive=true' ;;
    generalize) edit='.generalize=true' ;;
  esac
  jq "$edit" "$out/control.json" > "$out/$arm.json"
done

run_arm() {
  local name=$1 seed=$2 extension=$3
  "${java_cmd[@]}" concept-create "$out/$name" "$out/seed-$seed.json" "$out/$extension.json" > "$out/$name-create.json"
  "${java_cmd[@]}" universe-run "$out/$name" > "$out/$name-epoch-1.json"
  "${java_cmd[@]}" universe-run "$out/$name" 5 > "$out/$name-paused.json"
  "${java_cmd[@]}" universe-resume "$out/$name" > "$out/$name-epoch-2.json"
  jq -e '.epoch == 2 and .sessionWork.status == "complete" and .sessionWork.replayedEvents == 5' "$out/$name-epoch-2.json" >/dev/null
  "${java_cmd[@]}" universe-export "$out/$name" "$out/$name-export" > "$out/$name-export.json"
  "${java_cmd[@]}" dataset-validate "$out/$name-export" > "$out/$name-validation.json"
}
pids=()
for task in control:0:control full:0:full control-731:731:control full-731:731:full \
  unary:0:unary binary:0:binary ternary:0:ternary predicate:0:predicate relation:0:relation \
  quantified:0:quantified conditional:0:conditional inductive:0:inductive generalize:0:generalize; do
  IFS=: read -r name seed extension <<< "$task"
  (run_arm "$name" "$seed" "$extension") > "$out/$name.log" 2>&1 &
  pids+=("$!")
  if (( ${#pids[@]} == 4 )); then
    for pid in "${pids[@]}"; do wait "$pid"; done
    pids=()
  fi
done
for pid in "${pids[@]}"; do wait "$pid"; done
for arm in full unary binary ternary predicate relation quantified inductive generalize; do
  "${java_cmd[@]}" concept-compare "$out/control-export" "$out/$arm-export" > "$out/$arm-comparison.json"
  jq -e '.sameBudgets and .decisionsPerArm > 20' "$out/$arm-comparison.json"
done
"${java_cmd[@]}" concept-compare "$out/relation-export" "$out/conditional-export" > "$out/conditional-comparison.json"
"${java_cmd[@]}" concept-compare "$out/control-731-export" "$out/full-731-export" > "$out/full-731-comparison.json"
"${java_cmd[@]}" concept-compare "$out/full-export" "$out/full-731-export" > "$out/cross-seed.json"
jq -e '.sameBudgets' "$out/conditional-comparison.json" "$out/full-731-comparison.json"
jq -e '(.verifiedConceptKinds.Function // 0) >= 3 and
  (.verifiedConceptKinds.Relation // 0) >= 3 and .verifiedConceptKinds.Data >= 1 and
  .verifiedConceptKinds.Conditional >= 1 and .abstractionUseEdges > 0' "$out/full-export/metrics.json"
jq -e '[.[] | select(.shape.form == "function") | .shape.parameters | length] | unique == [1,2,3]' "$out/full-export/concepts.json"
jq -es '
  . as $events | [
    .[] | select(.epoch == 2 and .decision.outcomes.verified and .decision.action.concept.shape.form == "lift")
    | . as $proof | .decision.outcomes.usedLemmas[]
    | select(.leanName | startswith("Genesis.c"))
    | . as $concept | select($events[$concept.discoveredAt - 1].epoch == 1)
    | select(.leanName as $name | $proof.decision.verification.decision.dependencies | index($name) != null)
    | {proof: $proof.decision.action.id, event: $proof.sequence,
       input: $proof.decision.artifacts.input, dependency: $concept}
  ] | select(length > 0)
' "$out/full-export/experience.jsonl" > "$out/abstraction-reuse.json"
"$lean_bin" --trust=0 "$out/full-export/Corpus.lean"
"$lean_bin" --trust=0 "$out/full-731-export/Corpus.lean"
"${java_cmd[@]}" learning-build "$out/learning" "$out/control-export" "$out/control-731-export" \
  "$out/full-export" "$out/full-731-export" > "$out/learning-build.json"
"${java_cmd[@]}" learning-validate "$out/learning" > "$out/learning-validation.json"
jq -e '.quality.independentUniverses == 4 and .quality.rows > 100' "$out/learning/learning.json"
cp -R "$out/learning" "$out/corrupt-learning"
printf '{}\n' >> "$out/corrupt-learning/train.jsonl"
if "${java_cmd[@]}" learning-validate "$out/corrupt-learning" > "$out/corrupt-learning.log" 2>&1; then exit 1; fi
rg -q 'Modified learning partition' "$out/corrupt-learning.log"
printf '%s\n' "$out"
