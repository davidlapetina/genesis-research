# v0.9.1 model failure analysis

Replayed the corrected v0.9 developmental arm against its original mathematical scope and token grammar. All six archived successes compiled. Each of the 244 remaining programs has one first detectable failure, its token offset and phase, the exact typed scope, and the first disagreement with the teacher program. Teacher disagreement alone has no correctness meaning.

| First detectable failure | Attempts |
|---|---:|
| Invalid conversion operands | 101 |
| Invalid congruence context | 64 |
| Degenerate transitivity intermediate | 23 |
| Inapplicable hypothesis | 21 |
| Inapplicable theorem instantiation | 15 |
| Sequence limit with an open obligation | 20 |
| Illegal constructor, out-of-scope term token or other wall/resource exhaustion | 0 |

The mask already prevents most illegal constructors and variable indices. The operand failures are legal tokens forming an expression that does not support the proposed inference. Zero separate illegal-strategy labels were assigned. Whether a legal strategy would have led to eventual closure cannot be decided by the first failure. The 20 incomplete attempts reached the 96-token ceiling, so these carry both an open subgoal and a length cause. Median distance from the first teacher divergence to the detected failure was 11 tokens.

The strongest directly observed issue was constructing valid operands. Small training volume, missing branch alternatives and earlier token decisions are plausible contributors. Backtracking later improved outcome counts on the new development panel, providing intervention-based evidence for the role of search. The structured ablation improved validation loss and some proof outcomes while compressing away some scope distinctions. The replay does not identify a causal fraction for insufficient supervision, encoding, compounding errors or unsupported mathematical reasoning. All replay targets had checked teachers in the fixed grammar.

## Witness interventions

The archived model matched the teacher term 24 times over six goals yet closed none of the nine witness targets. The interventions reused those nine targets. The model-prefix conditions selected an exact archived match when one existed and otherwise used the first available emitted witness. This post-hoc selection makes them diagnostic conditions.

| Starting reasoning | Continuation | Verified / 9 |
|---|---|---:|
| Archived model witness | Existing symbolic proof completion with that witness fixed | 1 |
| Teacher witness | Frozen neural program continuation | 0 |
| Teacher prefix through both conversion operands | Frozen neural continuation | 0 |
| Valid archived model prefix through the witness | Frozen neural best-first continuation | 0 |

Supplying a witness or conversion operands failed to fix neural closure on this cohort. The one admitted symbolic completion demonstrates that at least one model-constructed witness could support a complete proof. The mixed quality of the emitted terms and remaining failures even under teacher witnesses implicate both construction and closure. Each completed submission passed Lean and the transitive dependency audit. [Replay and interventions](runs/v091-guided/diagnostics)
