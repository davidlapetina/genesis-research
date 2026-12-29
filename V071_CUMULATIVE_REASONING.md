# v0.7.1 cumulative symbolic reasoning

The study ran two symbolic policies across identical ordered streams of four unplanted targets in six training-side worlds. Both arms had a 1,440 typed work limit per target and 12 seconds of search allowance, with native verification required for every success. The direct arm allocated its post-normalization balance to existing multigoal search. The memory arm used a smaller initial multigoal phase and reserved remaining work for obstacle-driven proposals, auxiliary proof and retry. Verified useful helpers were rechecked as part of the mathematical corpus on later turns. Proof target statements themselves were not persisted as newly acquired helper facts.

| World | Direct solved / 4 | Persistent solved / 4 | Direct work | Persistent work | Helpers acquired | Later target use |
|---|---:|---:|---:|---:|---:|---:|
| 7110 | 2 | 3 | 1,481 | 2,144 | 1 | 0 |
| 7111 | 1 | 1 | 2,018 | 3,301 | 0 | 0 |
| 7112 | 2 | 3 | 1,811 | 1,982 | 1 | 0 |
| 7113 | 2 | 3 | 1,812 | 2,214 | 1 | 0 |
| 7114 | 1 | 2 | 2,028 | 2,899 | 1 | 0 |
| 7115 | 2 | 3 | 1,477 | 1,822 | 1 | 0 |
| **Total** | **10** | **15** | **10,627** | **14,362** | **5** | **0** |

The persistent arm used 3,924 work units on helper acquisition attempts. Summed wall time was 51.06 seconds versus 30.50 seconds. Per verified target, the memory arm used 957.5 typed work units and 3.40 seconds versus 1,062.7 and 3.05 seconds for direct search. Five families gained a solution and one tied. The sample is descriptive and uses no held-out outcomes.

Every added helper had a checked same-turn proof with an audited dependency. Four of the five helpers had at least one subsequent target in their stream, but none appeared in a later successful proof. Consequently the withholding-on-reuse check had no eligible witness. No later savings, amortization, independent reuse or cumulative dependency depth were established. Improved immediate coverage required more total work and elapsed time. The study did not compare neural weights. [Per-family receipts](runs/v071-curriculum/memory) · [Machine-readable totals](runs/v071-curriculum/summary.json)
