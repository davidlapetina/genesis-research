# Genesis 2 first experiment scientific validation

**Decision. A certified 24→8→4 representation chain completed the cycle in one world. The registered two-world feasibility gate and the amplification gate both failed.** Withholding the parent and running exact symbolic refinement produced the same child partition and proved the same five independent queries at lower inclusive cost in that world. The prototype establishes an audited way to evolve an executable representation. This run gives no evidence that the earlier representation was necessary for the later discovery.

Genesis 1 remains frozen at `ca8f6fb` on `main`, with its v0.27 STOP and v0.28 qualification results intact. This separate `genesis2` experiment uses the [frozen protocol](GENESIS2_RESEARCH_PROTOCOL.md) and [input manifest](runs/genesis2-first/frozen-inputs.sha256). It never loaded a historical theorem corpus, model, proof policy or reserve.

## What was generated and certified

Four programs supplied anonymous finite transition and observation tables. A separate seed committed 96 downstream queries before discovery. Each requires equality of a readout after **every** finite continuation of a sampled prefix. Java experimentally proposed and repaired class encoders. Lean independently checked action commutation, readout preservation, the arbitrary-word induction theorem, and the final statements in the raw language. Verification uses the original pinned Lean foundation and auditor.

| World | Raw → parent → child classes | Round 1 evolving / fixed | Round 2 evolving / withheld / exact | Finding |
|---|---:|---:|---:|---|
| 200201, unrestricted | 18 → 18 → 18 | 1 / 1 | 1 / 1 / 1 | No semantic compression. |
| 200202, unrestricted | 24 → 24 → 23 | 0 / 0 | 2 / 2 / 2 | Small single-channel reduction after an identity parent. |
| 200203, permuted lift | 18 → 2 → 2 | 10 / 10 | 8 / 8 / 8 | Useful parent. The child did not shrink it. |
| 200204, permuted lift | 24 → 8 → 4 | 3 / 4 | 5 / 5 / 5 | Strict parent and child. Same child obtainable directly. |

Each round has 12 queries per world. Round-one evolving and exact-global controls each proved 14/48. Fixed, facts and macro controls each proved 15/48. The missing case belonged to world 200204. Exact comparison on the jointly preserved two-channel signature was stronger than the query's one-channel requirement, while a task-local symbolic proof succeeded. In round two both exact approaches and both parent access conditions proved the same 16/48. The exact and evolving child partitions agreed up to renaming in all four worlds. Restoring the authenticated parent from disk produced the same child in all four worlds. The random-probe control proved 10/48 and 8/48. Its trial budget and candidate grammar were narrower than the exact optimizer. [Query commitment](runs/genesis2-first/run/query-commitment.json) · [Study ledger](runs/genesis2-first/run/study.json) · [Decision](runs/genesis2-first/run/decision.json)

## The completed chain

In world 200204 the first candidate grouped objects by the first anonymous readout. Three distinguishing experiments led to the eight-class encoder that preserves both readouts under both actions. A second search on that carrier used two refining counterexamples and produced a four-class encoder preserving the registered first readout. Lean verified a counterexample at each stage as well as both encoders and their proof transfer laws. Two round-one proofs and four of the five round-two proofs used equality of encodings for endpoints that remained distinct in the original carrier after the prefix.

The 24→8→4 chain is a semantic reduction in the tested observational sense. It carries an executable map and universal transfer theorem. It is also a coarsening under a prespecified change in scope. It does not establish a newly invented kind of abstraction. The child equals direct single-channel behavioral minimization on the raw universe, so the first abstraction was not necessary. This distinction survives matched withholding and restoration. [Parent lineage](runs/genesis2-first/run/world-200204/parent/ancestry.json) · [Parent certificate](runs/genesis2-first/run/world-200204/parent/native/Candidate.lean) · [Rejected child collision](runs/genesis2-first/run/world-200204/child-counterexample/Candidate.lean) · [Child certificate](runs/genesis2-first/run/world-200204/child/native/Candidate.lean) · [Independent proofs](runs/genesis2-first/run/world-200204/round2/evolving/native/Candidate.lean)

## Costs and blind spots

| Round-two comparison in world 200204 | Verified coverage | Charged work | Inclusive elapsed | Native audit |
|---|---:|---:|---:|---:|
| Fixed local pair reasoning | 5/12 | 434 | 0.730 s | 0.726 s |
| Evolving parent and child | 5/12 | 823 | 1.705 s | 1.671 s |
| Parent withheld, active raw search | 5/12 | 494 | 1.077 s | 1.057 s |
| Parent restored | 5/12 | 823 | 1.676 s | 1.643 s |
| Parent expanded into raw probe computation | 5/12 | 2,952 | 1.674 s | 1.640 s |
| Exact global symbolic refinement | 5/12 | 288 | 1.089 s | 1.065 s |

The parent made child **acquisition alone** cheaper in this world, with 157 charged operations against 434 in the direct active discovery. After charging the first acquisition and proof reconstruction, the full evolving arm spent more than both withholding and exact refinement. Expansion recomputed the same parent coordinates to discover the child, then used the certified logical chain for downstream proof. Its extra operations measure the effect of replacing materialized lookups with recomputation, rather than a second expressive mechanism. Expansion hit its native-independent operation limit on both unrestricted worlds. No end-to-end computational advantage qualified.

Other limitations matter for interpreting the negative result.

- **The meaningful compression depended on generator structure.** The two lifted worlds were constructed with anonymous redundant states. Neither unrestricted world compressed in round one. The observer channels were supplied, and the sift was expressly designed to discover stable observational quotients. The experiment tested which representation emerges within that grammar. It did not test whether an agent can discover the grammar or which measurements should count as mathematical observations.
- **The mathematical problem already has an exact solver.** With full access to a finite table, exhaustive refinement can form the same global representation. The fixed language control was allowed strong local exact proofs with temporary witnesses. Neither control was artificially prevented from exploiting semantic structure.
- **More expressive facts and macros contributed little in this setting.** The fact control actually used ground facts in 15 verified queries across the two rounds. The repeated-prefix macro was used in only two verified queries, both in round two. Coverage tied the fixed control. The low invocation rate leaves the macro comparison weak as a broader statement about library induction.
- **Inputs and outcomes are limited.** Universal claims are about one finite algebra and arbitrary continuations within its registered operations. New pairs and prefixes express within-world transfer. Four worlds under two generator regimes do not establish population-level findings. Work units combine table accesses and selected search operations, and only aggregate process-tree CPU was measured. Native verification dominated wall time.
- **No evidence of learned conceptual decisions was collected.** Active and random signatures used complete finite instruments. There is no trained selector or causal observation-utility dataset. The 24→8→4 case offers a test of a representation interface, not a basis for a neural rollout.

[Per-arm costs, query outcomes and native evidence index](runs/genesis2-first/analysis.json)

## Integrity and reproduction

An isolated engineering fixture first exposed that the pinned Lean native code generator would not compile the explicit dependent recursor tables as ordinary executable definitions. The correction marked those Lean declarations noncomputable, preserving their kernel reduction behavior. The Java interpreter still executes the same tables. The corrected fixture passed before the autonomous docket was opened. Neither engineering run enrolled generated worlds or contributed queries. [Original engineering record](runs/genesis2-fixture/fixture.stderr) · [Corrected fixture](runs/genesis2-fixture-checked/fixture/fixture.json)

Run `bash scripts/genesis2-study.sh freeze runs/genesis2-REPRODUCTION` followed by `bash scripts/genesis2-study.sh run runs/genesis2-REPRODUCTION` from the repository root with a fresh name. The Java 21 runner authenticates the existing Lean and verifier dependencies and freezes the new code and protocol before the study. Only compatible runtime classes are taken from the authenticated archives. The run analyzer `python3 scripts/genesis2-report.py runs/genesis2-first` rechecks candidate source hashes and every positive query receipt.

The as-run study spent 57.48 seconds elapsed and 54.29 seconds aggregate user plus system CPU. It produced 88 accepted native batches and 3,132 audited declaration instances, including repeated context. The generated evidence uses approximately 10 MiB. All 96 regression tests passed and the 519-entry evidence manifest verified. No unsafe dependency, external axiom, or training step was admitted. [Evidence manifest](runs/genesis2-first/evidence.sha256) · [Authoritative registration](GENESIS2_RESEARCH_PROTOCOL.md) · [Architecture and scholarly positioning](GENESIS2_ARCHITECTURE.md)

## Research decision

Retain the independently certified representation interface and stop this full-table quotient experiment. Scaling its seeds or fitting a neural selector would leave the exact-refinement explanation intact. A different experiment would need meaningful competing representation classes and expensive or unavailable observations, where choosing the next experiment affects independent downstream inference. Establish that causal opportunity before selecting a learning architecture or reopening a campaign. The current result preserves a concrete end-to-end chain and a negative result on its advantage.
