#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply the v0.17 run directory}
audit="$run-seal-audit"
mkdir -p "$audit"
while :; do
  if [[ -s "$run/fit-broad/status.json" && -s "$run/fit-replay/status.json" &&
        -s "$run/laboratory-comparison/results.json" && -s "$run/challenges/outcomes.json" &&
        -s "$run/proof-depth.json" && -s "$run/semantic-audit.json" ]]; then
    ready=true
    for arm in broad replay; do
      step=$(jq -er '[.[]|select(.assess)]|last.step' "$run/fit-$arm/progress.json")
      if [[ ! -s "$run/frontier/$arm-$step-trials/trials.json" || ! -s "$run/policy/$arm-$step-hard/trials.json" ||
            ! -s "$run/policy/$arm-$step-familiar/trials.json" ]]; then ready=false; fi
    done
    [[ "$ready" == true ]] && break
  fi
  if [[ -f "$run/cancel" ]]; then exit 0; fi
  sleep 30
done
python3 scripts/v017-report.py "$run" --finalize >/dev/null
bash "$run/study-as-run.sh" "$run" report
git rev-parse HEAD > "$run/revision.txt"
git status --short > "$run/worktree.txt"
{ java -version; mvn -version; "${GENESIS_LEAN:-$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean}" --version; } \
  > "$run/toolchain.txt" 2>&1
sources=(V017_*.md REFERENCES.bib RESEARCH_PROVENANCE.md RELATED_WORK.md README.md docs/RESEARCH_LOG.md lean-toolchain
  lean/{Foundation,StructuralAuditV2}.lean src/main/java/genesis/{Study017,Frontier017,Holes017,Plans017,Lab017,LabServer017,LabStudy017,Semantic017,Challenges017}.java
  src/test/java/genesis/Construction017Test.java genesis-learning/src/main/java/genesis/learning/{Fit017,Learn017,LabLaunch017}.java
  genesis-observatory/src/main/java/genesis/observatory/{Main,ConstructionReport017}.java
  scripts/v017-{study.sh,report.py,close.sh,proof-depth.py,lab-smoke.py,backup.sh})
shasum -a 256 "${sources[@]}" > "$run/sources.sha256"
tar -cf "$run/source-files.tar" "${sources[@]}"
tmp=$(mktemp)
find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$tmp"
mv "$tmp" "$run/evidence.sha256"
shasum -a 256 -c "$run/sources.sha256" > "$audit/sources.log"
shasum -a 256 -c "$run/evidence.sha256" > "$audit/evidence.log"
wc -l "$audit"/{sources,evidence}.log
