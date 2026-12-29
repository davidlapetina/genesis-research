# v0.18 mathematical territories and dual discovery

| Territory | Definitions available at the start | Implemented reasoning |
|---|---|---|
| Arithmetic | The original carrier U, primitive recursive addition and multiplication | Computation, explicit congruence, induction with optionally generalized parameters, acquired-theorem withholding |
| Lists | A new `Seq` carrier with U elements, concatenation, reversal, successor mapping and summing fold | Structural induction over lists, mixed list and arithmetic expressions, cross-conjecture rewrites |
| Trees | A new binary `Tree` carrier, mirror, flatten and summing fold | Two recursive hypotheses and terms relating trees, lists and arithmetic |
| Algebra | A finite carrier and binary operations. A separate supplemental environment quantifies over all two-element operation tables | Local equality implications, exhaustive proof and checked finite countermodels |
| Relations | A two-element relation encoded with a characteristic operation and three-place path composition | Finite quantified implications and audited witness counterexamples |
| Constructive logic | U and a conservative existential proposition with explicit witness and proof fields | Quantified first-order equations, equality premises and typed witness construction from the local grammar |

Only definitional computation equations with `rfl` and the registered declarations are supplied at the start. The auditor also checks these computation equations. No domain theorem library was loaded. The original foundation and auditor fingerprints are unchanged. The supplementary table certificate covers arbitrary binary operations on the declared two-element carrier.

The prover emits explicit equality and recursor certificates. When it cannot construct a certificate, the directed path synthesizes whole equality propositions, including fresh-variable generalizations of repeated subterms and candidates that connect operators in the failed goal. Each helper receives an independent proof attempt without the target in its context. Independently admitted declarations are available across later challenges of the same trajectory, and their references are visible in Lean's transitive dependency report.

The skeptic samples typed assignments independently and concurrently. For supported equalities and implications, it uses an actual assignment satisfying the premises, a contrasting constructor observation and `Eq.ndrec` to produce the exact negation. An unsuccessful finite search supplies no label about truth. The present skeptic does not certify existential failures. Verdicts and diagnostics preserve proof, refutation and unresolved status.

The Theory Laboratory keeps external and endogenous project namespaces separate. It parses a fixed subset of Lean proposition syntax into the typed AST and re-emits a certificate request. It accepts explicit binders, fully applied operations, equality, equality premises under implication, and one existential over U in the logic territory. The Lean source of a verified proof or refutation is available for inspection. Endogenous projects start from an immutable, authenticated knowledge snapshot and advance a territory ledger using admitted facts only. External goals and their intermediate results stay in their own project.

[Prospective registration](V018_RESEARCH_PROTOCOL.md) · [Engineering and diagnostic registrations](V018_ENGINEERING_ADDENDUM.md) · [Theory Laboratory](http://127.0.0.1:8098/)
