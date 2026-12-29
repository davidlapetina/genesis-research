#!/usr/bin/env bash
set -euo pipefail

out=${1:?Pass the A-F campaign directory}
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
lean_bin=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
jq '.refine=false | .familyPolicy=2' "$out/C.json" > "$out/G.json"
pids=()
for seed in 0 731; do
  (
    name="G-$seed"
    "${java_cmd[@]}" correct-create "$out/$name" "$out/$seed-profile.json" profiles/correction-concepts.json "$out/G.json" > "$out/$name-create.json"
    "${java_cmd[@]}" universe-run "$out/$name" > "$out/$name-first.json"
    "${java_cmd[@]}" universe-run "$out/$name" > "$out/$name-second.json"
    "${java_cmd[@]}" universe-export "$out/$name" "$out/$name-export" > "$out/$name-checkpoint.json"
    "$lean_bin" --trust=0 "$out/$name-export/Corpus.lean"
    "$lean_bin" --trust=0 "$out/$name-export/Corpus.compressed-representation.lean"
    "${java_cmd[@]}" concept-compare "$out/F-$seed-export" "$out/$name-export" > "$out/$name-comparison.json"
  ) > "$out/G-$seed.log" 2>&1 &
  pids+=("$!")
done
for pid in "${pids[@]}"; do wait "$pid"; done
printf '%s\n' "$out"
