# v0.9.2 scientific validation

| Hypothesis | Result |
|---|---|
| H1 · Generate an adaptive curriculum near the current frontier | **Supported for aggregate headroom.** The selected mixture had 50% frozen calibration closure and 52.5% frozen closure on fresh targets. The hard theorem-rewrite family stayed at a floor in calibration. |
| H2 · Acquire useful verified supervision without seeing teacher proofs | **Supported in Stream A.** The model acquired 23 verified proofs across four lineages. Stream B supplied no complete acquisitions. |
| H3 · Acquired supervision improves later reasoning | **NO-GO under the registered criterion.** Acquired-only weights proved 22 of 40, frozen weights proved 21, and replay and synthetic updates proved the same 22 goals as the acquired-only model. |
| H4 · Progress toward more challenging independently generated conjectures | **No improvement observed.** All weight sets proved the same one unplanted evaluation target. Additional search helped the frozen model on the scoped subset. |

The primary evaluation qualified on 40 fresh goals across five independent lineages before scoring. The matched acquired-only gain was +2.5 percentage points with a 95% seed-cluster resampling interval of 0 to +7.1. It did not meet the +10 point threshold or separate the learned experience from ordinary additional training. These results concern an unchanged architecture and unchanged mathematical knowledge at inference. The update experiment stopped after one cycle.

A late qualification check found unused universal binders in both verified hindsight cuts. The exploratory arm and evidence were retained, and the new filter rejects this form. It had no effect on the acquired-only arm or the common stopping step. [Cut qualification](V092_HINDSIGHT_LEARNING.md)

Historical STOP and NO-GO decisions and the v0.9.1 composition reserve remain in force. No production state changed.

## Integrity regressions

Passed 58 core Maven tests, 13 learner tests, one Observatory test, native Lean tests, the historical JavaScript reference, core smoke, universe recovery, v0.2/v0.3 stages, v0.5.1 integrity and v0.5.2 recovery. Replayed 34 induction fixtures, independently audited 20 archival exports and recomputed five non-promoting historical gates. Verified 67,618 historical artifact hashes. The v0.9.2 Observatory authenticated 308 Lean links and the v0.8.1, v0.9 and v0.9.1 Observatory regressions also passed. [Regression outputs](runs/v092-regressions)

## Reproduction

```bash
bash scripts/v092-study.sh runs/v092-reproduction runs/v091-guided
```

The current script uses the tightened cut filter. The recorded exploratory hindsight run is reproducible with the retained original core and learner JARs in the evidence directory. The follow-up `hindsight-screen.jar` replays the separate qualification audit. The primary comparison and checkpoints, exposure records, proofs and exact staged executables are retained together.

[Research protocol](V092_RESEARCH_PROTOCOL.md) · [Benchmark](V092_REASONING_BENCHMARK.md) · [Observatory](runs/v092-expert/observatory.html) · [Evidence manifest](runs/v092-expert/evidence.sha256)
