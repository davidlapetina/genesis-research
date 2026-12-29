#!/usr/bin/env bash
# Explicitly select a phase. A fresh test requires a prospective audit and frozen fit.
set -euo pipefail

mode=${1:?Use prepare, fit or test}
run=${2:?Supply a campaign directory}
core=${3:?Supply the immutable core JAR}
learner=${4:?Supply the immutable Java/DJL research JAR}
plan=${5:-profiles/v055-curriculum.json}
command() {
  local name=$1
  shift
  java scripts/V055Supervise.java "$run/processes/$name" "$run" 90 1024 128 "$@"
}
case "$mode" in
  prepare)
    exposure=${6:?Supply the hashed historical exposure inventory}
    mkdir "$run"
    mkdir "$run/processes"
    command seal java -Xmx256m -jar "$core" curriculum-seal "$run/seal" "$plan" "$exposure"
    chmod a-w "$run/seal/"{seal.json,plan.json,exposure.json}
    command develop java -Xmx256m -jar "$core" curriculum-develop "$run/development" "$run/seal"
    jq -e '.readiness == "QUALIFIED_TRANSFER_RESEARCH"' "$run/development/qualification.json" >/dev/null
    command qualify java -Xmx256m -jar "$core" curriculum-qualify "$run/qualification" "$run/seal" "$run/development"
    chmod a-w "$run/qualification/authorization.json" "$run/development/training-data/"{train,validation}.jsonl
    ;;
  fit)
    command fit-research java -Xmx384m -jar "$learner" curriculum-fit "$run/model"       "$run/development/training-data" "$run/qualification/authorization.json"
    chmod a-w "$run/model/"{frozen.json,linear.weights,typed.weights,curve.json,resume.json}
    ;;
  test)
    transfer_audit=${6:?Supply a supplementary outcome-blind transfer audit}
    jq -e '.finalOutcomesOpened == false and (.crossRoleCollisions | length == 0)' "$transfer_audit" > /dev/null
    test ! -f "$run/seal/final-test.spent"
    # Prove the pinned scorer can load its native runtime before spending the locked test.
    head -1 "$run/development/training-data/validation.jsonl" |
      jq -c '{method:"typed",input:.input}' |
      java -Xmx256m -jar "$learner" curriculum-score "$run/model" > "$run/scorer-preflight.json"
    jq -e '.action >= 0' "$run/scorer-preflight.json" > /dev/null
    command test-frozen java -Xmx256m -jar "$core" curriculum-test "$run/evaluation" "$run/seal"       "$run/qualification/authorization.json" "$run/model" "$learner"
    ;;
  *) exit 2 ;;
esac
