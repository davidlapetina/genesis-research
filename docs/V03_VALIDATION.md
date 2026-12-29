# Genesis v0.3 validation

## Results

Genesis generated and independently checked unary, binary and ternary function templates, a unary predicate, a binary relation, a predicate with an internal universal binder, conditional propositions, and an inductive type. It used an epoch-one function explicitly in an epoch-two Lean proof. The unary foundation remained fixed.

Autonomous equation anti-unification and corpus compression did not succeed in this experiment. All eight anti-unified proposals from the two full runs had concrete counterexamples. Two accepted folds shortened individual statements, but paying for the chosen abstraction increased total measured expression length. The four source universes formed one trajectory component under the conservative leakage check, leaving the validation and test partitions empty. The infrastructure is ready for dataset prototyping. The current evidence cannot support a first-model training evaluation.

## Reproduction and integrity

| Command | Observed result |
| --- | --- |
| `mvn -o package` | All 12 JUnit tests passed. New tests checked consistent anti-unification, native admission of a generated recursive inductive, and rejection of an inductive with a foreign field type. |
| `bash scripts/smoke.sh` | Reproduced 370 decisions, two definitions and 40 audited equality theorems under continuous and resumed standalone execution. |
| `bash scripts/universe-smoke.sh` | Persistence, corpus isolation, timeout and corruption handling, and cross-session theorem reuse passed. |
| `bash scripts/lean-test.sh && node prototype/reproduce.mjs` | Native negative fixtures and the historical audit passed. The reference corpus still has two definitions and 40 theorems. |
| `bash scripts/v02-smoke.sh` | Matched v0.2 comparisons, batch and serial restoration, dataset validation, and Lean recheck passed. |
| `bash scripts/v03-smoke.sh` | Thirteen independent arms completed two epochs. Each resumed its second epoch after five decisions. The two full exports rechecked through Lean. Learning dataset validation and deliberate partition corruption rejection passed. |
| `bash scripts/v03-policy-study.sh runs/v03-v4r9Vbqg` | Four additional single-factor policy arms completed and exported reproducible comparison reports. |

The full v0.3 run was archived in `runs/v03-v4r9Vbqg/`. Its seed-0 concept-phase replay stopped after 19 decisions, including the first accepted function, and resumed to the same epoch-one semantic ledger as the primary run. The regression outputs are in `runs/smoke-7qOz835p/`, `runs/universe-smoke-zN2HaNry/`, `runs/reference-kk4lY2/`, and `runs/v02-HpjrGJZK/`.

The source checksum manifest is `36f3df0052e25c387f2aceffe8c3e2a6d29fa7d91e0f8673d93c249786c7cbcd`. The archived Java JAR SHA-256 is `15cc60c826adc295d515758e8b3a57765eb7395b4f394553841e379e66f972ea`. Each universe binds its configuration to the exact Java and Lean fingerprints. The seed-0 full snapshot is `854b5042cb180b66a6b3dbeb5e0b40ef4d013e7bed6b0d1874d9004fc27b7f0c`. Both app audit files preserve the original axiom-free trust policy. The inductive audit allows only a checked single new type and its kernel-reported constructors, and still checks their dependencies.

## Abstraction and reuse

In the seed-0 full universe, epoch one proposed `c1001 (x : U) : U := f4 (U.s U.z) x` from the generated corpus. Epoch two admitted `c2002` at event 78:

```lean
theorem c2002 (x : U) : c1001 (f4 U.z x) = c1001 x :=
  congrArg (fun (v : U) => c1001 v) (t1 x)
```

Lean's audit reports `Genesis.c1001`, `Genesis.f4` and `Genesis.t1`, with empty axiom and forbidden-dependency lists. The exact checked input hash is `6026cfd49359812ecfc9e27e39d8e9d0fbc0c1f87ec0ad45861e0814acc351fb`. The proof uses the abstraction inside the proof term. Epoch one also generated the ternary composition `c1003 (x y uZ : U) := f4 x (f4 y uZ)` and the quantified predicate `c1006 (x : U) := ∀ y : U, f4 (U.s x) y = f4 x (U.s y)`. The source and dependencies are in `full-export/Corpus.lean` and `abstraction-reuse.json`.

Each full run had ten audited uses of generated concepts. These uses arise from the explicit folding, lifting, witnessing and conditional proof strategies. The ordinary v0.2 proof search still uses its existing equality grammar. The generated inductive passed Lean as a declaration, while no theorem over that type was produced. Arity-three functions are first-order templates and compositions over the original type, while recursive function generation remains binary.

Both seeds measured the same net compression result. The best replacement of one distinct existing theorem reduced its expression size from six nodes to four. The shared abstraction cost six nodes, so the total grew by four nodes. Referencing the existing 16-node proof took one proof node in each folded theorem. Because the folded results still rely on that proof, this is local proof sharing and supplies no independent evidence of shorter standalone proofs or lower future search cost.

## Comparisons

The v0.2 control uses the existing equality engine with the concept options off. Each paired run uses the same seed, 35 conjecture slots per round, five ordinary admissions per round, the same time ceilings and a 384-step cap per proof search. Each comparison uses the common decision prefix. Two completed epochs are also reported below, where concept-enabled runs commit extra decisions.

| Seed | Control through matched prefix | Full through matched prefix | Shared admitted declarations |
| --- | --- | --- | ---: |
| 0, 66 decisions | 2 recursive definitions, 9 ordinary equality theorems | 2 recursive definitions, 8 ordinary equality theorems, 7 concept declarations | 10 |
| 731, 81 decisions | 2 recursive definitions, 10 ordinary equality theorems | 2 recursive definitions, 7 ordinary equality theorems, 7 concept declarations | 9 |

The additional concepts displaced ordinary exploration within equal committed-decision budgets. Across two complete epochs the ordinary search produced the same 9 and 10 theorems for the respective controls and full runs. The full runs additionally produced ten derived concept theorems each. This distinction matters because folded or transported theorems inherit an existing proof. The full universes at 87 common decisions had 17 shared admitted declarations and a canonical Jaccard similarity of 0.607. This indicates some convergence and some trajectory divergence. It measures the canonical forms recorded by the engine.

| Two completed epochs | Definitions, including concept declarations | Theorems, including derived concept results | Proof success | Max dependency depth | Mean logged action ms per admission | Decisions |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Seed 0 control | 2 | 9 | 9/53 | 3 | 643 | 66 |
| Seed 0 full | 9 | 19 | 19/67 | 3 | 628 | 87 |
| Seed 731 control | 2 | 10 | 10/68 | 3 | 662 | 81 |
| Seed 731 full | 10 | 20 | 20/82 | 3 | 626 | 103 |

These wall times overlap with other test workers and are point observations. The higher aggregate success fractions include template-derived proof actions and do not establish improved ordinary proof search. The full runs had 19 and 20 theorem-shape IDs and two ordinary concept combinations in each run. Derived representation shapes inflate the first of those measures.

### Single-feature results

| Seed-0 extension | Additional verified results across two epochs | Audited concept uses |
| --- | --- | ---: |
| Unary templates | 1 function, 1 fold, 1 lift | 2 |
| Binary templates | 1 function, 1 fold, 1 lift | 2 |
| Ternary templates | 1 function, 1 lift | 1 |
| Predicate | 1 predicate, 1 proof of an instance | 1 |
| Relation | 1 relation, 1 proof of an instance | 1 |
| Internal universal quantifier | 1 quantified view, 1 proof | 1 |
| Conditional, with relation enabled in both arms | 1 conditional theorem beyond the relation arm | 2 total |
| Inductive type | 1 type | 0 |
| Equation anti-unification | 0 accepted out of 4 proposals, all refuted | 0 |

The conditional acceptance landed beyond the common 68-decision prefix. The per-feature comparison files distinguish this from a matched improvement. The growth run retained the same ordinary theorems for these single-feature arms.

The follow-up policy study changed one input at a time. Reducing the expression-complexity ceiling or returning to the smaller recursive base/step grammar left all 28 admissions unchanged in their 87-decision comparisons. With an 82-decision prefix, the simpler normalization strategy incurred 512 symbolic steps versus 1,257 for the portfolio and produced ten ordinary theorems versus nine. Narrowing the concept history window from 16 to four changed the generated concept templates and relations, with 19 shared admissions and Jaccard similarity 0.528 at 84 decisions. These measurements favor retaining the simple v0.2 control and provide no evidence for adopting a new default score or search policy.

## Dataset and v0.4 recommendation

The learning export has 337 decision rows from four separate universes. There are 87 distinct canonical encodings, 250 repeated encodings, 81 verification successes, eight counterexamples, 170 redundancy-filtered rows, 44 empirically filtered rows and 34 unresolved proofs. Equality search accounts for 242 rows. Outcomes and reuse rewards are supervision labels. Input features consist of the state reference, typed goal representation, and offered alternatives. Runtime proof outcomes and later graph edges should remain excluded from a policy's input.

The format includes `states.jsonl` for the persistent state and dependency graph, partition JSONL files for decision trajectories, and `learning.json` for source hashes, partition hashes and quality counts. Canonical encoding replaces local function names with verified definition identities. Structural family links include original statements behind the generated views, so their derived proofs cannot be placed in a different split. All four universes joined one component. The partition counts are 337 training rows, zero validation rows and zero test rows. Corrupting a partition caused validation to fail closed. The learning manifest SHA-256 is `fbd788cfd695ed58d7ab159baad89e53d4b5cfced978793a075aa6b1132ff02f`.

For v0.4, start with a small randomly initialized typed-term encoder with a masked policy head over engine-generated candidate actions and a separate value head for future verified progress. Add the dependency graph as a bounded message-passing input in an ablation. Train first on self-generated action rankings and verified/failed outcomes, then evaluate fixed-compute policy guidance against the simpler symbolic engine. Weight repeated or derived variants by family. Keep the kernel and audit independent. An independent frozen test corpus needs held-out trajectory components with enough successful and failed actions to measure search effects. The measured overlap and zero held-out rows make the current corpus unsuitable for that first comparison. No neural model was trained.
