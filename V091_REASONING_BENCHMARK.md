# v0.9.1 reasoning benchmark

Validation-selected weights were frozen before the fresh development and unplanted cohorts were generated. Each arm started with the same lineage-local rechecked definitions and verified theorem. The 18 development targets had withheld native-checked teacher proofs. The 12 unplanted propositions were separately sampled without a planted proof path.

| Arm | Development / 18 | Unplanted / 12 | Development ms per verified target |
|---|---:|---:|---:|
| Existing direct symbolic prover | 5 | 0 | 431 |
| Frozen v0.9 model | 1 | 0 | 676 |
| v0.9.1 complete programs | 2 | 0 | 472 |
| v0.9.1 incremental repair | 3 | 0 | 452 |
| v0.9.1 neural best-first | 11 | 0 | 439 |
| Matched symbolic-only prefix search | 0 | 0 | — |
| Actual hybrid | 12 | 0 | 435 |

Neural best-first proved seven goals missed by direct search and missed one that direct search proved. The hybrid closed five with direct symbolic reasoning and seven with neural generation. Relative to the standalone arms it added one direct-only goal to the guided arm and seven guided-only goals to the direct arm. This describes the observed budgeted run, with each goal independently checked in its actual arm.

Guided search proved four of five Level 2 tasks, five of five Level 3 tasks, zero of four corrected witness tasks and two of four Level 5 tasks. The hybrid closed all five Level 2 tasks and matched guided search at the other levels. Archived witness interventions are reported separately. No development witness closure or unplanted proof was observed.

Caps were 1,600 ms, four native submissions, 96 tokens per program and 768 checked prefix states for both queues. The direct prover had a 640-work and 128-equality-work bound. The hybrid timed both phases under one ceiling. Time includes model calls, checks, search and Lean attempts. Shared preparation and checkpoint loading are outside the per-goal cost. The symbolic prefix control reached its state cap on every goal and ran far below the wall ceiling. These are matched resource ceilings in the registered comparison, with different realized cost. [Per-arm metrics and proof evidence](runs/v091-guided/analysis.json)

## Prospective within-mechanism evaluation

The A profile was registered after development and teacher-only reserve construction, before scoring any reserved target. Screening qualified 36 distinct statements from three fresh seeds. All target families were accessible through the selected training examples. Statement screening included the corrected v0.9 archive, new training and validation exposure, and the fresh developmental cohort. Exact operation fingerprints and proof families were recorded. Within-mechanism transfer permits shared constructions. [Scientific profile](profiles/v091-scientific-a.json) · [Qualification](runs/v091-guided/scientific-a/qualification.json)

| Arm | Within-mechanism / 36 |
|---|---:|
| Existing direct symbolic prover | 10 |
| Frozen v0.9 model | 8 |
| v0.9.1 complete programs | 15 |
| v0.9.1 incremental repair | 16 |
| v0.9.1 neural best-first | 29 |
| Matched symbolic-only prefix search | 0 |
| Actual hybrid | 32 |

The strongest symbolic control was the direct prover. Guided search improved by 19 goals overall, with 22 paired gains and three paired losses. Its seed-cluster resampling interval for the paired rate difference was **+41.6 to +68.1 percentage points**, with exact paired sign-test `p = 0.000157`. The hybrid improved by 22 goals, with 22 paired gains and zero paired losses. Its corresponding interval was **+54.4 to +70.1 percentage points**, with `p < 0.000001`. Both passed the registered criterion. With three clusters the interval describes resampling of the available seed lineages. It gives limited evidence about other domains or grammars.

The teacher-only reserve for B contains 33 screened and Lean-verified propositions composing conjunction elimination and transitivity inside the fold-witness proof. Evaluation stayed sealed after the analogous corrected development lane yielded no closure. Strict structural transfer remains unqualified because the construction and operation ancestry are shared. [Within-mechanism evidence](runs/v091-guided/scientific-a/summary.json) · [Composition reserve receipt](runs/v091-guided/scientific-reserve/qualification.json)
