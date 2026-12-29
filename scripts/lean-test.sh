#!/usr/bin/env bash
set -euo pipefail
lean_bin=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
mkdir -p target
cat lean/Audit.lean lean/Foundation.lean lean/Tests.lean > target/LeanTests.lean
"$lean_bin" --trust=0 --json target/LeanTests.lean > target/lean-tests.jsonl
jq -es '
  map(select(.data | startswith("GENESIS_AUDIT ")) | .data | ltrimstr("GENESIS_AUDIT ") | fromjson)
  | length == 3 and
    (.[0] | .declaration == "Genesis.clean" and .accepted and .axioms == [] and .forbidden == []) and
    (.[1] | .declaration == "Genesis.transitive" and (.accepted | not) and .axioms == ["Genesis.contamination"]) and
    (.[2] | .declaration == "Genesis.outsideUse" and (.accepted | not) and (.forbidden | index("Nat.succ") != null))
' target/lean-tests.jsonl
