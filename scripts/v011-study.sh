#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a new run directory}
v091=${2:-runs/v091-guided}
test ! -e "$run"
mvn -o -DskipTests package
mvn -o -f genesis-learning/pom.xml -DskipTests package
mvn -o -f genesis-observatory/pom.xml -DskipTests package
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
java -Xmx2g -cp target/genesis.jar genesis.Discovery011 "$run"
cp target/genesis.jar genesis-learning/target/genesis-learning.jar "$run"
cp genesis-observatory/target/genesis-observatory.jar "$run"
engine="$run/genesis.jar:$run/genesis-learning.jar"
java -Xmx2g -cp "$engine" genesis.Value011 "$run"
if jq -e '.developmental' "$run/dataset-gate.json" >/dev/null; then
    java -Xmx2g -cp "$engine" genesis.learning.GroundedFit011 "$run"
    java -Xmx1g -cp "$engine" genesis.learning.GroundedGuide011 register "$run" "$v091"
    for arm in frozen historical-symbolic grounded learned; do
        java -Xmx1g -cp "$engine" genesis.learning.GroundedGuide011 "$arm" "$run" "$v091"
    done
    java -Xmx2g -cp "$engine" genesis.learning.GroundedFit011 "$run" extend
fi
java -Xmx1g -cp "$engine" genesis.Procedures011 "$run"
java -Xmx1g -cp "$engine" genesis.Experience011 "$run"
java -jar "$run/genesis-observatory.jar" grounded-learning "$run/observatory.html" "$run"
git rev-parse HEAD > "$run/revision.txt"
git status --short > "$run/worktree.txt"
shasum -a 256 V011_{RESEARCH_PROTOCOL,CAPACITY_EXTENSION,EXPERIENCE_EXTENSION}.md lean-toolchain \
    src/main/java/genesis/{Discovery011,Experience011,Grounded011,GroundedEvaluation011,Procedures011,Value011}.java \
    genesis-learning/src/main/java/genesis/learning/Grounded{Model,Fit,Guide}011.java \
    genesis-observatory/src/main/java/genesis/observatory/{GroundedReport,Main}.java \
    scripts/v011-{study.sh,report.py} > "$run/sources.sha256"
python3 scripts/v011-report.py "$run" > "$run/analysis.json"
find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$run/evidence.sha256"
shasum -a 256 -c "$run/evidence.sha256"
