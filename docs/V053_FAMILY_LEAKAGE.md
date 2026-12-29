# v0.5.3 family reservations and leakage

The protocol reserved family 12 for training-side development, 29 for validation-side development, 38 for internal evaluation and 54 for final test. Only 12 and 29 were allowed to execute. The other reservations remained locked and their outcome evidence was never collected or used for selection. The two active reservations have different ordered carrier profiles but share important mathematical and program structure.

The family audit distinguishes four kinds of evidence.

| Relationship | Observation |
| --- | --- |
| Exact artifacts | The audited candidate input bytes did not coincide across the two active families. Equal whole-source hashes would link components immediately. |
| Structural equivalence candidates | Constructor-order-normalized fingerprints overlapped for all six family pairs, including the reserved families. This is a conservative signal of possible structural equivalence. No general map and inverse theorem was used to certify equivalence. |
| Shared proof schemas and lineage | Both active families produced the same carrier-parameterized composition theorem. The concrete instance proofs share an abstraction pattern, even though their carrier and operation IDs refer to different declarations. |
| Common foundation | The pinned Lean environment, equality and `Genesis.U` are common by protocol. The shared foundation is tracked separately from evidence of family overlap. |

Under the conservative screen, **one component contains all four candidate families** and **zero independent evaluation components are validated**. The pre-outcome reservations are useful for fail-closed scheduling, and they did not make these families statistically independent. The existing learner’s conservative overlap screen was left in place. The supplemental report adds reasons to retain blocking rather than certifying a replacement split.

The historical exposure inventory checked 15 pilot checkpoint and weight identities, their dataset commitments and stored state exposures. Their parent links resolved within the inventoried pilot with up to four ancestors. Each model’s report includes the union of exposure snapshots over its resolved ancestry. This inventory covers the five historical v0.5 pilot cycles. The v0.5.3 runs load no model or inherited checkpoint. Other archived training campaigns would need their own exposure joins before a future cross-campaign training decision.

[Prospective reservations and prior exposure inventory](../runs/v053-acceptance/prospective-reservations.json) · [Observed conservative groups](../runs/v053-acceptance/families.json)
