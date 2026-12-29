# v0.6.1 historical induction proof replay

The instrumented original prover ran from each archived v0.6 verified prefix under the original 1,536-unit allowance. It reconstructed all 34 certificates with identical recorded work and exact emitted Lean declaration text. The trace retains the original statement, selected variable, motive, fields and generated hypotheses for every constructor, normalization steps and residual equations, successful and unresolved case attempts where observed, retrieval outcomes and the final certificate. The historical prover records the alternatives it inspected. Its deterministic normalization strategy visits a subset of mathematically valid rewrite orders.

Replay separated certificate interpretation from action enumeration. It flattened each checked branch into changes of equality terms, asked the new environment for an independent legal menu, and used the reference only to choose a legal action reaching its required intermediate equality. Replaying a transition could construct a different proof of the same intermediate equality. Lean then checked the assembled original statement against the exact restored prefix.

| Historical measure | Count |
| --- | ---: |
| Archived fixtures selected | 34 |
| Exact original certificates recovered | 34 |
| Required residual transitions all exposed by independent menus | 34 |
| Rebuilt certificates verified by Lean | 34 |
| Executed reference transitions | 747 |
| A · deterministic normalization or reflexivity | 401 |
| B · one forced substantive action | 34 |
| C · equivalent alternatives represented by one strategy class | 0 |
| D · distinct untested strategy choices at the focused goal | 312 |

The historical D labels identify offered strategies with unmeasured bounded utility. No operation required by these 34 traces was missing. The replay covers the supported equality motives and leaves dependent index changes and variable generalization untested. [Reference traces](runs/v061-induction/reference/traces.json) · [Per-fixture reconstruction](runs/v061-induction/final/historical/results.json) · [Example native certificate](runs/v061-induction/final/historical/601-005/certificates/Candidate.lean)
