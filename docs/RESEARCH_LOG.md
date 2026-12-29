# Research log

## Reference experiment (initial prototype, reproduced 2026-12-19)

Source: existing Genesis prototype, copied from the original project document.
Foundation: custom inductive type with zero and successor constructors, equality and primitive recursion. No Mathlib or external theorem corpus was used by the search.

Observed default run in the preparation workspace:

- Definitions: 2; interpreted after generation as addition and multiplication.
- Candidate proof terms: 40; proof attempts: 351 (including retries).
- Finite evaluation checks: 20,480; counterexamples: 0; skipped: 0.
- Deterministic output: true.
- Node syntax check: passed.
- Lean verification: unavailable (spawnSync lean ENOENT); zero kernel-verified results in this run.

The numerical test is not a proof. The emitted Lean code must be compiled and audited in a local Lean environment.

Open concerns: narrow grammar, heuristic and bound biases, redundant conjectures, all-or-nothing textual axiom auditing and provisional proof reuse. The next experiment should use a pinned Lean toolchain and an independent, fail-closed verification and dependency gate; record exact versions and reproducibility manifest.

Preparation runtime: Node.js v24.24.0. Reference source SHA-256: f3021ad93a905f3c3a9caebf37228a37ddbf19e0d14a4f1bdb129e4def16ad5e.
The default experiment uses deterministic enumeration rather than a random seed.

## Local baseline and independent verification (2026-12-19)

The checkout had no Git commit at the start. The original source SHA-256 matched the preparation record. This machine used macOS 27.2.1 aarch64, Node v22.21.0, Temurin 21.0.2+13 and Maven 3.9.11. Lean was initially absent. The approved Elan installation placed Lean 4.19.0 (commit `6caaee842e94`) under `.lean/elan/`, with no global PATH changes.

- `node --check genesis.mjs && /usr/bin/time -p node genesis.mjs '{}'` from `prototype/` reproduced 2 definitions, 40 candidate proofs, 351 proof attempts, 20,480 completed finite comparisons, zero skips or counterexamples, and deterministic source. Lean was missing and the run exited 1 in 0.13 s. Artifacts are in `prototype/runs/genesis-mVo6S0/`.
- With the pinned Lean binary, the unchanged prototype again produced the same counts and candidate bytes. Lean’s native code generator rejected direct use of `Genesis.U.rec` in the two executable definitions. The textual axioms report alone would have appeared clean for all 40 theorem names, so the nonzero exit was decisive. See `prototype/runs/genesis-rwA70j/lean.log`.
- The one-line prototype change marks the emitted definitions `noncomputable`. The original kernel expressions and proof terms are unchanged. The corrected source SHA-256 is `e6d6859a0b0257e73fdc6f44bcee032d54590b3e65685243f002c00eae832197`, and the corrected candidate SHA-256 is `6b92c6639201686d0b59a94a37b0038742444ef63be6f363be7e3a834f60d307`. The unmodified candidate hash was `e10b9f2a27dfb96a36a6fb15ebaaea8b7df1667e2051474bd0a3da65d6c9e38d`.
- `node prototype/reproduce.mjs` reproduced both versions and archived the exact sources, default arguments, outputs, timing, diagnostics and native audit in `runs/reference-3bz9Wl/`. That run took about 541 ms for the original and 532 ms for the correction. The corrected `Candidate.lean` exited 0. The independent audit accepted both definitions and all 40 theorems with empty axiom and forbidden-dependency lists. See `runs/reference-3bz9Wl/corrected/runs/genesis-SNhpTR/native-audit.json`. The default reference enumeration has no random seed.

## Java port experiments (2026-12-19)

The first Java integration run (`runs/java-first/`) failed closed with zero accepted declarations. Although the pinned binary’s help advertised `-M`, its Lean frontend rejected that flag because `max_memory` is unregistered. The adapter now uses an explicit Lean heartbeat budget and subprocess deadline. The example uses a 256 MiB JVM heap limit. The current native worker has no hard memory cap.

The port retains the unary universe and the reference-style grammar, signatures and induction approach. It adds seeded conjecture sampling and ordering, a separate finite counterexample pass, and proof reuse only after the Lean gate. These differences affect which statements are found. The reference experiment used finite checks only on its proof candidates, so its counts have a different denominator from the Java counterexample filter. [Architecture and decision record](ARCHITECTURE.md).

### Accepted v0.1 runs

| Command | Observed result |
| --- | --- |
| `mvn -o package` | Java 21 build and six JUnit 5 tests passed. The tests exercised kernel acceptance and rejection, transitive contamination, an unapproved axiom, malformed audit output and a real subprocess timeout. |
| `bash scripts/lean-test.sh` | Lean accepted the clean declaration and rejected the transitive axiom and foreign dependency fixtures. |
| `/usr/bin/time -p java -Xmx256m -jar target/genesis.jar run runs/java-v01` | Seed 0 completed in 23.41 s wall time, with 22.432 s inside the experiment. Two definitions and 40 inductive theorems passed the kernel and dependency audit. |
| `bash scripts/smoke.sh` | Seed 731 completed both continuously and after pausing at 25 events. Both reached 370 events, two definitions and 40 audited theorems. Manifests, semantic event sequences, canonical corpora and Lean exports matched byte-for-byte. Lean rechecked the exported file. Artifacts are in `runs/smoke-4FaOD8lt/`. |
| `java -cp target/genesis.jar evaluation/Evaluate.java runs/java-v01/corpus.json runs/reference-3bz9Wl/corrected/runs/genesis-SNhpTR/discovery.json` | The output matched both generated operations to addition and multiplication on 64 inputs each. Comparing alpha-renamed, orientation-normalized equations with structurally matched definitions gave 30 shared statements out of 40 in each corpus. The exact differences are saved in `runs/java-v01/reference-comparison.json`. |

For seed 0, the journal contains 13 definition proposals and 377 conjecture attempts, including retries. It recorded 11 empirically filtered definitions, 261 redundancy-filtered conjectures, 76 unproved attempts, and 42 verified declarations. The bounded counterexample filter completed 183,288 pair evaluations, skipped 9,736 because of evaluation bounds, and found zero counterexamples for this run. The separate term-evaluation counter was 2,064,755 across generation and evaluation. Symbolic normalization recorded 4,968 steps. Example `Genesis.t14` proves associativity of the first generated definition.

The exact engine JAR SHA-256 was `bb0f1a7513845028abb3b286f01cc1e26a934c06c7f5e41f78c82649f519d491`. With no Git HEAD, the source file checksums are in `runs/java-v01/sources.sha256` (SHA-256 `1ea9ce429b1766abf7d391892a585732a860f037c43d1bbe40404a247edb2fef`). The canonical JSON corpus SHA-256 is `1b5e87bad159d1e08eaf2a4770868fab52da606a8e7351fd500b82beec5949ba`. See `runs/java-v01/manifest.json` for the seed, exact budgets, JVM heap, and hashes of the Lean binary, installed core, foundation, and auditor. Verifier inputs, reports, and timing for every checked declaration are linked from the journal.

The proof search remains narrow. Declared heuristics favor small expressions and can produce redundant results. Resume replays and re-verifies saved work, which consumes part of the invocation budget. Lean emitted unused-variable linter warnings on two generated proof binders, and Maven Shade reported overlapping Jackson metadata. Neither prevented the reported builds or checks.

## Cumulative discovery and experience (2026-12-19)

Integrated GENESIS_CONTINUOUS_LEARNING_ADDENDUM.md into the existing Java/Lean implementation. The persistent universe commands use the same scoped grammar, typed proof emitter and independent kernel gate. The original standalone v0.1 run and its exact JAR are archived in `runs/java-v01/`. The cumulative work is based on Git revision `ab91351b6f684c2f57afecd720743c26219f8d78` plus this local source increment.

The cumulative acceptance scenario uses `src/test/resources/universe-config.json`. It fixes seed 0, one round per epoch, 60 candidate slots, six proofs per round, a 5 s per-verification deadline, 200,000 Lean heartbeats and a 120 s exploration budget. It runs Java 21.0.2+13 with a 256 MiB heap and the pinned Lean 4.19.0 kernel. The scenario contains resource settings only. All admitted definitions and theorems are generated by the engine.

The journal makes completed decisions immutable, including failed proof searches and UNKNOWN outcomes. A structural retrieval filter records considered lemmas and selected rewrites. Delayed credit requires both a reference in the typed proof and a matching Lean audit dependency. Versioned rewards are derived at export from raw observations and have no input to the current symbolic search. Weight updates are reserved for the learning milestone.

| Command | Observed result |
| --- | --- |
| `mvn -o package` | All seven JUnit 5 tests passed and the Java 21 JAR built. |
| `bash scripts/universe-smoke.sh` | Separate processes restored the checkpoint, rechecked the corpus, and reused previous-session theorems. Continuous exploration and checkpoint/resume matched all 41 semantic decision records and the ordered corpus snapshot after two epochs of work. The test stopped during epoch 2 at its twentieth decision. |
| `bash scripts/smoke.sh` | The standalone seed 731 test still matched 370 semantic events, two definitions and 40 audited theorems across continuous and resumed runs. The exported Lean corpus rechecked. Artifacts are in `runs/smoke-bWfr2im1/`. |
| `bash scripts/lean-test.sh && node prototype/reproduce.mjs` | The native positive and negative audit fixtures passed. Lean audited both historical definitions and all 40 historical theorems in `runs/reference-rEM9Td/`. |

The universe test artifacts are in `runs/universe-smoke-OeA9Kzhp/`. Session A stopped after 17 decisions with one definition and four theorems. Session B rechecked those five declarations and completed epoch 1 with one definition and six theorems. Lean accepted its `Genesis.t5` at event 18 with direct proof references to `Genesis.t2` and `Genesis.t4` from events 10 and 17 in session A. The exact checked input hash is `dde13a485a49dff6c03a72024ee7281575e7c3fc369cb07ae0a2dbae58240324`. Session C independently restored seven declarations from the closed epoch. Lean then accepted `Genesis.t8` at event 36, which uses `Genesis.t1` from event 5 of epoch 1. The files `cross-session-edge.json` and `cross-epoch-edge.json` link each proof to its earlier discovery.

The test also checked fresh-universe isolation, a pending false theorem beside a torn journal write, recovery from a stale checkpoint, duplicate prevention, corrupt checkpoint and artifact rejection, and incompatible policy rejection. A deliberate subprocess delay yielded UNKNOWN and replay kept it out of the corpus. The separate real Lean checks accepted the exported corpus of two definitions and nine theorems. The exported ledger and offline rewards preserve machine-readable state, costs, artifact references and cross-session credit.

The final snapshot ID is `ff00232d573857d6c09dc6b20fb8c83c50b5eb389d1faec7c3186456e5703ecb`. The archived JAR SHA-256 is `e5b86e5e33b8bcbd1578b24a4f53d50018ff8210973827b4235663aaeffe712d`. The source checksum manifest SHA-256 is `b0fb0a27f3d6d7d5d259d060b297db23318591d38f2cc452a49c4f2dc453f865`. The experience export SHA-256 is `b3d266c6b31ba69134aa674034f6498c423790b863e09bc0a3df0ca5b2aece21`. Physical session IDs, journal chain hashes and timings differ across separate universes. The equivalence test compares semantic decisions, audited dependencies, artifact IDs and snapshots after removing that runtime provenance.

Restoration cost grows with the number of declarations because Lean rechecks them in order and the active epoch replays the frontier. The current CLI rejects a changed policy or executable and preserves standalone archives separately. Efficient migration and indexed corpus queries remain follow-on engineering.

## Scalable exploration v0.2 (2026-12-19)

The preliminary archived v0.1 export took 6.20 s for 11 declarations, including startup and artifact export. This motivated a separate same-prefix serial/batch restoration benchmark. The final v0.2 run in `runs/v02-SWxSotsu/` rechecked 21 declarations in 8.973 s serially and 0.543 s in a fresh batch worker, with identical audited declarations. The batch revalidates every declaration and uses no imported cached proof environment.

`mvn -o package`, `bash scripts/smoke.sh`, `bash scripts/universe-smoke.sh`, `bash scripts/lean-test.sh`, `node prototype/reproduce.mjs`, and `bash scripts/v02-smoke.sh` passed. The cumulative run finished three epochs with 3 definitions, 18 audited theorems, and 233 experience rows. Six proof terms directly used theorems from earlier epochs. In the 22-decision comparisons, the tested portfolio increased symbolic work without increasing verified output. Interest ranking produced larger expressions, fewer reuse edges and more unresolved conjectures at the same theorem count.

See [the v0.2 validation report](V02_VALIDATION.md) for precise commands, proof evidence, performance measurements, artifact hashes and the assessment of training readiness.

## Generated abstractions v0.3 (2026-12-19)

Added opt-in function templates, definitional predicates and relations, quantified and conditional views, generated inductives, cross-theorem motif extraction, and anti-unified equation proposals in the existing checkpointed universe. The native Lean gate accepted `Genesis.c2002` in epoch two with an explicit use of epoch one's generated function `Genesis.c1001`. Its audit and source are archived at event 78 in `runs/v03-v4r9Vbqg/full-export/`. Two-seed controls, feature ablations and a concept-phase resume passed along with the prior regression suites.

The full universes yielded 28 and 30 admitted declarations, including ten derived concept theorems each. All eight anti-unified equations from the full runs had counterexamples. Measured description length grew by four nodes after paying for the best fold's definition. The 337 learning rows came from four independent universes but a single connected trajectory component, yielding empty held-out splits. See [the v0.3 validation report](V03_VALIDATION.md) for the controls, policy ablations, artifacts, and the proposed v0.4 architecture and evidence gate.

## v0.3.1 correction campaign (2026-12-19)

The eight v0.3 refutations repeated two equations that detached the output variable from the inputs. The corrected planner links complete generated equations to verified families and keeps exact Lean instance examples alongside the new generalization. In the seed-0 guided arm, Lean accepted `c1501` and three earlier statements as instances. The refinement arm recorded a concrete detached-slot witness and verified a repair with no added hypothesis.

The checked full-corpus representations gained 295 bytes on seed 0 and lost 166 bytes on seed 731. Guided exploration retained fewer ordinary results at the same decision cutoff, and compression priority did not improve the result over unweighted guidance in the bounded campaign. The seed-0 and seed-731 diversity arms produced different recursive structures from the controls. Applying proof guidance to those structures produced one certified family per seed. See [the v0.3.1 validation report](V031_VALIDATION.md) for controlled comparisons, provenance, leakage diagnostics, and the proposed masked model design.

The separate collection run `runs/v031-collection-omoe6d1v/` reached 10,000 records under ten independently created manifests. The validated learning dataset contained two connected trajectory components and 2,604 unique canonical encodings. Its split has 4,000 training rows, 6,000 validation rows and no test rows. The raw target was met, while the independent held-out training gate remained unmet.

## v0.4a first policy and family pilot

The archived 10,000 decisions had 2,604 canonical encodings and 376 verified equivalence classes present in multiple universes. Two connected components reflected generated content and lineage despite ten distinct action sequences and a shared foundation. Variant-driven procedural collection produced four components across six universes. Its 30 verified-prefix states yielded 420 matched action trials, with two train components, one validation component and one locked test component. A second seed in each of two families added only six structural keys across 2,313 further proof steps.

The first random-initialized policy used 133,991 parameters. Resuming from six epochs reproduced the uninterrupted epoch 12 weights, optimizer state and metrics. The Java bridge admitted three neural-selected proofs in five engineering reruns and refused a masked and a stale choice. Direct Lean checks accepted the three proofs. The locked family replicated across two seeds. The learned policy matched the interest heuristic on verified discoveries, used fewer symbolic steps, and took more measured branch time. The familiar-family evaluation widened the frontier to obtain four eligible states after overlap filtering. Every selector returned zero verified discoveries there. The symbolic policy remains the default. The [v0.4a report](V04A_VALIDATION.md) records the exact profiles, test results and artifact locations.

## v0.4b Java-native learning pilot

The DJL/PyTorch port reproduced archived reference logits within 1.91×10⁻⁶ and the JS/Lean and Java regression suites passed. Controlled Java training reproduced the twelve-epoch checkpoint from a six-epoch parent. The historical familiar-family oracle found zero verified actions among 50 eligible alternatives. The fresh lock retained three mathematical families across two seeds each. It exposed a productive action in 22 of 30 starts. The validation-selected Java reference produced six primary discoveries, matching interest ordering. The linear architecture produced ten with fewer symbolic steps, at higher branch time. It was not the validation-selected architecture, and requires fresh confirmation before promotion.

The same-action profiling check showed lower median cold Java latency and slower warm reference inference than the archival Python model. Native Lean dominated verified branch cost. The [v0.4b validation report](V04B_VALIDATION.md) records the manifest, exact comparisons and experimental limitations.

## v0.5 autonomous pilot and Discovery Observatory

The frozen confirmation rejected v0.4b linear promotion. The first collection had one isolated component and the second had none. Anchoring family-local recursive bases and requiring generated dependencies in selected concept proposals produced two usable independent components without changing leakage controls. Linear and the reference tied at three verified primary discoveries across 12 distinct snapshots. Linear's branch time per admission exceeded interest's.

Two persistent universes accumulated 406 decisions over five research cycles. The final corpus included 37 definitions, 31 equality theorems, one certified generalization, eight abstraction-use declarations and eleven derived propositions. A later dependency audit found 210 cross-epoch credits. The original evaluation families were quarantined, and later training reverted to the bootstrap after overlapping lineages were excluded. The anchored follow-up tested 15 distinct snapshots in three independent components. Interest verified five primary actions, whereas the validation-selected typed policy verified none. All promotion decisions retained the symbolic policy.

The Observatory verified the natural-number addition interpretation of an independently generated function, the commutativity rediscovery at epoch 2, and a shifted-argument special case. Its static dashboard replay matched byte for byte. The original export was unchanged, and the ordinary pure audit rejected the external declaration dependency. See the [v0.5 validation report](V05_VALIDATION.md) for reproduction paths, interruption evidence, and the limits of the current structural and external evaluation.

## 2026-12-20 · Independent v0.5 audit

Audited the v0.5 working tree over Git revision `3021a73853bcd9d94eaa3452307d8f18b64f911e` using local Java 21.0.2+13, Maven 3.9.11, and Lean 4.19.0 at `6caaee842e94`. The two final pilot corpora contained 88 generated declarations and passed independent kernel, dependency and assumption checks. The replay covered 20 pilot corpus exports and 478 saved admission or restoration inputs, alongside representative historical corpora and both Observatory witnesses. The matching proof-work ablation on the 31 pilot equality goals reproduced archived steps. Removing earlier equality lemmas left 21 independently verified proofs and ten unresolved constructions. Of the 210 distinct cross-epoch dependency credits, 27 are direct references to earlier theorems in declaration bodies.

Independent reconstruction reproduced all five original evaluation quarantines. The v0.4a PyTorch checkpoint and four v0.4b Java models reproduced archived weights. A fresh cycle and interruption recovery retained symbolic operation. Synthetic local fixtures showed that the promotion gate accepts an aggregate with no locked branch evidence and that the Observatory renders an imported formal label without validating the witness. The genuine Lean-core witnesses passed replay. The audit added two targeted trust tests and made no production corrections.

See the [architecture audit](../GENESIS_ARCHITECTURE_AUDIT.md), [scientific audit](../GENESIS_SCIENTIFIC_AUDIT.md), [dataset audit](../GENESIS_DATASET_AUDIT.md), [Observatory audit](../GENESIS_OBSERVATORY_AUDIT.md), [prioritized action plan](../GENESIS_AUDIT_ACTION_PLAN.md) and [commands and evidence](audit-evidence/README.md). Decision is **NO-GO for v0.6** pending review and approval of the corrective implementation plan.

## 2026-12-20 · v0.5.1 trust and scientific evidence integrity

Froze the pre-remediation tree at `aa427ea2537c2c8cb7307f57f1c8faf543c11a0b`, the bit-exact reference executables and pilot evidence under `runs/v051-reference`. The two prior negative fixtures reproduced before editing. The v0.5.1 trust root independently pins Lean, its native/core libraries, the Genesis foundation and allowed auditors. Mathematical export and branch replay now validate exact proof and receipt provenance. The learning runner reconstructs dataset membership, checks novelty and independent evaluation before fitting, and recomputes policy decisions from registered locked evidence. The Observatory validates the two built-in mathematics witnesses before rendering formal labels.

All 20 original pilot exports replayed successfully, including both final corpora with 88 declarations. All nine rejected promotion reviews remained rejected. The bounded two-cycle test kept the size-order symbolic policy and skipped the second fit for no new eligible experience. Signal interruption, six before/after phase marker transitions and five tampered-product scenarios exercised process-level recovery. Thirty JUnit tests, the native suite, and the historical regressions completed. The resumed ten-universe collection validated 10,000 rows on the pinned core. See the [remediation report](../GENESIS_V051_REMEDIATION_REPORT.md), [trust boundary](../GENESIS_TRUST_BOUNDARY.md), [promotion protocol](../GENESIS_PROMOTION_PROTOCOL.md) and [validation record](V051_VALIDATION.md).

## v0.5.2 · Productive mathematical exploration and abstraction reuse

The pre-change working-tree files, the immutable v0.5.1 JAR and their hashes are under `runs/v052-reference`. The registered A–F runs used seeds 0 and 731, four epochs, at most ten typed offers per epoch and a 384-step typed proof allowance. The original 384 MiB Lean RSS ceiling halted all arms before native admissions. The separate 1 GiB follow-up held the search settings fixed and completed every planned frontier. A one-factor screen varied seven generation settings individually.

The typed engine admitted a theorem over an independently generated three-constructor type and later cross-epoch proof reuse. The D runs checked a constructor-context consequence with direct citation in 12 steps. Removing that theorem from retrieval left the same goal unresolved in 72 steps under the matched budget. The instance is identical across the two structural trajectories. D scored typed discoveries in six of eight planned epochs. E and F each scored three of eight despite admitting more typed definitions. All six arms had at least one baseline or typed scored theorem in every completed epoch. Retain the null overall productivity comparison.

The historical 42-admission prefix identified `c3503` as an exact cross-category duplicate of `t17`. All 20 historical pilot exports rechecked, the five pilot candidates remained rejected, and the revised Observatory preserved the approved historical correspondences. No learning was initiated for v0.5.2. The completed evidence supports bounded further symbolic work if separately authorized. [Validation](../GENESIS_V052_VALIDATION.md) · [Experiment record](V052_EXPERIMENTS.md)

## v0.5.3 · Bounded structural discovery and typed counterfactuals

Frozen source and baselines are retained under `runs/v053-reference`. The two active signature recipes ran registered shared, separated, pruning, parameterization, alternate-signature and exploratory combination trials. Separating construction work increased productive opportunities from 2/72 to 14/72 and scored throughput from 0.049 to 0.356 per second. These are bounded paired observations with unequal actual work. H removed eight redundant executions without changing proof work.

Two verified unary diagrams in each I trajectory supported the same two-carrier generalization. Lean checked the explicit operation premise, two earlier witness diagrams per run, and later application to a further carrier. All eight withholding attempts proved the corresponding goal with the ordinary typed portfolio, so the trial did not establish proof-enabling utility for the schema. The conservative family analysis linked all four prospective reservations. No held-out or locked-test outcomes were executed, and no training was initiated. [Validation](../GENESIS_V053_VALIDATION.md)

## v0.5.4 · Learning readiness and mathematical transfer

An audit of v0.5.3 found that constructor-order-normalized overlap alone connected all four reservations. The generic proof schema did not explain the collapse. The new pilot froze 16 prospective roles for strict, transfer and extrapolation analyses. Four train-side recipes were executed. All 117 eligible offers had positive design support, 87 matched executions replayed, and no held-out outcome was collected. A canonical negative screen found no matches between 37 provisional reserved targets and 26 training-side target fingerprints. Semantic target equivalence and complete exposure ancestry remain open.

The resource comparison tied at the same proof cap, Lean submission cap and realized 14-decision prefix. The historical schema ablation found checked reuse at 8 and 24 work units where withholding stayed unresolved. Both variants proved the goal at 64. No neural training, learned promotion or v0.6 execution was authorized. [Validation](../GENESIS_V054_VALIDATION.md)

## v0.5.5 · Self-generated curriculum and typed learning

A sealed proof-first curriculum qualified 386 informative training and 89 validation decisions through exact Java/Lean replay. The first bounded Java/DJL fit trained a 16,961-parameter graph scorer and nine-parameter linear comparator, with frozen model selection restricted to validation. On 48 unseen registered targets, typed completed 36 Lean proofs, symbolic action guidance 9, linear 7 and random 3. The carrier recipes are shared with development. An interrupted locked run preserved committed baseline receipts and continued only unfinished conditions using the original weights and test seal.

The archived autonomous bridge remained tied at 9/16 verified outcomes and exercised the model only once. The result establishes learned action selection in the curriculum, with autonomous discovery improvement unproven. No production learned policy was promoted. [Validation](../GENESIS_V055_VALIDATION.md)

## v0.6 · Transfer opportunity diagnostic

Archived the v0.5.5 evidence in place under a SHA-256 inventory of 2,127 files. The v0.5.5 release ledger matched, including the learner and core JARs, epoch-eight typed weights, optimizer state, results, bridge and foundation. The v0.6 compiled source is archived from the dirty tree over `aa427ea2537c2c8cb7307f57f1c8faf543c11a0b`. Java 21.0.2+13, Maven 3.9.11 and Lean 4.19.0 at `6caaee842e94` were used locally. [Collection registration](../runs/v060-transfer/discovery-registration.sha256) · [Diagnostic registration](../runs/v060-transfer/replay/registration.sha256)

The archived v0.5.5 collector generated four development trajectories under `profiles/v060-diagnostic-discovery.json`. Arm I used families 601 and 602 with seeds 6007013 and 6007021. Arm J used families 603 and 604 with seeds 6007031 and 6007043. Families 651 and 652 stayed unopened. This is a fixed-prefix typed discovery experiment. The structural recipes and operation seed parity give a narrow group of proof shapes. The 84 offers reduced to three coarse structural-risk fingerprints.

The diagnostic enrolled all 144 frontiers, including 34 with no admissible offers. The 32 property states supplied 84 ordinary equalities. The bounded primitive interface offered an action on six, all re-proofs of a verified statement. Both old and expanded interfaces presented zero choices between multiple actions. The existing prover certified 37, the higher-budget oracle 40, and primitive breadth-first search six. The 34 oracle certificates outside the primitive interface used structural induction. Three proofs appeared only with the larger symbolic budget. The matched oracle without theorem retrieval certified the same 40. The resulting evidence supports NO-GO for new training and leaves both prospective evaluations and experimental learning cycles unopened.

The first diagnostic attempt failed on a missing parent directory. The failure receipt and pre-fix executable were kept. The corrected replay ran in a new directory and rechecked all 32 input prefixes and all 28 nonempty candidate batches in Lean. Resource supervision capped each command at 90 seconds, the Java heap at 256 MiB, sampled Lean RSS at 1,024 MiB, and sampled storage growth at 128 MiB. The per-batch Lean deadline was eight seconds, with a five-rewrite maximum, eight counterfactual first actions per interface, 192 symbolic proof units, 1,536 oracle proof units and 1,536 primitive work units.

The core build used `mvn -o package`. Module tests ran with `mvn -o -f genesis-learning/pom.xml test` and `mvn -o -f genesis-observatory/pom.xml test`. They passed 31, 12 and one tests, respectively. Historical command receipts are preserved with the validation record. The collector, diagnostic and reporting invocations were:

```bash
r=runs/v060-transfer
collector=runs/v055-acceptance/jars/genesis.jar
java scripts/V055Supervise.java "$r/supervision/601" "$r" 90 1024 128 \
  java -Xmx256m -jar "$collector" structural-study "$r/discovery-601" "$r/protocol.json" 601 I
java scripts/V055Supervise.java "$r/supervision/replay-601" "$r" 90 1024 128 \
  java -Xmx256m -jar "$r/replay/genesis.jar" transfer-diagnostic "$r/replay/diagnostic-601" \
  "$r/discovery-601/study.json" "$r/protocol.json" "$collector"
python3 scripts/v060-report.py "$r" profiles/v060-diagnostic-gate.json \
  runs/v055-acceptance/benchmark-summary.json --output "$r/report-final"
```

The collection and diagnostic commands were repeated for 602, 603 and 604 with the same budgets and their registered arms. Each output directory was fresh. The archive retains Lean source, dependency audits, per-frontier receipts, exact code and binaries, and the post-run report. [Validation](../GENESIS_V060_VALIDATION.md) · [Observatory](../runs/v060-transfer/report-final/observatory.html) · [Machine-readable report](../runs/v060-transfer/report-final/summary.json)

## v0.6.1 · Scoped induction and action opportunities

The study started at Git revision `3c5fb2e70d3d9f1f0116b1061baebb801a129e5e`. The v0.5.5 and v0.6 evidence manifests rechecked before finalization. The instrumentation reproduced 34 original typed induction certificates with exact emitted Lean text and work counts. Independent action enumeration then exposed the required moves for all 34, including the recursive hypotheses in each case. Lean accepted all reassembled proofs. The original structural prover, Lean foundation and auditor, and promotion boundary remain the same.

Development recipes BINARY, CONDITIONAL, CROSS_PAIR and PAYLOAD ran as families 611–614 with seeds 6100301, 6100326, 6100347 and 6100362. The registered v0.5.4 coverage collector ran from the immutable v0.6 core. The final Java study enrolled 108 frontiers and 98 property offers. At most 64 moves were available on a path, with 32 states and 4,096 work units per search or continuation, and a 10 s native batch deadline. All four supervised final probes completed within the 90 s wall, 256 MiB JVM heap, 1,024 MiB sampled Lean RSS and 128 MiB sampled output-growth limits. Recipes 671 and 672 remained unopened.

The 284 forced trials split into 142 independently verified and 142 bounded unresolved continuations. Two decisions on the same initial payload goal exposed a verified versus unresolved alternative based on the induction variable. At most four fingerprints qualified when any unequal verified continuation cost was counted. Eight coarse target fingerprints were present across all offers. Training remained closed against the registered minimum of 12 across at least two recipe strata. Twenty property frontiers offered both verified and unresolved nonduplicate alternatives under the same cap, suggesting a higher-level conjecture-selection study.

The bounded curriculum generated two independent contexts and sealed 20 exercises. A preliminary generator hit an ill-typed mixed-payload cross fold, and the corrected generator used only available typed fields and recursive results. The follow-up added four parameterized lifts. The historical v0.5.1 interruption regression required an unsandboxed retry for native child-process enumeration. It passed, as did 34 core, 12 learner and one Observatory tests, native and historical regressions, and 20 archived corpus and five promotion receipt replays.

```bash
r=runs/v061-induction
collector=runs/v060-transfer/replay/genesis.jar
java -Xmx256m -jar "$collector" readiness-reserve "$r/reservations" "$r/protocol.json"
java scripts/V055Supervise.java "$r/supervision/collect-611" "$r" 90 1024 128 \
  java -Xmx256m -jar "$collector" readiness-study "$r/discovery-611" "$r/protocol.json" 611 I coverage "$r/reservations"
java -Xmx256m -jar "$r/trace-engine.jar" induction-trace "$r/reference" runs/v060-transfer
java -Xmx256m -jar "$r/final/genesis.jar" induction-replay "$r/final/historical" "$r/reference/traces.json" runs/v060-transfer "$r/gate.json"
java scripts/V055Supervise.java "$r/supervision/final-611" "$r" 90 1024 128 \
  java -Xmx256m -jar "$r/final/genesis.jar" induction-opportunities "$r/final/probe-611" \
  "$r/discovery-611/study.json" "$r" "$r/search.json" "$collector"
java -Xmx256m -jar "$r/final/curriculum-engine.jar" induction-curriculum "$r/final/curriculum-parameterized" \
  "$r/curriculum-plan.json" "$r/gate.json"
python3 scripts/v061-report.py "$r"
```

The supervised phases above were repeated for 612, 613 and 614. Use fresh output directories for a new run. The manifests bind the actual binaries, registered profiles, compiler sources and completed evidence. [Validation](../GENESIS_V061_VALIDATION.md) · [Discovery registration](../runs/v061-induction/registration.sha256) · [Final evidence](../runs/v061-induction/evidence.sha256)

## v0.6.2 · Conjecture selection and initial proof strategy

Registered Track B before collection at Git revision `cc1a60fb1faae85c24b991d3b57d84f53a2dcd27`. The expanded profile registered 24 training, 12 validation and eight reserved families across the BINARY, CONDITIONAL, CROSS_PAIR and PAYLOAD recipes. It fixes seed start 6205000 and stride 103, four stages, 384 typed symbolic work units, 50 ms for finite checking, an 8 s native deadline, and 32 states, 4,096 work units and 64 moves for a strategy search. Investigations and their controller inputs were sealed against the exact rechecked prefix. A–B native verification and work metrics were kept separate.

The existing v0.6.1 collector produced 36 complete dev trajectories. The initial resource monitor encountered three concurrent pending-file renames. The corrected file visitor treated that specific disappearing path as an atomic publication race, and the same three seeds completed in fresh directories. All 36 probe profiles finished. Of 1,296 recorded frontiers, 422 had no admissible offers and 288 were property frontiers. There were 325 verified receipts across 59 distinct structural targets, 742 finite constructor witnesses, 32 unresolved investigations, 146 unexecuted legal offers and 144 known redundancies.

Conjecture selection met the raw opportunity-volume target at 147 training and 77 validation observations. Screening left 11 and eight, with 10 and five distinct menus in one recipe. The strategy gate retained one and two observations on one target per role. Target normalization found 88 cross-development keys, 47 historical recurrences, 86 development-to-reserve matches and 40 shared keys between evaluation and test reserves. The two objectives missed the registered thresholds. No training, reserved target proof search, or autonomous controller cycle opened.

The DJL typed initializer seeded 10,596 parameters and the linear comparison initialized 1,028. Both zero-update files reproduced exactly. Core, learner and Observatory passed 36, 13 and one tests, respectively. All 34 v0.6.1 induction fixtures replayed again, the 20 archived mathematical export receipts and five promotion decisions matched and the historical regressions completed.

```bash
r=runs/v062-controller
collector=runs/v061-induction/final/genesis.jar
python3 scripts/v062-register.py profiles/v062-research.json "$collector" "$r"
java -Xmx256m -jar "$collector" readiness-reserve "$r/reservations" "$r/collector.json"
java scripts/V055Supervise.java "$r/supervision/collect-6210" "$r/collection" 90 1024 128 \
  java -Xmx256m -jar "$collector" readiness-study "$r/collection/6210" "$r/collector.json" 6210 I coverage "$r/reservations"
java scripts/V055Supervise.java "$r/supervision/probe-6210" "$r/probes/6210" 90 1024 128 \
  java -Xmx256m -jar "$r/genesis.jar" research-frontier "$r/probes/6210/evidence" "$r/collection/6210/study.json" "$r" "$collector"
java -Xmx256m -jar "$r/seal-engine.jar" research-seal "$r/sealed/6260" "$r" 6260
java -Xmx256m -jar "$r/controller-learner.jar" controller-initialize "$r/untrained" "$r/research.json"
python3 scripts/v062-report.py "$r" runs/v055-campaign/seal/seal.json
```

The commands use new output directories when reproduced. The receipts also retain source hashes, randomized observation probabilities, exact Lean certificate inputs and local execution costs. [Validation](../GENESIS_V062_VALIDATION.md) · [Registration](../runs/v062-controller/registered.sha256) · [Final evidence](../runs/v062-controller/evidence.sha256)

## v0.6.3 · Observational conjecture generation

Started at Git revision `510a86731e8b8407e218d9d37aba902f3bf5ff70`. Registered six training, three validation and three final-test construction families with explicit carrier layouts and seeds. Each used the same six base operations. The C arm added five typed construction steps per family. The template and observational arms shared the identical base prefix. Builder keys found 72 unique base operations and 132 unique enriched operations, with zero normalized body overlaps across roles. The target seal found no cross-role exact structural target overlap among plausible candidates.

The first preparation spent its generation allowance producing the input panel, leaving no budget to enumerate B/C expressions. It stayed closed to proofs. The corrected engine divided the original work ceilings between sample construction and expression enumeration, and between vector grouping and independent challenge checks. It generated a new sealed run without altering the registered recipe, seed, total work or training thresholds. The cap was 90,000 generation and 220,000 evaluation units per scope, with 540 interned expressions, seven representatives per class, 48 proposals and eight offers per size band. The 384-unit typed prover and 8 s native deadline were matched across arms.

Prospective C menus numbered 37 training and 17 validation before proof outcomes, below the 100 and 30 targets. The feasibility investigation kept all 540 development menus, including 390 empty ones. Template A checked 68 properties and yielded zero informative menus. B and C each checked 87 properties and yielded 27 and 26 informative menus respectively. Initial and challenge counterexamples remained separate from bounded unresolved outcomes and did not qualify the readiness gate. All final-test target proofs stayed unopened.

The screened C evidence authorized one DEVELOPMENT-ONLY fit with 16 training-side frontiers and one fully observed internal check from family 6315. The unchanged DJL encoder and same-feature linear scorer each completed 64 updates over four registered epochs. The typed controller selected the same 383-unit verified conjecture as the interest heuristic. The linear scorer selected an unresolved conjecture. The one-check result leaves scientific transfer and policy utility unvalidated. No scientific test or production activation ran.

```bash
r=runs/v063-observation
python3 scripts/v063-exposure.py runs/v062-controller runs/v055-campaign/seal/seal.json "$r/exposure-registration.json"
java -Xmx256m -jar "$r/observational-engine.jar" observe-prepare "$r/prepared-corrected" \
  profiles/v063-observation.json "$r/exposure-registration.json"
java scripts/V055Supervise.java "$r/supervision/6310" "$r/formal/6310" 90 1024 128 \
  java -Xmx256m -jar "$r/observational-engine.jar" observe-investigate "$r/formal/6310/evidence" "$r/prepared-corrected" 6310
python3 scripts/v063-report.py "$r"
java -Xmx384m -jar "$r/development-learner.jar" controller-observation-development "$r/development-fit" \
  "$r/development" "$r/prepared-corrected/profile.json"
java -Xmx384m -jar "$r/development-check-learner.jar" controller-observation-check "$r/development-fit" \
  "$r/development" "$r/prepared-corrected/profile.json"
```

The supervised proof phases repeated for all nine non-test families. Use new destinations when reproducing. The retained evidence covers exact binaries, generated Lean sources, native proof and dependency receipts, role commitments, optional training-side authorization and the frozen prior inventories. The native suite, 39 core tests, 13 learner tests, one Observatory test, 34 induction replays, 20 archived corpus receipts and five promotion reviews passed. [Validation](../GENESIS_V063_VALIDATION.md) · [Prospective registration](../runs/v063-observation/prospective.sha256) · [Role seal](../runs/v063-observation/target-seal.sha256) · [Final evidence](../runs/v063-observation/evidence.sha256)

## v0.6.4 · Behavioral operation exploration

Started at Git revision `e2d7d6ae7b6380b360a62158d7dfa347818c705b`. Registered 12 construction contexts across training, validation and final-test roles, four matched arms, and separate completion, cost and ranking gates. Six construction slots per context offered four typed proposals each. The behavioral selector used discovery-panel novelty and maintained a separate exploration slot. An additional stratified challenge panel was common to all arms. The reference retained its v0.6.3 operation prefix and band menu rule.

The registered proof caps were 384 typed search units, 8 s per native deadline and 12 investigations per context and arm. Nine development contexts completed. Arms A through D verified 45, 38, 46 and 35 distinct properties and produced 11, 20, 9 and 9 informative menus, respectively. Within the combined arm the three validation groups missed the five-group pointwise minimum, the cost observations had zero exhausted strata, and ranking missed its 100/30 target with six training and three validation menus. All three final-test groups stayed sealed.

The development fit used 48 combined-arm and 36 auxiliary behavioral-arm training observations. The latter contributed pointwise labels without ranking gradients. Two other training-role groups were reserved for internal checks. Joint training with auxiliary observations improved work prediction on both check groups and made the same selections as pairwise-only training. The result supports further investigation of pointwise supervision. Scientific transfer, autonomous productivity and production promotion were unqualified.

```bash
r=runs/v064-behavior
java -Xmx256m -jar "$r/genesis.jar" behavior-prepare "$r/prepared" \
  profiles/v064-behavior.json runs/v063-observation/prepared-corrected/profile.json "$r/exposure.json"
java scripts/V055Supervise.java "$r/supervision/6410" "$r/formal/6410" 90 1024 128 \
  java -Xmx256m -jar "$r/genesis.jar" behavior-investigate "$r/formal/6410/evidence" "$r/prepared" 6410
python3 scripts/v064-report.py "$r"
java -Xmx384m -jar "$r/learner.jar" controller-behavior-development "$r/development-fit" \
  "$r/development" "$r/prepared/profile.json"
python3 scripts/v064-report.py "$r" --report-only
```

Reproduce the supervised command for 6410–6415 and 6440–6442, using fresh output paths. The report-only step uses a fresh report directory. The run preserves the registered preparation and investigation binary, the final core build, the learner executable, exact Lean inputs, role and dataset commitments, process receipts and model parameters with trainer state. [Validation](../GENESIS_V064_VALIDATION.md) · [Registration](../runs/v064-behavior/registration.sha256) · [Target seal](../runs/v064-behavior/target-seal.sha256) · [Evidence inventory](../runs/v064-behavior/evidence.sha256)

## v0.6.5 · Direct generative conjecturing

Started at Git revision `88858d8211e378e55056c4b1f61d561c5d06286f`. The masked autoregressive decoder has 156,224 randomly initialized parameters. It fits typed demonstrations derived from archived training-role Genesis results. The registered treatment resumes the first checkpoint only on screened native-verified results from its own eight adaptation contexts. Both checkpoints freeze before the six validation contexts and 12 final-test contexts open. Four additional contexts evaluate two-epoch research and theorem withholding. The symbolic observational and typed mutation controls start from identical knowledge and use the same formal budget.

Preflight rebuilt the carrier recipes before fitting after the existing five-constructor bound rejected the original drafts. The first adaptation dispatch omitted parent directories and failed before any episode started. The corrected runner resumed the existing fitted checkpoint. The original profiles, dispatcher, failure receipts and repair digest remain in the archive. Neither correction changed the registered thresholds, proof caps, role counts or frozen decoder.

The sealed test yielded 59 useful properties for the observational generator, zero for uniform grammar sampling, 137 for the frozen decoder, 140 for the updated decoder and 51 for mutation. The update gained 2.2% against the registered 20% threshold and received a STOP decision. On growing corpora the frozen and updated models produced 42 and 40 useful properties respectively. Withholding confirmed two specific symbolic-corpus effects across two eligible probes. The separate hindsight diagnostic checked four constructor obligations from two unresolved goals through Lean.

```bash
r=runs/v065-generation
java -Xmx384m -jar "$r/genesis.jar" conjecture-prepare "$r/prepared" profiles/v065-generation.json \
  "$r/learner.jar" runs/v064-behavior
python3 scripts/v065-study.py "$r" learn
python3 scripts/v065-study.py "$r" evaluate
python3 scripts/v065-study.py "$r" trajectory
python3 scripts/v065-report.py "$r"
java -Xmx384m -cp "$r/diagnostics.jar" genesis.HindsightProbe "$r" "$r/hindsight"
```

Use fresh destinations for reproduction. The diagnostics executable adds the independent hindsight audit entry point. The registered core executable ran every experimental arm. [Validation](../GENESIS_V065_VALIDATION.md) · [Protocol](V065_RESEARCH_PROTOCOL.md) · [Checkpoint lock](../runs/v065-generation/evaluation-lock.json) · [Evidence inventory](../runs/v065-generation/evidence.sha256)

## v0.6.6 · Independent confirmation

Started at Git revision `557630808afbb1423d869f563906d5a60f7bff82`. The registered confirmation reuses the 156,224-parameter decoder, frozen v0.6.5 C and D, and the original prover and auditor. It seals 20 fresh test contexts, deepens compositional terms and excludes symmetry-wrapped direct lemma proofs from new credit. The v0.6.5 archive's 6,169 hashes rechecked. The original STOP remains in the historical validation.

The first development calibration gave D 152 of 180 theoretical credits and failed the utilization gate. No episode censored a candidate at that cap. Before opening the test, the separately registered budget amendment raised the formal cap to 40 and repeated development calibration. D again earned 152 credits, now 63.3% of the bound. All candidate, wall, proof-work and verification budgets except the per-context formal cap, and all test role assignments and acceptance thresholds, stayed fixed.

Eight fresh adaptation contexts provided 115 verified examples and 835 construction decisions. Paired withholding found three cases of audited lemma use with a 20% or greater work reduction and zero newly enabled proofs across eight tested pairs. The fourth positive required for a usefulness-only treatment was absent. The registered fallback trained E on all eligible first-epoch verified results for 28 updates. A separate hindsight diagnostic verified two concrete constructor cases while their original goal remained unresolved.

On the 20 sealed test contexts A/B/C/D/E yielded 308/118/397/510/527 useful results. E gained 3.3% over D, the stronger frozen reference, with a paired 95% interval from −2.7% to +10.0%. D used 63.75% of the test ceiling and both arms produced about 1.30 credited conjectures per process second. The confirmation decision was STOP THIS LEARNING ARCHITECTURE, independent of the original v0.6.5 STOP. The native Lean suite and 34 historical induction fixtures rechecked.

[Validation and exact run paths](../GENESIS_V066_VALIDATION.md) · [Reproduction](../METHODOLOGY.md) · [Original protocol](V066_PROTOCOL.md) · [Calibration amendment](V066_CALIBRATION_AMENDMENT.md) · [Evidence](../runs/v066-confirmation/evidence.sha256)

## v0.7 · Goal-directed auxiliary lemma invention

The original v0.6.6 learning-architecture STOP remains unchanged. This registered campaign isolates whether a new auxiliary lemma enables or accelerates a specified target under a fixed prover. It reserved 30 internal operation contexts with four targets each, opened only 18 development contexts, and independently replayed every useful intervention. Goal-directed symbolic invention solved 43 of 72 targets versus 11 for full-budget direct symbolic search. On the fixed 16-target subset the counts were A 1, B 8 and frozen C 2. A separate experimental check found one independently verified downstream use among 18 same-family interventions. Historical withholding yielded seven useful curriculum examples across eight pairs.

The independent dataset gate failed. Coarse target skeletons crossed roles for 102 of 120 targets even though operation ancestry and exact target keys were disjoint. Only three prospective examples from two training contexts passed the screen and validation contributed none. The 48 reserved final-test target outcomes stayed sealed. No policy fit or autonomous update ran. Local evidence includes trial costs, full proof receipts, paired work measurements, redacted observations and separated labels. [Validation](../V07_SCIENTIFIC_VALIDATION.md) · [Protocol](../V07_RESEARCH_PROTOCOL.md) · [Observatory](../runs/v070-lemma/invention.html) · [Evidence](../runs/v070-lemma/evidence.sha256)

## 2026-12-21 — v0.7.1 proof-first curriculum pilot

Reconstructed the historical 102/120 coarse overlap from committed construction surfaces and development traces. Construction-only preflight rejected world 7190 for an operation ancestry collision. Before any target investigation, introduced a single cross-carrier constructor field, archived the rejected manifest and sealed the corrected 28-world profile. The preregistered thresholds and existing v0.7 reservations were unchanged.

The first wave generated 72 checked exercises and 24 positive causal labels, with eight training and six validation rows retained after deduplication. The training shortfall stopped collection. The separate 24-target memory experiment solved 15 targets versus 10 direct with greater total work and time, and found no later dependency reuse. No neural fitting or test outcome access was authorized. The v0.6.6 STOP and v0.7 data-gate failure remain historical. See [protocol](../V071_RESEARCH_PROTOCOL.md), [results](../V071_SCIENTIFIC_VALIDATION.md), and [evidence](../runs/v071-curriculum/evidence.sha256).

## 2026-12-21 — v0.8 constructive theory formation

Audited candidate generation, representations, symbolic proof search, finite observations, native verification, persistence and neural encoding. Reviewed HR, Peano, MINIMO, DreamCoder and UseFor for methodology. Registered fixed-stream and evolving-theory arms. The existing pinned foundation and auditor accepted constructive logical encodings using dependent products and functions. An interrupted engineering preflight preserved construction artifacts without opening any proof outcomes. The final preregistered campaign ran 24 five-epoch trajectories.

Verified 15 distinct two-hypothesis goals and admitted nine distinct generated predicates. The 14 standalone existential targets remained unresolved; none of their operational source expressions entered the fixed B witness search. No witness procedure activated, no acquisition helped a later proof, and no new training was admitted. Earlier STOP and NO-GO decisions and unopened cohorts are preserved. See [protocol](../V08_RESEARCH_PROTOCOL.md), [validation](../V08_SCIENTIFIC_VALIDATION.md), and [machine-readable results](../runs/v08-theory/summary.json).

## 2026-12-21 — v0.8.1 witness diagnostics

Authenticated all 14 historical fixed-B witness targets, reconstructed 106 attempted candidates and accounted for 28 omitted typed source expressions. Both explicit-witness allowances recovered zero targets. An independently registered residual test separated equality proof construction from proposal coverage: 26 typed runs ended unresolved below their cap, two reached the leaf work cap, and all 28 multi-goal comparisons reached registered cutoffs. The fresh synthesis, reuse and neural branches stopped at feasibility. Existing proof trust checks and archive inventories passed. [Protocol](../V081_RESEARCH_PROTOCOL.md) · [Validation](../V081_SCIENTIFIC_VALIDATION.md)

## 2026-12-21 · v0.9 proof-first neural proof generation

Registered a local Java 21 and DJL CPU PyTorch study over the pinned Lean foundation and auditor. The first developmental pilot fitted a complete program decoder from random weights and proved 14 of 37 targets. It exposed a constructor-peeling shortcut in its existential family. The pilot and its checkpoint are retained. The corrected witness generator samples a constructed fold input, makes its behavior over an open seed the target and withholds the witness.

The corrected campaign audited 265 complete derivations and retained 186 distinct statement keys across all five levels. The fitted checkpoint closed 6 of 36 developmental goals, against 0 for random weights and 10 for direct symbolic proof search. It emitted the exact withheld teacher witness 24 times in 72 attempts, with no accepted complete witness proof. All six arms closed 0 of 12 unplanted propositions. H1 met the bounded gate. H2 remains developmental and H3 did not open. v0.8.1 evidence and its STOP and NO-GO decisions were carried forward.

Reproduce with `bash scripts/v09-study.sh runs/v09-reproduction`. The two cohort runs, token supervision, original Lean submissions, diagnostics, receipts, comparison attempts and checkpoints are separate archives. See the [registration](../V09_RESEARCH_PROTOCOL.md), [results](../V09_SCIENTIFIC_VALIDATION.md), [provenance](../RESEARCH_PROVENANCE.md) and [bibliography](../REFERENCES.bib).

The first attempted collection exceeded the term parser depth before fitting. The pilot reran with a compatible depth bound, and the final campaign added the registered witness amendment. Final regressions passed 53 core, 13 learner and one Observatory Maven test, native Lean tests, 34 induction fixtures, 20 archived corpus exports and five read-only historical gate recomputations. The second corrected fit reproduced both weight digests. The Observatory authenticated 288 submissions. [Corrected evidence](../runs/v09-qualified-witness/evidence.sha256) · [Pilot evidence](../runs/v09-development/evidence.sha256) · [Regression outputs](../runs/v09-regressions)

## 2026-12-21 · v0.9.1 neural-guided constructive proof search

Replayed the corrected v0.9 development record. Of 244 unsuccessful programs, 188 first failed on an intermediate expression, 36 on a premise or theorem application and 20 at the token ceiling. Symbolic completion using an archived model-generated witness verified one of nine tasks. Teacher-witness and conversion-prefix continuation closed none. The diagnostics were isolated from evaluation.

A 70-attempt pilot yielded 50 new canonical proofs. The expansion added 165 independent full demonstrations in total, alongside 111 screened archive proofs and 11 separately audited scoped closures. Selected structured weights after two-seed validation, with 144 full proofs and the scoped supplement. The development comparison gave 5/18 direct, 11/18 neural guided and 12/18 hybrid. All arms found zero proofs on 12 unplanted goals.

Registered a separate teacher-only reserve and qualified track A with 36 targets across three independent seeds. With frozen weights and the same resource ceilings, direct proved 10/36, v0.9 complete sampling 8/36, v0.9.1 complete sampling 15/36, guided 29/36 and the actual hybrid 32/36. Both matched gains passed the registered paired criterion within mechanisms. B contains 33 screened teacher proofs and remains unopened after the development witness floor. C and H4 did not qualify. [Protocol](../V091_RESEARCH_PROTOCOL.md) · [Scientific validation](../V091_SCIENTIFIC_VALIDATION.md)

Final checks passed 56 core, 13 learner and one Observatory Maven test, native Lean, the JavaScript reference, previous smoke and recovery scripts, 34 historical induction fixtures, 20 archive exports and five non-promoting historical gate replays. The new Observatory authenticated 52 development submissions and shows the actual symbolic and neural paths taken by the hybrid. [Evidence ledger](../runs/v091-guided/evidence.sha256) · [Regression outputs](../runs/v091-regressions)

## 2026-12-21 · v0.9.2 expert iteration

Calibrated five generator families on two fresh frozen-model development lineages. The registered mixture yielded 9/18 in calibration and 21/40 on the fresh five-lineage primary cohort. Native verification admitted 23 model-generated proof-backed acquisitions and no complete unplanted acquisitions. Five acquisition conjectures had sampled refutations. Two native-checked partial cuts had vacuous binder artifacts and the exploratory hindsight arm did not qualify. Tightened the cut filter without starting another update cycle.

From the identical v0.9.1 weights and Adam state, matched 12-step updates gave 22/40 for replay, synthetic and acquired-only. Acquired-only improved on the frozen 21/40 by +2.5 percentage points (seed-cluster 95% interval 0 to +7.1), below the registered threshold. The hybrid moved from 26/40 to 27/40. Stronger frozen search produced 13/15 versus 9/15 under the primary allowance on the scoped subset. All five weights closed the same one held-out unplanted conjecture and all six preservation targets. No update was promoted, and the historical reserve stayed sealed. [Scientific validation](../V092_SCIENTIFIC_VALIDATION.md) · [Research protocol](../V092_RESEARCH_PROTOCOL.md)

Final validation passed 58 core, 13 learner and one Observatory Maven test, native Lean tests and historical smoke, recovery and trust regressions. Independently rechecked 34 induction fixtures and 20 archival exports, preserved five non-promoting decisions and verified 67,618 historical artifact hashes. The Observatory authenticated 308 Lean links. [Evidence manifest](../runs/v092-expert/evidence.sha256) · [Regression outputs](../runs/v092-regressions)

## 2026-12-22 · v0.9.3 search distillation and contrastive reasoning

Preregistered an unchanged-model four-rung search comparison. Frozen pilot closure was 11, 13, 15 and 15 across 31 fresh statements. Two clean 768-state gaps arose in scoped reasoning and induction reuse, with verified proofs at 1,229 and 1,069 states. The two paths contributed 48 supervised positions and eight local same-scope negative pairs. The four-proof expansion gate and the fitting gates remained closed.

On the screened five-lineage held-out cohort, frozen proof counts were 8, 13, 17 and 18 of 40. Five extra successes beyond 768 states occurred across three mechanisms. The unplanted stream had four sampled refutations, eight unresolved conjectures and no verified proofs. No training was run and no evidence of a distillation effect or amortization was available. All old STOP and NO-GO outcomes remain intact. [Protocol](../V093_RESEARCH_PROTOCOL.md) · [Scientific validation](../V093_SCIENTIFIC_VALIDATION.md)

Final checks passed 75 Maven tests, native Lean and historical regressions. Rechecked 34 induction fixtures and 20 archive exports, recomputed five non-promoting historical gates and verified 70,214 historical artifact hashes. The Observatory authenticated 115 Lean links. The frozen search and trust classes match v0.9.1 byte for byte. [Evidence](../runs/v093-distill/evidence.sha256) · [Regressions](../runs/v093-regressions)

## v0.9.4 scaled frontier learning

Preregistered one local 384-target campaign on the qualified frozen v0.9.1 model. Four families remained sampled under the planned wave-two allocation. Collected 51 clean frontier proofs across 32 lineages from 368 screened targets, with 196 frontier-specific and 916 general contrast pairs. All training dataset gates passed. The two learning rates tied at 2/8 development proof closures and the registered rule chose 0.00035. Independent validation selected the shared eight-step checkpoint.

At 768 states on 64 fresh within-mechanism targets, frozen, replay, ordinary, frontier-only, frontier contrast, general contrast and synthetic teacher closed 23, 24, 23, 25, 25, 23 and 25 goals respectively. Frontier-only gained two scoped goals against each of frozen and ordinary, +3.125 percentage points [0, 7.813] by the preregistered paired site bootstrap. This missed the +8 point criterion. Contrastive supervision changed no proof outcomes in either paired comparison. The 32-target resource slice retained both frozen extended-search advantages. All arms closed the four preservation goals and zero of 16 unplanted goals.

Stopped the tested frontier learning recipe at the registered decision. Nothing was promoted. Retained all historical STOP and NO-GO decisions and sealed reserves. Passed 77 Maven tests, historical and native trust checks, 34 induction replays, 20 archive replays, five historical gate recomputations and 71,385 historical artifact hash checks. [Protocol](../V094_RESEARCH_PROTOCOL.md) · [Scientific validation](../V094_SCIENTIFIC_VALIDATION.md) · [Evidence](../runs/v094-scaled/evidence.sha256)

## v0.10 constraint-guided proof planning

Registered a 30-goal development diagnostic over multi-variable chains, theorem rewrite, scoped congruence, induction with theorem reuse and constructed witnesses. The frozen v0.9.1 prover closed 5. Teacher strategies closed 15 and teacher operands closed 28. Operand assistance recovered 23 of the 25 frozen misses, with especially clear separation from strategy assistance in rewrite and witness tasks.

A bounded Java operand resolver reconstructed 27 teacher proofs across five strata. At a shared withheld-operand prefix, it improved closure from 6 to 24 and reduced total invalid operand episodes from 4,233 to 2,103. The per-state invalidity rate rose 14.92%, missing the registered decrease. Unassisted factorized search closed four rewrite targets missed by both frozen and direct symbolic controls, with zero new closures in the other strata. Eight unassisted verified proofs retained checked local ambiguities. The all-criteria feasibility gate failed. Stopped before training or opening new evaluations. [Protocol](../V010_RESEARCH_PROTOCOL.md) · [Decision](../V010_SCIENTIFIC_VALIDATION.md) · [Evidence](../runs/v010-planning/evidence.sha256)

## v0.11 grounded mathematical learning and cumulative discovery

Implemented an axioms-only certificate-bearing grounded engine, latent graph-policy learner, and an isolated knowledge-selection experiment. The pinned Lean verifier admitted 1,536 roots and 10,646 scoped training positions across 24 lineages. Independent validation contained 1,303 positions. Runs at 108,494, 985,510 and 4,712,574 parameters completed 1,024 updates. The edge-channel comparison was also completed at matched capacity. Larger models improved supervised validation loss. The validation-selected learner and empty-knowledge grounded control closed the same 46/48 development goals.

All four retrieval arms lost proof coverage versus empty knowledge. Several random, generality and low-reprovability proofs used stored dependencies. Additional exploration verified four unplanted targets, 24 explicitly library-composed goals and two hindsight fragments. The selected two-rule procedure saved 1,621 abstract representation units across the corpus with the definition charged. Lean rechecked 131 independently generated validation proof expansions, with primitive execution unchanged.

The scientific reservation and historical reserves stayed sealed. No weights or theorems were promoted. The next comparison should isolate retrieval overhead on a calibrated frontier before scaling the model again. [Protocol](../V011_RESEARCH_PROTOCOL.md) · [Decision](../V011_SCIENTIFIC_VALIDATION.md) · [Evidence](../runs/v011-grounded/evidence.sha256)

## v0.12 large-scale mathematical pretraining

Registered two conservative typed environments and a resumable parallel factory. The factory completed 88 lineage shards with 10,240 distinct verified training roots and 512 validation roots. The second invocation resumed committed work and verified 9,984 further training roots in 140.77 seconds. Seventeen coarse certificate skeletons remain a material diversity constraint.

The randomized 1.05M decoder completed both 2,000- and 10,240-root schedules at 3,072 updates. Full-pool proof-token validation loss reached 0.203 versus 0.391 for the smaller pool. A 5.04M capacity arm reached 0.112 at the same update count. The 19.90M hardware profile completed 32 updates after a nonfinite initial attempt. The original validation-selected pure decoder closed six of 32 development goals, with four fold and two mixed-sort proofs. No symbolic fallback added a closure. The independent stream yielded zero proofs in 64 unplanted rollouts. The registered gate stopped RL and expert iteration before weight updates.

The 100k and larger datasets and scientific generalization work remain unqualified. The recommendation is to broaden proof mechanisms and calibrate complete-proof controls before scaling the existing templates or attempting policy optimization. [Protocol](../V012_RESEARCH_PROTOCOL.md) · [Scientific decision](../V012_SCIENTIFIC_VALIDATION.md) · [Evidence](../runs/v012-scale/evidence.sha256)

The fixed supplemental development comparison closed 3/32 for the smaller data pool, 6/32 for the original full 1.05M pool and 14/32 for the full 5.04M arm. The 5.04M arm gained nine goals and lost one versus the original full arm. The prior RL gate and sealed evaluation decision remained fixed. [Supplemental registration](../V012_PROOF_COMPARISON_ADDENDUM.md)

## v0.13 mathematical scaling and first Level 1 policy campaign

The verified factory resumed from eight committed shards and closed at 100,352 training roots and 2,048 validation roots. The two invocations took 721.28 combined wall seconds and retained 571 independently checked alternative programs. Declaration-aware canonical keys separate the roles, and the reports also disclose cross-basis normalization matches. The 1.05M and 5.04M models consumed every training root in 12,551 updates. A separate 19.90M arm passed its 128-update finite optimizer reload profile. The campaign added same-generator 10K controls and one repeat initialization for the compact slice. These supplements preserve the original matched and complete-pass endpoints.

A 38/64 frozen rollout across seven lineages passed independent Level 1 qualification. Twelve rounds per trainable arm followed. Masked policy and masked policy plus replay each verified 121 of 288 acquisition attempts. Expert iteration acquired 118. On the separate assessment, frozen typed generation verified 37/64, synthetic continuation and both policy arms each verified 38/64, and expert iteration verified 35/64. The strongest symbolic result was 48/64. The budgeted hybrid verified 45/64. On the exploratory composition panel the 5.04M full-pass fit verified 13/16, against 12/16 for the symbolic control. Both 10K same-generator fits verified zero on this panel. The unplanted panel yielded no verified results.

The result qualifies the large factory, full-corpus fitting, and an executable Level 1 policy campaign. The outcome does not establish a policy advantage or autonomous discovery. The historical scientific archive and the final v0.13 reserve stay closed. Both the initial native timeout under load and the authorized historical interruption retry are retained in the regression evidence.

Reproduce from the repository root using `bash scripts/v013-study.sh runs/v013-reproduction`. Individual `factory`, `fit`, `volume`, `policy`, `benchmark`, `report` and `seal` phases support resumable execution. [Protocol](../V013_RESEARCH_PROTOCOL.md) · [Scientific decision](../V013_SCIENTIFIC_VALIDATION.md) · [Observatory](../runs/v013-scale/observatory.html) · [Evidence](../runs/v013-scale/evidence.sha256)

## v0.14 cumulative competence and guided self-play

The pinned factory closed a 100,352-root tranche and resumed to 251,904 new roots across 492 shards. The first tranche cleared all structural and throughput thresholds. The one-million-root storage estimate included a 5 GiB reserve and exceeded available capacity, so the registered 250K local continuation applied. Both environments remain conservative. The expanded mixed-sort grammar adds partitioned branching, with 61,427 checked program roots passing the archived-shape screen. A resume check reopened the completed inventory without changing its manifest.

The two frozen models fit different generations. The old 5.04M checkpoint verified 39 familiar targets and zero compositions on the fresh panels. The v0.13 full-pass reference verified 34 familiar goals and 46 compositions. The three continuation strategies consumed matched 131,072 proof-target tokens each on two independently ordered sampler seeds. E was the only balanced treatment that passed both eligibility thresholds. It verified 41 and 42 familiar goals, and five and ten compositions. Replay improved familiar verification relative to the v0.13 start under this treatment while losing a substantial fraction of its composition capability.

The learned prefix value raised the developmental result from 54 to 55 of 64 at increased prefix work. The guide and uniform ranks acquired no independent conjecture proofs over two cycles. Verified forward deductions were abundant, but neural greedy selection used one erased program shape per cycle. The adaptive premise-weakening probe verified no conjecture. The paired theorem-withholding test found no attributed reuse benefit, and no autonomous cycle-two weight update was admitted.

[Prospective protocol](../V014_RESEARCH_PROTOCOL.md) · [Scientific validation](../V014_SCIENTIFIC_VALIDATION.md) · [Study driver](../scripts/v014-study.sh)

The separate 100-round experiment started from E at seed 140513. Both policy variants took 100 optimizer steps. Expert iteration took 91. On the independent familiar and composition panels the selected balanced start verified 42 and nine goals. Synthetic continuation verified 56 and 30. Expert iteration verified three and zero. Pure masked policy verified 43 and 11, and masked policy plus replay verified 45 and ten. Neither policy variant beat the supervisory control. The registered 1,000-update stage remained closed. Supplemental frozen checks found a continued composition advantage for v0.13 on the same panel.

## v0.15 Multiverse feasibility

The first packing operation overlapped the owner's deletion of archived run directories to free disk space. The v0.12 training objects and 149 v0.13 shards were already packed. A separately registered recovery authenticated those objects and the surviving v0.14 archive. The resulting overlay has 335,218 eligible roots and occupies 130.51 MB of gzip payloads for 2.98 GB of original objects. The compact writer later committed 8,192 independent fresh roots. A recovered proof-source object independently replayed through Lean.

The unchanged 5.04M architecture continued from the v0.14 supervised endpoint for 12,288 updates, consuming 94,208 distinct roots and 2,865,816 proof targets. On fresh proof assessments, the endpoint verified 25 familiar and 27 composition goals. The frozen v0.14 start verified 22 and 11. The unavailable v0.13 checkpoint remained outside this comparison.

The recursive proof archive generated a typed closure procedure and verified its interpretation in four binary algebras. A second-generation image procedure carried an audited dependency on the first. Four held-out relation/function worlds independently supplied its required premise witnesses. At tight budget transfer closed four additional B and eight additional C targets. At a generous cap all arms tied on reach, with lower online procedure counts and equal expanded inference work. Four known-negative finite controls certified refutations and repairs. No final evaluation or substantial reinforcement-learning stage was opened.

The separately registered blind skeptic certified 11 refutations among 16 sampled finite relations. Witness-guided repair restored transitivity on all 11, and random repair restored it on six at the same per-relation edge budgets. All 89 Maven tests passed, and the 19,792 surviving v0.14 evidence entries matched their manifest.

[Protocol](../V015_RESEARCH_PROTOCOL.md) · [Validation](../V015_SCIENTIFIC_VALIDATION.md) · [Observatory](../runs/v015-multiverse/observatory.html)

## v0.16 mathematical abstraction and reasoning amplification

The fixed exposure snapshot contains 343,410 eligible proof roots, comprising the 335,218 recovered roots and the 8,192 audited v0.15 fresh roots. The exact epoch audit counted 10,541,808 proof targets and 35,000,646 total targets. The frozen v0.15 checkpoint closed 45 of 64 familiar and 53 of 64 compositional goals in the new independently screened panels. The first-pass training and compression stages have separate commitments.

The initial scaling tranche committed 65,536 verified roots in 872.3 elapsed seconds. It had 128 completed lineages, no failed shards, and 59,049 variable-erased proof program skeletons. These outcomes qualified the registered extension. The previous v0.14 and v0.15 evidence volumes were separately backed up and rehashed. The closed v0.16 abstraction, optimizer snapshots and initial compressed tranche also have an independently checked local-volume copy.

The typed proof-DAG source produced 223 audited proof roots and 42 reusable procedures over three generations. On 144 independently generated destination goals, all four arms solved the same 108. The transfer arm yielded 33 native-attributed uses, all generation two, at 38.78 ms search CPU and 706 expanded primitive steps in aggregate. The optimized primitive arm took 21.01 ms CPU and 620 steps. No amplification criterion passed. The neural ranker found 13 proofs at three checks per goal, compared with six for each ordering control. An exhaustive symbolic replay over the same candidates found 21, at much lower recorded selection work than neural scoring. A supplemental witness-driven guard certified 24 statements in refuted finite structures with only two nonvacuous supports and separately yielded a certified universal guarded transport. No higher-scope novelty or efficiency claim follows from these results.

[Protocol](../V016_RESEARCH_PROTOCOL.md) · [Scientific validation](../V016_SCIENTIFIC_VALIDATION.md) · [Verified analysis](../runs/v016-amplification/analysis.json)

### v0.16 final measurements

The full-pass foundation-model improvement gate passed.
The continued familiar endpoint gained 3 and lost 6 goals relative to the frozen start, a net change of -4.69 points with a descriptive paired lineage interval of -12.50 to +3.12 points.
The continued composition endpoint gained 9 and lost 2 goals relative to the frozen start, a net change of +10.94 points with a descriptive paired lineage interval of +3.12 to +18.75 points.
The scaling archive contains 1,000,000 admitted verified proof roots.
No production or reinforcement-learning gate was opened.

[Complete outcome table](../V016_FOUNDATION_MODEL_TRAINING.md) · [Scientific validation](../V016_SCIENTIFIC_VALIDATION.md)

## v0.17 constructive intelligence and goal-directed research

The preregistered study freezes the v0.16 million-root archive and exact optimizer for a streaming broad exposure arm and a length-matched replay arm. The screened inventory retained one million roots. The original hard panel verified 59 of 64 with frozen weights and failed the headroom gate. A separately registered calibration chose 48 model calls and the frozen model verified 46 of 96 on the independent supplemental frontier.

The construction corpus admitted 576 training cases. Supervised infilling selected update 384 on 25 of 48 validation proofs. The trained generator verified 41 of 96 test targets, compared with two from frozen weights and 96 from optimized symbolic inversion. The hybrid used no model calls on the proof-backed panel. Both optimized symbolic and hybrid verified three unplanted goals. This closes the registered leverage gate for this cohort and preserves the historical reinforcement-learning STOP.

The Research Laboratory uses bounded typed goals, durable events, independent native certificates and an isolated memory snapshot. Its initial acquisition independently admitted 281 scoped facts across 41 failed whole-goal attempts. A separate local smoke test verified submit, scope rejection, pause/resume and certificate retrieval. The laboratory evaluation measures actual subsequent use with weights frozen.

[Protocol](../V017_RESEARCH_PROTOCOL.md) · [Scientific validation](../V017_SCIENTIFIC_VALIDATION.md) · [Observatory](../runs/v017-construction/observatory.html)

### v0.17 final measured disposition

- **H1 Broad-exposure improvement — NO-GO.** The result is scoped to the registered complete-pass comparison and calibrated panel.
- **H2 Generative construction — CONDITIONAL GO.** New typed terms enabled verified proofs, with alternative-to-teacher attribution confined to one mechanism.
- **H3 Constructive reasoning amplification — NO-GO.** The strongest symbolic control matched or exceeded learned and hybrid reach.
- **H4 Knowledge leverage — NO-GO.** Admission and later proof attribution were measured separately.
- **Goal-conditioned laboratory — CONDITIONAL GO.** Verified local operation and adaptive development trajectories were demonstrated. Open-ended autonomous reasoning and reinforcement learning remain unqualified.

[Training record](../V017_MILLION_ROOT_TRAINING.md) · [Knowledge withholding](../V017_KNOWLEDGE_ACCUMULATION.md)

## v0.18 Autonomous Mathematician

Registered six territories and a paired knowledge-withholding experiment from parent `c26ae8e`. Preserved the failed initial recursor/code-generation and simplifier audit attempts. The repaired engine emitted explicit equality and recursor certificates under the existing pinned auditor. The pilot logged 576 outcomes and accepted three proofs plus nine countermodels in a separate two-element law-implication exercise.

Cumulative access unlocked three distinct arithmetic targets after duplicate cross-territory goals were collapsed. The isolated dependency audit reproduced all three gains. Untargeted symbolic exploration matched directed exploration and the broad scientific gate failed. No weight update, learned ranking or reinforcement learning was executed. External submissions run in isolated project storage. [Protocol](../V018_RESEARCH_PROTOCOL.md) · [Validation](../V018_SCIENTIFIC_VALIDATION.md)

## v0.19 Learning from Mathematical Failure

Registered independent arithmetic, list and tree definition programs and a four-treatment proof-repair pilot. The original run logged 144 episodes. An isolated nested-induction qualification exposed a need to transport normalized induction motives back to the original goal. The same-cohort engineering replay preserved the first run and logged another 144 episodes. The corrected standalone critic proved 6/24 versus 3/24 under untargeted exploration. Persistence added one verified proof, and its earlier dependency survived an independent withholding replay. The calibration tree floor closed the evaluation gate. No training or reinforcement learning was opened. [Protocol](../V019_RESEARCH_PROTOCOL.md) · [Results](../V019_SCIENTIFIC_VALIDATION.md)

## v0.20 Mathematical Learning Factory

Completed the two bounded counterfactual collection campaigns on twelve recursive programs. Of 466 source attempts, 126 verified and 30 used explicit induction. Twelve composites yielded four useful tree repairs of one composition type. Five recorded dependencies had alternate reduced proofs. Independently rechecked nine restored proofs and confirmed all four gains after adding only the selected withheld fact. The stronger symbolic critic recovered one selected case under the same allowance. The acquisition gate stayed closed, and no optimization or evaluation was opened. [Protocol](../V020_RESEARCH_PROTOCOL.md) · [Validation](../V020_SCIENTIFIC_VALIDATION.md)

## v0.21 The Mathematical Agent

Kept the v0.20 collection decision closed and separated verified supervised trajectories from counterfactual necessity. Constructor-algebra proof generation supplied 289 verified fitting roots. A randomly initialized Java/DJL agent was optimized for 512 supervised steps, with the checkpoint at 128 selected by independent proof closure. It verified 24/34 validation goals versus 10/34 at initialization. The frozen trained-only model verified 21/34 development goals and hybrid search verified 25/34. The selected knowledge-withholding probe found six exact later proofs with locally acquired lemmas and none with those lemmas withheld. The bounded conjecturer–skeptic run produced seven certified refutations and no learned positive proofs, so no weight update was opened. [Protocol](../V021_RESEARCH_PROTOCOL.md) · [Architecture](../V021_INTERACTIVE_ARCHITECTURE.md)

## v0.22 Learning from Mathematical Experience (2026-12-28)

Registered a fresh within-mechanism comparison from the authenticated v0.21 checkpoint. Frozen control coverage on 42 goals was 25 for neural search, 38 for the neural portfolio, 39 for optimized symbolic search, and 39 to 40 for the random portfolio across three seeds. The latter comparison keeps the portfolio explanation viable without learned guidance.

Frozen acquisition produced 65 verified proofs of 90 targets, 97 verified controlled continuations, 16 targets with alternative productive first actions, and 36 independently checked scoped deductions. Java and DJL trained three 96-update arms with identical token and padded attention schedules. Step 64 was selected for each using validation alone. Fresh assessment on 67 targets gave frozen 44, teacher 46, uniform experience 46, and adaptive experience 47. Teacher and uniform experience solved identical targets. The strongest random portfolio proved 65 and the frozen neural portfolio proved 64. The prospective unplanted panel produced 12 certified refutations and zero verified proofs. The registered weight-improvement gate failed and the research decision is **NO-GO for this replay recipe**. No further training cycle or reinforcement learning was opened.

Local reproduction uses `bash scripts/v022-study.sh build`, then `prepare`, `controls`, `run` and `final` with a fresh run directory. The offline reporting command is `python3 scripts/v022-report.py RUN`. The [protocol](../V022_RESEARCH_PROTOCOL.md), [implementation notes](../V022_EXPERIENCE_ARCHITECTURE.md) and [validation](../V022_SCIENTIFIC_VALIDATION.md) record the preregistered thresholds, deviations and paired uncertainty. Historical archives and reserve commitments were preserved.

## v0.23 Evolution of Mathematical Reasoning Algorithms (2026-12-28)

Registered six source, six calibration and twelve prospective recursive definition programs, plus six untouched reserve recipes. Lean independently verified the explicit feasibility proofs for all prospective goals. The unchanged native auditor rejected out-of-policy dependencies in an initial feasibility encoding. The corrected proof generator uses explicit recursor, congruence and equality terms. The failed receipts remain preserved.

Implemented a typed strategy language and bounded backtracking, dynamic selectors, full-program neural decoding and hierarchical calls. Two independently initialized 118,784-parameter DJL models ran 128 supervised updates from certified executable strategy data. Each evolutionary run compared random programs, static macros, flat evolution, neural evolution and hierarchy through up to three generations. Every final arm and control proved the identical 21 of 36 goals under the 1,200 ms ceiling. One learned program closed 20 goals directly in seed 173. Static macros closed the same targets, and withholding the ancestral library changed no outcome. The separate induction diagnosis yielded 0/4 under a fixed motive, 4/4 under a generalized motive, and 4/4 for the existing portfolio. Both registered amplification gates failed. The v0.22 replay NO-GO and historical reserves stayed closed.

Reproduction uses `bash scripts/v023-study.sh build`, then `prepare`, `calibrate`, `develop`, `final` and `diagnostic` on a fresh output directory. The offline report is `python3 scripts/v023-report.py RUN`. See [protocol](../V023_RESEARCH_PROTOCOL.md) and [validation](../V023_SCIENTIFIC_VALIDATION.md).

## v0.24 Mathematical Landmarks and Long-Horizon Reasoning (2026-12-29)

Dissected the twelve opened v0.23 multi-stage cases in an isolated retrospective dock. Standard and extended frozen search proved one and three goals, respectively. Lean revalidated all twelve complete reference proofs. Supplying verified auxiliary proofs yielded eight with the old portfolio and twelve with the strengthened executor. Unordered statements alone and ordered decomposition each yielded twelve independently reconstructed proofs. Thirty-one of 48 named fact and descendant withdrawals blocked bounded proof closure.

Built a typed AND-OR landmark graph with scoped certificate admission, alternative plans and memoization. Audited 24 new prospective goals across eight sequence and tree programs and kept four reserve recipes unopened. The frozen portfolio and forward and bidirectional planning each proved 16. The strengthened direct executor proved 12. Backward planning proved 18, including two new long-horizon list goals certified using five independently discovered facts each. Bidirectional planning proposed useful tree equations but exhausted the budget certifying and using the necessary lemmas. Memoization withholding changed no proof outcomes. The neural gate remained closed. No weights or historical decisions changed.

Reproduction uses `bash scripts/v024-study.sh build`, then `forensics`, `prepare` and `final` on a fresh output directory. The offline report is `python3 scripts/v024-report.py RUN`. The [forensic registration](../V024_RESEARCH_PROTOCOL.md), [prospective registration](../V024_PROSPECTIVE_REGISTRATION.md) and [scientific validation](../V024_SCIENTIFIC_VALIDATION.md) record outcomes and research limits.

## v0.25 bounded landmark forensics

Replayed the eight already-open long-horizon v0.24 bidirectional graphs with the exact archived proof executor and matched 3,200 ms graph-execution ceilings. Two counterbalanced repeats gave the archived order two proofs of one sequence case and prerequisite-first zero proofs. There were zero stable gains and one stable loss. All four tree graphs contained the needed append-distribution and flattening statements and omitted the dependency edge between them. The 12 blocked reversal and flattening auxiliaries all verified with independently rebuilt prerequisites. All eight final targets verified in separately budgeted rebuilt-library probes. The isolated tree edge insertion verified flattening through that edge in all four cases, but all four final verifier calls timed out under the shared deadline. The prospective scheduling gate stayed closed. No fresh cohort, model update or reserve access was opened. [Protocol](../V025_FORENSIC_PROTOCOL.md) · [Validation](../V025_FORENSIC_VALIDATION.md)

## v0.26 fundamental research audit (2026-12-29)

Reviewed implementation through `a356112` and historical evidence, ranking eleven blind spots by their impact on autonomous reasoning improvement. The research record establishes scoped competence, discovery and reuse. It has yet to isolate a feedback loop in which an acquired capability enables independent later reasoning and subsequent acquisition. The recommendation is to investigate learning from the downstream usefulness of acquired reasoning operators after independently establishing oracle headroom. The audit ran no training, prospective evaluation, proof replay or reserve access. Historical decisions stand.

Run `python3 scripts/v026-audit-observations.py` from the repository root to reproduce the prompt, label and target-shape counts from authenticated, previously opened artifacts. [Audit](../V026_FUNDAMENTAL_RESEARCH_AUDIT.md) · [Research provenance](../RESEARCH_PROVENANCE.md#v026-fundamental-research-audit) · [Shared handover](../GENESIS_HANDOVER.md)

## v0.27 cumulative reasoning acquisition calibration

Addressed independent review by separating the diagnostic oracle from the prospective selector, defining scope of transfer and operational procedure identity, and allowing reproducible work and CPU improvements to qualify at equal proof coverage. Froze the revised parent and calibration registrations before opening outcomes. A first engineering run failed a witness fixture and was preserved. The corrected fixture and all 20 calibration roots passed pinned Lean verification. The frozen direct-first control proved 7/11 tuning and 8/9 confirmation goals at 3,200 ms. The latter exceeded the 70% gate and stopped the run after 31 comparator attempts. The cumulative acquisition hypothesis remains untested. Preserved historical runs and reserves and kept training closed. [Registration](../V027_PROSPECTIVE_REGISTRATION.md) · [Calibration protocol](../V027_CALIBRATION_REGISTRATION.md) · [Validation](../V027_SCIENTIFIC_VALIDATION.md)

## v0.28 benchmark and learning-opportunity qualification

Froze a two-mechanism calibration docket, qualified two procedure schemas on separate donor programs, and ran 48 tuning and 48 confirmation attempts with audited feasibility isolated from proof search. Recursive confirmation rose from 3/6 to 6/6 with both automatic and forced procedure access. Each gain was a concrete-accumulator instance on a different tree-fold program. Scoped confirmation reached 6/6 with symbolic procedure access withheld and failed the headroom gate. The work and wall grid changed no tuning solve sets. An identical proof timed out at the short verifier deadline and passed at the ordinary deadline. Lower charged work did not establish end-to-end computational savings. The combined benchmark remained unqualified and v0.27 stayed closed. No neural training, reserve access, or second acquisition round. [Protocol](../V028_RESEARCH_PROTOCOL.md) · [Validation](../V028_SCIENTIFIC_VALIDATION.md) · [Evidence](../runs/v028-opportunity/evidence.sha256)

## Genesis 2 first concept-invention experiment

Froze Genesis 1 at `ca8f6fb` on `main` and created `genesis2`. Registered and ran a separate four-world experiment in generating, refining, certifying and composing executable representations. In world 200204 a 24→8→4 chain of certified observational reductions proved five independent round-two queries. Parent withholding, restoration and strongest exact refinement verified the same queries. Direct exact refinement produced the same child, with lower inclusive cost. An unrestricted world had one small reduction without a compressed parent. Only world 200204 met the full per-world cycle criteria. The two-world feasibility gate and the amplification gate failed. Preserved all negative and engineering evidence and performed no training or historical reserve access. [Architecture](../GENESIS2_ARCHITECTURE.md) · [Protocol](../GENESIS2_RESEARCH_PROTOCOL.md) · [Validation](../GENESIS2_SCIENTIFIC_VALIDATION.md) · [Evidence](../runs/genesis2-first/evidence.sha256)

## Genesis 2 experimental choice

Ran a separate registered six-program formula experiment. Four matched branches per program changed the first observation while holding continuation and certification allowances fixed. None of the four high-width programs showed a change in verified mathematical utility. The nine-variable program yielded the same useful certified contraction in all four branches and in the strongest symbolic control. Formal certificate construction exhausted its bounds for the largest provisional symbolic reductions at widths 32 and 40. Follow-up selection spent its observation budget on scoring in both the raw and restored branches. The opportunity and comparison gates failed. The quotient decision stands, the formula-choice recipe stopped, and no training or historical reserve access took place. [Protocol](../GENESIS2_EXPERIMENTATION_PROTOCOL.md) · [Validation](../GENESIS2_EXPERIMENTATION_VALIDATION.md) · [Evidence](../runs/genesis2-experiments-first/evidence.sha256)

## Genesis final certification forensics and strategic reassessment

Authenticated and replayed the five archived, already-open symbolic equivalences whose original explicit-case certificate construction censored. Initial syntax-first shared terms timed out, so one emitter correction used separate Lean definitions and lemmas over a shared assignment type. It certified both width-32 pairs. A distinct signed tableau comparator certified the width-28 pair and both width-40 pairs under the original three-second native timeout and pinned auditor. The latter two met the archived execution-work threshold, with 266 visits reduced to 115 and 202. The prior symbolic control had identified both, so the Boolean-formula direction is closed. The strategic review recommends suspending research pending a stronger causal hypothesis and owner review. No new targets, training, experiment-selection campaign or reserve access was made. [Forensic protocol](../GENESIS2_FINAL_FORENSIC_PROTOCOL.md) · [Validation](../GENESIS2_FINAL_CERTIFICATION_FORENSICS.md) · [Strategic reassessment](../GENESIS_STRATEGIC_REASSESSMENT.md)

## Publication preparation while research is suspended

Verified the frozen Genesis 1 and Genesis 2 endpoints and prepared a separate local `publication-prep` branch. The owner selected MIT. Two exact opened Lean submissions were extracted with their original SHA-256 commitments and independently replayed. Publication review separates source verification, archived integrity and full experimental reproduction. Historical analyses, research gates, checkpoints and reserves stayed in place. No push, publication or new research campaign was initiated. [Memoir](../GENESIS_RESEARCH_MEMOIR.md) · [Reproducibility](../REPRODUCIBILITY.md) · [Readiness audit](../PUBLICATION_READINESS.md)
