# v0.12 mathematical environment

The two registered environments use the same pinned foundation and independent native checker. Neither adds axioms or imports theorem data.

| Environment | Types and operations | Forward proof mechanisms |
|---|---|---|
| Fold | Foundation type U and internally sampled unary and binary recursors | Generated U induction, quantified lemma instantiation, congruence, logical composition, existential construction and definitional conversion |
| Mixed | U, a second recursive inductive type, a binary U recursor, a recursive cross-sort unary operation, binary and ternary composition, and a binary equality predicate | Scoped hypotheses, predicate unfolding, symmetry, transitivity, cross-sort congruence, conjunction and explicit witnesses |

Mixed forward programs use separate typed expression and proof stacks. A congruence context has a declared hole sort, and a witness carries a term checked against its substituted body. The interpreter compiles candidates to explicit certificates. The native batch independently checks every root and its dependencies. Same-batch candidates are unavailable as premises. Fold environments recheck the induction result as an earlier declaration before use.

The completed pilot exercises U induction and recursion over the second type. It does not claim general induction search over arbitrary inductive signatures. Operations vary within registered generator templates. The v0.11 engine, archived procedures and trust implementation remain intact. [Protocol](V012_RESEARCH_PROTOCOL.md) · [Native source and shard index](runs/v012-scale/factory-summary.json)
