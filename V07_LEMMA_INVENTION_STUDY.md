# v0.7 lemma invention study

## Prospective development comparisons

| Arm | Targets | Lean-verified targets | Total prover work | Native submissions | Process seconds |
| --- | ---: | ---: | ---: | ---: | ---: |
| A · Direct symbolic search, 1,440 units | 72 | 11 | 10,363 | 11 | 36.87 |
| B · Scoped symbolic auxiliary invention | 72 | 43 | 40,034 | 144 | 158.34 |
| C · Frozen v0.6.6 generator, nested development subset | 16 | 2 | 17,833 | 72 | 66.52 |

On C's matched 16 targets A solved one, B solved eight and C solved two. These are development results. They establish the experimental comparison path and supply no final-test claim. B added 32 proofs beyond A's full-budget result and accelerated 11 short-budget direct successes. Across 18 contexts, the paired descriptive interval for B minus A was +1.44 to +2.17 verified targets per context, with mean +1.78 from 20,000 family resamples. Both strategies had the same work and wall ceilings. Actual work and native cost were higher for B. Process time per verified target was 3.68 s for B and 3.35 s for A, including launch and context recheck. [Matched episode ledger](runs/v070-lemma/summary.json) · [Descriptive comparison](runs/v070-lemma/descriptive.json)

The symbolic arm issued 733 proposals. The recorded methods were 567 reachable connectors and 166 shared-subterm generalizations. Typed anti-unification supplies a proposed gap when operator structure aligns and a typed gap survives the bounds. No separate attribution for that class survived in this run. The ledger contains 369 sampled mismatches, 46 target restatements or instances, 83 censored proposals, 145 bounded unresolved acquisitions, 47 bounded unresolved retries and the 43 confirmed useful outcomes. The run charges the full proposal stream up to the accepted improvement and includes acquisition, retries, in-branch persistence and Lean checking.

Of the 43 replayed positives, 21 directly generalize a target by typed instantiation. The other 22 are indirect connectors. Nineteen of those indirect results also exceed the full-budget A control on the exact target. This sensitivity separates useful rewriting from gains that arise through invoking a more general lemma as the target's entire proof. [Diagnostic classifications](runs/v070-lemma/reuse-diagnostics/summary.json)

## A worked connector and downstream reuse

In family 7013, the unresolved equation was

```text
c100.j4(v0, c111(v0)) = c100.j4(v0, c110(c111(v0)))
```

The invented lemma was `c111(v0) = c110(c111(v0))`. The unassisted 320-unit trial stopped unresolved after 185 work units. The helper took 107 work units to prove, and the target retried successfully in 16. The whole invention episode used 401 prover work units across all acquired and failed candidates and took 1.11 episode seconds. Lean checked both proofs and independently replayed the auditable dependency. [Helper certificate](runs/v070-lemma/episodes/7013/B/326713a109f0251c/candidate-7/lemma/Candidate.lean) · [Target replay](runs/v070-lemma/episodes/7013/B/326713a109f0251c/independent-replay/target/Candidate.lean)

A separate already-enrolled goal in the same family was `c120(v0, c111(v1)) = c111(c100.j4(v0, c111(v1)))`. The paired attempt exhausted all 320 units without the lemma and verified in 39 with it, citing the independently re-proved helper. Reacquisition cost 107 work units. The recorded paired intervention took 0.90 seconds. It supplies concrete cross-goal reuse within one universe. Across the 18 exploratory downstream trials, one enabled a proof, one proved without depending on the helper, and 16 remained unresolved. There is one certified reuse step. A deeper cumulative chain or cross-family transfer was not established. [Downstream certificate](runs/v070-lemma/reuse-diagnostics/family-7013/0277a646013bfb31/with/Candidate.lean) · [Post-feasibility protocol](docs/V070_DOWNSTREAM_DIAGNOSTIC.md)
