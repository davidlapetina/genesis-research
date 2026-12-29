# v0.7 architecture

The release adds a bounded research driver around the existing Java typed prover, verified corpus, and native Lean auditor. The pinned foundation, proven production workflow and historical learning result stay intact. The invention process receives typed equations, a verified starting snapshot and events already emitted by the prover.

| Component | Role |
| --- | --- |
| ProofObstacle | Frames direct normalization and each attempted constructor case separately. Includes typed binders, induction hypotheses, rewrites, residuals, effort, strategy labels and references to visible declarations. Proof terms are omitted from this observation. |
| ObstacleLemma | Proposes typed equalities from the two sides of a residual. It abstracts an identical repeated nonvariable subterm into a fresh parameter, checks common operator structure through typed anti-unification, and tests same-sort subterm pairs as connectors. It compacts unused binders and computes duplicate keys. |
| LemmaFeasibility | Registers fresh operation lineages and target surfaces, runs the matched feasibility arms, forks a corpus for each candidate and independently checks the helper and target. A separate evidence replay reconstructs the useful intervention. |
| FrozenLemmaProposals | Checks the v0.6.6 runtime and checkpoint digests, then generates ASTs from the verified context without a goal input. It applies the same screening and adjudication as the symbolic proposal arm. |
| LemmaInterventionAudit | Separates direct generalizations from indirect connectors and runs optional within-family downstream interventions. |
| Observatory invention view | Reads finished ledgers, filters episodes, shows scoped obstacles and paired outcomes, and checks proof-file digests before linking certificates. The Observatory has no output channel to the learner or search. |

The same scoped residual is examined as both a reachability boundary and a source of speculative syntax. A speculative equation is rechecked as its own unconditional theorem. Local hypotheses never become facts in the global corpus. This mechanism draws on LFind's generalization and CCLemma's connector selection, with bounded pairings in place of example-driven program synthesis or equality saturation. The underlying prover is unchanged. [Sources and implementation differences](V07_RELATED_WORK.md)

Withholding computes reverse dependency closure over audited references, omits the hidden lemma and affected declarations, and restores the remainder through Lean. The hidden theorem's old proof is not used to admit it. A fresh acquisition must prove it from the remaining context. The export stores proof-free inputs, labels and provenance in different files. Attempts certify a target only inside the chosen branch. A failed or sampled-refuted candidate is never admitted.

The inherited DJL decoder offers a typed, autoregressive output space and a compact checkpoint, but learned goal conditioning would require an explicit encoding of the target, active case scope and residual on the input side. The current declaration-only encoder cannot represent that distinction without a change. A future eligible comparison could contrast reusing its output grammar and initialization against a random-init goal-conditioned control. It would need to validate per-feature input isolation, binder/operation renaming and both initialization lineages on training-side data. This study did not fit either variant because independent supervision failed its gate.

The discovery and intervention binaries, frozen control checkpoint binding, targets and operation contexts are hash committed. Lean source and receipts are preserved for independent replay. Corpus commits inside branches use the previous admission mechanism. Evidence and model-facing exports are local, with neural training and production gates closed. [Protocol](V07_RESEARCH_PROTOCOL.md) · [Manifest](runs/v070-lemma/evidence.sha256)
