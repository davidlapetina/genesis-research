# v0.10 scientific validation

**Decision.** Stop this pilot before training. The evidence supports constrained expression construction as a route to some previously unclosed theorem-rewrite goals. The registered campaign did not qualify the representation for neural planner training.

| Registered feasibility criterion | Observed | Result |
|---|---|---|
| At least 18 exact reconstructions across four strata | 27 across five strata | Pass |
| At least 25% fewer operand-invalid episodes per checked state, with ten fewer episodes in total | 2,130 fewer episodes in total and a 14.92% relative rate increase | Fail |
| At least two newly closed rewrite goals and one new closure in a second stratum against both existing controls | Four in rewrite and zero in a second stratum | Fail |
| At least three verified unassisted proofs with independently replayed locally viable ambiguity across two strata | Eight across four strata | Pass |

A and B support operand construction as a priority, especially in theorem instantiation and witness closure. C shows that bounded resolution can convert a partial plan into a complete proof more often within the state cap. The unassisted rewrite gains rule out a pure teacher-replay explanation for those four targets. They also came entirely from symbolic reasoning in this pilot. The matched scientific comparison involving learned planning remains unmeasured.

The selected proof panel and experimental caps were registered before execution. Native trust and historical regressions are retained separately with their outputs. The historical v0.9.4 decision, weights, evidence and sealed evaluations remain archived. No production model was promoted and nothing was published. [Protocol](V010_RESEARCH_PROTOCOL.md) · [Development analysis](V010_ARCHITECTURAL_BOTTLENECK_ANALYSIS.md) · [Benchmark](V010_REASONING_BENCHMARK.md) · [Evidence manifest](runs/v010-planning/evidence.sha256)

Verification passed 65 core, 14 learner and one Observatory Maven test, plus the native Lean audit checks. The qualified proof grammar, interpreter, guided search, direct solver and audit class bytes match the v0.9.1 qualified search JAR. The frozen model's implementation matches the v0.9.3 learner archive. Verified 576 new evidence hashes and 77,088 historical artifact hashes. Independently rechecked 34 induction fixtures and 20 archival native exports, and recomputed five non-promoting historical gates. The authorized standalone v0.5.1 replay passed interruption recovery and tamper checks. [Regression outputs](runs/v010-regressions)
