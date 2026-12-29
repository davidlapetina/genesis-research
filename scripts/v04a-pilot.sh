#!/usr/bin/env bash
set -euo pipefail

mkdir -p runs
out=$(mktemp -d "$PWD/runs/v04a-pilot-XXXXXXXX")
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
width=${GENESIS_WIDTH:-14}
states=${GENESIS_STATES:-5}
first_replicate=${GENESIS_FIRST_REPLICATE:-0}
replicates=${GENESIS_REPLICATES:-1}
if (( $# == 0 )); then set -- 0 1 4 6 8 11; fi
exports=()
pids=()

run_family() {
  local variant=$1 replicate=$2 seed=$((6143+811*variant+1009*replicate))
  local name="family-$1-$2"
  "${java_cmd[@]}" family-create "$out/$name" "$seed" "$variant" > "$out/$name-created.json"
  "${java_cmd[@]}" universe-run "$out/$name" > "$out/$name-epoch-1.json"
  "${java_cmd[@]}" universe-run "$out/$name" > "$out/$name-epoch-2.json"
  "${java_cmd[@]}" universe-export "$out/$name" "$out/$name-export" > "$out/$name-export.json"
  "${java_cmd[@]}" policy-collect "$out/$name" "$out/$name-lab" "$seed" "$width" "$states" > "$out/$name-lab.json"
}

for variant in "$@"; do
  for ((replicate=first_replicate; replicate<first_replicate+replicates; replicate++)); do
    (run_family "$variant" "$replicate") > "$out/family-$variant-$replicate.log" 2>&1 &
    pids+=("$!")
    exports+=("$out/family-$variant-$replicate-export")
    if (( ${#pids[@]} == 3 )); then
      for pid in "${pids[@]}"; do wait "$pid"; done
      pids=()
    fi
  done
done
for pid in ${pids[@]+"${pids[@]}"}; do wait "$pid"; done
"${java_cmd[@]}" learning-build "$out/trajectory-learning" "${exports[@]}" > "$out/trajectory-validation.json"
printf '%s\n' "$out"
