# v0.7.1 compositional generation

The composition layer builds a new target and its checked derivation from available typed constructors, verified operations and already verified facts. It has six registered construction lanes.

| Lane | Generated target and certificate |
|---|---|
| Constructor context | Transport an equality under a generated constructor with congruence. |
| Operation context | Transport it through one typed argument of a verified operation. |
| Parameterized context | Introduce a fresh argument of the required carrier and build congruence in the enlarged scope. |
| One-sided unfold | Join the transported equality with a checked definitional conversion on one side. |
| Nested context | Compose typed contexts around the helper and record outer and inner context atoms. |
| Two-lemma chain | Match a typed middle term, orient the second lemma as needed, and assemble transitivity using both declarations. |

The seed helper can itself require constructor induction. Multi-stage reasoning appears as nested congruences or multiple helper leaves. A generated target equal to the helper, an immediately reducible identity, or a direct typed instance is excluded by construction. The number of helper leaves is logged separately from nesting depth. It measures width of the planted derivation. A nontrivial temporal dependency chain requires independent later use and is assessed in the memory study.

Each descriptor stores carrier roles, operation-body ancestry, recursion/arity labels, target skeleton, helper proof strategy, construction mechanism, compound form, expression context depth and dependency width. Categorical atoms and compounds follow the methodological distinction in Keysers et al., Section 2. A held-out recipe produces a prospective reservation only; qualifications require observed component overlap and audited target/helper compositions. [Keysers et al.](https://openreview.net/pdf?id=SygcCnNKwr)
