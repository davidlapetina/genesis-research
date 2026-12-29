#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a new run directory}
test ! -e "$run"
mvn -o -DskipTests package
mvn -o -f genesis-learning/pom.xml -DskipTests package
mvn -o -f genesis-observatory/pom.xml -DskipTests package

java -Xmx768m -cp target/genesis.jar genesis.ProofCampaign09 collect "$run"
cp target/genesis.jar genesis-learning/target/genesis-learning.jar "$run"
cp genesis-observatory/target/genesis-observatory.jar "$run/observatory.jar"
cp V09_RESEARCH_PROTOCOL.md "$run/protocol.md"
git rev-parse HEAD > "$run/revision.txt"
git status --short > "$run/worktree.txt"
shasum -a 256 pom.xml genesis-learning/pom.xml genesis-observatory/pom.xml \
  src/main/java/genesis/{Constructive,ProofProgram09,ProofFirst09,ProofCampaign09}.java \
  genesis-learning/src/main/java/genesis/learning/ProofModel09.java \
  genesis-observatory/src/main/java/genesis/observatory/{Main,ProofFirstReport}.java \
  genesis-observatory/src/main/resources/proof-first.html lean/{Foundation,StructuralAuditV2}.lean \
  scripts/v09-study.sh scripts/v09-report.py V09_RESEARCH_PROTOCOL.md > "$run/sources.sha256"
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
if jq -e '.developmentEligible' "$run/gate.json" >/dev/null; then
  java -Xmx768m -cp "$run/genesis.jar:$run/genesis-learning.jar" genesis.learning.ProofModel09 fit "$run"
  java -Xmx768m -cp "$run/genesis.jar:$run/genesis-learning.jar" genesis.learning.ProofModel09 benchmark "$run"
fi
python3 scripts/v09-report.py "$run" > "$run/analysis.json"
java -jar "$run/observatory.jar" proof-first "$run/proof-first.html" "$run"
find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$run/evidence.sha256"
shasum -a 256 -c "$run/evidence.sha256"
