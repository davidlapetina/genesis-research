# Genesis v0.9.4 scientific validation

**Decision.** The scaled campaign qualified acquisition and both contrast datasets. The completed weight-update comparison missed the registered improvement criterion. Stop this frontier distillation recipe and its contrastive variants at the tested settings. Retain the qualified v0.9.1 checkpoint and all historical decisions.

## Held-out proof closure

The within-mechanism cohort contained 64 previously screened, teacher-verified goals in eight separately seeded lineages. Each line covered four construction families. Cohort commitments preceded acquisition, and the six shared-step checkpoints were selected and hashed on proof-level validation before held-out inference. All arms used the same starting mathematical corpus, guided prover, 768-state ceiling, four-second limit and four Lean submissions per goal. The proof count includes only complete, independently verified results.

| Arm | Verified / 64 | Scoped / 16 | Induction and reuse / 16 | Multi-variable chains / 16 | Theorem rewrite / 16 | Search states | Inference and verification, s |
|---|---:|---:|---:|---:|---:|---:|---:|
| Frozen v0.9.1 | 23 | 9 | 12 | 2 | 0 | 39,217 | 10.380 |
| Historical replay | 24 | 10 | 12 | 2 | 0 | 39,028 | 10.689 |
| Ordinary expert iteration | 23 | 9 | 12 | 2 | 0 | 39,573 | 10.272 |
| Frontier-only | 25 | 11 | 12 | 2 | 0 | 39,191 | 11.106 |
| Frontier contrast | 25 | 11 | 12 | 2 | 0 | 39,179 | 11.110 |
| General contrast | 23 | 9 | 12 | 2 | 0 | 39,569 | 10.242 |
| Synthetic teacher | 25 | 11 | 12 | 2 | 0 | 38,905 | 11.057 |

Frontier-only added two scoped goals across two lineages and lost zero relative to each of frozen and ordinary. Its paired effect was +3.125 percentage points with a 95% lineage-cluster interval of [0, 7.813] points against each comparator. Against replay it gained one goal, +1.563 points [0, 4.688]. Frontier-only and synthetic teacher closed the same target set. The registered criterion required +8 points with a positive lower bound. [Protocol](V094_RESEARCH_PROTOCOL.md) · [Paired results and Lean evidence index](runs/v094-scaled/analysis.json)

## Hypotheses

- **H1, supported at this scale.** Acquisition found 51 useful frontier proofs across 32 lineages and 25 operation bases from 368 screened targets. Both contrast sets qualified with 196 frontier and 916 general pairs. Induction and scoped reasoning accounted for 50 of the 51 frontier proofs. The 23-goal acquisition diagnostic ladder yielded 5, 7, 10 and 11 proofs with increasing budgets.
- **H2, threshold unmet.** Frontier-only had a small matched-budget scoped gain. It stayed below the meaningful improvement threshold against each registered comparison and tied the synthetic teacher control.
- **H3, unestablished.** Each contrast arm closed exactly the same goals as its matched positive-only arm. Frontier contrast recorded 26.011 invalid continuations per 100 checked states versus 25.996 for frontier-only. General contrast recorded 25.980 versus 26.003 for ordinary. Those trace rates describe visited states, with dependence within searches. Conversion and congruence remained leading rejection causes.
- **H4, unestablished.** On the same registered 32-goal budget slice, frozen, frontier-only, frontier contrast and general contrast each closed 8, 12, 13 and 14 goals at 384, 768, 1,600 and 3,200 states. At 768, every update missed both extra frozen successes from extended search. Frozen at 3,200 took 6.831 seconds on this slice and frontier-only at 768 took 5.332 seconds. The loss of proof coverage prevents a matched-coverage amortization estimate. Acquisition cost 161.6 seconds end to end. Validation search cost 23.8 seconds and rate-calibration search cost 2.0 seconds across the campaign. These costs are separate from gradient time and final inference.

All seven arms closed the same four preservation goals. In the 16-goal unplanted panel, eight had sampled counterexamples and eight remained unresolved at the ordinary allowance in every arm. There were zero verified unplanted proofs. The theorem-rewrite floor also persisted on the primary panel. Compositional and strict-transfer outcomes remain gated. [Limitations](V094_LIMITATIONS.md)

## Reproduction and integrity

Reproduce in a new directory with `bash scripts/v094-study.sh runs/v094-reproduction runs/v091-guided runs/v092-expert runs/v093-distill`. The archived study retains both executed JARs, source hashes, toolchain details, the protocol copy, cohort and dataset seals, scoped programs, failed branches, weights with Adam state, verification receipts and Lean sources. The report authenticates the certificates, panel membership, budget ladder and validation selection. The interpreter, proof grammar, constructive representation, guided search, direct prover and Lean integration match the qualified v0.9.1 `search-core.jar` class bytes. The model and objective match the v0.9.3 `learner-final.jar` class bytes. The review also checked identical replay rows, paired positive token draws and the optimizer state in all 18 update checkpoints. [Review checks](runs/v094-scaled/review-checks.txt)

Passed 77 Maven tests, native Lean checks and the historical baseline, smoke, universe, recovery and trust regressions. Independently rechecked 34 induction fixtures and 20 archival exports, recomputed five non-promoting historical gates and verified 71,385 historical artifact hashes. Historical review used the existing non-promoting commands and archived inputs. [Regressions](runs/v094-regressions) · [Evidence manifest](runs/v094-scaled/evidence.sha256)

The review also verified all 5,703 new evidence hashes. During a fresh legacy replay, the process sandbox blocked Java from enumerating its child processes in the historical interruption test. The authorized standalone retry passed the interruption, recovery and tamper checks. [Retry log](runs/v094-regressions/v051-confirmation.log)
