# v0.16 counterexample-driven refinement

The supplemental skeptic keeps generated algebra operations and observed categories fixed. It searches for violations of preservation of one observed category by a unary operation. The candidate guard grammar compares iterates of either operation. The grammar excludes the observed category and desired preservation claim from guard operands. Guard selection uses certified calibration refutations and observable nonvacuous support. A second seed supplies independently sampled held-out refuted environments.

The selected rule was a fixed-point guard on the challenged operation. The random comparison selected equality of the second and third iterates. The selected guard yielded five nonvacuous correct refinements on 24 calibration structures, versus two for random. On 24 held-out original refutations, Lean certified 24 guarded statements under the selected rule. Only two had a certified source-category witness satisfying the guard. The random guard certified 11 statements, all vacuous, with 13 certified refined refutations. All original sampled violations were separately certified.

This is evidence that the structured search can identify a modest scoped hypothesis without editing the object. The predominance of vacuity blocks a broad claim about useful concept invention. The guard grammar is engineered, and the experiment tests selection among its structural predicates.

[Prospective registration](V016_COUNTEREXAMPLE_REGISTRATION.md) · [Outcomes and checked finite witnesses](runs/v016-amplification/counterexamples.json)

A separately registered transport probe asked the typed primitive prover to justify the selected guard over an arbitrary carrier. The prover derived `P (f x)` from `x = f x` and `P x` using equality transport, and Lean independently accepted the quantified certificate. The random guard's universal target remained unresolved. This generalizes the conditional statement outside the finite tables. The predicate grammar and original target remain engineered.

[Refinement transport registration](V016_REFINEMENT_TRANSPORT.md) · [Lean-audited outcomes](runs/v016-amplification/guard-transport.json)
