# v0.16 abstraction leverage

The primary abstraction comparison used 144 goals from 36 lineages in three environment families. The optimized primitive baseline uses a bidirectional equality index, breadth-first path search, shared congruence prefixes, memoized subgoals and witness candidates derived from goal predicates. The concrete arm attempts recorded theorem reuse under a fixed slot map. Separate local procedure libraries use the same acquisition-lineage allowance as the source library. The transfer arm pays for candidate retrieval and premise interpretation.

| Arm | Verified | Library-attributed proofs | Search inspections | Expanded logical steps | Search CPU, ms | Grouped Lean elapsed, s |
|---|---:|---:|---:|---:|---:|---:|
| Primitive | 108/144 | 0 | 4,206 | 620 | 21.01 | 55.49 |
| Concrete | 108/144 | 0 | 37,566 | 620 | 89.43 | 55.22 |
| Local | 108/144 | 22 | 19,167 | 671 | 41.19 | 62.53 |
| Transfer | 108/144 | 33 | 19,174 | 706 | 38.78 | 69.83 |

All methods reached the same targets. Paired family-stratified lineage resampling gives zero gain on the realized cohort. Transfer consumed additional expanded deductions and more search CPU than the strongest primitive control. Its source acquisition took 9.61 seconds on this run. There were no measured inference savings to amortize. Grouped native time includes process and concurrent workload effects. The principal reason for the negative leverage decision is equal reach paired with higher search work and expanded proof cost.

The primary result separates verified invocation from proof benefit. The positive evidence is that the computed mappings were accepted and the procedure dependencies appeared in audited destination proofs.

[Paired analysis](runs/v016-amplification/analysis.json) · [Per-target evidence](runs/v016-amplification/amplification.json)
