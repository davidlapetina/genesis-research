# Genesis v0.3.1 research validation

## Results

The proof-guided arm produced a nontrivial equality family under both seeds. Lean checked each generalized theorem and re-derived its exact earlier statements as instances. Seed 0 also produced a formally certified repair of a refuted v0.3-style template. Corpus-wide representation cost decreased on seed 0 and increased on seed 731. Neither the guided arm nor the tested curriculum improved ordinary theorem yield under the matched decision budgets. The v0.2 control remains the default.

## Diagnosis

The eight v0.3 failures were repeated observations of just two shapes, `f4(x,y)=z` and `f4(s(x),y)=z` in the canonical variable notation. The anti-unifier used one consistent substitution map across both sides. The failure was that the right-side mismatch introduced a new variable unconstrained by either input. It had dropped the structural relationship needed to determine the output. The independently quantified result slot admits concrete counterexamples before proof search. The logs do not establish eight independent failure mechanisms.

The archived v0.3 learning export had 146 family keys crossing universe boundaries, including 85 that appeared in all four universes. The shared keys occurred in 116 equality action families and nine recursive-definition action families. These counts can overlap by action. Renaming a generated symbol did not change its content identity. The leakage graph therefore measures genuine shared generated structure and repeated proposals. Its conservative edges also include unproved candidates and recorded source families. The shared foundation itself does not create cross-universe edges.

## Generalization and certificates

The guided planner evaluates entire equations from the bounded typed frontier. It proposes a family only with at least two distinct earlier equations linked by coherent substitutions and definitional equality. A result stays provisional until finite filtering, proof search, and a Lean check of the generated proof plus every instance example. The ledger cross-checks each source AST against the earlier verified theorem. The old rule that promoted an isolated anti-unification attempt is outside the correction experiment.

In the seed-0 guided arm, event 19 admitted:

```lean
theorem c1501 (x y : U) : (f4 y x) = (f4 x y) := …
```

Lean checked three instance proofs, reproducing the statements of earlier `t1`, `t2`, and `t5` exactly. Seed 731 checked two. The proof was independently synthesized by induction. It may use previously verified theory, including some family members, and the original results remain available. The formal certificate is the source with explicit `example` declarations, recorded at `runs/v031-campaign-M1SyiFTE/B-0-export/ledger/000000000019.json` and in `B-0-export/Corpus.lean`. A negative test confirms that a true theorem accompanied by a false instance is rejected as a unit.

In arm C, a counterexample to the detached result slot assigned it 1 when the inputs were both 0. The refinement identified the slot, replaced it with a term tied to the same inputs, and obtained 0 at the transported witness. It then survived the full finite filter and Lean checked its proof and all three earlier instances. The refuted source is still a COUNTEREXAMPLE row. An unresolved proof remains UNPROVED. The repair did not add an assumption. Its precise witness and edited term are in `refinements.json`.

A generated declaration, an independently certified generalization, and a proof applying an existing concept have separate ledger categories. The graph additionally records certified instance edges. Its abstraction classification requires evidence of shared structure and audited use across distinct originating results. This benchmark does not establish a general computationally useful abstraction. The positive encoding sample below concerns a specific checked generalization and corpus.

## Compression and utility

The encoding is the complete, consistently emitted Lean source in UTF-8 bytes, including the foundation, declarations, theorem statements, proof terms and instance checks. The baseline includes the original statements and proofs. The re-encoded alternative pays for the newly introduced family and uses its checked applications to re-prove eligible original statements by the same names. A replacement is ineligible when the new family depends on the original proof or when the replacement creates a dependency cycle. The campaign independently kernel-checked the materialized before and after sources.

| Arm | Seed | Before bytes | After bytes | Gain | Earlier proofs replaced |
| --- | ---: | ---: | ---: | ---: | ---: |
| B, C and D | 0 | 6,526 | 6,231 | +295 | 2 |
| B, C and D | 731 | 6,606 | 6,772 | −166 | 1 |

The seed-0 run saved 962 bytes by re-encoding two independently generated proofs in the expanded corpus. After charging for the family and certificates the gain was 295 bytes. Seed 731 re-encoded a proof but lost 166 bytes overall. These are corpus-level representation measurements for this encoding. The two re-encoded proofs are applications to earlier results. The engine did not establish a reduction in later ordinary proof-search effort and no production corpus replaced its proof archive. Neither result is evidence of model learning.

## Controlled campaigns

All arms used the pinned Java/Lean stack, identical starting foundations, and independent local universes. A uses the v0.2-style control. Its behavioral equivalence is covered by the v0.2 regression. Per-seed configuration holds the conjecture cap at 75, successful ordinary theorem target at five per round, and the proof-search cap at 384. Interventions can change search opportunity and execution cost. A common committed-decision prefix provides a budget cut while recorded symbolic work and measured execution cost remain separate.

| Arm | Two completed epochs, seed 0 / 731 | Observation |
| --- | --- | --- |
| A · control | 10 / 10 ordinary theorems | 975 / 1,151 recorded work units |
| B · proof-guided | 10 / 10 ordinary, plus 1 / 1 family | 1,840 / 2,026 work units, including extra coverage checks |
| C · refinement | 10 / 10 ordinary, plus 1 / 1 family | Four counterexamples per seed, with a recorded successful repair in seed 0 |
| D · compression priority | 10 / 10 ordinary, plus 1 / 1 family | Same families and encoding costs as B under this budget |
| E · curriculum | 6 / 6 ordinary | Advanced from L0 to L2. Fewer ordinary theorems across full epochs |
| F · recursive family diversity | 8 / 8 ordinary | Structurally distinct verified recursive definitions and zero canonical overlap with A at the matched prefix |
| G · guided plus diverse recursion | 8 / 8 ordinary, plus 1 / 1 family | Proof guidance transferred to a different recursive family. Encoding gain was +406 / −168 bytes |

For both seeds, B, C and D retained eight ordinary theorems plus one certified family at the matched cutoff, versus ten ordinary theorems in A. The checkable family is additional formal output, while ordinary yield remains lower at equal decision budgets. F retained three and four ordinary theorems there. Combining the successful proof-family mechanism with F's structural diversity produced verified generalized statements in both runs, but their final events fell beyond F's matched decision cutoffs. D's ranking did not improve the tested compression outcome. E did not test a long-run saturation policy and exposes only the initial allocation levels in these two epochs. No default policy was changed.

The A-0 completed searches took about 5.68 and 5.99 seconds in their first and resumed epochs. B-0 took 6.68 and 6.10 seconds. Wall-clock samples overlap with other test workers and cannot establish a speedup. The checked JSON reports preserve time, candidate cost, proof outcomes and deterministic search state. This campaign measures verified coverage and representation cost more reliably than timing differences.

## Verification and reproducibility

`mvn -o package` passed 13 tests. The standalone, universe persistence, v0.2 and v0.3 smoke suites passed. `bash scripts/lean-test.sh && node prototype/reproduce.mjs` still audits both historical definitions and all 40 historical theorems.

The A–F arms and native rechecks were run with `bash scripts/v031-campaign.sh`. A Bash empty-array error stopped the original wrapper after the arms had finished. After fixing the wrapper, `bash scripts/v031-campaign.sh runs/v031-campaign-M1SyiFTE` completed the comparisons, instance certificate checks and dataset validation from those saved outputs. All A–F arms resumed from six committed decisions in epoch two. `bash scripts/v031-combination.sh runs/v031-campaign-M1SyiFTE` ran G on both seeds and rechecked the original and compact outputs.

The main campaign export contains 926 rows from 12 independently created universes. Reaching the same generated families connected them into two leakage groups. There are 177 unique encodings, 749 repeated encodings, 788 repeats under operator coarsening, 62 unique state hashes, and 12 distinct sequences. Of 338 family keys, 320 cross universe boundaries. The training and validation partitions have 725 and 201 rows respectively. The test partition is empty. Schema 2 keeps sampled untried actions labeled UNEXPLORED and retains unchecked, unresolved, refuted and verified outcomes separately.

## v0.4 architecture and evidence gate

Use a small randomly initialized typed-term encoder with a structural position encoding and canonical constant references. Encode the verified context separately with a bounded neighborhood of typed dependency edges. For each offered action, encode its rule, typed arguments and any lemma references, then score it against the state. Apply the executable grammar and scope mask before selection. Record which candidates were offered and explored. Partial frontiers are suitable for conditional ranking supervision, while untried actions remain unlabeled. Add a value head for future verified utility and cost, with a lemma relevance head as an optional ablation.

Train only on Genesis-generated trajectories. Freeze corpus snapshots, seed lists, masks, cost budgets and evaluation suites before comparing the randomly initialized learned policy with symbolic controls. Use the same episode grouping for policy, value and any lemma retrieval targets. Keep the final test group untouched by tuning. Admission and corpus promotion remain independent Lean operations. Evaluate verified generalizations, proof-search cost, and downstream usefulness separately from raw acceptance counts and from improvements obtained by access to a larger corpus.

## Provenance

The executable SHA-256 is `cb304014df8967c0844a60dc10cf495bb2fd5fa16aa05e518c9e27c6c1a0ccca`. The source checksum manifest SHA-256 is `e6eadbbe8667215c5b2642e32245ec3237c273fb3ec6dea105900b5fdd047fdd`. The archived input containing the seed-0 generalized proof and three instance examples is `697935d66be2bc7f385774c20b53b1a5c66d434eebf4d9c18140fe8324750871`. Replaying the first 19 decisions through the admitted family regenerated the same epoch-one semantic ledger as the uninterrupted B-0 run.

## Scope of the acceptance evidence

- The accepted families and their original instances were each kernel-checked. The witnessed refinement and its refuted precursor both survive replay.
- The corpus representation experiment includes proof bodies and new infrastructure. It found a gain in one seed and a loss in the other. The measured reuse within independently established instances is separate from ongoing search-policy improvement.
- Two-seed factor isolation, the combined arm and the prior regression suites completed. The curriculum observation covers early levels and does not establish a steady-state exhaustion or marginal-utility policy.
- Runtime experiments used a fixed unary foundation. The alternative family policy changes how recursive constructor depth is sampled. Generation remains limited to the currently implemented function and concept grammars.
- The partitioner separates observed canonical and lineage families. It does not decide general semantic equivalence, and its resulting effective group count governs the training gate.

## 10,000-decision collection

`bash scripts/v031-collection.sh` completed and validated the bundle in `runs/v031-collection-omoe6d1v/learning/`. Each of ten separate universes committed 1,000 decisions. Collection used the three recursive-depth policies, ten seeds, varying function arities, and different predicate, relation, quantifier and inductive options. The universe exports independently rechecked 259 definitions and 1,061 theorems across the ten separate corpora. Maximum dependency depth was 10. Cumulative recorded candidate verifier wall time was about 1,487 s summed across universes. Some 120-second sessions hit a pause boundary and resumed under the same manifest.

| Quality measure | Observed |
| --- | ---: |
| Committed decision records | 10,000 |
| Verified / counterexample / unresolved / unknown | 1,320 / 20 / 1,342 / 2 |
| Redundancy-filtered / empirically filtered / evaluation-bound | 5,792 / 1,239 / 285 |
| Unique canonical encodings / exact repeated encodings | 2,604 / 7,396 |
| Operator-coarsened repeated encodings | 9,457 |
| Unique mathematical states / action sequences | 1,269 / 10 |
| Family keys / cross-universe family keys | 4,833 / 3,750 |
| Dependency-bearing decisions / untried offered alternatives | 1,298 / 23,924 |
| Effective train / validation / test groups | 1 / 1 / 0 |
| Train / validation / test rows | 4,000 / 6,000 / 0 |

The ten universes formed two components: the four depth-policy-1 universes and the six depth-policy-2/3 universes. In a check on the first four exports, two policy-1 universes shared 1,733 structural keys. The policy-2 and policy-3 universes shared five keys, including one definition verified in both. Unsuccessful or filtered definition proposals supplied the other links. The shared definition and related histories justify retaining the connections. The fixed foundation supplied no automatic linking rule. The observed data do not establish that the components are disjoint under semantic equivalence beyond the recorded structural and proof evidence.

The learning manifest SHA-256 is `12318e022379461bef3c57f88bf960b8212082089d086a041ee315aa6ee6c0cd`. The build-time and separate validation reports matched byte-for-byte. The **raw collection count** was achieved. The effective count of independent groups, repeated encodings, sparse distinct goal families and absent test data leave the evaluation gate unmet. No production model was trained.
