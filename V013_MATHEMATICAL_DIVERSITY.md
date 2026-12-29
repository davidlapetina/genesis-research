# v0.13 mathematical diversity

The factory composes typed proof objects in two internal mathematical worlds. In the mixed sort it builds path segments from scoped equalities and predicate premises, randomizes hypothesis order and transitivity association, and applies congruence before or after composing branches. Conjunction combines two separately established subgoals. Existential derivations construct a scoped intermediate term that closes both sides of the goal. The Fold generator composes recursive terms, theorem instantiations and multiple obligations, and retains witnessed and inductive families.

| Construction family | Roots | Independent lineage seeds | Program shapes after reference erasure |
|---|---:|---:|---:|
| Branching chain | 9,145 | 147 | 4,802 |
| Distributed congruence | 9,229 | 147 | 4,857 |
| Branching conjunction | 27,750 | 147 | 22,072 |
| Interior witness | 29,140 | 147 | 22,561 |
| Branching theorem instances | 21,017 | 49 | 19,603 |
| Recursive instantiation | 3,365 | 49 | 2,122 |
| Fold witness and rewriting | 552 | 48 | 228 |
| Recursor and theorem reuse | 154 | 28 | 146 |

The 2,613,688 counted proof positions omit selected scoping or definitional steps. They still include some forced grammar positions. A program shape erases indexed proof and term references while retaining inference and construction tokens. These counts respond to association, arrangement, and expression structure. The v0.12 inventory counted 17 coarser skeletons, so these columns do not supply a multiplicative diversity claim.

The canonical key normalizes alpha names, premise order, equality orientation and selected shared successor shells. A candidate is rejected when its goal closes by bounded definitional coincidence or direct repetition in the checked cases. Different checked programs for the same statement stay linked to one root. The current generator depends heavily on congruence, local equality paths and shared internal Fold definitions. It does not establish semantic independence of all roots or independent new objects for every lineage.

[Generation and certificate code](src/main/java/genesis/Derive013.java) · [Audit and deduplication](src/main/java/genesis/Factory013.java) · [Aggregated shape evidence](runs/v013-scale/analysis.json)
