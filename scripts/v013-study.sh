#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a run directory}
phase=${2:-all}
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1

case "$phase" in all|factory|fit|volume|policy|benchmark|report|seal) ;; *) echo "Invalid v0.13 phase" >&2; exit 2 ;; esac

if [[ "$phase" == seal ]]; then
    test -s "$run/analysis.json" && test -s "$run/observatory.html"
    git rev-parse HEAD > "$run/revision.txt"
    git status --short > "$run/worktree.txt"
    files=(V013_*.md REFERENCES.bib RESEARCH_PROVENANCE.md README.md docs/RESEARCH_LOG.md lean-toolchain
      lean/{Foundation,Audit,ConceptAudit,StructuralAuditV2,Tests}.lean
      src/main/java/genesis/{Derive013,Factory013,Factory012,Interactive013,Mixed012,Policy013,Symbolic013,Words012,LeanVerifier}.java
      src/test/java/genesis/Interactive013Test.java genesis-learning/src/test/java/genesis/learning/Transformer012Test.java
      genesis-learning/src/main/java/genesis/learning/{Campaign013,Fit013,Transformer012}.java
      genesis-observatory/src/main/java/genesis/observatory/{Main,ScalingReport}.java
      scripts/v013-{study.sh,report.py})
    shasum -a 256 "${files[@]}" > "$run/sources.sha256"
    tar -cf "$run/source-files.tar" "${files[@]}"
    { java -version; mvn -version; "${GENESIS_LEAN:-$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean}" --version; } \
        > "$run/toolchain.txt" 2>&1
    manifest=$(mktemp)
    find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$manifest"
    mv "$manifest" "$run/evidence.sha256"
    exit 0
fi

if [[ "$phase" != report ]]; then
    mvn -o -DskipTests package
    mvn -o -f genesis-learning/pom.xml -DskipTests package
fi
engine=genesis-learning/target/genesis-learning.jar:target/genesis.jar
policy() { java -Xmx2200m -cp "$engine" genesis.learning.Campaign013 "$run" "$@"; }
fit() { java -Xmx2200m -cp "$engine" genesis.learning.Fit013 "$run" "$@"; }

if [[ "$phase" == all || "$phase" == factory ]]; then
    java -Xmx2200m -cp "$engine" genesis.Factory013 "$run"
fi
if [[ "$phase" == factory ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == fit ]]; then
    # Caps total 3,000 seconds. Run large fits together to match the study host schedule.
    fit 1m-10k 150
    fit 5m-10k 200
    fit 20m-stability 70
    fit 1m-100k 950 &
    small=$!
    fit 5m-100k 1630 &
    large=$!
    wait "$small"
    wait "$large"
fi
if [[ "$phase" == fit ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == volume ]]; then
    for arm in 1m-10k-current 5m-10k-current 1m-10k-current-seed2; do
        if [[ -f "$run/fit-$arm/complete.json" ]]; then continue; fi
        spent=$(jq -s 'map(last.fitNanos) | (add / 1000000000 | ceil)' "$run"/fit-*/progress.json)
        remaining=$((3000 - spent))
        if (( remaining <= 5 )); then break; fi
        fit "$arm" "$remaining"
    done
fi
if [[ "$phase" == volume ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == policy ]]; then
    if [[ ! -e "$run/policy/registration.json" ]]; then policy reserve; fi
    if [[ ! -e "$run/policy/gate.json" ]]; then policy qualify; fi
    if jq -e '.qualified' "$run/policy/gate.json" >/dev/null; then
        jobs=()
        for arm in synthetic expert rl rl-replay; do
            policy "$arm" &
            jobs+=("$!")
        done
        for pid in "${jobs[@]}"; do wait "$pid"; done
    fi
fi
if [[ "$phase" == policy ]]; then exit 0; fi
if [[ "$phase" == all || "$phase" == benchmark ]]; then
    policy freeze
    for arm in typed lexical beam symbolic retrieval hybrid composition unplanted; do policy "$arm"; done
    if jq -e '.qualified' "$run/policy/gate.json" >/dev/null; then
        for arm in synthetic expert rl rl-replay; do policy "assess-$arm"; done
    fi
    for arm in 1m-10k 5m-10k 1m-100k 5m-100k 1m-10k-current 5m-10k-current 1m-10k-current-seed2; do
        if [[ -f "$run/fit-$arm/progress.json" ]] &&
            jq -e 'any(.[]; .step == 1536)' "$run/fit-$arm/progress.json" >/dev/null; then
            policy "scaling-$arm-matched"
        fi
        if [[ -f "$run/fit-$arm/complete.json" ]]; then policy "scaling-$arm-pass"; fi
    done
    for panel in composition unplanted; do
        policy "transfer-$panel-symbolic"
        if [[ -f "$run/policy/update-rl/round-11.weights" ]]; then policy "transfer-$panel-rl"; fi
        if [[ -f "$run/fit-5m-100k/complete.json" ]]; then policy "transfer-$panel-5m"; fi
    done
    for arm in 1m-100k 1m-10k-current 5m-10k-current; do
        if [[ -f "$run/fit-$arm/complete.json" ]]; then policy "transfer-composition-$arm"; fi
    done
fi
if [[ "$phase" == benchmark ]]; then exit 0; fi
result=$(mktemp "$run/analysis-XXXXXX")
python3 scripts/v013-report.py "$run" > "$result"
mv "$result" "$run/analysis.json"
mvn -o -f genesis-observatory/pom.xml -DskipTests package
page="$run/.observatory-${BASHPID}-${RANDOM}.html"
java -jar genesis-observatory/target/genesis-observatory.jar mathematical-scaling "$page" "$run"
mv "$page" "$run/observatory.html"
