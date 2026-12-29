# v0.9.3 reasoning efficiency

The separately screened within-mechanism evaluation held 40 targets over five independent lineages. With constant frozen weights its observed budget curve was:

| State cap | Verified / 40 | Actual checked states | End-to-end seconds |
|---:|---:|---:|---:|
| 384 | 8 | 14,064 | 3.57 |
| 768 | 13 | 24,716 | 5.75 |
| 1,600 | 17 | 46,524 | 7.71 |
| 3,200 | 18 | 81,819 | 8.72 |

The extra five verified targets over the ordinary budget used 1,387 to 1,695 states. They comprised two longer chains, two induction and reuse exercises and one scoped exercise. All exhausted the ordinary state limit. The high allowance checked 57,103 more states and spent 2.98 more seconds over the whole held-out panel. The recorded time includes scorer calls, prefix replay and Lean submissions. Fixed setup and checkpoint loading are separate.

The training-side pilot spent 23.41 seconds across its four independent search passes, 116,924 checked states and 12.38 seconds of teacher verification. Frozen probability replay and local pair checking are separately timed in the decision logs. The acquisition gate left fitting at zero steps. With no updated small-budget accuracy or latency measurement, there is no measured amortization horizon.

At the ordinary allowance the frozen checkpoint verified five of six preservation goals and zero of 12 fresh unplanted conjectures. Four conjectures had sampled refutations and eight remained unresolved at the resource bound. These observations describe frozen search across different workloads. [Budget curves and costs](runs/v093-distill/analysis.json)
