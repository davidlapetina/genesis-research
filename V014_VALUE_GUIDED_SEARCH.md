# v0.14 proof-state value guidance

The value model estimates budgeted closure from typed prefix features: remaining obligations, established facts, operand stack, local premises, action-mask size, environment and prefix length. It uses four prefixes from each archived rollout. All prefixes from an exercise stay in the same chronological split. There are 768 training observations from 192 attempts and 384 validation observations from 96 attempts. A successful label requires the original terminal proof and native dependency receipt. Other labels mean resource-bounded failure to verify.

| Predictor | Temporal validation Brier score | Prevalence-only Brier score |
|---|---:|---:|
| Proposal guide | 0.07949 | 0.23820 |
| Typed prefix value | 0.08891 | 0.23820 |

These are rollout-distribution diagnostics. They do not predict a causal advantage in proof search. Typed greedy, width-limited beam, policy best-first and value-guided best-first use the same proposition, model, proof grammar and budgets on fresh composition targets. Value guidance ranks states using locally inspected features, with each lookahead charged to the same prefix inspection limit. The endpoint remains independently certified proofs and cost, not value classification accuracy.

[Archived calibration](runs/v014-cumulative/role-calibration.json) · [Proof and search evidence](runs/v014-cumulative/analysis.json)

## Search outcomes

| Strategy | Lean-verified / 64 | Inspected prefixes |
|---|---:|---:|
| Typed greedy | 46 | 67,982 |
| Width-limited beam | 54 | 68,794 |
| Policy best-first | 54 | 68,850 |
| Policy-value best-first | 55 | 76,443 |

Value guidance passed the prospectively registered one-proof engineering criterion. It used 11.0% more inspected prefixes than policy-only best-first and did not demonstrate a compute saving. The eight-lineage comparison remains developmental. Values were trained on the time-bounded trajectory outcomes of an earlier model, so calibration quality can shift as the prover changes.

The paired eight-lineage interval for the verified proof increase over policy-only best-first spans 0.00 to 4.69 percentage points. The one additional solved target was unique to the value arm. There were no policy-only successes missing from that arm.
