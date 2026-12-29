#!/usr/bin/env bash
set -euo pipefail

pilot=${1:?Pass the Java pilot run directory}
py=${GENESIS_PYTHON:-python3.13}
if [[ ! -f "$pilot/dataset/dataset.json" ]]; then
  "$py" model/data.py build "$pilot" "$pilot/dataset"
fi
"$py" model/policy.py train "$pilot/dataset" "$pilot/checkpoint-6" --epochs 6
"$py" model/policy.py train "$pilot/dataset" "$pilot/checkpoint-12" --epochs 6 --parent "$pilot/checkpoint-6"
"$py" model/policy.py train "$pilot/dataset" "$pilot/checkpoint-12-continuous" --epochs 12
"$py" model/policy.py compare-checkpoints "$pilot/checkpoint-12" "$pilot/checkpoint-12-continuous" > "$pilot/replay-check.json"
jq -n --slurpfile first "$pilot/checkpoint-6/checkpoint.json" --slurpfile second "$pilot/checkpoint-12/checkpoint.json" '
  [$first[0],$second[0]] | map({epoch, weights: .weightsSha256, chosenUtility: .metrics[-1].validation.meanChosenUtility,
    loss: .metrics[-1].validation.meanLoss}) as $models
  | ($models | max_by([.chosenUtility, -.loss])) as $selected
  | {candidates:$models, selectedEpoch:$selected.epoch, selectedWeights:$selected.weights,
    selection:"maximum mean observed validation utility, then minimum loss", testAccessed:false}
' > "$pilot/model-selection.json"
checkpoint="$pilot/checkpoint-$(jq -er .selectedEpoch "$pilot/model-selection.json")"
for split in engineering validation test; do
  "$py" model/policy.py evaluate "$pilot/dataset" "$checkpoint" "$pilot/$split-evaluation.json"     --split "$split" --selection "$pilot/model-selection.json"
done
