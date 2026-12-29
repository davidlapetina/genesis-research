# v0.24 mathematical landmarks and long-horizon reasoning

## Retrospective forensic result

The cohort consists of the twelve previously assessed multi-stage v0.23 goals, four each from unary recursion, sequences and trees. Complete archived references independently replayed on all twelve under the unchanged pinned Lean auditor.

| Intervention | Unary | Sequence | Tree | Total | Search or assembly seconds | Native verification seconds |
|---|---:|---:|---:|---:|---:|---:|
| Frozen portfolio, 1.2 seconds per goal | 1 | 0 | 0 | 1/12 | 0.117 | 4.079 |
| Frozen portfolio, 6 seconds per goal | 3 | 0 | 0 | 3/12 | 0.091 | 9.565 |
| Complete reference replay | 4 | 4 | 4 | 12/12 | 0.006 | 6.556 |
| Verified auxiliaries, legacy portfolio | 0 | 4 | 4 | 8/12 | 2.265 | 4.061 |
| Verified auxiliaries, proof-producing executor | 4 | 4 | 4 | 12/12 | 0.024 | 6.188 |
| Unordered statements only, independently reproved | 4 | 4 | 4 | 12/12 | 0.050 | 30.295 |
| Correct dependency graph and statements, independently reproved | 4 | 4 | 4 | 12/12 | 0.050 | 29.924 |

Ordinary search effort explains two additional unary successes. It did not resolve any list or tree case even at the extended allowance. The ability to replay the references rules out a fundamental representational barrier in this cohort. The legacy portfolio closed every sequence and tree problem once verified facts were supplied, and failed on the four unary cases under that library. The strengthened executor closed all twelve with the same library. Fact use, including congruence and combining rewrite directions, is therefore a second bottleneck alongside identifying useful statements. Archived auxiliaries can change legacy proof search adversely, as the unary outcomes show.

The ordered and unordered arms both rebuilt every target independently. The graph supplied nine paired gains over extended unassisted search and zero gains over supplying the propositions alone. In this diagnostic the identity of useful intermediate statements mattered more than knowing their order. A correct dependency order is a valid route but its incremental benefit remains unqualified.

There were 48 individual withholding interventions. Removing a named fact and its supplied descendants left 31 targets unresolved and preserved 17 proofs. All four tree cases lost closure under each of their four removals, including fusion, append transport, flatten transport and reverse transport. Sequence removals blocked all four when append transport was removed together with its dependent reverse theorem. Withholding sequence fusion or reverse alone still allowed recovery. Unary losses concentrated on fusion and prerequisites for commutation. The standalone unary distribution and commutation facts could be withheld with recovery on all four. These are bounded effects and allow other proofs.

## Prospective long-horizon pilot

The panel contains 24 independently audited targets on eight unseen recursive definition programs, split evenly across sequences and trees. The reference horizons are one, two, and three or four auxiliary results. Every horizon-two case has a second independently audited proof using a different composition order. The tree horizon-one and horizon-two targets each have seven expression nodes. This separates those two nominal horizons from expression size in that family. The three horizons remain within the same two generative families.

| Arm | Reference horizon 1 | Reference horizon 2 | Reference horizon 3+ | Total | End-to-end seconds |
|---|---:|---:|---:|---:|---:|
| Frozen portfolio | 8/8 | 8/8 | 0/8 | 16/24 | 9.618 |
| Strengthened direct executor | 8/8 | 4/8 | 0/8 | 12/24 | 6.846 |
| Forward exploration | 8/8 | 8/8 | 0/8 | 16/24 | 39.013 |
| Backward planning | 8/8 | 8/8 | 2/8 | 18/24 | 22.485 |
| Bidirectional planning | 8/8 | 8/8 | 0/8 | 16/24 | 43.085 |
| Bidirectional, memoization withheld | 8/8 | 8/8 | 0/8 | 16/24 | 41.499 |

Backward planning gained two sequence goals and lost none against the strongest direct control. Its paired gain was 8.33 percentage points with a 95% definition-program bootstrap interval from 0 to 20.83 percentage points. Each additional proof independently certified and used five auxiliary facts. The planner distributed each component map over concatenation, proved that each commutes with reversal, then used a fusion result. The isolated reference instead fused first and moved the fused operation across reversal. This is evidence of alternative, coordinated mathematical discovery rather than teacher-path recovery. The five facts form a dependency graph with parallel branches, so their count is distinct from serial dependency depth.

The bidirectional policy proposed the pertinent tree flattening and reversal facts, verified the recursive fusion and later verified the append-distribution prerequisite. It did not schedule and close all dependent facts before the deadline. On all four long tree goals the first flattening attempt remained unresolved, and the later reversal attempt was censored. Candidate identification was possible there. Selecting a compact plan, ordering its reusable prerequisites, and reserving verification time were the limiting steps. Bidirectional planning considered about four times as many candidates as backward planning, under the same wall ceiling. Native verification accounted for 42.78 of its 43.08 aggregate seconds. Memoization withheld changed no proof outcomes, and no efficiency advantage qualified. The strongest comparison used complete proofs and actual total wall costs.

## Scientific decisions

| Question | Decision |
|---|---|
| Can the pinned engine express and certify the reference proofs? | **GO within this fragment.** All twelve replayed, and the enhanced executor independently reconstructed all twelve from statements. |
| Can Genesis identify and prove useful intermediate objectives? | **GO in the bounded sequence diagnostic.** Two fresh long-horizon proofs used different, independently acquired auxiliary chains. Tree coordination remains unresolved. |
| Does long-horizon planning provide a qualified improvement? | **CONDITIONAL GO for the observed backward mechanism.** The two additional proofs were confined to one family, and the paired interval included zero. Bidirectional planning did not improve coverage. |
| Does knowledge accumulation or caching produce a broader prospective benefit? | **Unqualified.** The two proofs depended on their acquired facts and the retrospective withdrawals showed bounded effects. In-goal memoization did not change coverage, and cross-problem memory was outside this study. |
| Is the neural planning gate open? | **NO-GO.** No planning arm gained four targets or demonstrated useful multi-fact improvements in two families. No separate training cohort qualified. |
| Does planning reduce end-to-end computation? | **Unqualified.** Forward and bidirectional exploration took longer at equal coverage. Backward planning bought coverage at additional cost. |

Weights, historical decisions and reserves remain preserved. The bounded campaign stops here. The design targeted decomposition quality and verification scheduling before undertaking any new learned planning study.

[Forensic protocol](V024_RESEARCH_PROTOCOL.md) · [Prospective registration](V024_PROSPECTIVE_REGISTRATION.md) · [Implementation and reproduction](V024_LANDMARK_PLANNING.md) · [Limitations](V024_LIMITATIONS.md) · [Analysis](runs/v024-landmarks/analysis.json) · [Evidence manifest](runs/v024-landmarks/evidence.sha256)
