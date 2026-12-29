# v0.12 pretraining results

All three fit arms below used the same deterministic sampling formula, batch size and 3,072-update schedule. The full-volume capacity extension did not replace the selected proof or RL baseline. The 19.90M arm ran a separate 32-update hardware profile.

| Training pool | Parameters | Updates | Validation proof loss | Correct proof tokens | Correct statement tokens |
|---|---:|---:|---:|---:|---:|
| 2,000 roots | 1,050,048 | 3,072 | 0.391 | 2,665 / 3,273 | 3,717 / 5,909 |
| 10,240 roots | 1,050,048 | 3,072 | 0.203 | 2,996 / 3,273 | 4,056 / 5,909 |
| 10,240 roots | 5,036,800 | 3,072 | 0.112 | 3,115 / 3,273 | 4,291 / 5,909 |

The 1.05M full arm improved proof-token loss from 4.370 at random initialization to 0.757 at 256 steps and 0.477 at 1,024. The small-volume arm's loss worsened between 256 and 1,024 updates before recovering. The enlarged full-pool model lowered loss further at the final matched step. These curves characterize one seed and this generated corpus.

The selected primary checkpoint emitted 607 proof tokens over the 32 development trials, of which 575 completed valid interpreter continuations, with terminal EOS and rejected actions counted separately. Lean independently verified six complete proof programs. The random decoder proved zero. Symbolic fallback closed the same six. The statement-only sample yielded 15 well-typed unproved candidates from 32 draws. Token accuracy, syntactic coverage and full proof completion are separate measurements.

The finite typed program records include premise references and intermediate term operands. Current validation tables report aggregate token accuracy and typed continuations. A qualified per-head premise, term-construction and compositional-transfer estimate is still unavailable. [Curves and proof records](runs/v012-scale/analysis.json)

The fixed supplemental pure-generation comparisons verified three of 32 targets with the 2,000-root checkpoint and 14 of 32 with the 5.04M full-pool checkpoint. The larger model added nine closures and lost one versus the original full-pool 1.05M checkpoint. It closed eleven mixed-sort and three fold goals. The descriptive paired eight-lineage interval for the net gain of 25 percentage points was [0, 53.125] points. The comparison used the same target panel and inference allowances and did not update the RL checkpoint decision. [Supplemental registration](V012_PROOF_COMPARISON_ADDENDUM.md)
