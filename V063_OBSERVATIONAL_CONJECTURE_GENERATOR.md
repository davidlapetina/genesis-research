# v0.6.3 observational conjecture generator

The Java generator enumerates well-typed terms bottom-up by size. Per-type buckets provide constructor and operation arguments. Structural interning merges exact duplicate terms, with separate quotas per root and size. Terms can reuse, repeat or reorder available arguments. The grammar uses the existing carriers, their verified constructors, and operations admitted by Lean. The observational arms have no target-law templates.

For each fixed typed variable scope, the interpreter evaluates expressions on a generated discovery panel and hashes complete value vectors into output-carrier-specific classes. A class retains up to seven structurally distinct representatives. A round-robin traversal compares a representative to other members, limiting proposals to 48 per scope without enumerating every pair. The challenge panel is sampled from the remaining distinct tuples with a different seed. Every mismatch carries its typed input and both constructor values.

Stage A applies the same panels to all three arms, then excludes bounded definitional conversions and known verified statements. Menus are grouped by statement size within a common binder scope and verified context. Stage B uses the existing 384-unit typed prover, including its lemma retrieval and structural induction. The solver receives the original statement and context. It has no access to the observational trace. Lean independently checks any completed certificate. Bounded evaluation and formal search have separate unresolved statuses.

| Registered bound | Value |
| --- | ---: |
| Expression nodes / depth / operation calls | 7 / 4 / 3 |
| Variable positions / interned expressions per scope | 2 / 540 |
| Terms per root and size / representatives per class | 28 / 7 |
| Discovery inputs / independent challenge inputs | 4 / up to 12 |
| Constructor depth for inputs / values per carrier | 3 / 16 |
| Evaluation recursion / maximum constructor-value nodes | 40 / 96 |
| Retained calls per evaluator cache | 4,096 |
| Generation / evaluation work per scope | 90,000 / 220,000 |
| Offers per size band / frontier generation time | 8 / 2.5 seconds |

The interpreter evaluates Lean-style recursors with the original captured parameters and a changing constructor scrutinee. A regression independently verifies this distinction in Lean and checks the interpreter's budget cutoff. Generated richer recursive branch bodies avoid direct reference to the original scrutinee slot, keeping them compatible with the existing Java proof reducer. The sampled panels cover a finite subset of constructor values and do not certify universal validity. [Typed enumeration](src/main/java/genesis/ObservationalTerms.java) · [Interpreter](src/main/java/genesis/ObservationalEvaluator.java) · [Grouping and filters](src/main/java/genesis/ObservationFrontier.java) · [Cross-checks](src/test/java/genesis/ObservationGeneratorTest.java)
