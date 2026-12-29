#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply the v0.16 run directory}
stage=${2:?Supply build, reserve, train, assess, watch, control, audit, scale, million, abstraction, skeptic, refinement, selector-corpus, selector-fit, report, await-completion or seal}
mkdir -p "$run"
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
prior=runs/v015-multiverse
core="$run/build/core.jar:$prior/resumable-core.jar"
learning="$run/build/learning.jar:$prior/final-learner.jar"
observatory="$run/build/observatory.jar:$prior/observatory.jar"

java_core() { java -Xmx2200m -cp "$core" "$@"; }
java_learning() { java -Xmx1500m -cp "$learning:$core" "$@"; }
control_status() {
  local tmp
  tmp=$(mktemp "$run/control-status-XXXXXX")
  jq -n --arg status "$1" '{status:$status}' > "$tmp"
  mv "$tmp" "$run/fit-control-status.json"
}
report() {
  local data page
  data=$(mktemp "$run/analysis-XXXXXX")
  python3 scripts/v016-report.py "$run" > "$data"
  mv "$data" "$run/analysis.json"
  if [[ -s "$run/amplification.json" ]]; then
    page="$run/.observatory-$$-$RANDOM.html"
    java -cp "$observatory" genesis.observatory.Main amplification "$page" "$run"
    mv "$page" "$run/observatory.html"
  fi
}

case "$stage" in
  build)
    # Bootstrap against the already authenticated and pinned shaded jars.
    (cd "$prior" && test -s resumable-core.jar && test -s final-learner.jar && test -s observatory.jar)
    for artifact in resumable-core.jar final-learner.jar observatory.jar; do
      expected=$(awk -v path="$prior/$artifact" '$2 == path { print $1 }' "$prior/evidence.sha256")
      actual=$(shasum -a 256 "$prior/$artifact")
      [[ -n "$expected" && "${actual%% *}" == "$expected" ]]
    done
    mkdir -p "$run/build"
    staging=$(mktemp -d "$run/build/classes-XXXXXX")
    mkdir -p "$staging"/{core,learning,observatory}
    javac --release 21 -cp "$prior/resumable-core.jar" -d "$staging/core" \
      src/main/java/genesis/{Panel016,Scale016,Deduction016,Amplification016,Skeptic016,SelectorCorpus016,Refine016,Compression016,ClosedTransfer016,VolumeIndex016}.java
    javac --release 21 -cp "$prior/final-learner.jar" -d "$staging/learning" \
      genesis-learning/src/main/java/genesis/learning/{Fit016,Select016}.java
    javac --release 21 -cp "$prior/observatory.jar" -d "$staging/observatory" \
      genesis-observatory/src/main/java/genesis/observatory/{Main,AmplificationReport}.java
    for module in core learning observatory; do
      jar --create --file "$staging/$module.jar" -C "$staging/$module" .
      mv "$staging/$module.jar" "$run/build/$module.jar"
    done ;;
  reserve) java_core genesis.Panel016 "$run" ;;
  train) java_learning genesis.learning.Fit016 "$run" train "${3:-continued}" ;;
  assess) java_learning genesis.learning.Fit016 "$run" assess "${3:-continued}" "${4:-0}" ;;
  audit) java_learning genesis.learning.Fit016 "$run" audit ;;
  scale) java_core genesis.Scale016 "$run" ;;
  million) java_core genesis.Scale016 "$run" million ;;
  index) java_core genesis.VolumeIndex016 "$run" ;;
  abstraction) java_core genesis.Amplification016 "$run" ;;
  skeptic) java_core genesis.Skeptic016 "$run" ;;
  refinement) java_core genesis.Refine016 "$run" ;;
  refactoring) java_core genesis.Compression016 "$run" ;;
  closed-transfer) java_core genesis.ClosedTransfer016 "$run" ;;
  selector-corpus) java_core genesis.SelectorCorpus016 "$run" ;;
  selector-fit) java_learning genesis.learning.Select016 "$run" ;;
  report) report ;;
  watch)
    arm=${3:-continued}
    progress="$run/fit-$arm/progress.json"
    status="$run/fit-$arm/status.json"
    while :; do
      if [[ -s "$progress" ]]; then
        while IFS= read -r step; do
          if [[ ! -s "$run/policy/$arm-$step-familiar/trials.json" || ! -s "$run/policy/$arm-$step-composition/trials.json" ]]; then
            java_learning genesis.learning.Fit016 "$run" assess "$arm" "$step"
            report
          fi
        done < <(jq -r '.[] | select(.assess) | .step' "$progress")
      fi
      report
      if [[ -s "$status" ]]; then break; fi
      sleep 30
    done ;;
  control)
    registration=$(shasum -a 256 V016_CONTROL_EXECUTION.md)
    [[ "${registration%% *}" == 73575fd3333effb4bdbc7d81a11789211d57ac823d86ab6c967caba98dcd989d ]]
    control_status WAITING_FOR_PRIMARY
    until [[ -s "$run/fit-continued/status.json" ]]; do sleep 30; done
    spent=$(jq -r 'last.elapsedNanos' "$run/fit-continued/progress.json")
    available=$(df -k "$run" | awk 'END {print $4}')
    if ! jq -e '.stop == "PASS_COMPLETE" and .roots == .target' "$run/fit-continued/status.json" >/dev/null ||
      [[ "$spent" -gt 14400000000000 || "$available" -lt 16777216 ]]; then
      printf '%s\n' 'Random control resource or primary-pass gate did not qualify.'
      control_status RESOURCE_GATE_CLOSED
      exit 0
    fi
    jq -e --slurpfile planned "$run/epoch-audit.json" 'last | .coverage == $planned[0].orderedCoverage and .proofTokens == $planned[0].proofTokens and .totalTokens == $planned[0].targetTokens' \
      "$run/fit-continued/progress.json" >/dev/null
    control_status ACTIVE
    bash "$0" "$run" watch random &
    watcher=$!
    if bash "$0" "$run" train random && wait "$watcher"; then
      control_status COMPLETE
    else
      kill "$watcher" 2>/dev/null || true
      control_status ERROR
      exit 1
    fi ;;
  await-completion)
    audit="$run-seal-audit"
    mkdir -p "$audit"
    while :; do
      if [[ -s "$run/fit-random/status.json" ]]; then
        random_step=$(jq -er '[.[] | select(.assess)] | last.step' "$run/fit-random/progress.json")
        if [[ -s "$run/policy/random-$random_step-familiar/trials.json" &&
              -s "$run/policy/random-$random_step-composition/trials.json" ]]; then
          control_status COMPLETE
        fi
      elif rg -q 'Random control resource or primary-pass gate did not qualify' "$run/logs/random-control.log"; then
        control_status RESOURCE_GATE_CLOSED
      fi
      if [[ -s "$run/fit-continued/status.json" && -s "$run/fit-control-status.json" && -s "$run/scaling-million/summary.json" ]] &&
        jq -e '.status == "COMPLETE" or .status == "RESOURCE_GATE_CLOSED"' "$run/fit-control-status.json" >/dev/null &&
        jq -e '.status != "RUNNING"' "$run/scaling-million/summary.json" >/dev/null; then
        bash "$0" "$run" seal
        shasum -a 256 -c "$run/sources.sha256" > "$audit/sources.log"
        shasum -a 256 -c "$run/evidence.sha256" > "$audit/evidence.log"
        wc -l "$audit"/{sources,evidence}.log
        break
      fi
      sleep 30
    done ;;
  seal)
    jq -e '.stop == "PASS_COMPLETE" and .roots == .target' "$run/fit-continued/status.json" >/dev/null
    jq -e '.status != "RUNNING"' "$run/scaling-million/summary.json" >/dev/null
    indexed=$(shasum -a 256 "$run/million-dataset.json")
    [[ "${indexed%% *}" == "$(jq -er .manifest "$run/million-index-audit.json")" ]]
    jq -e '.status == "COMPLETE" or .status == "RESOURCE_GATE_CLOSED"' "$run/fit-control-status.json" >/dev/null
    jq -e --slurpfile planned "$run/epoch-audit.json" 'last | .coverage == $planned[0].orderedCoverage and .proofTokens == $planned[0].proofTokens and .totalTokens == $planned[0].targetTokens' \
      "$run/fit-continued/progress.json" >/dev/null
    if [[ -s "$run/fit-random/status.json" ]] && jq -e '.stop == "PASS_COMPLETE"' "$run/fit-random/status.json" >/dev/null; then
      jq -e --slurpfile planned "$run/epoch-audit.json" 'last | .coverage == $planned[0].orderedCoverage and .proofTokens == $planned[0].proofTokens and .totalTokens == $planned[0].targetTokens' \
        "$run/fit-random/progress.json" >/dev/null
    fi
    python3 scripts/v016-report.py "$run" --finalize >/dev/null
    report
    git rev-parse HEAD > "$run/revision.txt"
    git status --short > "$run/worktree.txt"
    sources=(V016_*.md REFERENCES.bib RESEARCH_PROVENANCE.md README.md docs/RESEARCH_LOG.md lean-toolchain
      lean/{Foundation,StructuralAuditV2}.lean src/main/java/genesis/{Panel016,Scale016,Deduction016,Amplification016,Skeptic016,Refine016,Compression016,ClosedTransfer016,VolumeIndex016,SelectorCorpus016}.java
      src/test/java/genesis/Deduction016Test.java genesis-learning/src/main/java/genesis/learning/{Fit016,Select016}.java
      genesis-observatory/src/main/java/genesis/observatory/{Main,AmplificationReport}.java scripts/v016-{study.sh,report.py,backup.sh,replay.sh})
    shasum -a 256 "${sources[@]}" > "$run/sources.sha256"
    tar -cf "$run/source-files.tar" "${sources[@]}"
    tmp=$(mktemp)
    find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$tmp"
    mv "$tmp" "$run/evidence.sha256" ;;
  *) exit 2 ;;
esac
