# v0.6.2 conjecture selection benchmark

These are development comparisons on common logged support. A frontier contributes when all four baseline choices have an observed success or unsuccessful investigation. Each policy receives one investigation from the same prefix and candidate set. The policies use the same fixed typed symbolic prover and independent Lean checks. The recorded work and elapsed costs can differ according to the chosen goal and the need for a native submission.

| Partition and policy | Investigations | Useful verified receipts | Distinct structural targets | Proof work |
| --- | ---: | ---: | ---: | ---: |
| Train, seeded random | 154 | 46 | 25 | 3,321 |
| Train, collector order | 154 | 47 | 25 | 1,548 |
| Train, typed interest | 154 | 94 | 21 | 7,699 |
| Train, complexity | 154 | 3 | 3 | 280 |
| Validation, seeded random | 78 | 21 | 16 | 1,458 |
| Validation, collector order | 78 | 32 | 18 | 953 |
| Validation, typed interest | 78 | 44 | 17 | 3,543 |
| Validation, complexity | 78 | 1 | 1 | 73 |

The typed interest adapter uses the existing Interest scoring weights with typed motifs, operation diversity, shared variables and verified-prefix use counts. It found more verified receipts on common support, while collector order produced more distinct targets and used less proof work. This difference is material under the stated utility objective. Simple complexity often selected candidates rejected by finite checking before substantial proof work.

The explored oracle found at least one verified useful candidate on 149 training and 77 validation frontiers. The oracle can choose after seeing outcomes and has no deployment interpretation. The common support excludes frontiers with an unexecuted choice, and the reported subsets remain development evidence. No matched-wall-clock, matched-Lean-submission, linear or neural held-out comparison opened. [Per-policy work, native calls and timing](runs/v062-controller/report/summary.json)
