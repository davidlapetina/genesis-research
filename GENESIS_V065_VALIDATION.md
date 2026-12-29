# Genesis v0.6.5 validation

**Project recommendation: STOP.** The learned generators produced substantially more verified conjectures than the symbolic controls under the matched research envelope. The self-experience update moved the total from 137 to 140, a 2.2% gain against the registered 20% threshold.

## Sealed test results

| Policy | Generated proposals sent to shared screening | Useful Lean-verified | Proof work | Native submissions | Research and context recheck seconds |
| --- | ---: | ---: | ---: | ---: | ---: |
| A. Observational | 569 | 59 | 13,514 | 62 | 49.02 |
| B. Uniform grammar | 1,152 | 0 | 0 | 0 | 8.81 |
| C. Frozen learned generator | 1,152 | 137 | 17,801 | 140 | 105.30 |
| D. Updated learned generator | 1,152 | 140 | 19,454 | 142 | 105.21 |
| E. Typed mutation | 1,152 | 51 | 11,187 | 53 | 39.99 |

All 12 test contexts completed all five arms and the observational control was productive in every context. For D minus C, the paired 95% bootstrap interval on the mean useful count per context was [−0.08, 0.67]. D improved in three contexts, tied in eight and declined in one. The test ceiling was 144, so C's realized count left at most 5.1% headroom on this metric. The registered cap, result and stopping decision stand.

D produced 137% more credited results than A and 175% more than E at the same per-context caps. Its 1.33 discoveries per research and context-recheck second compare with 1.20 for A, 1.30 for C and 1.28 for E. Time savings and increased production are distinct measurements. The neural arms incurred more native verification time because they submitted more proofs. D produced 93 multi-operation results, compared with 88 for C, 36 for A and 41 for E. The four results with heterogeneous binder types came from A. D produced 46 fewer sampled counterexamples than C, along with ten more exact repeats. [Machine-readable results](runs/v065-generation/summary.json) · [Test integrity](runs/v065-generation/test-integrity.json)

A secondary process-clock analysis includes Java startup and reported 1.11 credited discoveries/s for D, 1.08 for C, 0.84 for A and 0.85 for E. As a sensitivity check, excluding symmetric applications of existing lemmas reduces C to 135 and D to 136. The registered implementation excluded direct lemma applications and counted those wrapped by symmetry. The main table preserves the registered counts. [Process and redundancy sensitivity](runs/v065-generation/process-cost-and-redundancy-sensitivity.json)

## Experiment

Genesis evaluated five policies on identical Lean-rechecked snapshots. Policy A used v0.6.3 observational grouping, pooling its candidates within a context. Policy B sampled legal grammar productions uniformly. Policy C used the initial decoder. Policy D resumed C from its own verified adaptation experience. Policy E proposed single typed AST edits to verified Genesis statements. The proof engine, foundation, auditor and production policy were preserved. [Registered protocol](docs/V065_RESEARCH_PROTOCOL.md) · [Architecture](docs/V065_GENERATIVE_ARCHITECTURE.md)

Each arm received up to 96 proposals, 12 proof investigations, 384 typed work units per investigation, a 22-second research cap, and the same native Lean audit with an eight-second per-submission cap. The observational arm's internally discarded candidates are recorded in its raw generation receipts and charged through generation and observation work. Every admitted comparison candidate follows the shared screen. Fixed snapshots and growing research universes serve different comparisons.

The 156,224-parameter decoder started from random weights and fit 2,408 prefix decisions from 172 archived Genesis training-role targets, including both equality orientations. It completed 380 updates. The second phase used 1,304 decisions from 94 independently verified conjectures it generated on eight adaptation contexts and added 44 updates. Both checkpoints froze before validation. Six validation contexts passed the gate. The profile reserved a further 12 matched test contexts and four trajectory contexts. All test contexts had two common verified starting lemmas. Normalized operation ancestries were disjoint from historical and other reserved contexts under the registered structural key.

The experiment distinguishes distinct nondefinitional Lean-verified equations, finite counterexamples, repeated targets, budget-censored candidates, and bounded unresolved proofs. Its usefulness count is a local discovery proxy. A verified equation can still be mathematically routine or equivalent to a more distant known result. The seed and typed fold generator define the scope of the Track B evidence.

## Hindsight and downstream learning

The four isolated two-epoch contexts produced 15 useful properties for A, 0 for B, 42 for C, 40 for D and 22 for E. Lean certificates from the second epoch cited first-epoch discoveries once for A, five times for C, 16 times for D and once for E. This dependency count includes certified lemma reuse. The D corpora provided more reuse while yielding two fewer credited properties than C.

The registered exclusion of all trajectory targets left two fresh paired withholding probes across four contexts. Both were bounded unresolved with starting knowledge alone. The observational and mutation corpora each enabled one Lean-verified proof, and the certificates cited acquired lemmas. The frozen and updated neural corpora completed neither probe. This supports two concrete symbolic knowledge effects. The sample is too small to estimate generalization or rank the usefulness of the grown corpora. [Withholding receipts](runs/v065-generation/withholding)

The post-fit diagnostic reran two unresolved adaptation goals and submitted four closed constructor cases using their complete recorded scopes. Lean independently verified all four. The extraction code retains constructor hypotheses as premises. These four cases came from constructors with no induction hypotheses. Both original goals remained unresolved, and the extracted statements were archived separately from model experience. [Diagnostic trace and audit receipts](runs/v065-generation/hindsight)

The frozen v0.5.5 curriculum policy exposes a rewrite-action interface that does not cover the typed induction proofs found here. A matched learned proof-policy transfer experiment would require a compatible proving model. The corpus-withholding probe measures a different effect by varying which verified results the same symbolic prover can use.

## Provenance and engineering checks

The archive stores the fixed runner and learner binaries, the separate hindsight executable, the source snapshot, assumptions and budgets, exact emitted Lean certificates, candidate trajectories, proof and timing receipts, frozen and updated checkpoints with Adam state, role commitments and target exposure inventories. The five-constructor limit rejected the first preflight draft before any world was admitted or any model fit ran. The first adaptation dispatch failed at output directory creation before any episode started. The corrected dispatch preserved the initial checkpoint and every evaluation threshold. The archive retains both failures.

The 43 core Java tests, 13 learner tests and one Observatory test passed. Pinned Lean tests, continuous-versus-resumed runs, universe recovery, v0.2/v0.3 scripts and the v0.5.2 recovery replay passed. The historical induction regression independently verified 34 fixtures. Archive hashes rechecked the frozen v0.5.5 release and the v0.6.3/v0.6.4 experiments. [Regression receipts](runs/v065-generation/regressions) · [Checkpoint lock](runs/v065-generation/evaluation-lock.json) · [Evidence manifest](runs/v065-generation/evidence.sha256)
