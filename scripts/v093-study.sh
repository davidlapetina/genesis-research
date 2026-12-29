#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a new run directory}
v091=${2:-runs/v091-guided}
v092=${3:-runs/v092-expert}
test ! -e "$run"
mvn -o -DskipTests package
mvn -o -f genesis-learning/pom.xml -DskipTests package
mvn -o -f genesis-observatory/pom.xml -DskipTests package
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
java -Xmx768m -cp target/genesis.jar:genesis-learning/target/genesis-learning.jar \
  genesis.learning.DistillationFit093 collect "$run" "$v091" "$v092"
cp target/genesis.jar genesis-learning/target/genesis-learning.jar "$run"
cp genesis-observatory/target/genesis-observatory.jar "$run/observatory.jar"
git rev-parse HEAD > "$run/revision.txt"
git status --short > "$run/worktree.txt"
shasum -a 256 pom.xml genesis-learning/pom.xml genesis-observatory/pom.xml lean/{Foundation,StructuralAuditV2}.lean \
  src/main/java/genesis/{Constructive,ProofProgram09,ProofSearch091,ProofState091,Curriculum092,Distillation093}.java \
  genesis-learning/src/main/java/genesis/learning/{ProofModel09,DistillationFit093}.java \
  genesis-observatory/src/main/java/genesis/observatory/{Main,SearchDistillationReport}.java \
  genesis-observatory/src/main/resources/proof-first.html V093_RESEARCH_PROTOCOL.md \
  scripts/v093-{study.sh,report.py} > "$run/sources.sha256"
engine="$run/genesis.jar:$run/genesis-learning.jar"
java -Xmx768m -cp "$engine" genesis.learning.DistillationFit093 fit "$run" "$v091" "$v092"
java -Xmx768m -cp "$engine" genesis.learning.DistillationFit093 evaluate "$run" "$v091" "$v092"
python3 scripts/v093-report.py "$run" > "$run/analysis.json"
java -jar "$run/observatory.jar" search-distillation "$run/observatory.html" "$run"
find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$run/evidence.sha256"
shasum -a 256 -c "$run/evidence.sha256"
