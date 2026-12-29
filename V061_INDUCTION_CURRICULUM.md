# v0.6.1 induction curriculum feasibility

Two dedicated Java-generated contexts used seeds 610901 and 610932. The recipes built recursive carriers with several constructor forms, multiple folds over each carrier, a cross-carrier fold, and a binary recursive operation. Independently checked early theorems supplied optional later lemmas. The task generator used the existing property grammar, then formed nested and cross-carrier congruence contexts, tasks with explicit premises, and parameterized lifts of verified equations. In the follow-up, each unused operation argument in a parameterized lift became a fresh variable of the required carrier.

| Exercise family | Lean-verified sealed references | Independently solved through the action environment |
| --- | ---: | ---: |
| Recursive | 2 | 2 |
| Nested | 4 | 4 |
| Cross-carrier | 4 | 4 |
| Parameterized | 4 | 4 |
| Conditional | 2 | 2 |
| Lemma lift | 4 | 4 |
| Total | 20 | 20 |

The follow-up attempted 38 candidates. Eighteen reference proofs used the old symbolic normalization pathway and two used its structural induction pathway. Selection favored small solvable generated tasks, including direct lifts. The pilot demonstrates representability, reference sealing and independent solving. It leaves deep generalization, dependent premises in induction motives, and statistical task diversity unqualified. The other 18 candidates remained bounded unresolved. The curriculum stayed outside training, held-out evaluation and the discovery corpus.

The initial generator rejected an ill-typed derived cross-carrier operation in Java. The retained follow-up used a cross fold whose constructor branches choose among typed payloads, recursive results and a nullary constructor. Lean checked the generated contexts before exercise proofs. The reference certificate batch was written and sealed before independent best-first search consumed the bare task statements. [Curriculum protocol](profiles/v061-curriculum.json) · [Seals, proofs and independent outcomes](runs/v061-induction/final/curriculum-parameterized)
