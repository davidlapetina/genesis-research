# Genesis v0.5 audit evidence

Run reproductions from the repository root. The audit used no external downloads. Scratch proof sources, build logs and fresh experiment products were placed under a local scratch directory, Maven targets, or newly allocated `runs/` directories. The small audit fixtures here are separate from discovery and training.

## Reproduce the independent checks

```bash
o=$(mktemp -d)
mkdir -p "$o/classes" "$o/ablation"
python3 -B docs/audit-evidence/replay.py "$o/replay"
python3 -B docs/audit-evidence/reuse.py "$o/replay/replay.jsonl" > "$o/reuse.json"
python3 -B docs/audit-evidence/measure.py > "$o/datasets.json"
python3 -B docs/audit-evidence/leakage.py > "$o/leakage.json"

javac -cp target/genesis.jar -d "$o/classes" docs/audit-evidence/ReuseAblation.java
java -cp "$o/classes:target/genesis.jar" genesis.ReuseAblation "$o/ablation" \
  runs/v05-autonomous-pilot/cycle-005/observations/family-18-0-export \
  runs/v05-autonomous-pilot/cycle-005/observations/family-25-0-export > "$o/ablation.tsv"

l=genesis-learning/target/genesis-learning.jar
javac -cp "$l" -d "$o/classes" docs/audit-evidence/PromotionProbe.java
java -cp "$o/classes:$l" genesis.learning.PromotionProbe

lean=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
"$lean" --trust=0 docs/audit-evidence/EquivalentTranslations.lean
```

[Replay index](replay-index.jsonl) records the source fingerprint and outcome per unique input and scope. The 614 checked inputs comprised 20 pilot corpus audits, 114 kernel-only corpus/representation checks, 478 saved admission or restoration audits and two archive bridge witnesses. Fresh Observatory comparison separately checked all witness audit roots. The complete candidate and branch proof inputs remain in the original run artifacts. [Reuse results](reuse.json) include the 210 edges and all 31 elaborated equality declarations' reference types. [Ablation](ablation.tsv) columns give the export, goal ID, recorded method and steps, full-prefix method and steps, no-equality-lemma method and steps, and fresh no-lemma verification. [Dataset inventory](datasets.json) covers the local dataset registries, including flagged deliberately corrupt smoke fixtures. [Leakage reconstruction](leakage.json) records every rejected component. [Promotion fixture output](gate.json) is a known failure characterization. [Checkpoint lineage](pilot-checkpoints.json) lists all 15 checked weights and transitive local parent links. [Corpus inventory](corpus-inventory.json) tabulates declaration occurrences and proof shapes over the frozen replay index, using `corpus_inventory.py`.

## Regression commands and observed runs

| Command | Outcome or artifact |
| --- | --- |
| `mvn -o test` | 15 tests passed including the new unsafe-definition and transitive placeholder fixtures. |
| `mvn -o -f genesis-learning/pom.xml test` and `mvn -o -f genesis-observatory/pom.xml test` | Four learning tests and one Observatory test passed. |
| `bash scripts/lean-test.sh` | All three native trust cases passed. |
| `mvn -o -DskipTests package` and the corresponding two module commands with `-f` | All three offline JARs built. |
| `node prototype/reproduce.mjs` | `runs/reference-E1g72O`. Corrected baseline produced two definitions, 40 proof candidates across 351 attempts, 20,480 finite checks, zero counterexamples, deterministic Lean source and successful native audit. |
| `bash scripts/smoke.sh`, `bash scripts/universe-smoke.sh` | `runs/smoke-BuxMh1kW`, `runs/universe-smoke-lV1KLi2S`. |
| `bash scripts/v02-smoke.sh` | First concurrent invocation failed to re-establish event 4 during serial restore with an empty Lean diagnostic file. Retry passed in `runs/v02-XP7x7CNQ`. Timing sensitivity is a plausible contributor. The failed run lacked diagnostics sufficient to pin a cause. |
| `bash scripts/v03-smoke.sh` and `bash scripts/v03-policy-study.sh runs/v03-970TusOi` | Passed under `runs/v03-970TusOi`. |
| `bash scripts/v031-campaign.sh` and `bash scripts/v031-combination.sh runs/v031-campaign-Wp7e3S9E` | A–G campaigns passed under `runs/v031-campaign-Wp7e3S9E`. |
| `bash scripts/v031-collection.sh` | Fresh ten-universe collection and dataset validation passed under `runs/v031-collection-2cavqlBs`. It produced 9,352 of the requested 10,000 rows, 1,201 distinct states, 2,645 distinct encodings and two trajectory components. The command accepts incomplete per-universe quotas after four sessions and yielded an empty test partition. |
| `bash scripts/v05-observatory-smoke.sh runs/v04a-pilot-A8uBHiBW/family-0-0-export` | Passed under `runs/v05-observatory-smoke-NOvVqeHk`. An initial invocation omitted the required export argument and exited before doing work. |
| `node scripts/v05-dashboard-check.cjs runs/v05-observatory/combined-dashboard.html` | Mock-DOM assertions passed. |
| `shasum -a 256 -c runs/v05-artifacts/source.sha256` and `shasum -a 256 -c runs/v05-artifacts/artifacts.sha256` | Source check passed before the new audit test. The artifact manifest had one mismatch at the mutable learner target JAR after a fresh package build. |

The pinned pilot JAR SHA-256 values were `6b908adece7dd21d62c6c168177015444401b80fff9a03b17f15c17a1ccfd12f` (core), `4731534b5809d2e77d7510b20de8844146f3231fd11c00f1152c8e80d1f8e8a8` (learner), and `5450c2bd5771dcd5950407447ea57deb6282c10803e897cbb93e6b197dc2b103` (Observatory).

## Learning, promotion and recovery

- Java migration ran `migration runs/v04b-reference OUTPUT`. Largest logit absolute error was 1.91×10⁻⁶ and largest loss error was 5.96×10⁻⁸, below the 2×10⁻⁵ replay tolerance. Recorded fixture rewards matched exactly.
- The Java learning JAR's `train runs/v04a-pilot-A8uBHiBW/dataset OUTPUT ARCH 12 404` reproduced the four archived weights in `runs/v04b-validation`. A separate six-epoch and six-epoch-resume pair reproduced the 12-epoch reference weight file.
- The Java `evaluate` replay used `runs/v04a-pilot-A8uBHiBW/dataset`, `runs/v04b-validation/{heldout.json,selection.json}`, `runs/v04b-reference` and the four archived model directories. It scored 30 starts, 25 distinct snapshots, without changing selected actions or cost summaries. The `oracle` replay used `runs/v04a-family-replication/family-0-1-wide` and reproduced all 50 eligible statuses.
- With Python 3.13 and PyTorch 2.11.0, `bash scripts/v04a-train.sh` on a scratch copy of the archived dataset reproduced the selected epoch-12 digest `b02749896ebe31e8eb81de182b6332fc81db1f951c7f3062220ae0f14cab9c89`, both continuously and from the epoch-six checkpoint. `model/assess.py` on the second historical seed reproduced five starts and zero cross-family overlap under the implemented screen. A scratch v0.4a engineering replay using its archived core proved three primary results, rejected masked and stale requests, and left its parent checkpoint hash unchanged.
- The cold replay used `bash scripts/v05-confirmation-replay.sh` with scratch copies of the original lock and results, `runs/v04b-validation/release-engine.jar`, the freshly built learner and the archived `linear` and `reference` directories. All 32 chosen action IDs matched the original.
- The pinned v0.5 learner ran `research profiles/v05-pilot.json SCRATCH 1` then the same command with `4`, completing cycle 1 and pausing before cycle 2. The fresh lock again admitted zero evaluation starts and the governing policy remained symbolic. The archived interruption exercise was rerun on a separate scratch root. It observed exit 143 on TERM, resumed, and the two sampled previously committed ledger files retained their byte hashes. A separate fresh learned-commit smoke admitted `t5` at epoch 2, event 22. Its repeated commit produced an identical checkpoint, and a later symbolic epoch and export completed.
- A separate Observatory annotation fixture changed one status in a scratch copy of the comparison while retaining its matching snapshot/corpus headers. The local renderer carried the unsupported label into HTML. No discovery, model or historical file was altered by this check.
