#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a run directory}
phase=${2:-all}
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1

mvn -o -DskipTests package
mvn -o -f genesis-learning/pom.xml -DskipTests package
engine=target/genesis.jar:genesis-learning/target/genesis-learning.jar

if [[ "$phase" == all || "$phase" == factory ]]; then
    java -Xmx2g -cp "$engine" genesis.Factory012 "$run"
fi
if [[ "$phase" == factory ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == fit ]]; then
    java -Xmx2g -cp "$engine" genesis.learning.Fit012 "$run"
fi
if [[ "$phase" == fit ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == development ]]; then
    java -Xmx2g -cp "$engine" genesis.learning.ProofRun012 "$run" register
    for arm in random pretrained assisted grounded fallback-library unplanted-rollout; do
        java -Xmx2g -cp "$engine" genesis.learning.ProofRun012 "$run" "$arm"
    done
    if [[ ! -e "$run/neural-statement-samples.json" ]]; then
        java -Xmx2g -cp "$engine" genesis.learning.ProofRun012 "$run" sample-statements
    fi
    if [[ ! -e "$run/reinforcement/gate.json" ]]; then
        java -Xmx1g -cp "$engine" genesis.learning.Reward012 "$run"
    fi
fi
if [[ "$phase" == all || "$phase" == capacity ]]; then
    for arm in 5m 20m-profile; do
        java -Xmx2g -cp "$engine" genesis.learning.Capacity012 "$run" "$arm" ||
            jq -e '.status == "FIT_FAILED"' "$run/capacity-$arm/outcome.json" >/dev/null
    done
    if [[ -e "$run/fit/selection.json" ]] && jq -e '.actualUpdates == 3072' "$run/capacity-5m/outcome.json" >/dev/null; then
        for arm in proof-small proof-5m; do
            java -Xmx2g -cp "$engine" genesis.learning.ProofRun012 "$run" "$arm"
        done
    fi
fi
if [[ "$phase" != all && "$phase" != development && "$phase" != capacity && "$phase" != report ]]; then
    echo "Expected all, factory, fit, development, capacity or report" >&2
    exit 2
fi
python3 scripts/v012-report.py "$run" > "$run/analysis.json"
mvn -o -f genesis-observatory/pom.xml -DskipTests package
if [[ ! -e "$run/observatory.html" ]]; then
    java -jar genesis-observatory/target/genesis-observatory.jar pretraining-scale "$run/observatory.html" "$run"
fi
git rev-parse HEAD > "$run/revision.txt"
git status --short > "$run/worktree.txt"
shasum -a 256 V012_{RESEARCH_PROTOCOL,TRAINING_REGISTRATION,CAPACITY_REGISTRATION,PROOF_COMPARISON_ADDENDUM}.md lean-toolchain \
    src/main/java/genesis/{Factory012,Mixed012,Words012,Evaluate012}.java \
    genesis-learning/src/main/java/genesis/learning/{Transformer012,Fit012,Capacity012,ProofRun012,Reward012}.java \
    genesis-observatory/src/main/java/genesis/observatory/ScaleReport.java \
    scripts/v012-{study.sh,report.py} > "$run/sources.sha256"
find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$run/evidence.sha256"
shasum -a 256 -c "$run/evidence.sha256"
