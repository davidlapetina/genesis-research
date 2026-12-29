# Genesis historical usage

This manual preserves the operational README from the frozen Genesis 2 endpoint. Commands refer to original experiments, archives and sometimes superseded expectations. Use the [current reproduction guide](REPRODUCIBILITY.md) for source checks and the [research status](FINAL_SCIENTIFIC_ASSESSMENT.md) for current gates.

Genesis is a local laboratory for autonomous mathematical theory formation. The Java 21 engine generates primitive-recursive definitions and equality conjectures in a custom Lean 4 universe. Lean checks each submitted declaration and audits its transitive dependencies before the declaration can enter the trusted corpus.

The `genesis2` branch adds a separate concept-first prototype using generated finite universes and Lean-certified representation changes. Genesis 1 is frozen on `main` at v0.28. See the [Genesis 2 architecture](GENESIS2_ARCHITECTURE.md), [first experiment](GENESIS2_SCIENTIFIC_VALIDATION.md) and [shared handover](GENESIS_HANDOVER.md) for reproduction and the research decision.

## Toolchain

Use Temurin Java 21.0.2+13, Maven 3.9.11, and Lean 4.19.0 (commit `6caaee842e94`). The Maven dependencies are pinned in `pom.xml`. Node.js 22.21.0 reproduces the historical experiment. The Java CLI uses Java and the pinned Lean executable at runtime. The verification scripts also use Bash and `jq`.

With [Elan installed](https://lean-lang.org/install/), run these from the repository root:

```bash
elan toolchain install leanprover/lean4:v4.19.0
export GENESIS_LEAN="$(elan which lean)"
mvn -o package
```

The JVM expects the real Lean toolchain binary. If `GENESIS_LEAN` is unset, it looks in the repository-local `.lean/elan/toolchains/` installation. Maven uses its local cache in offline mode. If needed, use `mvn package` once to acquire the pinned build dependencies before working offline.

## Persistent universes

```bash
java -Xmx256m -jar target/genesis.jar universe-create runs/my-universe 731
java -Xmx256m -jar target/genesis.jar universe-run runs/my-universe 25
java -Xmx256m -jar target/genesis.jar universe-checkpoint runs/my-universe
java -Xmx256m -jar target/genesis.jar universe-resume runs/my-universe
java -Xmx256m -jar target/genesis.jar universe-inspect runs/my-universe
java -Xmx256m -jar target/genesis.jar universe-export runs/my-universe runs/my-universe-export
```

`universe-create` initializes a fresh universe with its own identity and an empty generated corpus. It accepts a seed or a config file. `universe-run` resumes an open exploration epoch or starts the next epoch from the existing verified corpus. The optional event limit provides an orderly checkpoint and stop. A fresh process can resume at any time using the same build, toolchain, and JVM options. `universe-resume` returns the existing checkpoint when the last epoch is complete.

Checkpoints also advance every 16 journal entries and at orderly stop. Sessions preserve the original discovery and verifier artifacts in the immutable ledger. Reopening for search re-establishes the Lean context before carrying out new work. Export rechecks the corpus and writes Lean, JSON, `experience.jsonl`, independently derived `rewards.jsonl`, and the referenced journal and artifacts.

## v0.2 research profiles

```bash
java -Xmx256m -jar target/genesis.jar experiment-create runs/scaled profiles/bounded.json
java -Xmx256m -jar target/genesis.jar universe-run runs/scaled 22
java -Xmx256m -jar target/genesis.jar universe-resume runs/scaled
java -Xmx256m -jar target/genesis.jar universe-run runs/scaled
java -Xmx256m -jar target/genesis.jar universe-export runs/scaled runs/scaled-export
java -Xmx256m -jar target/genesis.jar dataset-validate runs/scaled-export
java -Xmx256m -jar target/genesis.jar universe-benchmark runs/scaled runs/scaled-benchmark
```

`profiles/bounded.json` provides a short repeatable experiment. `profiles/research.json` allows longer searches and larger terms. Profiles fix the seed, grammar bounds, complexity schedule, proof-search budget, ranking weights, and restoration method. Use `universe-lineage RUN LEAN_NAME` with a name from the graph export to traverse dependencies in either direction. Use `experiment-compare EXPORT_A EXPORT_B` to validate and compare independent profiles. The export includes `graph.json`, `metrics.json`, a versioned `training.jsonl` dataset and its hash manifest, plus the original verification evidence.

The v0.2 executable creates schema 2 universes. Existing v0.1 universes stay paired with their archived executable. See the [v0.2 validation report](docs/V02_VALIDATION.md) for measured tradeoffs.

## v0.3 concept experiments

```bash
java -Xmx256m -jar target/genesis.jar concept-create runs/concepts profiles/bounded.json profiles/concepts.json
java -Xmx256m -jar target/genesis.jar universe-run runs/concepts
java -Xmx256m -jar target/genesis.jar universe-run runs/concepts
java -Xmx256m -jar target/genesis.jar universe-export runs/concepts runs/concepts-export
java -Xmx256m -jar target/genesis.jar learning-build runs/concepts-learning runs/concepts-export
java -Xmx256m -jar target/genesis.jar learning-validate runs/concepts-learning
```

The concept options control function arities, predicates, relations, nested universal quantification, conditional properties, generated inductives, equation generalization, and the theorem history window. Conditional proposals draw on an earlier verified unquantified relation. Additional exports include `concepts.json` and `compression.json`. Use `concept-compare EXPORT_A EXPORT_B` to compare equal-length decision prefixes. Multiple independent exports can be passed to `learning-build`. Its group assignment keeps overlapping trajectory families together and can produce empty held-out partitions. The archived v0.2 executable remains the matching reader for v0.2 manifests. See the [v0.3 validation report](docs/V03_VALIDATION.md) for proof examples, dataset specifications and controlled comparisons.

## v0.3.1 correction experiments

```bash
java -Xmx256m -jar target/genesis.jar correct-create runs/corrected profiles/bounded.json profiles/correction-concepts.json profiles/proof-guided.json
java -Xmx256m -jar target/genesis.jar universe-run runs/corrected
java -Xmx256m -jar target/genesis.jar universe-export runs/corrected runs/corrected-export
bash scripts/v031-campaign.sh
bash scripts/v031-collection.sh
```

The correction profile opts into proof-guided families, witness-guided repair, corpus-cost ranking, exploration allocation, or a recursive-structure policy. An accepted family carries a Lean-checked example of each original theorem instantiated from the generalized proof. `corpus-cost.json` compares full Lean representations and keeps re-encoding gains separate from the cost of the new infrastructure. Schema 2 of the learning export records candidate coverage, untried alternatives, outcomes and conservative partition group counts. See the [v0.3.1 research report](docs/V031_VALIDATION.md).

## v0.4a experimental policy

The policy ranks engine-supplied equality actions in isolated counterfactual branches. Ordinary universe runs still use the symbolic engine. The model requires a Python environment with the pinned dependency in [model/requirements.txt](model/requirements.txt).

```bash
mvn -o package
pilot=$(bash scripts/v04a-pilot.sh)
bash scripts/v04a-train.sh "$pilot"
bash scripts/v04a-engineering.sh "$pilot"
replication=$(GENESIS_FIRST_REPLICATE=1 bash scripts/v04a-pilot.sh 0 4)
selected=$(jq -er .selectedEpoch "$pilot/model-selection.json")
python3.13 model/assess.py "$pilot" "$replication" "$pilot/checkpoint-$selected" "$pilot/replication-evaluation.json"
```

The wider within-family check reuses the replication snapshots and the frozen model.

```bash
java -Xmx256m -jar target/genesis.jar policy-collect \
  "$replication/family-0-1" "$replication/family-0-1-wide" 7152 32 5
python3.13 model/assess.py "$pilot" "$replication" "$pilot/checkpoint-$selected" \
  "$pilot/wider-frontier-evaluation.json" --familiar-lab "$replication/family-0-1-wide"
```

Set `GENESIS_PYTHON` for the training and engineering scripts if your PyTorch environment uses a different executable. See the [v0.4a validation report](docs/V04A_VALIDATION.md) for partitions, reproducibility checks, the Java–Lean integration and the locked comparison.

## v0.4b Java-native learning

The separate `genesis-learning` Maven package uses Java 21, DJL 0.34.0 and native PyTorch 2.7.1. Install the pinned dependencies once with `mvn -f genesis-learning/pom.xml package`. Subsequent offline builds use `mvn -o -f genesis-learning/pom.xml package`. macOS arm64 and Linux CPU packages select their platform libraries in Maven. For Linux x86-64 with CUDA 12.8 use the `cuda` Maven profile and pass `-Dgenesis.device=gpu` before `-jar`. The current evidence is from macOS arm64 CPU.

```bash
mvn -o package
mvn -o -f genesis-learning/pom.xml package
old=runs/v04a-pilot-A8uBHiBW
reference=runs/v04b-reference
fresh=$(GENESIS_WIDTH=24 GENESIS_REPLICATES=2 bash scripts/v04a-pilot.sh 2 3 5 7 9 10)
extended=$(GENESIS_WIDTH=24 GENESIS_REPLICATES=2 bash scripts/v04a-pilot.sh 12 13 14 15)
bash scripts/v04b-compare.sh "$old" "$reference" runs/my-java-comparison "$fresh" "$extended"
```

The historical checkpoint and frozen migration fixtures are archived alongside the validation runs. Train new candidates with the learning JAR's `train` command, score a locked cohort with `evaluate`, and generate a choice for the existing engine with `choose CHECKPOINT REQUEST CHOICE`. Assemble future training sets with `assemble DATASET PILOT...`. Keep reported holdouts outside future training and model-selection campaigns until explicitly retired. The discovery JAR's `policy-probe` reruns a frozen frontier under a changed symbolic proof budget or strategy. Its `policy-structural` records separately audited definition and generalization alternatives and follow-up attempts. The [v0.4b validation report](docs/V04B_VALIDATION.md) records performance, the oracle analysis and the promotion decision.

## v0.5 autonomous research and Observatory

The research runner lives in the Java learning module. Its plan pins the core, learner and Observatory JARs, the bootstrap dataset and the confirmation decision. It resumes incomplete phases on the same research directory. `MAX_PHASES` limits the invocation, and a `PAUSE` file stops it at the next phase boundary. Profiles specify the live families, reserved evaluation families, collection and training budgets, and duration. Report generation runs after the promotion decision.

```bash
mvn -o package
mvn -o -f genesis-learning/pom.xml package
mvn -o -f genesis-observatory/pom.xml package
java -Xmx512m -jar runs/v05-build/genesis-learning.jar \
  research profiles/v05-pilot.json runs/my-research 1
java -Xmx512m -jar runs/v05-build/genesis-learning.jar \
  research profiles/v05-pilot.json runs/my-research
```

The example uses the frozen JARs from the recorded pilot. For a new environment point a new plan at the locally built JARs and at its bootstrap and confirmation artifacts. Keep the plan and artifacts available while resuming. Each completed cycle produces a self-contained HTML file under `reports/`. The symbolic engine remains active unless the internal gate explicitly promotes a candidate.

Run the Observatory separately on a read-only universe export to obtain a formally checked external comparison and an annotated report.

```bash
obs=genesis-observatory/target/genesis-observatory.jar
snapshot=runs/v04a-pilot-A8uBHiBW/family-0-0-export
lean=${GENESIS_LEAN:-"$PWD/.lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"}
java -jar "$obs" compare runs/my-external-comparison "$lean" "$snapshot"
java -jar "$obs" annotated runs/my-observatory.html - \
  runs/my-external-comparison/comparison.json "$snapshot"
```

Optional versioned external catalogs are accepted by `compare`. The separate `catalog-audit OUTPUT_DIR LEAN CATALOG CHECKOUT OLEAN_DIR...` command audits a locally installed, pinned Lean workspace. The [v0.5 validation report](docs/V05_VALIDATION.md) gives the observed promotion decisions and experimental limits. The [catalog schema](genesis-observatory/CATALOG.md) describes the external interface and provenance.

## Standalone Java experiments

```bash
java -Xmx256m -jar target/genesis.jar run runs/default
java -Xmx256m -jar target/genesis.jar inspect runs/default
java -Xmx256m -jar target/genesis.jar export runs/default runs/default-export
```

The default seed is 0. Pass a seed or a config file after the run directory to change it. The `config` object in `manifest.json` can be saved as a standalone config file. To pause after a fixed number of journal entries and then resume:

```bash
java -Xmx256m -jar target/genesis.jar run runs/resumable 731 25
java -Xmx256m -jar target/genesis.jar resume runs/resumable
```

The run directory holds the input manifest, Lean foundation and auditor snapshots, append-only event files, exact verifier inputs and raw diagnostics for each submission, and the trusted Lean and JSON exports. Resume reconstructs the saved prefix through deterministic replay, rechecks its declarations in Lean, and aborts on a manifest or event mismatch. Use the same jar, JVM options, and verifier inputs when resuming.

## Reproduce the evidence

```bash
mvn -o test
bash scripts/lean-test.sh
bash scripts/smoke.sh
bash scripts/universe-smoke.sh
bash scripts/v02-smoke.sh
bash scripts/v03-smoke.sh
node prototype/reproduce.mjs
```

The baseline harness stores the original and corrected JavaScript sources, both runs, and the native dependency audit under a new `runs/reference-*` directory. The one-line historical correction marks generated recursor definitions `noncomputable` so Lean checks their logical bodies without attempting executable code generation. The regression checks that the original and corrected Lean outputs differ only in those declaration modifiers.

The independent post-run evaluator accepts a Java `corpus.json` and the corrected reference run’s `discovery.json`:

```bash
java -cp target/genesis.jar evaluation/Evaluate.java JAVA_CORPUS_JSON REFERENCE_DISCOVERY_JSON
```

See [the architecture record](docs/ARCHITECTURE.md) for the trust boundary and search biases, [the research log](docs/RESEARCH_LOG.md) for observed runs, and [the roadmap](docs/ROADMAP.md) for the next milestone.

## v0.5.1 trust and scientific evidence integrity

The discovery language and model architectures are unchanged. The v0.5.1 research runner expects a version 2 plan with `coreSha256`, `observerSha256` and the registered `proofWork` cap. Use immutable JAR paths in the plan. Run and archived phase directories from v0.5 are read-only inputs for independent review, with their original executables retained for replay.

See the [trust boundary](GENESIS_TRUST_BOUNDARY.md), [promotion protocol](GENESIS_PROMOTION_PROTOCOL.md), [remediation report](GENESIS_V051_REMEDIATION_REPORT.md) and [updated corrective action plan](GENESIS_AUDIT_ACTION_PLAN_V051.md).

## v0.5.2 generated types and abstraction reuse

The v0.5.2 release keeps symbolic exploration as the default. Version 2 experimental profiles enable bounded structural exploration and cross-category retrieval. Their raw experience can be exported for inspection. The legacy learner rejects these profiles.

Use the immutable core JAR, the registered profile, and the approved local Lean installation to reproduce the runs. See the [experiment report](docs/V052_EXPERIMENTS.md) for seed, budget and resource-monitoring details, the [checked mathematical examples](docs/V052_MATHEMATICAL_EXAMPLES.md) for exact artifacts, and the [validation report](GENESIS_V052_VALIDATION.md) for regression results and the conditions for any future milestone.

## v0.5.3 bounded symbolic studies

`structural-study NEW_OUTPUT PLAN FAMILY ARM` runs an expressly registered symbolic trial. `structural-study-validate STUDY PLAN NEW_REPLAY` independently regenerates the branch evidence and exports a typed research encoding. Use the pinned local release JAR and approved Lean toolchain. The [validation report](GENESIS_V053_VALIDATION.md) records the experimental limits, family overlap, and the NO-GO for further neural learning.

## v0.5.4 readiness and mathematical transfer

The structural readiness pilot registers sealed family roles, measures supported counterfactual action coverage and separates strict independence from transfer and extrapolation. Its typed outputs remain outside production training. See the [validation report](GENESIS_V054_VALIDATION.md) for executable provenance, observed results and the NO-GO decision.

## v0.5.5 self-generated proof curriculum

The registered Java/DJL curriculum run trained a research-only typed proof-action scorer after independent Lean qualification. Its checkpoint is frozen and outside production policy promotion. See the [validation report](GENESIS_V055_VALIDATION.md), [benchmark and discovery bridge](V055_BENCHMARK_RESULTS.md), and [explicit phase runner](scripts/v055-study.sh).

## v0.6 curriculum-to-discovery diagnostics

The bounded development replay qualified no action-ranking opportunities for new training. The diagnostic and frozen v0.5.5 artifacts are under `runs/v060-transfer` and `runs/v055-campaign`. See the [validation report](GENESIS_V060_VALIDATION.md) for the acceptance decisions, [transfer gap analysis](V060_TRANSFER_GAP_ANALYSIS.md) for the measured limitations, and [Observatory report](runs/v060-transfer/report-final/observatory.html) for the checked examples.

## v0.6.1 scoped induction and multi-goal search

The research interface rebuilds typed structural induction through individual constructor obligations and independently checks the assembled theorem in Lean. All 34 historical fixtures replayed. Fresh development probes missed the opportunity threshold for training. [Validation](GENESIS_V061_VALIDATION.md) · [Observatory proof trees](runs/v061-induction/report/observatory.html)

## v0.6.2 research-controller feasibility

The registered campaign collected complete conjecture frontiers, measured conjecture selection and initial proof strategy on fixed prefixes, and sealed reserved target surfaces. Both learning opportunity gates failed after target overlap screening. The Java/DJL controller has a reproducible zero-update initialization. [Validation](GENESIS_V062_VALIDATION.md) · [Research Observatory](runs/v062-controller/report/observatory.html)

## v0.6.3 observational conjecture generation

The bounded generator groups well-typed expressions by behavior on generated inputs and challenges the resulting equalities on a separate panel before proof search. Observational frontiers contained genuine plausible alternatives, while their volume remained below the scientific gate. The unchanged DJL controller ran only a training-side development fit. [Validation](GENESIS_V063_VALIDATION.md) · [Observational Observatory](runs/v063-observation/report/observatory.html)

## v0.6.4 behavior-driven exploration

The registered study separates behavioral operation selection from cross-class frontier construction. All four arms completed matched proof investigations. The unchanged controller used completion and cost labels from candidates outside informative ranking menus in a development-only experiment. The scientific evaluation gates stayed closed. [Validation](GENESIS_V064_VALIDATION.md) · [Research Observatory](runs/v064-behavior/report/observatory.html)

## v0.6.5 generative conjecture experiment

A Java/DJL decoder constructs quantified equations one typed production at a time. The registered comparison includes the frozen bootstrap decoder, a single self-generated update, a uniform grammar policy, the observational generator and typed edits to verified Genesis statements. Existing Lean verification and corpus admission apply to every arm. [Validation](GENESIS_V065_VALIDATION.md) · [Protocol](docs/V065_RESEARCH_PROTOCOL.md) · [Architecture](docs/V065_GENERATIVE_ARCHITECTURE.md)

## v0.6.6 independent confirmation and research record

The confirmation tests one further model update against both frozen learned checkpoints with an independently registered, unsaturated discovery budget. The project citation and research documents record how to reproduce the experiment and review the software, weights, dataset lineage and third-party artifacts. [Validation](GENESIS_V066_VALIDATION.md) · [Research charter](RESEARCH_CHARTER.md) · [Methodology](METHODOLOGY.md) · [Related work](RELATED_WORK.md)

## v0.7 goal-directed auxiliary lemmas

The feasibility study records typed proof obstacles, invents and verifies symbolic auxiliary lemmas, and replays their effect on the original goal. It separates acquiring useful knowledge from improving a learned policy. [Validation](V07_SCIENTIFIC_VALIDATION.md) · [Registered protocol](V07_RESEARCH_PROTOCOL.md) · [Interactive invention Observatory](runs/v070-lemma/invention.html)

## v0.7.1 mathematical curriculum pilot

See the [registered protocol](V071_RESEARCH_PROTOCOL.md) and [scientific validation](V071_SCIENTIFIC_VALIDATION.md) for reproduction. To open the local curriculum view, build `genesis-observatory` and run `java -jar genesis-observatory/target/genesis-observatory.jar curriculum runs/curriculum.html runs/v071-curriculum`. The output is a standalone HTML file with links to archived Lean certificates.

## v0.8 constructive theory formation

The [expressiveness audit](V08_EXPRESSIVENESS_AUDIT.md) and [scientific validation](V08_SCIENTIFIC_VALIDATION.md) describe the constructive pilot. Build the Observatory and run `java -jar genesis-observatory/target/genesis-observatory.jar theory runs/theory.html runs/v08-theory` to open a local view of the proof attempts, theory snapshots and Lean receipts.

## v0.8.1 witness diagnostics

See the [scientific validation](V081_SCIENTIFIC_VALIDATION.md) for reproduction. Build the Observatory and run `java -jar genesis-observatory/target/genesis-observatory.jar witness runs/witness.html runs/v081-witness` for the local expression trees and proof-search diagnostics.

## v0.9 proof-first learning

The v0.9 developmental campaign generates typed proof programs, audits them in pinned Lean and trains a compact proof decoder from random weights on internally generated demonstrations. The original pilot and corrected witness campaign are documented in the [scientific validation](V09_SCIENTIFIC_VALIDATION.md). Historical witness STOP and NO-GO decisions remain in force.

Use `bash scripts/v09-study.sh runs/v09-reproduction` for a fresh local campaign. The script builds all three Java modules offline, trains under the registered gate and renders the Observatory. [Open the completed local Observatory](runs/v09-qualified-witness/observatory.html). See the [research protocol](V09_RESEARCH_PROTOCOL.md) and [reasoning benchmark](V09_REASONING_BENCHMARK.md) for the controls and scope.

## v0.9.1 neural-guided constructive proof search

The new study replays v0.9 failures, trains the same-size model on explicit scoped proof states, and compares best-first generation and a budgeted symbolic–neural portfolio. Reproduce locally with `bash scripts/v091-study.sh runs/v091-reproduction runs/v09-qualified-witness`. [Validation and benchmark](V091_SCIENTIFIC_VALIDATION.md) · [Observatory](runs/v091-guided/observatory.html)

## v0.9.2 expert iteration

The v0.9.2 study calibrated a proof curriculum using the frozen v0.9.1 baseline, acquired proofs without teacher access, and ran one matched weight-update cycle. The acquired model improved by one of 40 goals over frozen weights and tied both training controls. Reproduce locally with `bash scripts/v092-study.sh runs/v092-reproduction runs/v091-guided`. [Validation](V092_SCIENTIFIC_VALIDATION.md) · [Evolution Observatory](runs/v092-expert/observatory.html)

## v0.9.3 search distillation

A fresh four-rung experiment on the frozen model found two clean pilot budget gaps and five held-out budget gaps. The pilot fell below the preregistered acquisition threshold, so fitting stayed closed. Run `bash scripts/v093-study.sh runs/v093-reproduction runs/v091-guided runs/v092-expert` to reproduce locally. [Validation](V093_SCIENTIFIC_VALIDATION.md) · [Budget Observatory](runs/v093-distill/observatory.html)

## v0.9.4 scaled frontier learning

One registered campaign scales ordinary-first acquisition and keeps frontier-specific and general local contrast pools separate. Run `bash scripts/v094-study.sh runs/v094-reproduction runs/v091-guided runs/v092-expert runs/v093-distill` to reproduce locally. [Protocol](V094_RESEARCH_PROTOCOL.md) · [Scientific validation](V094_SCIENTIFIC_VALIDATION.md)

## v0.10 constraint-guided proof planning

The development pilot separated proof strategies from typed operand construction. It independently closed four theorem-rewrite goals missed by both existing controls and stopped before training at the registered feasibility gate. Reproduce in a new directory with `bash scripts/v010-study.sh runs/v010-reproduction`. [Protocol](V010_RESEARCH_PROTOCOL.md) · [Decision](V010_SCIENTIFIC_VALIDATION.md)

## v0.11 grounded mathematical learning

Genesis verified an axioms-only proof corpus, trained three model sizes and measured paired effects of theorem retrieval and learned guidance. The scientific reservation remains sealed. Reproduce in a new directory with `bash scripts/v011-study.sh runs/v011-reproduction`. [Protocol](V011_RESEARCH_PROTOCOL.md) · [Decision](V011_SCIENTIFIC_VALIDATION.md) · [Observatory](runs/v011-grounded/observatory.html)

## v0.12 mathematical pretraining

A resumable factory built 10,240 independently verified training roots across two conservative typed environments. CPU transformer fits and the separate proof-closure and reward gates are documented locally. Run `bash scripts/v012-study.sh runs/v012-reproduction` or select a phase to resume. [Protocol](V012_RESEARCH_PROTOCOL.md) · [Scientific decision](V012_SCIENTIFIC_VALIDATION.md) · [Observatory](runs/v012-scale/observatory.html)

## v0.13 mathematical scaling and policy learning

The audited factory reached 100,352 training roots in the two registered mathematical environments. The study also tests typed interactive decoding and runs a separate Level 1 policy campaign on withheld internal exercises. Run `bash scripts/v013-study.sh runs/v013-reproduction` or select a phase to resume. [Protocol](V013_RESEARCH_PROTOCOL.md) · [Scientific validation](V013_SCIENTIFIC_VALIDATION.md) · [Observatory](runs/v013-scale/observatory.html)

## v0.14 cumulative competence and guided self-play

The resumable factory collected 251,904 fresh Lean-verified roots. Balanced continuation, typed value guidance, independent conjecture selection and forward mathematical discovery are evaluated as separate experiments. Run `bash scripts/v014-study.sh runs/v014-reproduction` or select a phase to resume. [Protocol](V014_RESEARCH_PROTOCOL.md) · [Scientific validation](V014_SCIENTIFIC_VALIDATION.md)

## v0.15 mathematical Multiverse

The bounded Multiverse study combines lossless proof archives, a substantial streaming continuation and typed two-generation transfer across recursive, algebraic and relational structures. Use `scripts/v015-study.sh` for the individual reproducible stages. The recovery study requires its preserved compressed prefix and surviving v0.14 archive. [Protocol](V015_RESEARCH_PROTOCOL.md) · [Validation](V015_SCIENTIFIC_VALIDATION.md) · [Multiverse Observatory](runs/v015-multiverse/observatory.html)

## v0.16 mathematical abstraction and reasoning amplification

The fixed 343,410-root snapshot is streamed without replacement for the first full-pass experiment. A separate verified factory extends the compressed archive toward one million roots. The abstraction campaign compares primitive inference, concrete lookup, independently mined local procedures and transferred procedures, then runs a separately controlled neural-selection probe. The Java engine still emits explicit proofs for the pinned Lean verifier.

```bash
bash scripts/v016-study.sh runs/v016-amplification build
bash scripts/v016-study.sh runs/v016-amplification report
bash scripts/v016-study.sh runs/v016-amplification train continued
bash scripts/v016-study.sh runs/v016-amplification million
```

The train and million commands resume their committed states. Use `reserve` first for a new run directory, and use `scale` to qualify the initial acquisition tranche. The `watch` stage assesses scheduled proof checkpoints and refreshes the local report. The Java 21 overlay builds against the authenticated v0.15 shaded jars. [Protocol](V016_RESEARCH_PROTOCOL.md) · [Scientific validation](V016_SCIENTIFIC_VALIDATION.md) · [Observatory](runs/v016-amplification/observatory.html)

## v0.17 constructive intelligence and goal-driven research

The v0.17 study authenticates and streams the million-root archive, compares continued exposure against matched historical replay, and measures typed construction on independently checked hidden-object benchmarks. The local Research Laboratory accepts supported Genesis prefix goals and persists scoped discoveries, native certificates and resumable experiment rounds.

```bash
bash scripts/v017-study.sh runs/v017-construction build
bash scripts/v017-study.sh runs/v017-construction report
bash scripts/v017-study.sh runs/v017-construction lab 8097
```

Open the Research Laboratory at the loopback address printed by the last command. The experiment driver supports bounded local training and proof assessment from already committed artifacts. [Scientific validation](V017_SCIENTIFIC_VALIDATION.md) · [Interactive Observatory](runs/v017-construction/observatory.html)

## v0.18 Autonomous Mathematician

The Theory Laboratory runs a prover and a skeptic on supported typed conjectures. It keeps external submissions separate from its endogenous theory library. The Observatory exposes the paired comparisons and Lean proof dependencies.

```bash
bash scripts/v018-study.sh runs/v018-theory build
bash scripts/v018-study.sh runs/v018-theory campaign
python3 scripts/v018-report.py runs/v018-theory
bash scripts/v018-study.sh runs/v018-laboratory serve 8098
```

The study script reuses authenticated local build artifacts from the previous campaigns. A fresh run directory preserves the original pilot. The local laboratory prints its loopback address. [Territories and interface](V018_MATHEMATICAL_ENVIRONMENT.md) · [Scientific validation](V018_SCIENTIFIC_VALIDATION.md) · [Observatory](runs/v018-theory/observatory.html)

## v0.19 Learning from Mathematical Failure

The proof critic records induction branches, proposes independently checked repairs, and compares persistent knowledge with the same search after withholding. Use a fresh run directory to reproduce the corrected pilot.

```bash
bash scripts/v019-study.sh runs/v019-repair-review build
bash scripts/v019-study.sh runs/v019-repair-review campaign
bash scripts/v019-study.sh runs/v019-repair-review diagnostics
python3 scripts/v019-report.py runs/v019-repair-review
bash scripts/v019-study.sh runs/v019-repair-review lab 8099
```

[Architecture](V019_PROOF_REPAIR_ARCHITECTURE.md) · [Scientific validation](V019_SCIENTIFIC_VALIDATION.md) · [Repair Observatory](runs/v019-repair-corrected/observatory.html)

## v0.20 Mathematical Learning Factory

The v0.20 record preserves two completed counterfactual proof-generation campaigns. The Laboratory runs bounded symbolic proof repair on submitted typed goals and offers an isolated verified-knowledge setting. Its portal links to the factory Observatory and Lean certificates.

```bash
bash scripts/v020-study.sh runs/v020-factory build
bash scripts/v020-study.sh runs/v020-factory lab 8100
bash scripts/v020-learning.sh probe
```

[Research protocol](V020_RESEARCH_PROTOCOL.md) · [Scientific validation](V020_SCIENTIFIC_VALIDATION.md) · [Laboratory](http://127.0.0.1:8100/)

## v0.21 The Mathematical Agent

Genesis now has a supervised interactive policy trained on proof-first derivations. The Research Laboratory runs the frozen checkpoint on submitted typed goals and exposes the audited proof and action trajectory.

```bash
bash scripts/v021-study.sh runs/v021-agent build
bash scripts/v021-learning.sh runs/v021-agent lab 8110
```

[Research protocol](V021_RESEARCH_PROTOCOL.md) · [Interactive architecture](V021_INTERACTIVE_ARCHITECTURE.md) · [Scientific validation](V021_SCIENTIFIC_VALIDATION.md) · [Laboratory](http://127.0.0.1:8110/)

## v0.22 Learning from Mathematical Experience

This local study continues the frozen v0.21 mathematical agent through three controlled supervised updates. It compares independent Lean-verified learner trajectories, adaptive replay and matched teacher supervision. A separate control compares random and learned search with the same symbolic fallback. See the [registered protocol](V022_RESEARCH_PROTOCOL.md), [implementation and reproduction commands](V022_EXPERIENCE_ARCHITECTURE.md) and [scientific results](V022_SCIENTIFIC_VALIDATION.md).

## v0.23 Evolution of Mathematical Reasoning Algorithms

Genesis can mine, evolve and execute typed proof strategies with guarded decisions, subgoal traversal and earlier-generation calls. A compact DJL model generates strategy programs and replacement subtrees. The bounded study tested two independent evolutionary runs on fresh recursive definitions. The strategies transferred within the registered grammar and tied the strongest controls on proof coverage. See the [strategy language and reproduction commands](V023_STRATEGY_LANGUAGE.md) and [scientific validation](V023_SCIENTIFIC_VALIDATION.md).

## v0.24 Mathematical Landmarks and Long-Horizon Reasoning

The forensic study separates competition between proof strategies from the ability to identify and certify useful intermediate theorems. A bounded symbolic planner constructs typed AND-OR dependency graphs and verifies every acquired lemma in Lean. On the fresh benchmark, backward planning added two long-horizon sequence proofs. The neural-training gate remained closed. See [scientific validation](V024_SCIENTIFIC_VALIDATION.md) and [reproduction](V024_LANDMARK_PLANNING.md).
