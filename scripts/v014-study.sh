#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a development run directory}
phase=${2:-all}
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
case "$phase" in all|factory|scale-gate|continue-scale|fit|study|assessment|experience|policy|report|seal) ;; *) exit 2 ;; esac
mkdir -p "$run"

if [[ "$phase" == all || "$phase" == factory ]]; then
    mvn -o -DskipTests package
    java -Xmx2200m -cp target/genesis.jar genesis.Factory014 "$run" "${3:-100000}"
fi
if [[ "$phase" == all || "$phase" == scale-gate ]]; then
    if [[ ! -e "$run/tranche-100k.json" ]]; then cp "$run/factory-summary.json" "$run/tranche-100k.json"; fi
    if [[ ! -e "$run/continuation-qualified.json" ]]; then
        python3 scripts/v014-report.py "$run" --scale-only > "$run/scale-analysis.json"
        sha=$(shasum -a 256 "$run/tranche-100k.json" | cut -d' ' -f1)
        jq --arg hash "$sha" '. + {trancheDigest:$hash}' "$run/scale-analysis.json" > "$run/continuation-qualified.json"
    fi
fi
if [[ "$phase" == all || "$phase" == continue-scale ]]; then
    mvn -o -DskipTests package
    if jq -e '.approved' "$run/continuation-qualified.json" >/dev/null; then
        java -Xmx2200m -cp target/genesis.jar genesis.Factory014 "$run" 1000000
    elif jq -e '.localApproved' "$run/continuation-qualified.json" >/dev/null; then
        java -Xmx2200m -cp target/genesis.jar genesis.Factory014 "$run" 250000
    fi
fi
if [[ "$phase" == factory || "$phase" == scale-gate || "$phase" == continue-scale ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == fit || "$phase" == study || "$phase" == assessment || "$phase" == experience || "$phase" == policy ]]; then
    mvn -o -DskipTests package
    mvn -o -f genesis-learning/pom.xml -DskipTests package
fi
engine=genesis-learning/target/genesis-learning.jar:target/genesis.jar
study() { java -Xmx2200m -cp "$engine" genesis.learning.Study014 "$run" "$1"; }
if [[ "$phase" == all || "$phase" == fit ]]; then
    java -Xmx2200m -cp "$engine" genesis.learning.Fit014 "$run" calibrate
    for seed in 140513 140657; do
        for arm in C D E; do java -Xmx2200m -cp "$engine" genesis.learning.Fit014 "$run" "$arm" "$seed"; done
    done
fi
if [[ "$phase" == fit ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == study ]]; then
    for mode in reserve calibrate historical current search-width search-policy search-value cycle-1 cycle-2; do study "$mode"; done
fi
if [[ "$phase" == study ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == assessment ]]; then
    for seed in 140513 140657; do
        for arm in C D E; do study "fit-$arm-$seed"; done
    done
    study qualify
fi
if [[ "$phase" == assessment ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == experience ]]; then
    study adapt
    java -Xmx2200m -cp "$engine" genesis.Experience014 "$run"
fi
if [[ "$phase" == experience ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == policy ]]; then
    if jq -e '.qualified | length > 0' "$run/competence-gate.json" >/dev/null; then
        policy() { java -Xmx1700m -cp "$engine" genesis.learning.Policy014 "$run" "$1"; }
        policy reserve
        jobs=()
        for arm in synthetic expert rl rl-replay; do
            policy "$arm" &
            jobs+=("$!")
        done
        result=0
        for pid in "${jobs[@]}"; do wait "$pid" || result=1; done
        (( result == 0 )) || exit "$result"
        policy assess
        study policy-reference-v012
        study policy-reference-v013
    fi
fi
if [[ "$phase" == policy ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == report ]]; then
    tmp=$(mktemp "$run/analysis-XXXXXX")
    python3 scripts/v014-report.py "$run" > "$tmp"
    mv "$tmp" "$run/analysis.json"
fi
if [[ "$phase" == seal ]]; then
    test -s "$run/analysis.json"
    git rev-parse HEAD > "$run/revision.txt"
    git status --short > "$run/worktree.txt"
    files=(V014_*.md REFERENCES.bib RESEARCH_PROVENANCE.md README.md docs/RESEARCH_LOG.md lean-toolchain
        src/main/java/genesis/{Derive013,Factory013,Factory014,Role014,Forward014,Experience014,Interactive013,Policy013}.java
        genesis-learning/src/main/java/genesis/learning/{Fit014,Study014,Policy014,Campaign013,Transformer012}.java scripts/v014-{study.sh,report.py})
    shasum -a 256 "${files[@]}" > "$run/sources.sha256"
    tar -cf "$run/source-files.tar" "${files[@]}"
    { java -version; mvn -version; "${GENESIS_LEAN:-$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean}" --version; } \
        > "$run/toolchain.txt" 2>&1
    tmp=$(mktemp)
    find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$tmp"
    mv "$tmp" "$run/evidence.sha256"
fi
