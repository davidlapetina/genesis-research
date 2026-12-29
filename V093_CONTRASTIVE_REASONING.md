# v0.9.3 contrastive reasoning

For each retained C proof, replay the frozen scorer at the exact successful scoped prefix and reconstruct the legal token distribution. Pair the positive next token from the audited complete proof with a different token in the same decoder mask. Independently re-run the typed interpreter on the immediate alternative. Admit a negative only when it triggers a deterministic mathematical rejection at that token. Pending obligations, a stopped search, or an unfinished suffix provide no negative label.

Eight paired positions qualified as local observations. All eight invalid alternatives were also explored during the original search.

| Local rejection | Observed pairs |
|---|---:|
| Invalid conversion operands | 4 |
| Invalid congruence context | 3 |
| Degenerate transitivity intermediate | 1 |
| Inapplicable hypothesis or theorem instance | 0 |

All pairs share their exact local scope, goal and typed prefix with their respective successful path. The eight structured feature vectors showed no observed cross-state alias or conflicting pair label. The full set of audited substantive positions on the two C paths also showed no exact-vector alias. These checks cover two proofs and do not establish representational separation across the grammar.

The compact experimental loss uses the existing masked token cross-entropy plus 0.20 times a mean softplus penalty on the rejected-minus-successful logit difference for paired rows. It adds no model parameters. Unit tests exercise legal mask enforcement and the additional penalty. The registered treatment required 12 pairs from at least four independent C proofs and two families. Eight pairs from two C proofs left the learning comparison unopened. [Exact paired states](runs/v093-distill/contrast.json)
