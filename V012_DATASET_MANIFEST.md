# v0.12 dataset manifest

| Role | Lineages | Verified proof roots | Environment-aware distinct statements | Recorded proof positions | Proof tokens with EOS | Context tokens |
|---|---:|---:|---:|---:|---:|---:|
| Train | 80 | 10,240 | 10,240 | 228,011 | 252,866 | 484,845 |
| Validation | 8 | 512 | 512 | 11,437 | 12,691 | 24,145 |

The two environments each supplied 5,120 training roots. The factory screened 20,492 training draws, dropping 10,251 normalized duplicates and one structurally unsuitable candidate before native submission. Exact screened statement keys were disjoint across training and validation. The key binds the environment's definition fingerprint to a statement normalized for premise order, equality orientation and matched outer successor lifts. Numeric variable slots follow the generated binder order. This screening does not decide semantic equivalence or quotient all binder permutations.

The corpus contains eight named construction mechanisms and 17 coarse certificate skeletons. Proof positions count executed proof-program decisions after dropping registered fixed scaffolding tokens. They are correlated by root, lineage and recurring motifs. Token counts describe the corpus. Each 3,072-update fit used 12,288 sampled sequences, with replacement.

The evaluation artifact commits the six track names, seed and lineage schedule. It contains no target or proof outcomes. A confirmatory concrete cohort remains unqualified. [Manifest](runs/v012-scale/factory-summary.json) · [Census and mechanism breakdown](runs/v012-scale/analysis.json)
