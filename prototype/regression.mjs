import assert from "node:assert/strict";
import { readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { spawnSync } from "node:child_process";

const [run, comparison] = process.argv.slice(2);
assert.ok(run, "Pass a completed prototype run directory");
const read = (file) => readFileSync(join(run, file), "utf8");
const { defs, facts, attempted, lean } = JSON.parse(read("discovery.json"));
const result = JSON.parse(read("verification.json"));
assert.equal(defs.length, 2);
assert.equal(facts.length, 40);
assert.equal(attempted, 351);
assert.equal(result.checked, 20480);
assert.equal(result.skipped, 0);
assert.deepEqual(result.counterexamples, []);
assert.equal(result.deterministic, true);
assert.equal(result.status, "kernel-verified");
assert.equal(read("Candidate.lean"), lean);
assert.equal(read("Verified.lean"), lean);
if (comparison) {
  const prior = readFileSync(join(comparison, "Candidate.lean"), "utf8");
  assert.equal(lean.replaceAll(/^noncomputable def /gm, "def "), prior);
}

// Audit in declaration order. The allowlist for each declaration includes
// only earlier declarations, and the regression requires every audit to pass.
const names = [...defs, ...facts].map((item) => "Genesis." + item.name);
const commands = names.map((name, i) => {
  const kind = i < defs.length ? "definition" : "theorem";
  return `#genesis_audit 1 ${name} expect "${kind}" [${names.slice(0, i).join(", ")}]`;
});
const auditor = readFileSync(new URL("../lean/Audit.lean", import.meta.url), "utf8");
const source = join(run, "Audited.lean");
writeFileSync(source, auditor + lean.replace(/^import Init\n/m, "") + commands.join("\n") + "\n");
const output = spawnSync(process.env.LEAN || "lean", ["--trust=0", "--json", source], {
  encoding: "utf8", timeout: 120000, maxBuffer: 8 * 1024 * 1024
});
writeFileSync(join(run, "native-audit.log"), output.stdout + output.stderr);
assert.ifError(output.error);
assert.equal(output.status, 0, output.stderr || output.stdout);
const prefix = "GENESIS_AUDIT ";
const audits = output.stdout.trim().split("\n").map(JSON.parse)
  .filter((message) => message.data.startsWith(prefix))
  .map((message) => JSON.parse(message.data.slice(prefix.length)));
writeFileSync(join(run, "native-audit.json"), JSON.stringify(audits, null, 2) + "\n");
assert.deepEqual(audits.map((report) => report.declaration), names);
for (const report of audits) {
  assert.equal(report.protocol, 1);
  assert.equal(report.accepted, true, JSON.stringify(report));
  assert.deepEqual(report.axioms, []);
  assert.deepEqual(report.forbidden, []);
}
console.log(`Lean audited ${defs.length} definitions and ${facts.length} historical theorems`);
