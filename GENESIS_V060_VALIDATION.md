# Genesis v0.6 validation

**NO-GO for new training in this experiment.** Of 84 freshly generated autonomous property offers, six exposed an executable rewrite. Each presented a single action and restated a theorem already in the verified context. The higher-budget prover checked 34 additional offers by structural induction, all from states with zero available rewrites. The development replay found zero instances of meaningful action competition.

| Acceptance decision | Result |
| --- | --- |
| A. Learned curriculum reasoning | Historical v0.5.5 result retained. The frozen policy verified 36 of 48 generated exercises on its original locked test. |
| B. Mathematical transfer | NO-GO at the discovery action-coverage gate. Prospective transfer remains unmeasured. |
| C. Improvement over strong symbolic proof search | Unestablished. The symbolic comparators ran during diagnostics. Learned comparators require a qualified action interface. |
| D. Improvement in genuine autonomous discovery | Unestablished. The only reachable proofs rechecked existing statements. No prospective discovery benchmark opened. |
| E. Cumulative improvement in learned reasoning | Unassessed. Zero experimental learning cycles. |
| F. Production learned-policy promotion | NO-GO. Production promotion remains prohibited. |

The Java 21 diagnostic uses the same typed rewrite machinery as the curriculum. It adds bounded rewriting on both sides of an equality and executable definitional unfolding. Tests passed for a generated curriculum proof through the expanded interface and for a nested right-hand rewrite under Lean. These extra actions provided no new opportunities on this cohort. The supported symbolic prover can construct induction proofs, but its generated constructor subgoals and induction hypotheses are still outside the model's action environment.

## Verification

The final core Maven build passed 31 tests, the DJL learner suite passed 12, and the Observatory suite passed one. The native Lean suite, historical JavaScript reference replay, symbolic smoke, universe restart, v0.2 and v0.3 smoke, v0.3 policy study, v0.5 Observatory smoke, v0.5.1 integrity and v0.5.2 recovery checks exited successfully. The recovery script expects the logged rejection of experimental data at the legacy training boundary. Twenty historical v0.5 mathematical exports rechecked with byte-identical receipts, and five re-adjudicated historical policy decisions still rejected promotion. [Core build](runs/v060-transfer/core-validated-package.log) · [Learner tests](runs/v060-transfer/learning-tests.log) · [Observatory tests](runs/v060-transfer/observatory-tests.log) · [Regression receipts](runs/v060-transfer/regressions.sha256)

The diagnostic's first invocation failed before Lean started because a parent artifact directory had not been created. The corrected run used a new output tree and kept the failed attempt. All 32 property contexts rechecked, all 28 nonempty certificate batches completed, and the four corrected replays exited within their registered resource bounds. The diagnostic archives retain the exact dirty-worktree source tar and its parent Git revision `aa427ea2537c2c8cb7307f57f1c8faf543c11a0b`. [Initial failure](runs/v060-transfer/supervision/diagnostic-601/stderr.log) · [Replay registration](runs/v060-transfer/replay/registration.sha256) · [Artifact manifest](runs/v060-transfer/evidence.sha256)

The v0.5.5 release manifest and a 2,127-file inventory of its run artifacts verified byte-for-byte. The existing final-test results were read only as historical aggregates. Fresh reserved seeds remained unopened. [Frozen inventory](runs/v060-transfer/v055-inventory.sha256) · [Inventory verification](runs/v060-transfer/v055-inventory-check.log) · [Observatory diagnostic](runs/v060-transfer/report-final/observatory.html)

## Deliverables

- [Transfer gap analysis](V060_TRANSFER_GAP_ANALYSIS.md)
- [Unified proof environment](V060_UNIFIED_PROOF_ENVIRONMENT.md)
- [Curriculum and discovery dataset](V060_CURRICULUM_AND_DISCOVERY_DATASET.md)
- [Model and learning report](V060_MODEL_AND_LEARNING_REPORT.md)
- [Reasoning benchmark](V060_REASONING_BENCHMARK.md)
- [Autonomous discovery benchmark](V060_AUTONOMOUS_DISCOVERY_BENCHMARK.md)
- [Experimental learning cycles](V060_EXPERIMENTAL_LEARNING_CYCLES.md)
