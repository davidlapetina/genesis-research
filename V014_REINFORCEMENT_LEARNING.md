# v0.14 reinforcement-learning qualification

The v0.13 12-update experiment remains archived as a short comparison. The v0.14 comparison starts only from a balanced model meeting both familiar retention and new-composition requirements on both sampler seeds. Its planned first rung compares 100 updates for continued supervised training, expert iteration, masked-policy learning and masked-policy with replay, with frozen weights as the control. Promotion to the conditional 1,000-update rung requires separately demonstrated improvement over both non-RL training arms while retaining familiar performance.

These gates avoid selecting an already-forgetting checkpoint because it excels at the newest generator. Proof-state likelihood and acquisition success can be measured with frozen weights and are separate evidence. A resource-censored outcome earns zero completion reward and remains logically unresolved. Verifier certificates and dependency status remain the sole positive proof reward.

[Policy and retention registration](V014_RESEARCH_PROTOCOL.md) · [Science decisions](V014_SCIENTIFIC_VALIDATION.md)

Balanced E passed on both sampler seeds and the registered seed-140513 checkpoint started the policy treatments. The course contains first-tranche v0.14 certified exercises. The held-out goal inputs never include their teacher programs. The assessment uses a separate familiar and composition panel and a monitoring panel. See the [policy execution registration](V014_POLICY_EXECUTION.md) for the frozen selection, exact treatment schedules and resource cap.

## Realized learning budget

| Arm | Rounds | Independently verified rollout proofs | Actual optimizer updates | Training proof tokens | Training wall seconds |
|---|---:|---:|---:|---:|---:|
| Synthetic continuation | 100 | — | 100 | 63,311 | 74.6 |
| Expert iteration | 100 | 344 / 2,400 | 91 | 43,352 | 1,625.4 |
| Masked policy gradient | 100 | 501 / 2,400 | 100 | 171,746 | 1,756.4 |
| Masked policy gradient with replay | 100 | 506 / 2,400 | 100 | 182,073 | 1,769.4 |

Nine expert rounds contained no verified proof and skipped their optimizer update. The 100-round conditions match opportunities and starting state. Supervised and masked-policy objectives use learning rates 0.00035 and 0.00005 respectively. Accepted-proof training, full rollout credit and historical replay consume different target counts. This design estimates the effects of the registered treatment packages. Acquisition counts alone do not measure independently held-out improvement.

## Frozen independent assessment

| Checkpoint | Familiar verified / 64 | Composition verified / 64 | Monitor at rounds 25 → 50 → 100, / 16 |
|---|---:|---:|---:|
| Selected balanced start | 42 | 9 | 9 at baseline |
| Synthetic continuation | 56 | 30 | 8 → 9 → 10 |
| Expert iteration | 3 | 0 | 9 → 9 → 4 |
| Masked policy gradient | 43 | 11 | 9 → 10 → 10 |
| Masked policy gradient with replay | 45 | 10 | 9 → 9 → 10 |
| Frozen v0.12 reference | 37 | 0 | — |
| Frozen v0.13 reference | 36 | 42 | — |

The independently measured gains of the two RL variants over the balanced start were small. Continued synthetic training led both registered assessment tracks. Expert iteration forgot historical competence despite collecting 344 verified demonstrations, showing that acquisition count is a poor proxy for retention under this treatment. The pure RL endpoint verified 11 composition targets. It needed at least 34 to clear the registered four-proof margin over synthetic continuation. The 1,000-update stage stays closed.

The frozen v0.12 and v0.13 rows are supplemental comparisons on the same already committed policy cohort. They do not enter the policy gate. The v0.13 reference remained stronger on compositions even though synthetic continuation improved familiar capability. [Supplemental frozen-reference registration](V014_POLICY_REFERENCE_ADDENDUM.md) · [Frozen checkpoints](runs/v014-cumulative/policy-assessment-freeze.json)

Across paired composition lineages, pure RL gained two proofs over the balanced start, with a descriptive interval from 0.00 to 7.81 percentage points. Against synthetic continuation it lost 19 net proofs, with an interval from −40.62 to −17.19 points. Synthetic continuation gained 21 net proofs against the balanced start, with an interval from +20.31 to +45.31 points.
