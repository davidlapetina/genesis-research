#!/usr/bin/env bash
set -euo pipefail

jars=${1:?Supply the immutable v0.5.1 JAR directory}
plan=${2:?Supply the bounded registered v0.5.1 plan}
out=$(mktemp -d "$PWD/runs/v051-integrity-XXXXXXXX")
core=(java -Xmx256m -jar "$jars/genesis.jar")
learner=(java -Xmx512m -jar "$jars/genesis-learning.jar")
observer=(java -jar "$jars/genesis-observatory.jar")
lean=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
source_export=runs/v04a-pilot-A8uBHiBW/family-0-0-export
printf '%s\n' "$out"

expect_error() {
  local label=$1 pattern=$2
  shift 2
  if "$@" > "$out/$label.log" 2>&1; then
    printf '%s unexpectedly accepted\n' "$label" >&2
    exit 1
  fi
  rg -q "$pattern" "$out/$label.log"
}

# Use one real mathematical admission and alter only disposable copies.
"${core[@]}" family-create "$out/source" 41018 18 > "$out/create.json"
"${core[@]}" universe-run "$out/source" 1 > "$out/run.json"
"${core[@]}" universe-export "$out/source" "$out/export" > "$out/export.json"
"${core[@]}" universe-audit-export "$out/export" "$out/replay" > "$out/replay.json"
jq -e '.verified and .declarations == 1' "$out/replay.json"
cp -R "$out/export" "$out/changed-foundation"
printf '\n' >> "$out/changed-foundation/Foundation.lean"
expect_error foundation "Unapproved Genesis foundation" "${core[@]}" universe-audit-export "$out/changed-foundation" "$out/unused"
cp -R "$out/export" "$out/changed-proof"
cp -R "$out/export" "$out/changed-receipt"
python3 - "$out" <<'PY'
import hashlib
import json
from pathlib import Path
import sys

out = Path(sys.argv[1])
for folder, key in (("changed-proof", "input"), ("changed-receipt", "diagnostics")):
    root = out / folder
    event = root / "ledger/000000000001.json"
    row = json.loads(event.read_text())
    decision = row["decision"]
    original = (root / "objects" / decision["artifacts"][key]).read_bytes()
    if key == "input":
        changed = original + b"\n"
    else:
        messages = [json.loads(line) for line in original.splitlines()]
        for message in messages:
            if message["data"].startswith("GENESIS_AUDIT "):
                report = json.loads(message["data"].removeprefix("GENESIS_AUDIT "))
                report["dependencies"] = []
                message["data"] = "GENESIS_AUDIT " + json.dumps(report)
        changed = ("\n".join(map(json.dumps, messages)) + "\n").encode()
    digest = hashlib.sha256(changed).hexdigest()
    (root / "objects" / digest).write_bytes(changed)
    decision["artifacts"][key] = digest
    if key == "input":
        decision["verification"]["sourceSha256"] = digest
    event.write_text(json.dumps(row))
PY
expect_error proof "Verifier receipt submitted a different proof or prefix" "${core[@]}" universe-audit-export "$out/changed-proof" "$out/unused"
expect_error receipt "Verifier receipt contradicts diagnostics" "${core[@]}" universe-audit-export "$out/changed-receipt" "$out/unused"

"${observer[@]}" compare "$out/compare" "$lean" "$source_export"
"${observer[@]}" annotated "$out/genuine.html" - "$out/compare/comparison.json" "$source_export"
jq '.matches["Genesis.t1"] = {"status":"Formally verified equivalent"} |
    .matches["Genesis.t4"].witness.source += "corrupted" |
    del(.matches["Genesis.t6"].witness)' "$out/compare/comparison.json" > "$out/altered.json"
"${observer[@]}" annotated "$out/altered.html" - "$out/altered.json" "$source_export"
python3 - "$out" <<'PY'
import json
from pathlib import Path
import re
import sys

out = Path(sys.argv[1])
def status(file):
    html = (out / file).read_text()
    payload = re.search(r"const data\s*=\s*(\{[^\n]+\});", html).group(1)
    return {entry["name"]: entry.get("match", {}).get("status")
            for entry in json.loads(payload)["universes"][0]["entries"]}
genuine = status("genuine.html")
assert genuine["Genesis.t6"] == "Formally verified equivalent"
assert genuine["Genesis.t4"] == "Verified one-way implication"
altered = status("altered.html")
for name in ("Genesis.t1", "Genesis.t4", "Genesis.t6"):
    assert altered[name] == "Unverified external annotation", (name, altered[name])
PY

# Interrupt after actual journal persistence and recover using the same immutable plan.
"${learner[@]}" research "$plan" "$out/interrupted" 1 > "$out/interrupted.log" 2>&1 &
worker=$!
seen=
for ((i=0;i<600;i++)); do
  if compgen -G "$out/interrupted/universes/family-18-0/ledger/*.json" > /dev/null; then seen=yes; break; fi
  sleep 0.05
done
if [[ "$seen" != yes ]]; then wait "$worker"; exit 1; fi
first=$(find "$out/interrupted/universes/family-18-0/ledger" -name '000000000001.json' -type f)
shasum -a 256 "$first" > "$out/before-interrupt.sha256"
kill -TERM "$worker"
code=0
wait "$worker" || code=$?
test "$code" = 143
"${learner[@]}" research "$plan" "$out/interrupted" 1 > "$out/recovery.log" 2>&1
shasum -a 256 -c "$out/before-interrupt.sha256"
test -f "$out/interrupted/cycle-001/explore.done.json"
# Change a real JSON field, rather than relying on whitespace changes inside a receipt file.
jq '.snapshot="tampered"' "$out/interrupted/cycle-001/family-18-0/symbolic-epoch/complete.json" > "$out/altered-epoch.json"
cp "$out/altered-epoch.json" "$out/interrupted/cycle-001/family-18-0/symbolic-epoch/complete.json"
expect_error resume "Research phase integrity error" "${learner[@]}" research "$plan" "$out/interrupted" 1
printf 'v0.5.1 integrity checks passed\n'
