#!/usr/bin/env bash
set -euo pipefail

mkdir -p runs
out=$(mktemp -d "$PWD/runs/v031-collection-XXXXXXXX")
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
resume_prefix=${GENESIS_COLLECTION_RESUME_PREFIX:-}
target=${GENESIS_ROWS_PER_UNIVERSE:-1000}
count=${GENESIS_COLLECTION_UNIVERSES:-10}
parallelism=${GENESIS_COLLECTION_PARALLELISM:-4}
if (( target < 1 || count < 1 || parallelism < 1 )); then exit 2; fi

collect() {
  local number=$1 dir="$out/u-$1"
  local policy=$(( 1 + (number - 1) % 3 ))
  jq --argjson seed "$(( 7919 * number ))" '.budget.seed=$seed | .budget.rounds=8 |
    .budget.termSize=7 | .budget.candidatesPerRound=240 | .budget.proofsPerRound=7 |
    .baseSize=4 | .stepSize=5 | .definitionProposals=256' profiles/bounded.json > "$dir-profile.json"
  jq --argjson family "$policy" '.guided=false | .refine=false | .familyPolicy=$family'     profiles/proof-guided.json > "$dir-correction.json"
  jq --argjson family "$policy" '.functionArities=[$family] | .window=(8+$family) |
    .predicates=($family==1) | .relations=($family==2) | .quantified=($family==3) |
    .inductive=($family!=1)' profiles/correction-concepts.json > "$dir-concepts.json"
  local decisions=0 previous=-1 first_session=1
  if [[ -n "$resume_prefix" && -d "$resume_prefix/u-$number" ]]; then
    for kind in profile concepts correction; do
      cmp "$dir-$kind.json" "$resume_prefix/u-$number-$kind.json"
    done
    cp -R "$resume_prefix/u-$number" "$dir"
    "${java_cmd[@]}" universe-checkpoint "$dir" > "$dir-recovered.json"
    decisions=$(jq -er '.work.decisions' "$dir-recovered.json")
    first_session=2
  else
    "${java_cmd[@]}" correct-create "$dir" "$dir-profile.json" "$dir-concepts.json" "$dir-correction.json" > "$dir-create.json"
  fi
  for ((session=first_session; session<=4 && decisions<target; session++)); do
    "${java_cmd[@]}" universe-run "$dir" "$(( target - decisions ))" > "$dir-session-$session.json"
    decisions=$(jq -r '.checkpoint.work.decisions' "$dir-session-$session.json")
    if (( decisions >= target || decisions == previous )); then break; fi
    previous=$decisions
  done
  "${java_cmd[@]}" universe-export "$dir" "$dir-export" > "$dir-checkpoint.json"
}

pids=()
exports=()
for ((n=1; n<=count; n++)); do
  (collect "$n") > "$out/u-$n.log" 2>&1 &
  pids+=("$!")
  exports+=("$out/u-$n-export")
  if (( ${#pids[@]} == parallelism )); then
    for pid in "${pids[@]}"; do wait "$pid"; done
    pids=()
  fi
done
for pid in ${pids[@]+"${pids[@]}"}; do wait "$pid"; done
"${java_cmd[@]}" learning-build "$out/learning" "${exports[@]}" > "$out/learning-build.json"
"${java_cmd[@]}" learning-validate "$out/learning" > "$out/learning-validation.json"
printf '%s\n' "$out"
