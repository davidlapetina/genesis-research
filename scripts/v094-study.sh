#!/usr/bin/env bash
set -euo pipefail

run=${1:?Supply a new run directory}
v091=${2:-runs/v091-guided}
v092=${3:-runs/v092-expert}
v093=${4:-runs/v093-distill}
test ! -e "$run"
mvn -o -DskipTests package
mvn -o -f genesis-learning/pom.xml -DskipTests package
export OMP_NUM_THREADS=1 MKL_NUM_THREADS=1
java -Xmx1g -cp target/genesis.jar:genesis-learning/target/genesis-learning.jar \
  genesis.learning.DistillationFit093 collect "$run" "$v091" "$v092" "$v093"
cp target/genesis.jar genesis-learning/target/genesis-learning.jar "$run"
git rev-parse HEAD > "$run/revision.txt"
git status --short > "$run/worktree.txt"
shasum -a 256 pom.xml genesis-learning/pom.xml lean/{Foundation,StructuralAuditV2}.lean \
  src/main/java/genesis/{Constructive,ProofProgram09,ProofSearch091,ProofState091,Curriculum092,Distillation093,ScaledFrontier094}.java \
  genesis-learning/src/main/java/genesis/learning/{ProofModel09,DistillationFit093}.java \
  V094_RESEARCH_PROTOCOL.md scripts/v094-{study.sh,report.py} scripts/v093-report.py > "$run/sources.sha256"
engine="$run/genesis.jar:$run/genesis-learning.jar"
java -Xmx1g -cp "$engine" genesis.learning.DistillationFit093 fit "$run" "$v091" "$v092" "$v093"
java -Xmx1g -cp "$engine" genesis.learning.DistillationFit093 evaluate "$run" "$v091" "$v092" "$v093"
python3 scripts/v094-report.py "$run" > "$run/analysis.json"
find "$run" -type f ! -name evidence.sha256 -print0 | sort -z | xargs -0 shasum -a 256 > "$run/evidence.sha256"
shasum -a 256 -c "$run/evidence.sha256"
