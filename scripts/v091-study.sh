#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a new run directory}
archive=${2:-runs/v09-qualified-witness}
test ! -e "$run"
mvn -o -DskipTests package
mvn -o -f genesis-learning/pom.xml -DskipTests package
mvn -o -f genesis-observatory/pom.xml -DskipTests package

java -Xmx768m -cp target/genesis.jar genesis.ProofCorpus091 "$run" "$archive"
cp target/genesis.jar genesis-learning/target/genesis-learning.jar "$run"
cp genesis-observatory/target/genesis-observatory.jar "$run/observatory.jar"
cp V091_RESEARCH_PROTOCOL.md "$run/protocol.md"
git rev-parse HEAD > "$run/revision.txt"
git status --short > "$run/worktree.txt"
shasum -a 256 pom.xml genesis-learning/pom.xml genesis-observatory/pom.xml lean/{Foundation,StructuralAuditV2}.lean \
  src/main/java/genesis/{ProofProgram09,ProofCampaign09,ProofCampaign091,ProofCorpus091,ProofReserve091,ProofSearch091,ProofState091}.java \
  genesis-learning/src/main/java/genesis/learning/{ProofModel09,ProofFit091}.java \
  genesis-observatory/src/main/java/genesis/observatory/{Main,ProofFirstReport}.java \
  genesis-observatory/src/main/resources/proof-first.html \
  profiles/v091-{reserve,scientific-a}.json V091_RESEARCH_PROTOCOL.md scripts/v091-{study.sh,report.py} > "$run/sources.sha256"
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
engine="$run/genesis.jar:$run/genesis-learning.jar"
java -Xmx768m -cp "$engine" genesis.learning.ProofFit091 diagnostics "$run" "$archive"
java -Xmx768m -cp "$engine" genesis.learning.ProofFit091 fit "$run" "$archive"
java -Xmx768m -cp "$engine" genesis.learning.ProofFit091 benchmark "$run" "$archive"
java -Xmx768m -cp "$engine" genesis.ProofReserve091 "$run"
java -Xmx768m -cp "$engine" genesis.learning.ProofFit091 scientific-a "$run" "$archive"
python3 scripts/v091-report.py "$run" > "$run/analysis.json"
java -jar "$run/observatory.jar" proof-search "$run/observatory.html" "$run"
find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$run/evidence.sha256"
shasum -a 256 -c "$run/evidence.sha256"
