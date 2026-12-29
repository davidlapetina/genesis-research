# Research provenance

This matrix records the papers consulted and the scope of their connection to Genesis. For earlier modules, “post-implementation comparison” dates the consultation and makes no priority or influence claim. No external research code, mathematics, model weights, or datasets were incorporated for this release. Bibliographic metadata and verified publication venues are recorded in [REFERENCES.bib](REFERENCES.bib).

| Source | Relationship and timing | Genesis module and decision | Protocol and implementation difference |
| --- | --- | --- | --- |
| colton1999automatic | Post-implementation comparison, v0.6.6 | StructuralGrammar, Interest | HR theory formation gives historical context. Genesis uses typed recursive terms and pinned Lean certification. |
| colton2005automated | Post-implementation comparison, v0.6.6 | ObservationStudy, LeanVerifier | Distinct exploratory and proof tools inform the comparison. Genesis has its own evaluator and Lean audit. |
| johansson2021conjectures | Post-implementation related technique, v0.6.6 | ObservationFrontier | Both explore observational classes. Genesis separately registers fresh contexts and accounts for native proof costs. |
| johansson2017hipster | Post-implementation comparison, v0.6.6 | ScopedCases, Corpus | Hipster explores Isabelle/HOL developments. Genesis generates its own typed contexts and records theorem withholding. |
| aygun2020synthetic | Post-implementation comparison, v0.6.6 | CurriculumCampaign, ConjectureDecoder | Genesis's self-generated experience derives from its own Lean-audited contexts. External benchmark data are outside Genesis. |
| aygun2022hindsight | Post-implementation comparison, v0.6.6 | HindsightProbe | Clause-scoring replay is a related objective. Genesis reconstructs constructor obligations with their exact local scopes. |
| wang2020generate | Post-implementation comparison, v0.6.6 | GenerativeStudy | MetaGen evaluates prover training. Genesis compares conjecture policies with a fixed prover. |
| poesia2023peano | Post-implementation comparison, v0.6.6 | GenerativeGrammar | Both expose typed actions. Genesis uses a bounded equality AST and native Lean certificates. |
| poesia2024minimo | Direct inspiration for hindsight, post-implementation related technique for the initial decoder | HindsightProbe, GenerativeGrammar | The paper was consulted during v0.6.5 after the first decoder and grammar were written and before implementing the scoped hindsight probe. Genesis distinguishes audited constructor cases from the original unresolved goal. |
| trinh2024geometry | Post-implementation comparison, v0.6.6 | TypedProofSearch, ConjectureDecoder | AlphaGeometry guides auxiliary construction. Genesis generates conjectures and freezes the proving policy. |
| ellis2021dreamcoder | Post-implementation related technique, v0.6.6 | StructuralGrammar, Corpus | Library learning contextualizes reuse. Genesis archives verified generated statements and does not infer a wake-sleep program library. |
| nandi2021rewrite | Post-implementation related technique, v0.6.6 | ObservationFrontier, ResearchIdentity | Ruler applies equality saturation. Genesis records empirical classes and structural fingerprints inside a verified context. |
| dong2025stp | Post-implementation comparison, v0.6.6 | GenerativeStudy | STP co-trains conjecturing and proving. Genesis has a matched checkpoint comparison with unchanged symbolic proving. |
| onda2025leanconjecturer | Post-implementation comparison, v0.6.6 | GenerativeGrammar | LeanConjecturer extracts Mathlib context and uses an LLM. Genesis uses local inductive types and its randomly initialized decoder. |
| kasriel2025usefor | Direct methodological inspiration, workshop PDF consulted before v0.6.6 paired probe implementation | ConfirmationExperience | UseFor motivates separating dependency from effect. Genesis verifies two matched symbolic attempts with one lemma withheld and measures effort. |
| agrawal2026conjecturing | Direct methodological inspiration consulted before v0.6.5 mutation baseline | ConjectureMutation | Genesis adapts the experimental idea of a small edit control. No external implementation or downstream prover data enters the project. |
| bailey2026scaling | Post-implementation comparison, v0.6.6 | Confirmation protocol | SGS controls conjecturer collapse with a learned guide. Genesis tests one update and uses a preregistered ceiling gate. |

Infrastructure documentation was consulted separately for the [CFF schema](https://github.com/citation-file-format/citation-file-format/blob/main/schema-guide.md), [DJL PyTorch compatibility](https://djl.ai/engines/pytorch/pytorch-engine/) and upstream package notices. [Third-party inventory](THIRD_PARTY_NOTICES.md)

## v0.7 goal-directed invention

| Source | Relationship | Genesis component and difference |
| --- | --- | --- |
| sivaraman2022lemmas | Direct methodological inspiration | ObstacleLemma shared-subterm parameterization with finite checking. No imported Coq synthesis code. |
| kurashige2024cclemma | Direct methodological inspiration | ObstacleLemma connectors from scoped residuals. Trace pairings replace e-graph saturation. |
| johansson2014hipster | Direct methodological inspiration | LemmaFeasibility invokes exploration and certifies a proof retry. The scorer sees a fixed solver with two independently checked contexts. |
| kasriel2025usefor | Direct methodological inspiration | LemmaFeasibility measures paired work reduction and audited dependency, without a neural proof score. |
| poesia2024minimo | Direct methodological inspiration for proof-state supervision | ProofObstacle separates inferential state from verified labels. No hindsight-based neural fit ran. |
| liu2026mathliblemma | Experimental comparison | Genesis evaluates downstream effect in generated contexts, without Mathlib or external formalized facts. |

The full v0.7 matrix includes AlphaGeometry, DreamCoder and Peano, relevant sections and the chronology of consultation. [v0.7 literature review](V07_RELATED_WORK.md)

## v0.7.1 curriculum mechanisms

| Peer-reviewed source consulted before implementation | Method | Genesis adaptation and difference |
|---|---|---|
| [Keysers et al., Section 2](https://openreview.net/pdf?id=SygcCnNKwr) | Preserve atom coverage while measuring held-out compositions | The Track B protocol records typed components and registers unseen complete combinations. Genesis uses categorical exposure audits and does not implement DBCA or ingest its benchmarks. |
| [Trinh et al., Fig. 3 and traceback methods](https://www.nature.com/articles/s41586-023-06747-5) | Trace proof dependencies to find sufficient premises and extract necessary constructions by dependency differences | `Curriculum071` verifies explicit consequences, removes a helper and its reverse dependency closure, and runs an independently replayed intervention. It does not derive globally minimal premises or import geometry. |
| [Ellis et al., Figure 1 and wake–sleep description](https://doi.org/10.1098/rsta.2022.0050) | Accumulate reusable abstractions and recombine them in newly generated practice tasks | `CurriculumCompositions` recombines native-verified equational helpers. `CurriculumMemory` tests reuse and its cost on an identical stream. Both are original implementations using the existing formal corpus. |

The cited work informed experimental methodology. No published mathematical examples, proofs, code, dataset rows, or learned weights entered discovery.

## v0.8 theory formation

| Source consulted before implementation | Mechanism | Genesis adaptation and limitation |
|---|---|---|
| Colton, Bundy and Walsh (1999), HR concept formation; Colton (2001), theory formation cycle | Construct definitions from earlier concepts, make and check conjectures and feed back results | `TheoryGeneration` constructs typed equality-based predicates and conjunctions from generated operations and prior predicates, using exact sampled behavior for diversity. Its choice function is smaller than HR’s production/search system. |
| Poesia and Goodman (2023), procedural abstraction | Induce reusable tactics from an agent’s prior proofs | `ConstructiveSearch` records scoped witness actions, and `Theory08` activates an abstract order only after two checked uses. The implementation generalizes a decision pattern and does not synthesize arbitrary tactic sequences. |
| Ellis et al. (2021/2023), abstraction sleep phase | Discover compositional abstractions by refactoring successful programs | Genesis abstracts a witness expression’s head class and argument use while dropping concrete operation and constructor IDs. It measures ordering work and causal effects; there is no Bayesian library induction. |
| Poesia et al. (2024), type-directed conjecturing | Synthesize well-formed propositions in a typed grammar | The Java constructive AST and scoped proof rules reuse bounded equational inference and the original Lean verification path. No self-play or learned synthesis ran in the pilot. |
| Kasriel et al. (2025), UseFor §2 | Re-prove future statements with or without previously verified knowledge and credit subsequent use | Fixed and evolving target streams preserve actual admission cost and use replay against a depleted corpus. Scientific endpoints use independent kernel audits and work instead of proof likelihood. |

All implementation code is original to Genesis. The references informed methodology only.

## v0.8.1 witness synthesis

| Source consulted | Provenance and role | Adaptation and difference |
|---|---|---|
| Osera and Zdancewic (2015), §§4.2–4.4 | Methodological inspiration for the planned enumerative arm | Typed term interning and size/depth refinement are planned controls. Genesis's shipped v0.8.1 diagnostic reconstructs the existing menu; it adds no refinement trees. |
| Polikarpova, Kuraj and Solar-Lezama (2016), §§2–3 | Methodological inspiration for separating construction from residual obligations | The diagnostic fixes a concrete term and submits the remaining equation to independent existing proof methods. It performs no refinement-type inference or SMT-driven synthesis. |
| Poesia et al. (2024), §3 type-directed synthesis | Methodological inspiration for recording typed choices separately from proof closure | The diagnostic validates each inserted term in its actual binder scope and logs outcome, depth and work. No self-play or dependent-language decoder was executed. |
| Trinh et al. (2024), Fig. 3 and Methods on traceback and dependency differences | Methodological inspiration for hiding proof ingredients, teacher separation and future reuse audits | The prospective design would seal teacher-derived witness data outside policy inputs and verify knowledge interventions. That stage did not open. |

The diagnostic and its evidence tools are original Genesis work. The research sources contributed methodology only.

## v0.9 proof-first learning

The preregistration identifies the six consulted works, the mechanisms that informed the implementation and the differences in data provenance. Wang and Deng and Trinh et al. directly informed forward derivation sampling. Polu and Sutskever informed goal-conditioned generation. Poesia et al. informed type-directed decoding. Peano and DreamCoder informed the distinction between composable reusable knowledge and what is learned in the weights. The generator, program grammar, compiler, curriculum, feature representation and comparisons are original Genesis implementations. External literature is used as methodology, and the run manifest contains only local code, local dependencies and internally generated mathematical evidence. [Protocol](V09_RESEARCH_PROTOCOL.md)

## v0.9.1 neural-guided search

Lample et al. inform conjunctive proof obligations and alternative continuation search. Polu et al. inform the separation of curriculum, search and any later experience update. Yang et al. inform scoped premise visibility and lineage-based exposure screening. Wang and Deng inform proof-first supervision, and Poesia et al. inform formal feedback and scoped reuse. The prefix inspection layer, field encoder, bounded search, tests, experiment and controls are Genesis implementations. The cited works provided methodological context. Training used only local, native-verified Genesis proofs. [Research protocol](V091_RESEARCH_PROTOCOL.md)

## v0.9.2 expert iteration

Lample et al. and Polu et al. inform replaying verified search trajectories into the learner and comparing search against weight updates with fixed inference. Dong and Ma inform development-side calibration toward the current reasoning frontier. Poesia et al. inform recertifying closed local proof progress from unsuccessful attempts. Kasriel et al. inform distinguishing a proof's mathematical reuse from an effect on model performance. The typed extensions, cohort screening, independent proof cuts and matched Adam updates are Genesis implementations. The campaign reused its own frozen checkpoint and proof environment. [Research protocol](V092_RESEARCH_PROTOCOL.md)

## v0.9.3 search distillation

Lample et al. inform recording verified search paths. Polu et al. inform separating training and search resources. Dong and Ma inform targeting the current model frontier. Poesia et al. inform typed feedback without converting incomplete search into negative mathematical labels. Genesis implemented independent budget replay, proof-qualified acquisition and a same-scope local contrast screen. The pilot closed the training gate. No external weights, proof programs, training data or libraries entered the work. [Research protocol](V093_RESEARCH_PROTOCOL.md)

## v0.9.4 scaled frontier acquisition

The registered campaign reused the v0.9.3 distillation and typed local contrast implementation. HyperTree Proof Search motivates retaining independently verified complete search paths. Statement Curriculum Learning informs using a held-out development panel and equal update budgets. STP motivates refining acquisition allocation using observed training-side frontier yield. MINIMO informs typed feedback and maintaining the unresolved category. Wang and Deng inform scaling internal verified exercise generation and the separate teacher control. The ordinary-first policy, fixed diagnostic subset, separated contrast pools and lineage gates are Genesis implementations. External sources were consulted for methodology only. [Research protocol](V094_RESEARCH_PROTOCOL.md)

## v0.10 constraint-guided proof planning

Bansal et al. (2019) inform the strategy and argument separation in the controlled diagnostics. Lample et al. (2022) inform search over pending proof obligations. Trinh et al. (2024) inform separating symbolic deductions from model-supplied constructions. The Lean Language Reference informs the distinction between unresolved holes, elaboration and kernel verification. The local design uses the existing Genesis grammar, internally certified proofs and explicit Lean terms. Source consultations contribute methodology only. [Registered design](V010_RESEARCH_PROTOCOL.md)

## v0.11 methodology provenance matrix

| Source | Disposition | Genesis implementation and boundary |
|---|---|---|
| DUTA | Adapted | Keep a native-verified theorem library. Measure bounded leave-one-out reprovability with a Beta(1,1) prior and one-way structural specialization. Compare random, generality, reprovability, measured utility and empty knowledge. This does not reproduce DUTA's calculus or external benchmarks. [Paper](https://arxiv.org/html/2606.28747v2) |
| Minimo | Adapted | Distinguish generated exercises from unplanted conjectures. Close and independently check hindsight fragments. This cycle does not jointly train a conjecturer and prover. [Paper](https://arxiv.org/abs/2407.00695) |
| UseFor | Adapted | Rank lemmas by incremental native proof reach and work on separate earlier development probes. Omit external judgments of theorem importance. [Workshop record](https://openreview.net/pdf/023eb56eadd5685c15a6489e0fddd540279b8c45.pdf) |
| Peano | Adapted | Use explicit scoped actions and replayable parameterized proof procedures. No imported exercises or learned procedural proof policy. [Paper](https://arxiv.org/abs/2211.15864) |
| DreamCoder | Adapted | Compare whole-corpus compression including the selected definition and preserve the primitive execution denominator. No imported domains or wake-sleep training data. [Paper](https://arxiv.org/abs/2006.08381) |
| TacMiner | Adapted | Mine repeated connected certificate dependencies with operand and proof inputs. The pilot uses two-rule motifs and does not implement full tactic dependence graph mining. [Paper](https://arxiv.org/abs/2503.24036) |
| ProofEvolve | Adapted | Store independently certified scoped subproofs from failed whole-goal attempts. No model-driven evolutionary recombination or external competition datasets. [Paper](https://arxiv.org/abs/2608.26334) |
| Invariant neural term synthesis | Adapted | Encode typed AST relationships and explicit binding edges in separate pooled message channels. Test an edge-channel ablation. No Herbrand search or claim of full symmetry invariance. [Journal record](https://doi.org/10.1016/j.jsc.2024.102375) |
| Lean equality saturation | Adapted | Use bounded certificate-bearing equality traversal, normalization and congruence over the internal unary signature. Reconstruct proofs through the existing Lean gate. No imported equality-saturation tactics. [POPL paper](https://doi.org/10.1145/3776667) |
| Equational Theories Project | Deferred recognition | Design only a one-way external evaluation interface. The unary foundation and exposure controls do not yet qualify a comparison with general magmas. No project laws, proof data or recognition outputs were imported. [Project paper](https://arxiv.org/abs/2512.07087) |

## v0.12 synthetic pretraining and reinforcement

| Source | Disposition | Genesis implementation and boundary |
|---|---|---|
| AlphaGeometry | Adapted | Parallel proof-first data generation, independent native checking and staged scale measurements. Geometry, weights and proof data stay outside Genesis. [Publication](https://research.google/pubs/solving-olympiad-geometry-without-human-demonstrations/) |
| Minimo | Adapted | Maintain an independent conjecturing stream and competence-adjusted curriculum. Failed rollouts supply no truth label. [Paper](https://arxiv.org/abs/2407.00695) |
| DUTA | Adapted | Reuse a verified theorem inside a conservative context and compare bounded fallback with the lemma withheld. No external benchmarks or library rules feed the experiment. [Paper](https://arxiv.org/abs/2606.28747) |
| STP | Adapted | Separate conjecture generation from proof-backed pretraining and retain rollout evidence before any policy update. The joint self-play loop did not qualify. [Proceedings](https://proceedings.mlr.press/v267/dong25h.html) |
| HTPS | Adapted | Separate generation, proof obligations and verification. Retain fitted policy and proof outcomes independently. No online hypertree or learned value search was trained in this stage. [Paper](https://arxiv.org/abs/2205.11491) |
| Peano and DreamCoder | Preserved methodology | Keep the prior scoped executable procedure artifacts and their expansion checks. The new transformer does not consume external abstractions or claim procedural discovery. [Peano](https://arxiv.org/abs/2211.15864) · [DreamCoder](https://arxiv.org/abs/2006.08381) |

The v0.12 contributions are the typed mixed-sort stack program and audited training worlds, resumable content-addressed factory, scoped causal transformer, and the separately recorded terminal reward gate. [Registered study](V012_RESEARCH_PROTOCOL.md)

## v0.13 mathematical scaling and first policy campaign

| Source | Disposition | Genesis implementation and boundary |
|---|---|---|
| AlphaProof | Adapted | Formal terminal validation, training and evaluation separated, and per-attempt feedback. Genesis uses its own typed benchmark and terminal policy gradient. AlphaProof uses Lean and Mathlib, autoformalized problems and reinforcement learning with search. No formalizations, pretrained parameters or competition problems were imported. [Nature](https://doi.org/10.1038/s41586-025-09833-y) |
| AlphaGeometry | Adapted | Generate deductions before masking them as exercises, vary dependency shape and measure audited throughput. Geometry rules and training material were excluded. [Nature](https://doi.org/10.1038/s41586-023-06747-5) |
| STP | Adapted | Separate proof-backed exercises from unplanted conjectures and retain a training-side adaptive frontier. Joint conjecturer training and external resources were excluded. [ICML](https://proceedings.mlr.press/v267/dong25h.html) |
| Minimo | Adapted | Keep achievable cases while retaining a hard tail. Independently unresolved statements receive no success credit. Hindsight remains a separate experiment. [NeurIPS preprint](https://arxiv.org/abs/2407.00695) |
| DUTA | Adapted | Recheck contextual theorems and compare fallback retrieval with those theorems withheld. The primary learning arms share a fixed library. [Preprint](https://arxiv.org/abs/2606.28747) |
| Reap | Adapted | Share typed state transitions between interactive inference and policy rollout and retain exact action masks. Reap's built-in Lean MCTS, learned value function, prior model and formal benchmark datasets were excluded from Genesis. [Preprint](https://arxiv.org/abs/2611.02678) |

Genesis adds randomized typed derivation trees, independently checked alternative programs, scoped policy-gradient logs, and two conservative-fragment symbolic controls. The experimental model weights descend only from internally generated and checked data. [Protocol](V013_RESEARCH_PROTOCOL.md) · [Policy registration](V013_POLICY_REGISTRATION.md) · [Benchmark registration](V013_BENCHMARK_ADDENDUM.md)

## v0.14 cumulative competence and guided self-play

| Source | Disposition | Genesis mechanism and boundary |
|---|---|---|
| DoReMi | Adapted | Uses development-domain losses to select a historical/new proof-token share. Genesis uses two frozen internal references and a discrete prospective rule. It does not duplicate Group DRO or import language corpora. [NeurIPS](https://proceedings.neurips.cc/paper_files/paper/2023/hash/dcba6be91359358c2355cd920da3fcbd-Abstract-Conference.html) |
| Scaling Self-Play with Self-Guidance | Adapted | Separates conjecture construction, independent solving and an internal difficulty guide. The guide learns from local acquisition traces. No human theorem targets, external foundation model or external reward judgments enter the run. [Bailey et al.](https://arxiv.org/abs/2604.20209) |
| Minimo | Adapted | Detects achievable novelty and stores achievements verified by the native kernel. This bounded prototype labels verified completion within a measured budget. [Poesia et al.](https://arxiv.org/abs/2407.00695) |
| STP | Adapted | Runs two disjoint internal conjecture and proof cycles, alongside a forward deduction stream. The guarded weight update is a separate event. [ICML](https://proceedings.mlr.press/v267/dong25h.html) |
| DUTA | Adapted | Records structural novelty and proof dependencies before studying the downstream effect of theorem reuse. Genesis withholds external mathematical libraries and outside estimates of theorem significance. [Ota et al.](https://arxiv.org/abs/2606.28747) |
| AlphaProof | Adapted | Keeps independent Lean verification as the terminal outcome and separates proof-state search from valuation. No Mathlib material, autoformalized competition problem or pretrained language model enters training. [Nature](https://doi.org/10.1038/s41586-025-09833-y) |

## v0.15 mathematical Multiverse

| Source | Disposition | Genesis implementation and boundary |
|---|---|---|
| POET | Adapted | Keep distinct environments and test transfer as a stepping stone. The bounded study freezes the symbolic grammar and the destination family. Environment co-evolution and learned-agent migration remain open. [POET](https://arxiv.org/abs/1901.01753) |
| DreamCoder | Adapted | Normalize repeated derivation trees and compose an existing lifted path procedure with a new preservation operation. No imported task grammar or wake-sleep optimization enters the experiment. [DreamCoder](https://arxiv.org/abs/2006.08381) |
| Peano | Adapted | Treat repeated valid actions as typed procedural abstractions. Check learned macro invocation costs and expanded primitive work separately. The source proofs are generated inside Genesis. [Peano](https://arxiv.org/abs/2211.15864) |
| MAP-Elites | Adapted | Maintain competing proof-tree shapes by premise arity and association depth, deduplicate equivalent shapes, and retain representative source ancestry. The local archive is much narrower than a full quality-diversity population. [MAP-Elites](https://arxiv.org/abs/1504.04909) |
| Multi-agent mathematical concept discovery | Adapted | Separate conjecture generation, finite counterexample search, proof certification and refinement. No homology targets, curated domain concepts or external agent outputs enter the workflow. [Aggarwal et al.](https://arxiv.org/abs/2603.04528) |
| DUTA | Adapted | Use audited library entries and test utility by paired withholding, including expanded proof work. The initial result concerns compositional procedures rather than cumulative theory discovery. [DUTA](https://arxiv.org/abs/2606.28747) |
| Equational Theories Project | Methodological comparison | Treat finite counterexamples and formal proofs as complementary. Genesis generates its own structures and withholds its target family before discovery. It does not import the Project's identities or proofs. [Equational Theories Project](https://arxiv.org/abs/2512.07087) |

Unlike surface-level proof analogy, Genesis supplies a type-correct predicate interpretation and independently checked witnesses for the laws the procedure requires. Unlike an unrestricted library-learning or empirical theory-formation system, this feasibility study limits interventions to a registered proof-forest grammar and a fixed structural audit.

## v0.16 typed abstraction

| Source | Relationship | Genesis mechanism |
|---|---|---|
| [Xin et al., TacMiner](https://arxiv.org/abs/2503.24036) | Direct methodological adaptation | Mine repeated connected proof dependency graphs after scope normalization. Genesis emits typed proof terms from its own forward derivations and checks every call through the existing Lean auditor. |
| [Wernhard, Generating Theorems by Generating Proof Structures](https://arxiv.org/abs/2602.15511v2) | Direct methodological adaptation | Grow verified proof structures first and extract repeated proof components into addressable reusable procedures. The Genesis rules, proof corpus and calibrated comparisons are internal. No Metamath data, condensed-detachment code or external proof terms enter the experiments. |

## v0.17 constructive objectives

| Primary source | Relationship | Mechanism in this study |
|---|---|---|
| [AlphaGeometry](https://doi.org/10.1038/s41586-023-06747-5) | Adapted | Forward generation, removal of hidden constructions and separate symbolic completion. |
| [Invariant neural architecture for learning term synthesis](https://doi.org/10.1016/j.jsc.2024.102375) | Adapted | Typed grammar, scope-sensitive operands and actual generated term trees. The GNN architecture and first-order benchmark do not enter this study. |
| [MINIMO](https://arxiv.org/html/2407.00695v2) | Adapted | Keep certified achievements from unsuccessful trajectories with scoped provenance and redundancy checks. |
| [ProofEvolve](https://arxiv.org/abs/2608.26334) | Adapted | Freeze verified memory before a separate knowledge-withholding comparison. The method is instantiated in the approved Genesis fragment. |
| [DeepSeek-Prover-V2](https://arxiv.org/abs/2504.21801) | Methodological comparison | Explicit decomposition and independently verified subgoal closure. No external decomposition teacher or reinforcement-learning recipe was incorporated. |

## v0.18 theory formation

| Source | Relation | Genesis implementation |
|---|---|---|
| johansson2014hipster | Methodological adaptation | Separation of untargeted theory exploration from failure-triggered theorem generalization. |
| johansson2021conjectures | Methodological adaptation | Finite behavioral grouping of generated typed terms in `Theory018.harvest`. Observation establishes candidate priority only. |
| etp2025project | Methodological adaptation | Separate native proof and refutation evidence. The external catalog and certificates are excluded. |
| brendel2025implication | Methodological comparison | Scoped fresh-variable strengthening and explicit local conditions. No implementation of implication-invariant inference or use of the paper's training or evaluation material. |
| ye2026proofevolve | Methodological adaptation | Persistent verified declarations across problems with independently audited reuse and prospective withholding. No external weights, proof fragments or datasets. |

## v0.19 repair research

| Source | Relation | Genesis use |
|---|---|---|
| bundy1993rippling | Methodological inspiration | Typed structural difference and induction hypothesis applicability. |
| walsh1996divergence | Methodological adaptation | Critic proposes independently checked repairs from blocked proof states. |
| singher2021deductive | Methodological comparison | Untargeted candidate generation as a baseline for bottom-up theory exploration. |
| johansson2014hipster | Methodological adaptation | Compare exploratory and proof-directed synthesis with the same prover. |
| etp2025project | Methodological comparison | Separate kernel proof, certified refutation, finite sample and unresolved evidence. |

## v0.20 counterfactual learning factory

| Source | Relation | Genesis use |
|---|---|---|
| walsh1996divergence | Methodological continuity | The repair critic examines blocked induction branches and proposes typed lemmas. |
| singher2021deductive | Methodological comparison | Compositions of admitted internal equalities supply candidate proof DAGs. |
| poesia2024minimo | Methodological adaptation | Reduced and restored proof states become a bounded supervised transition format. |
| ye2026proofevolve | Methodological adaptation | Audited proof dependencies define a transitive knowledge intervention and independent restoration checks. |

No publication supplied a Genesis conjecture, proof certificate, weight, training example or evaluation target.

## v0.21 supervised mathematical agent

| Source | Relation | Genesis use |
|---|---|---|
| poesia2024minimo | Methodological adaptation | Dynamic typed actions and a separately registered frozen conjecturer–skeptic diagnostic. |
| wu2021int | Methodological adaptation | Proof-first program generation and independently screened program roles. |
| bansal2019holist | Methodological comparison | Explicit interactive environment, bounded action exploration, and supervised learned guidance. |

No outside theorem corpus, proof objects, mathematical solutions or pretrained parameters entered the training corpus.

## v0.22 experience replay

| Mechanism | Provenance | Scope |
|---|---|---|
| Learner-visited checkpoints | Methodological adaptation of Ross et al. (2011) | Typed branch snapshots and Lean receipts qualify labels |
| Planning followed by supervised replay | Methodological adaptation of Anthony et al. (2017) | Frozen single collection round and matched supervised continuation |
| Competence-conditioned conjectures | Methodological adaptation of Florensa et al. (2018) | Genesis's own typed proposals and independent skeptic |
| Matched portfolios | Methodological adaptation of Xu et al. (2008) | Same fallback cap under random and neural guidance |
| Learning-progress sampling | Methodological adaptation of Jiang et al. (2021) | Training-side complete proof signal and controlled replay |
| Mathematical proofs, definitions and weights | Genesis's own generators, certificates and v0.21 checkpoint | No external learning data, external weights or incorporated research code |

The publication records were consulted for design and preregistration. See [related work](RELATED_WORK.md) for primary sources and [registration](V022_RESEARCH_PROTOCOL.md) for cohort and resource commitments.

## v0.23 strategy evolution

| Mechanism | Methodological influence | Genesis implementation |
|---|---|---|
| Measured runtime and correctness | Mankowitz et al. (2023) | Count expanded actions, terminal checks and total acquisition costs |
| Evolutionary program editing | Novikov et al. (2025) | Bounded mutation, recombination and quality-diversity archive |
| Abstraction from generated programs | Bowers et al. (2023) and Xin et al. (2025) | Abstract verified paths to typed local selectors and inspect proof-state transitions |
| Hierarchical automated theorem-prover strategies | Jakubův and Urban (2017) | Addressed earlier-generation strategies with withholding |
| Compositional library and neural guidance | Ellis et al. (2021) | Separately initialized strategy generator and accumulated executable library |

All mathematical content, proof trajectories, code and weights used by search or training originated in Genesis. No published proof, external pretrained model or external tactic code enters the experiment. Consulted primary records are linked in [related work](RELATED_WORK.md).

## v0.24 long-horizon reasoning

| Mechanism | Methodological influence | Genesis implementation |
|---|---|---|
| Ordered landmarks | Hoffmann et al. (2004), Richter and Westphal (2010) | Test ordered obligations and equality candidates under shared deadlines |
| Certified intermediate achievements | Levy et al. (2018, 2019) | Isolated scoped proofs, no reinforcement learning and no unresolved success labels |
| Proof hyperedges | Lample et al. (2022) | AND dependencies, OR alternatives, cycle rejection and verified memoization |
| Recursive decomposition | Ren et al. (2025) | Retrospective oracle interventions and a prospective symbolic comparison |
| Mathematical data | Genesis-generated v0.23 retrospective proofs and internally generated v0.24 prospective definitions | No literature-derived examples or model weights. Retrospective references remain outside prospective execution and training. |

The five requested primary sources were reviewed for design. See [related work](RELATED_WORK.md) for publication links and the distinction between the withdrawn preprint and the related peer-reviewed paper.

## v0.26 fundamental research audit

The audit draws its implementation findings from the repository at `a356112` and uses already-open Genesis evidence. The following publications inform interpretation or experimental proposals in the [audit](V026_FUNDAMENTAL_RESEARCH_AUDIT.md).

| Source | Relevance to the audit |
|---|---|
| [Lake and Baroni (2018)](https://proceedings.mlr.press/v80/lake18a.html) | Motivates separate checks of familiar compositions and systematic transfer. |
| [Schaul et al. (2015)](https://proceedings.mlr.press/v37/schaul15.html) | Informs the proposal to measure whether a particular acquisition helps with a named goal. |
| [Agarwal et al. (2021)](https://proceedings.neurips.cc/paper/2021/hash/f514cec81cb148559cf475e7426eed5e-Abstract.html) | Informs reporting uncertainty with few independent units. |
| [Wang et al. (2019), POET](https://arxiv.org/abs/1901.01753) | Provides a methodological analogue for separating environment generation and transfer. |
| [AlphaProof primary report](https://doi.org/10.1038/s41586-025-09833-y) | Provides an existence comparison under different training exposure and compute. |

These are retrospective methodological comparisons. The audit imported no code, training data or model weights and ran no training or prospective experiments.

## Genesis 2 concept-first feasibility study

This branch inherits only the pinned trust path, declaration emission and immutable receipt storage for the new runtime. The finite generator, experimentation API, counterexample refinement, representation compiler and withholding comparisons are new repository code. No Genesis 1 mathematical checkpoint, theorem corpus, outcome reserve, or learned policy is used as input.

| Sources consulted | Role in the study |
|---|---|
| Colton, automated theory formation, and Aggarwal et al., multi-agent concept discovery | Prior concept-driven cycles and a contrast with scoring named recognition tasks. |
| Angluin, queries and counterexamples, and Paige and Tarjan, partition refinement | Methodological precedent and exact finite symbolic control. No algorithm reproduction or external code. |
| DreamCoder and Minimo | Compositional library learning and axioms-only feedback loops. Compared at the level of research strategy. |
| AI Feynman and Locatello et al. | Declare generator and interpretation priors, and test downstream utility independently of recovery or compression. |

The primary records, distinctions and links are in the [Genesis 2 architecture](GENESIS2_ARCHITECTURE.md) and [bibliography](REFERENCES.bib). The only discovery data were the newly generated finite algebra tables and experiments performed on them.

## Genesis 2 experimental choice

Settles's distinction between active and passive sampling informs the fixed pool and disagreement-prioritized comparison. Bryant's ordered decision diagrams inform the strong symbolic equivalence control. The system independently generates all formula objects, typed proposals, assignments and certificates. Decision diagrams may reject or prioritize candidates. They never admit theorems. The direct evaluator, decision diagrams and compiler are local code with no imported mathematical examples or pretrained components. [Settles technical report](https://research.cs.wisc.edu/techreports/2009/TR1648.pdf) · [Bryant primary publication](https://doi.org/10.1109/TC.1986.1676819) · [Frozen protocol](GENESIS2_EXPERIMENTATION_PROTOCOL.md)

## Final Genesis 2 certification and reassessment

The retrospective compiler independently constructs proofs for five already-open Boolean pairs. It imports no solver certificates or new targets. The decision-diagram method retains Bryant's established symbolic setting. The compositional method uses explicit signed gate propagation and independently checked finite recursor rules. The strategic alternatives draw on Lakatos-style argumentation, iterated transmission, POET and Gödel machines as conceptual precedents. Those sources did not alter a measured hypothesis or enter a discovery run. [Certification report](GENESIS2_FINAL_CERTIFICATION_FORENSICS.md) · [Strategic reassessment](GENESIS_STRATEGIC_REASSESSMENT.md)

## Publication preparation

The publication-prep branch preserves the original study revisions and adds documentation, the owner-selected MIT license and two exact already-open Lean submissions with their original hashes. The publication review independently checks source regressions, proof replay and available archive integrity at different levels. No recovered or regenerated work is labeled as an original artifact. [Reproducibility](REPRODUCIBILITY.md) · [Publication checklist](PUBLICATION_READINESS.md) · [Public example input hashes](examples/verified/manifest.json)
