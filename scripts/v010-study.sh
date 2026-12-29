#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a new run directory}
v094=${2:-runs/v094-scaled}
v09=${3:-runs/v09-qualified-witness}
v091=${4:-runs/v091-guided}
test ! -e "$run"
mvn -o -DskipTests package
mvn -o -f genesis-learning/pom.xml -DskipTests package
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
engine=target/genesis.jar:genesis-learning/target/genesis-learning.jar
java -Xmx1g -cp "$engine" genesis.learning.PlanningStudy010 diagnose "$run" "$v094" "$v09" "$v091"
cp target/genesis.jar genesis-learning/target/genesis-learning.jar "$run"
git rev-parse HEAD > "$run/revision.txt"
git status --short > "$run/worktree.txt"
shasum -a 256 V010_RESEARCH_PROTOCOL.md pom.xml genesis-learning/pom.xml lean-toolchain \
    src/main/java/genesis/{ProofProgram09,ProofSearch091,ProofState091,LeanVerifier,PlanningDiagnostic010,PlanningFeasibility010,OperandConstraints010}.java \
    genesis-learning/src/main/java/genesis/learning/{ProofModel09,PlanningStudy010}.java \
    scripts/v010-{study.sh,report.py} > "$run/sources.sha256"
if jq -e '.qualified' "$run/diagnostic-gate.json" >/dev/null; then
    java -Xmx1g -cp "$run/genesis.jar:$run/genesis-learning.jar" genesis.learning.PlanningStudy010 feasibility "$run" "$v094" "$v09" "$v091"
fi
python3 scripts/v010-report.py "$run" > "$run/analysis.json"
find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$run/evidence.sha256"
shasum -a 256 -c "$run/evidence.sha256"
