# v0.15 trusted Multiverse architecture

The experiments share the original Genesis U foundation, Lean 4.19.0 and StructuralAuditV2. Each generated finite carrier is a single explicit inductive admitted by the same auditor. There is no extension of the global axiom list. Recursive definitions and explicit recursors are kernel-checked. All proof assumptions are local theorem parameters.

| Family | Mathematical structure | Transport interface |
|---|---|---|
| A recursive structures | Generated recursive observations on the original inductive U | Relate objects by equality of recursive observations |
| B binary-operation algebras | Independently generated three-element carriers and binary tables, with a distinguished input slice | Relate objects by equality on the fixed operation slice |
| C relational-function structures | Independently generated three-element relation tables with edges absent as well as present, and generated monotone endomaps | Compose an explicit relation and use a separately checked preservation witness |

The lifted procedure is polymorphic over a carrier, a binary predicate and a supplied composition proof. Its second generation takes an endomap and a proof that the map preserves that predicate. Object variables are interpreted positionally over the destination carrier and each operation is type-checked. The transfer claims a valid interpretation of this interface. It supplies no asserted isomorphism between entire universes.

The observational overlay represents separately generated definitions, original proof forests, activated procedures, source ancestry, skeptical certificates and target proof dependencies. C is constructed after committing both source procedures and remains absent from learner inputs.

[Implementation](src/main/java/genesis/Multiverse015.java) · [Observatory](runs/v015-multiverse/observatory.html) · [Execution registration](V015_TRANSFER_EXECUTION.md)
