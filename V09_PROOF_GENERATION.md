# v0.9 proof generation

`ProofFirst09` samples well-sorted terms, premises, operation parameters and compositions. Forward equality operations carry both the resulting proposition and its proof program. Transitivity joins on an exact middle term. Congruence constructs an explicit one-hole term. Scope closure introduces quantified variables and hypotheses. Separate families compose conjunction elimination, implication application, instantiation, previously verified theorems and constructive existence. The induction generator constructs base and step obligations for sampled recursive fold definitions, with a conversion and a congruence over the induction hypothesis.

| Level | Generated proof construction |
|---|---|
| 1 | Equality orientation and congruence under one scoped premise |
| 2 | Connected equality steps over separate hypotheses, a conjunction or an instantiated implication |
| 3 | Instantiation of a checked reusable theorem composed with rewriting |
| 4 | A constructed input to a generated fold over an open seed, with scoped equality rewriting |
| 5 | Explicit structural induction and rewriting in one branch, theorem application in a second branch |

The Church encodings for conjunction and existence, the typed terms, the corpus gate and the Lean dependency auditor are reused. The program compiler adds explicit universal instantiation, equality conversion and induction over `U`. The type-directed parser checks obligations and binding, constructs a structured certificate and emits Lean terms without tactics. Only Lean with the existing transitive dependency gate admits a theorem. The exact proposition, program, certificate, Lean input, diagnostics and receipt are retained. The induction rule uses the same pinned `U.rec` already allowed by the dependency auditor.

Applicability constraints include exact local matches, shape, available theorem signatures, scoped term construction, definitional conversion and the allowed constructors. Failed hole matching, noncomposable applications and exhausted programs remain unresolved generation outcomes. Grammar-constrained token sequences can still fail typing after an operand is generated.

The initial Level 4 pilot admitted a simple extraction shortcut from the right-hand side. The corrected sample derives the required behavior of a recursive fold applied to a constructed input, over a variable seed. Its target does not contain a direct witness equality. This task still has a restricted recursor shape and admits specialized structural inversion.

Independently sampled unplanted propositions are generated without a proof construction path and excluded from supervised data. The curriculum families are deliberate biases toward compositional scoped proofs and primitive recursion. The same generator never receives external theorem names, proofs or exercises.

The forward construction follows the methodological precedents documented in the protocol. [Research protocol](V09_RESEARCH_PROTOCOL.md)
