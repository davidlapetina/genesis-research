#!/usr/bin/env bash
set -euo pipefail

mkdir -p runs
out=${1:-}
if [[ -z "$out" ]]; then out=$(mktemp -d "$PWD/runs/v031-campaign-XXXXXXXX"); fi
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
lean_bin=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
jq '.budget.proofsPerRound=5 | .budget.candidatesPerRound=75' profiles/bounded.json > "$out/0-profile.json"
jq '.budget.seed=731' "$out/0-profile.json" > "$out/731-profile.json"
jq '.guided=false | .refine=false' profiles/proof-guided.json > "$out/A.json"
jq '.refine=false' profiles/proof-guided.json > "$out/B.json"
cp profiles/proof-guided.json "$out/C.json"
jq '.refine=false | .compressionRanking=true' profiles/proof-guided.json > "$out/D.json"
jq '.guided=false | .refine=false | .curriculum=true' profiles/proof-guided.json > "$out/E.json"
jq '.guided=false | .refine=false | .familyPolicy=2' profiles/proof-guided.json > "$out/F.json"

run_arm() {
  local arm=$1 seed=$2 name="$1-$2"
  "${java_cmd[@]}" correct-create "$out/$name" "$out/$seed-profile.json" profiles/correction-concepts.json "$out/$arm.json"     > "$out/$name-create.json"
  "${java_cmd[@]}" universe-run "$out/$name" > "$out/$name-first.json"
  "${java_cmd[@]}" universe-run "$out/$name" 6 > "$out/$name-paused.json"
  "${java_cmd[@]}" universe-resume "$out/$name" > "$out/$name-second.json"
  jq -e '.sessionWork.status=="complete" and .sessionWork.replayedEvents==6' "$out/$name-second.json" >/dev/null
  "${java_cmd[@]}" universe-export "$out/$name" "$out/$name-export" > "$out/$name-checkpoint.json"
  for artifact in Corpus.lean Corpus.baseline-representation.lean Corpus.compressed-representation.lean; do
    "$lean_bin" --trust=0 "$out/$name-export/$artifact"
  done
}
if [[ $# -eq 0 ]]; then
pids=()
for configuration in A:0 A:731 B:0 B:731 C:0 C:731 D:0 D:731 E:0 E:731 F:0 F:731; do
  IFS=: read -r arm seed <<< "$configuration"
  (run_arm "$arm" "$seed") > "$out/$arm-$seed.log" 2>&1 &
  pids+=("$!")
  if (( ${#pids[@]} == 4 )); then
    for pid in "${pids[@]}"; do wait "$pid"; done
    pids=()
  fi
done
for pid in ${pids[@]+"${pids[@]}"}; do wait "$pid"; done
fi

for seed in 0 731; do
  for arm in B C D E F; do
    "${java_cmd[@]}" concept-compare "$out/A-$seed-export" "$out/$arm-$seed-export" > "$out/$arm-$seed-comparison.json"
  done
done
jq -es '[.[] | select(.decision.category=="GENERALIZATION") |
  {event:.sequence,name:.decision.action.id,instances:.decision.action.concept.shape.instances,
   checkedSource:.decision.artifacts.input}] | select(length>0)' "$out/B-0-export/experience.jsonl" > "$out/certified-families.json"
jq -es '[.[] | select(.decision.category=="GENERALIZATION" and .decision.action.concept.shape.refinement != null) |
  {event:.sequence,name:.decision.action.id,refinement:.decision.action.concept.shape.refinement}] |
  select(length>0)' "$out/C-0-export/experience.jsonl" > "$out/refinements.json"
"${java_cmd[@]}" learning-build "$out/learning" "$out"/{A,B,C,D,E,F}-{0,731}-export > "$out/learning-build.json"
"${java_cmd[@]}" learning-validate "$out/learning" > "$out/learning-validation.json"
printf '%s\n' "$out"
