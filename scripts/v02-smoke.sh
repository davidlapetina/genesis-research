#!/usr/bin/env bash
set -euo pipefail

mkdir -p runs
out=$(mktemp -d "$PWD/runs/v02-XXXXXXXX")
java_cmd=(java -Xmx256m -jar "${GENESIS_CORE_JAR:-target/genesis.jar}")
lean_bin=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
cp profiles/bounded.json "$out/portfolio-size.json"
jq '.strategy = "NORMALIZE"' profiles/bounded.json > "$out/normalize-size.json"
jq '.ranking = "INTEREST"' profiles/bounded.json > "$out/portfolio-interest.json"

# Compare at equal decision budgets. The third profile changes ranking only
# relative to portfolio-size, preserving the grammar and proof portfolio.
for name in normalize-size portfolio-size portfolio-interest; do
  "${java_cmd[@]}" experiment-create "$out/$name" "$out/$name.json" > "$out/$name-create.json"
  "${java_cmd[@]}" universe-run "$out/$name" 22 > "$out/$name-run.json"
  jq -e '.sessionWork.eventCount == 22' "$out/$name-run.json"
  "${java_cmd[@]}" universe-export "$out/$name" "$out/$name-export" > "$out/$name-export.json"
  "${java_cmd[@]}" dataset-validate "$out/$name-export" > "$out/$name-dataset.json"
done
"${java_cmd[@]}" experiment-compare "$out/normalize-size-export" "$out/portfolio-size-export" > "$out/proof-comparison.json"
"${java_cmd[@]}" experiment-compare "$out/portfolio-size-export" "$out/portfolio-interest-export" > "$out/ranking-comparison.json"
jq -e '.matchedBudgets' "$out/proof-comparison.json" "$out/ranking-comparison.json"

"${java_cmd[@]}" experiment-create "$out/interest-resumed" "$out/portfolio-interest.json" > "$out/interest-resumed-create.json"
"${java_cmd[@]}" universe-run "$out/interest-resumed" 11 > "$out/interest-resumed-first.json"
"${java_cmd[@]}" universe-resume "$out/interest-resumed" 11 > "$out/interest-resumed-second.json"
jq -e '.sessionWork.eventCount == 22 and .sessionWork.replayedEvents == 11' "$out/interest-resumed-second.json"
for name in portfolio-interest interest-resumed; do
  jq -c 'del(.universe,.session,.parent,.decision.costs.decisionMillis,.decision.costs.verificationMillis,
    .decision.costs.proofNanos,.decision.costs.retrievalNanos,.decision.verification.elapsedMillis)
    | if .decision == null then . else
       .decision.outcomes.usedLemmas |= map(del(.session)) |
       .decision.outcomes.auditedGeneratedDependencies |= map(del(.session)) end' \
    "$out/$name"/ledger/*.json > "$out/$name-semantic.jsonl"
done
cmp "$out/portfolio-interest-semantic.jsonl" "$out/interest-resumed-semantic.jsonl"

# Finish the first epoch, then run two more with the same accumulated corpus.
for epoch in 1 2 3; do
  "${java_cmd[@]}" universe-run "$out/portfolio-size" > "$out/epoch-$epoch.json"
  jq -e --argjson epoch "$epoch" '.epoch == $epoch and .sessionWork.status == "complete"' "$out/epoch-$epoch.json"
done
"${java_cmd[@]}" universe-export "$out/portfolio-size" "$out/growth-export" > "$out/growth-export.json"
"${java_cmd[@]}" dataset-validate "$out/growth-export" > "$out/growth-dataset.json"
"$lean_bin" --trust=0 "$out/growth-export/Corpus.lean"
jq -e '.definitions >= 2 and .theorems > 8 and .crossEpochProofs > 0 and
  .maxDependencyDepth > 1 and .trainingExamples > 22 and .proofMethods["verified-instance"] > 0 and
  .canonicalDuplicatesSuppressed > 0 and .previouslySettledSuppressed > 0' \
  "$out/growth-export/metrics.json"
name=$(jq -r '.influential[0].label' "$out/growth-export/graph.json")
"${java_cmd[@]}" universe-lineage "$out/portfolio-size" "$name" > "$out/lineage.json"
jq -e '.depth > 0 and (.dependents | length > 0)' "$out/lineage.json"
"${java_cmd[@]}" universe-benchmark "$out/portfolio-size" "$out/restore-benchmark" > "$out/restore-benchmark.json"
jq -e '(.samples | length) == 4 and all(.samples[]; .declarations > 0 and .totalNanos > 0)' "$out/restore-benchmark.json"
cp -R "$out/portfolio-size-export" "$out/damaged-dataset"
printf '\n{}\n' >> "$out/damaged-dataset/training.jsonl"
if "${java_cmd[@]}" dataset-validate "$out/damaged-dataset" > "$out/damaged-dataset.log" 2>&1; then exit 1; fi
rg -q 'Dataset file hash mismatch' "$out/damaged-dataset.log"
printf '%s\n' "$out"
