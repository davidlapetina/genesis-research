# v0.13 developmental reasoning benchmark

The 64-target main comparison uses eight target lineages and matching goal and context files for the frozen reference and policy updates. Proofs complete only after independent verification. Neural, symbolic and hybrid completions are separate outputs. The inference budget is a common wall-clock ceiling with arm-specific primitive caps, so measured costs are part of the result. The composition and unplanted tracks each use a separately committed 16-target panel. They do not alter the Level 1 outcome.

The scaling arms share a strict comparison subset screened for exact normalized statement and basis identity across v0.13 fitting and validation. Cross-basis structural matches are disclosed. The historical 10K and new 100K controls can therefore be compared on the same denominator. Point estimates are developmental; paired intervals resample complete lineages, preserving dependence within each lineage. The policy comparison uses its separately screened acquisition and assessment roles, drawn from the historical environment and architecture.

[Benchmark registration](V013_BENCHMARK_ADDENDUM.md) · [Run manifests and proof certificates](runs/v013-scale/policy) · [Machine-readable comparison](runs/v013-scale/analysis.json)

## Frozen reasoning controls

| Arm | Verified / 64 | Neural calls | Checked prefixes | Symbolic work | Proposal seconds | Native verification seconds |
|---|---:|---:|---:|---:|---:|---:|
| Lexical greedy | 36 | 1,397 | 1,423 | — | 5.44 | 4.10 |
| Typed greedy | 37 | 2,324 | 48,734 | — | 12.38 | 4.57 |
| Typed best-first | 40 | 3,069 | 51,488 | — | 12.05 | 5.55 |
| Symbolic with theorem withheld | 48 | — | — | 5,220 | 0.14 | 4.23 |
| Symbolic with fallback access | 48 | — | — | 5,220 | 0.08 | 4.05 |
| Budgeted hybrid | 45 | 1,057 | 15,748 | 3,542 | 5.17 | 5.82 |

Lexical greedy generated 26 invalid programs. Typed greedy recorded 15 unresolved attempts and 12 resource-censored attempts and did not submit an invalid program. Beam verified three more goals than typed greedy under the configured caps, with a paired interval of 0.00 to 9.38 percentage points. Symbolic controls closed all 48 mixed-sort targets and none of 16 Fold targets. The hybrid certified 44 symbolically and one via the neural fallback. It finished three below the standalone symbolic control on the paired panel.

[Outcome traces and charged work](runs/v013-scale/analysis.json)

## Composition and unplanted tracks

| Complete-pass or frozen treatment | Composition verified / 16 | Unplanted verified / 16 |
|---|---:|---:|
| Frozen 5.04M typed | 0 | 0 |
| Level 1 masked policy update | 0 | 0 |
| Symbolic | 12 | 0 |
| 1.05M same-generator 10K | 0 | — |
| 5.04M same-generator 10K | 0 | — |
| 1.05M 100K | 3 | — |
| 5.04M 100K | 13 | 0 |

All 16 composition and 16 unplanted goals survived the exact exposure screen against the new fitting and validation corpus. The 5.04M full-corpus model closed ten mixed-sort and three Fold composition goals. The model-free control closed all twelve mixed-sort goals and none of four Fold goals. This gives the full-corpus checkpoint three unique successes and two misses against the symbolic control. The eight-lineage interval for the net gain spans −25.0 to +37.5 percentage points. The additional capacity and volume controls were added after observing the main comparison. The panel remains descriptive.

[Transfer protocol](V013_TRANSFER_ADDENDUM.md) · [Additional composition controls](V013_COMPOSITION_CONTROLS.md)

## Scaling on the screened familiar assessment

Twelve of the original 64 goals were exact normalized declaration-aware matches in the v0.13 fit or validation corpus. They were excluded from every scaling arm. The remainder contains 52 goals across seven lineages. The frozen v0.12 reference verified 36 of those 52 by typed generation.

| Fit | Matched updates verified / 52 | First corpus pass verified / 52 |
|---|---:|---:|
| 1.05M historical 10K | 26 | 26 |
| 5.04M historical 10K | 37 | 37 |
| 1.05M v0.13 10K | 1 | 0 |
| 1.05M v0.13 10K, second seed | 0 | 0 |
| 5.04M v0.13 10K | 3 | 5 |
| 1.05M v0.13 100K | 0 | 7 |
| 5.04M v0.13 100K | 3 | 16 |

At matched updates, fresh-corpus fits consumed approximately the same number of examples and showed little proof benefit from a larger available pool. At first-pass endpoints the 100K models had more optimization and broader exposure. Their checked success improved over the corresponding v0.13 10K passes but remained below the historical distribution-matched reference. The data support a volume-and-consumption effect for the tested v0.13 generator. They also show that composition improvements can coexist with weak performance on previously familiar problems.
