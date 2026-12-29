import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { existsSync, mkdirSync, mkdtempSync, readFileSync, writeFileSync } from "node:fs";
import { resolve, join } from "node:path";
import { spawnSync } from "node:child_process";
import { arch, platform, release } from "node:os";
import { fileURLToPath } from "node:url";

const referenceHash = "f3021ad93a905f3c3a9caebf37228a37ddbf19e0d14a4f1bdb129e4def16ad5e";
const sha256 = (value) => createHash("sha256").update(value).digest("hex");
const corrected = readFileSync(new URL("./genesis.mjs", import.meta.url), "utf8");
const historical = corrected.replace("noncomputable def ", "def ");
assert.equal(sha256(historical), referenceHash, "Reconstructed reference differs from the original source");
const local = resolve(".lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean");
const configured = process.env.LEAN || process.env.GENESIS_LEAN;
const lean = configured ? resolve(configured) : existsSync(local) ? local : "lean";
const version = spawnSync(lean, ["--version"], { encoding: "utf8" });
assert.ifError(version.error);
assert.equal(version.status, 0, version.stderr);
assert.match(version.stdout, /^Lean \(version 4\.19\.0,.*commit 6caaee842e94,/);
mkdirSync("runs", { recursive: true });
const out = mkdtempSync(resolve("runs/reference-"));
const environment = { ...process.env, LEAN: lean };
const config = "{}";

function run(label, source) {
  const cwd = join(out, label);
  mkdirSync(cwd);
  writeFileSync(join(cwd, "genesis.mjs"), source);
  const syntax = spawnSync(process.execPath, ["--check", "genesis.mjs"], { cwd, encoding: "utf8" });
  assert.ifError(syntax.error);
  assert.equal(syntax.status, 0, syntax.stderr);
  const start = performance.now();
  const result = spawnSync(process.execPath, ["genesis.mjs", config], {
    cwd, env: environment, encoding: "utf8", timeout: 125000
  });
  const elapsedMillis = performance.now() - start;
  writeFileSync(join(cwd, "stdout.json"), result.stdout ?? "");
  writeFileSync(join(cwd, "stderr.log"), result.stderr ?? "");
  assert.ifError(result.error);
  const summary = JSON.parse(result.stdout);
  const directory = join(cwd, summary.outputDirectory);
  return { sourceSha256: sha256(source), elapsedMillis, exit: result.status, directory, summary };
}

const original = run("original", historical);
const patched = run("corrected", corrected);
assert.equal(original.exit, 1);
assert.equal(original.summary.status, "lean-rejected-or-audit-incomplete");
assert.match(readFileSync(join(original.directory, "lean.log"), "utf8"), /code generator does not support recursor/);
assert.equal(patched.exit, 0);
const audit = spawnSync(process.execPath, [
  fileURLToPath(new URL("./regression.mjs", import.meta.url)), patched.directory, original.directory
], { env: environment, encoding: "utf8", timeout: 125000 });
writeFileSync(join(out, "regression.log"), (audit.stdout ?? "") + (audit.stderr ?? ""));
assert.ifError(audit.error);
assert.equal(audit.status, 0, audit.stderr);
const auditorSource = readFileSync(new URL("../lean/Audit.lean", import.meta.url));
writeFileSync(join(out, "Audit.lean"), auditorSource);
writeFileSync(join(out, "manifest.json"), JSON.stringify({
  schema: 1, node: process.version, lean: version.stdout.trim(), platform: platform(), release: release(), arch: arch(),
  argvConfig: config, seed: null, baselineTimeoutMillis: 120000, nativeAuditTimeoutMillis: 120000,
  auditorSha256: sha256(auditorSource), original, patched
}, null, 2) + "\n");
console.log(out);
