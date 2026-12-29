# Reproducing Genesis

Use the [README](README.md) to choose between source verification, proof replay, and a historical experiment. The commands below are archival checks. Running an unpublished prospective study or opening a reserve is outside their scope.

## Evidence levels

| Level | What it establishes | What it requires |
|---|---|---|
| Source build and regression | A clean set of source files builds, and tests pass in the approved environment. | The Git tree, declared dependencies, compatible host, and pinned external tools. |
| Independent proof replay | The exact included statement and certificate pass current replay through pinned Lean and the embedded dependency audit. | Two tracked proof inputs, their [hash manifest](examples/verified/manifest.json), Python and Lean. |
| Archive integrity | Present bytes match an existing digest, for the files actually checked. | The original evidence manifest and the authorized archive. |
| Historical outcome replay | A report is regenerated from exact recorded artifacts, validating the calculation and selected receipt hashes. | The opened inputs required by the read-only reporter. |
| Campaign reproduction | A rerun follows the registered generator, splits, budgets, models and native checks. | Exact tools and original bootstrap inputs, including assets that may be absent from Git. New outputs receive a new identity. |
| Documented historical result | A report preserves the outcome and its scope. | The historical report. Its presence does not supply missing inputs. |

## Source-only commands

Begin from the publication tree or the matching research endpoint. The root is a standalone Maven project. The learning and Observatory modules have separate POM files. The approved integrated Java verifier was tested on macOS ARM64 with Java 21.0.2+13, Maven 3.9.11, and Lean 4.19.0, commit `6caaee842e94`. `GENESIS_LEAN` must point to the **real toolchain executable**. The unchanged verifier hashes its executable, libraries, and core Lean objects. See [the trust boundary](GENESIS_TRUST_BOUNDARY.md). A repository-local installation can also be found at the compiled-in default path. Python 3.11+, Bash and `jq` support the checks below.

```sh
elan toolchain install leanprover/lean4:v4.19.0
export GENESIS_LEAN="$(elan which lean)"
java -version
mvn -version
"$GENESIS_LEAN" --version
mvn package
bash scripts/lean-test.sh
python3 scripts/replay-public-examples.py
bash scripts/smoke.sh
```

Dependency resolution on the first Maven invocation may need an internet connection. Once the cache is populated, use `mvn -o package`. A pre-existing incomplete offline cache is insufficient for a first package build. The smoke script allocates fresh ignored directories, generates a seed-731 run, pauses a second run after 25 events, resumes it, and compares semantic events, corpus and Lean export. The trust smoke checks deliberately rejected native fixtures as well as a positive fixture. The tests and examples can run on a source-only checkout without the historical `runs/` tree.

The publication branch makes one existing Laboratory integration test archive-aware. It skips only when the authenticated v0.16 dataset manifest is absent. If the manifest is present, the original test assertions and the manifest's native provenance gate still run. The two frozen research endpoints retain the original test sources. Source-only runs of either endpoint need that manifest for an unmodified full test invocation.

The standalone public examples print:

```text
VERIFIED Genesis1Fold.lean Genesis.procedureResult
VERIFIED Genesis2Boolean.lean Genesis.compositionalEquality
```

This rechecks the mathematical claim of two archived certificates. It does not rerun their experimental controls. The standalone script checks the reported Lean revision and the full source hash and parses the audit root. It does not act as a substitute for the Java platform byte pin.

### Optional modules and reference

```sh
mvn -f genesis-learning/pom.xml test
mvn -f genesis-observatory/pom.xml test
node --check prototype/genesis.mjs
```

The learner POM pins DJL 0.34.0 and PyTorch 2.7.1, with platform-native profiles. The historical CPU learner was exercised on macOS ARM64. Other POM profiles do not establish that the independently pinned Lean path or a GPU campaign is qualified on another host. The JavaScript project is a historical reference, and its original artifact-generating reproduction is documented in [historical usage](GENESIS_HISTORICAL_USAGE.md).

## Archived studies and safe replay

Git ignores `runs/` across both frozen branches. Older documents refer to it in links and commands to retain exact as-run provenance. “Available locally” means present in the audited workspace. A public clone will not inherit those files. In particular, late study scripts compile only new classes against authenticated previous runtime jars. Freshly built shaded JARs need not match archived digests and must not silently replace an admitted parent artifact.

The current workspace can recalculate the already-open Genesis 2 ledgers without training or running candidate generation:

```sh
python3 scripts/genesis2-report.py runs/genesis2-first
python3 scripts/genesis2-experiments-report.py runs/genesis2-experiments-first
python3 scripts/genesis2-final-forensics-report.py runs/genesis2-final-forensics-first runs/genesis2-final-forensics-corrected runs/genesis2-compositional-first
```

The [Genesis 2 quotient protocol](GENESIS2_RESEARCH_PROTOCOL.md), [experiment-choice report](GENESIS2_EXPERIMENTATION_VALIDATION.md), and [forensic report](GENESIS2_FINAL_CERTIFICATION_FORENSICS.md) give exact execution and input requirements. For Genesis 1, use the [chronological log](docs/RESEARCH_LOG.md) and each cohort's protocol to locate the relevant invocation. Do not execute a driver simply because its source is available. Some drivers contain both open replay and sealed assessment stages.

Verify an **authorized, open-only** manifest at the repository root with `shasum -c PATH_TO_MANIFEST`. For mixed archives use a reviewer-approved subset that excludes sealed entries and any absolute or out-of-root files. Work in a fresh directory, authenticate input bytes before use, and preserve the original archive. Do not assign retrospective artifacts an original run identity. Record platform, dependency hashes, policy and seed, status, complete resource accounting and every failed attempt.

## What remains missing

Several original early archives are missing from this workspace, including the documented v0.9.1 run and some v0.5/v0.6 outputs. The historical storage incident also left the v0.13 tail and checkpoint unavailable. Other objects were authenticated through separately documented recoveries and backups. Current clean-checkout reproduction should use the included certificates, not attempt to reconstruct an absent checkpoint. [Archive history](V016_ARCHIVE_INTEGRITY.md) · [Publication inventory](PUBLICATION_READINESS.md)
