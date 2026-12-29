#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a run directory}
stage=${2:?Supply pack, recover, fresh, transfer, skeptic, reserve, fit, assess, report, observatory or seal}
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
mkdir -p "$run"
case "$stage" in
  pack|recover|fresh|transfer|skeptic|reserve|fit|assess)
    mvn -o -DskipTests package ;;
esac
case "$stage" in
  reserve|fit|assess)
    mvn -o -f genesis-learning/pom.xml -DskipTests package ;;
esac
engine=genesis-learning/target/genesis-learning.jar:target/genesis.jar
case "$stage" in
  pack) java -Xmx1400m -cp target/genesis.jar genesis.Storage015 "$run/corpus" ;;
  recover) java -Xmx1400m -cp target/genesis.jar genesis.Storage015 "$run/corpus" recover ;;
  fresh) java -Xmx1000m -cp target/genesis.jar genesis.Fresh015 "$run" ;;
  transfer) java -Xmx1000m -cp target/genesis.jar genesis.Multiverse015 "$run" ;;
  skeptic) java -Xmx1000m -cp target/genesis.jar genesis.Multiverse015 "$run" skeptic ;;
  reserve) java -Xmx1200m -cp "$engine" genesis.learning.Fit015 "$run" reserve ;;
  fit) java -Xmx1500m -cp "$engine" genesis.learning.Fit015 "$run" train ;;
  assess)
    java -Xmx1200m -cp "$engine" genesis.learning.Fit015 "$run" assess v014
    if [[ -f runs/v013-scale/fit-5m-100k/step-12551.weights ]]; then
      java -Xmx1200m -cp "$engine" genesis.learning.Fit015 "$run" assess v013
    fi
    if [[ -f "$run/fit/progress.json" ]]; then
      last=$(jq -r 'last.step' "$run/fit/progress.json")
      while IFS= read -r endpoint; do
        if [[ "$endpoint" == 3072 || "$endpoint" == 6144 || "$endpoint" == "$last" ]] && [[ "$endpoint" != 0 ]]; then
          java -Xmx1200m -cp "$engine" genesis.learning.Fit015 "$run" assess "$endpoint"
        fi
      done < <(jq -r '.[].step' "$run/fit/progress.json")
    fi ;;
  report)
    tmp=$(mktemp "$run/analysis-XXXXXX")
    python3 scripts/v015-report.py "$run" > "$tmp"
    mv "$tmp" "$run/analysis.json" ;;
  observatory)
    mvn -o -f genesis-observatory/pom.xml -DskipTests package
    page="$run/.observatory-${BASHPID}-${RANDOM}.html"
    java -jar genesis-observatory/target/genesis-observatory.jar multiverse "$page" "$run"
    mv "$page" "$run/observatory.html" ;;
  seal)
    test -s "$run/analysis.json" && test -s "$run/observatory.html"
    git rev-parse HEAD > "$run/revision.txt"
    git status --short > "$run/worktree.txt"
    sources=(V015_*.md REFERENCES.bib RESEARCH_PROVENANCE.md README.md docs/RESEARCH_LOG.md lean-toolchain
      lean/{Foundation,StructuralAuditV2}.lean src/main/java/genesis/{Storage015,Fresh015,Panel015,Multiverse015,Native015,Factory013,Policy013}.java
      genesis-learning/src/main/java/genesis/learning/Fit015.java
      genesis-observatory/src/main/java/genesis/observatory/{Main,MultiverseReport}.java scripts/v015-{study.sh,report.py})
    shasum -a 256 "${sources[@]}" > "$run/sources.sha256"
    tar -cf "$run/source-files.tar" "${sources[@]}"
    { java -version; mvn -version; "${GENESIS_LEAN:-$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean}" --version; } \
        > "$run/toolchain.txt" 2>&1
    tmp=$(mktemp)
    find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$tmp"
    mv "$tmp" "$run/evidence.sha256" ;;
  *) exit 2 ;;
esac
