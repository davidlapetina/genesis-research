#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply the v0.17 run directory}
stage=${2:?Supply a stage}
mkdir -p "$run"
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
old=runs/v016-amplification
archive=runs/v015-multiverse
old_core="$old/build/core.jar:$archive/resumable-core.jar"
old_learner="$archive/final-learner.jar"
old_observatory="$old/build/observatory.jar:$archive/observatory.jar"
core="$run/build/core.jar:$old_core"
learner="$run/build/learning.jar:$old_learner:$core"
observatory="$run/build/observatory.jar:$old_observatory"

run_core() { java -Xmx2800m -cp "$core" "$@"; }
run_learning() { java -Xmx2400m -cp "$learner" "$@"; }
check_artifact() {
    local file=$1 manifest=$2 expected actual
    expected=$(awk -v path="$file" '$2 == path {print $1}' "$manifest")
    actual=$(shasum -a 256 "$file")
    [[ -n "$expected" && "${actual%% *}" == "$expected" ]]
}

case "$stage" in
  build)
    check_artifact "$old/build/core.jar" "$old/evidence.sha256"
    check_artifact "$old/build/observatory.jar" "$old/evidence.sha256"
    for artifact in resumable-core.jar final-learner.jar observatory.jar; do
      check_artifact "$archive/$artifact" "$archive/evidence.sha256"
    done
    mkdir -p "$run/build"
    temp=$(mktemp -d "$run/build/classes-XXXXXX")
    mkdir -p "$temp"/{core,learning,observatory}
    javac --release 21 -cp "$old_core" -d "$temp/core" \
      src/main/java/genesis/{Study017,Frontier017,Holes017,Plans017,Semantic017,Challenges017,Lab017,LabServer017,LabStudy017}.java
    javac --release 21 -cp "$old_learner" -d "$temp/learning" \
      genesis-learning/src/main/java/genesis/learning/{Fit017,Learn017,LabLaunch017}.java
    javac --release 21 -cp "$old_observatory" -d "$temp/observatory" \
      genesis-observatory/src/main/java/genesis/observatory/{Main,ConstructionReport017}.java
    for module in core learning observatory; do
      jar --create --file "$temp/$module.jar" -C "$temp/$module" .
      mv "$temp/$module.jar" "$run/build/$module.jar"
    done ;;
  reserve) run_core genesis.Study017 "$run" ;;
  train|assess|frontier) run_learning genesis.learning.Fit017 "$run" "$stage" "${3:-broad}" "${4:-0}" ;;
  frontier-reserve) run_core genesis.Frontier017 "$run" ;;
  semantic) run_core genesis.Semantic017 "$run" ;;
  infill) run_core genesis.Holes017 "$run" ;;
  symbolic) run_core genesis.Holes017 "$run" "${3:?Supply cohort}" "${4:?Supply arm}" ;;
  constructor-train) run_learning genesis.learning.Learn017 "$run" ;;
  constructor-assess) run_learning genesis.learning.Learn017 "$run" "${3:?Supply cohort}" "${4:?Supply arm}" ;;
  lab) run_learning genesis.learning.LabLaunch017 "$run" serve "${3:-8097}" ;;
  lab-compare) run_learning genesis.learning.LabLaunch017 "$run" compare ;;
  lab-optimized) run_learning genesis.learning.LabLaunch017 "$run" strongest ;;
  challenge) run_learning genesis.learning.LabLaunch017 "$run" challenge ;;
  report)
    tmp=$(mktemp "$run/analysis-XXXXXX")
    python3 scripts/v017-report.py "$run" > "$tmp"
    mv "$tmp" "$run/analysis.json"
    page="$run/.observatory-$$-$RANDOM.html"
    java -cp "$observatory" genesis.observatory.Main constructive-study "$page" "$run"
    mv "$page" "$run/observatory.html" ;;
  watch)
    arm=${3:?Supply arm}
    status="$run/fit-$arm/status.json"
    progress="$run/fit-$arm/progress.json"
    until [[ -s "$progress" && -s "$run/frontier/allowance.json" ]]; do sleep 30; done
    while :; do
      while IFS= read -r step; do
        [[ "$step" == 0 ]] && continue
        if [[ ! -s "$run/policy/$arm-$step-familiar/trials.json" || ! -s "$run/policy/$arm-$step-hard/trials.json" ]]; then
          run_learning genesis.learning.Fit017 "$run" assess "$arm" "$step"
        fi
        if [[ ! -s "$run/frontier/$arm-$step-trials/trials.json" ]]; then
          run_learning genesis.learning.Fit017 "$run" frontier "$arm" "$step"
        fi
      done < <(jq -r '.[]|select(.assess)|.step' "$progress")
      if [[ -s "$status" ]]; then
        last=$(jq -er '[.[]|select(.assess)]|last.step' "$progress")
        if [[ -s "$run/frontier/$arm-$last-trials/trials.json" && -s "$run/policy/$arm-$last-hard/trials.json" ]]; then break; fi
      fi
      sleep 30
    done ;;
  *) exit 2 ;;
esac
