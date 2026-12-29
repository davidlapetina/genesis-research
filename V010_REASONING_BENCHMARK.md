# v0.10 development reasoning benchmark

The 30-goal panel was used to diagnose feasibility. It includes teacher-backed targets from registered development and acquisition outputs. Counts denote complete, independently Lean-verified proofs.

| Stratum | Goals | Existing frozen guided | Existing direct symbolic | C prefix control | C with constraints | Unassisted factorized symbolic | Exact teacher reconstruction |
|---|---:|---:|---:|---:|---:|---:|---:|
| Multi-variable chains | 6 | 0 | 3 | 0 | 6 | 1 | 6 |
| Theorem instantiation and rewriting | 6 | 0 | 0 | 0 | 6 | 4 | 6 |
| Scoped congruence | 6 | 3 | 5 | 3 | 6 | 4 | 6 |
| Induction with conversion and theorem reuse | 6 | 2 | 0 | 3 | 6 | 1 | 6 |
| Substantive existential construction | 6 | 0 | 0 | 0 | 0 | 0 | 3 |
| Total | 30 | 5 | 8 | 6 | 24 | 10 | 27 |

The paired C intervention used the same teacher prefix, 768-state ceiling, four-second limit and at most four native submissions. Constraint completion used 8,541 checked states versus 19,757 with token generation, with 943 versus 3,114 model calls. Operand-invalid episodes fell from 4,233 to 2,103 in total. The rates were 21.43 and 24.62 per 100 checked states, a 14.92% relative increase with constraints. The rate criterion failed. Aggregate elapsed time including verification was 3.28 seconds for prefix control and 11.72 seconds with constraints. The arms submitted different numbers of proofs to Lean as they closed different numbers of goals.

The unassisted arm closed ten goals in 18,432 checked states and 4.89 seconds, with 5,669 additional counted resolver visits. It independently proved four rewrite goals missed by both existing controls, each in 226 to 228 checked states. None of its other closures was unique against the combined control outcomes. The ten verified symbolic paths recorded six deterministic operand assignments, 19 symbolic operand selections, 40 other symbolic choices and 63 grammar-forced steps. They used zero neural calls. Eight proofs across four strata had at least two locally valid alternatives at a recorded operand choice. That establishes nontrivial local choices. It does not show both alternatives can close the full theorem.

All six constructive witness targets remained unresolved in C and the unassisted arm, even though B closed six with privileged operands. In strict teacher reconstruction, the first unmatched operand on all three witness shortfalls was the left expression of a conversion. Constructing a candidate witness alone did not discharge its quantified body.

No fresh scientific cohorts were opened because the feasibility gate failed. Learned planner, hybrid, novel combinations and unplanted conjectures have no v0.10 benchmark outcomes. Historical sealed reserves remain sealed. [Authenticated outcomes](runs/v010-planning/analysis.json) · [Feasibility gate](runs/v010-planning/feasibility/summary.json)
