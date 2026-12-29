# v0.10 architectural bottleneck analysis

The first diagnostic gate passed. Supplying operands rescued 23 of the 25 development goals the frozen prover missed. Supplying the full inference and premise sequence rescued ten. The difference was largest for rewrite and existential construction, where strategy alone closed zero.

| Development stratum | Goals | A teacher strategy | B teacher operands | D frozen guided | Direct symbolic |
|---|---:|---:|---:|---:|---:|
| Multi-variable chains | 6 | 4 | 5 | 0 | 3 |
| Theorem instantiation and rewriting | 6 | 0 | 5 | 0 | 0 |
| Scoped congruence | 6 | 6 | 6 | 3 | 5 |
| Induction with conversion and theorem reuse | 6 | 5 | 6 | 2 | 0 |
| Substantive existential construction | 6 | 0 | 6 | 0 | 0 |
| Total | 30 | 15 | 28 | 5 | 8 |

A exposes proof constructors and premise selections but no expression tokens. B exposes complete operands only when the model reaches the matching operation, premise, focused goal, scope and pending obligations. The intervention also keys on previous operands of the current rule. A and B have different privileged information. A proof in B shows that the model can find a compatible strategy with help on expressions. It does not show that the model selected the exact teacher strategy or could discover the operand without help.

The archived acquisition searches had the same ordinary-budget proof counts in the four applicable strata as the reproduced D run. The reproduced run recorded 4,663 invalid frontier continuations. All were detected while completing expression operands. Conversion accounted for 2,688, congruence for 1,187, incompatible instantiation for 386, and degenerate transitivity for 402. Incomplete paths and resource cutoffs remain unresolved. The direct prover closed several chain and scoped targets, so those failures expose different search capabilities rather than universally unsupported reasoning.

At exact verified teacher prefixes, 158 of 510 informative expression choices ranked a different legal token first. The model's accumulated search failures far exceeded that disagreement rate. Representation also loses distinctions. The replay produced 606 distinct encoded feature vectors, 33 shared by distinct logged states and five with different teacher labels. Identical encoded features with different valid alternatives are a diagnostic, not proof of an irreducible model error. This experiment did not replace the encoder, so it cannot estimate its causal contribution independently of search.

The evidence points first to expensive or misranked expression construction as the actionable bottleneck, especially for theorems with instantiated intermediate expressions and for constructed witnesses. The contrast with D also leaves a role for search and strategy. It warrants a bounded constraint feasibility pilot. [Protocol](V010_RESEARCH_PROTOCOL.md) · [Authenticated machine-readable analysis](runs/v010-planning/analysis.json)
