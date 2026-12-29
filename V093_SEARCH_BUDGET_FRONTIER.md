# v0.9.3 search-budget frontier

The frozen v0.9.1 checkpoint searched each of 31 fresh, teacher-verified pilot targets from four independent lineages. The four state limits shared the same mathematical context, token grammar, deterministic search seed, four-second wall limit and four-submission cap. The lower rung was run independently, so its program and native receipt remain available.

| Pilot search-state cap | Verified / 31 | Observed states | Elapsed seconds |
|---:|---:|---:|---:|
| 384 | 11 | 10,505 | 4.62 |
| 768 | 13 | 17,557 | 5.49 |
| 1,600 | 15 | 31,631 | 6.49 |
| 3,200 | 15 | 57,231 | 6.81 |

| Construction family | Minimal A | Ordinary B | Extended-only C | Unresolved D |
|---|---:|---:|---:|---:|
| Scoped | 4 | 2 | 1 | 1 |
| Induction and reuse | 7 | 0 | 1 | 0 |
| Four-variable chain | 0 | 0 | 0 | 8 |
| Theorem instantiation and rewrite | 0 | 0 | 0 | 7 |

The two clean C targets consumed exactly 768 states at the ordinary cap. The induction proof reached Lean after 1,069 states and the scoped proof after 1,229. Both verified at the 1,600 and 3,200 rungs with the same observed work. No pilot run returned an unknown native submission or nonmonotone result. This supports a state-budget explanation for the observed gaps. It also exposes a floor in the longer chain and theorem-rewrite pilot families.

The 40-goal held-out frozen curve identified five clean additional successes across three construction families. They are evaluation evidence and remain outside acquisition. [Pilot traces](runs/v093-distill/frontier.json) · [Held-out analysis](runs/v093-distill/analysis.json)
