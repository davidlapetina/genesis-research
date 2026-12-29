# Related work

## Automated theory formation

HR combines concept formation, conjecture generation, proof and refutation, and interestingness search. Colton's later study separates theory-formation discovery from the roles of the external proving and algebra tools it invokes. Genesis likewise distinguishes generation, finite evidence, and certification. Genesis generates typed recursive operations in its own local foundation and independently checks Lean proof terms. [Colton, Bundy and Walsh 1999](https://ijcai.org/proceedings/1999/112) · [Colton 2005](https://doi.org/10.1016/j.jsc.2004.12.003)

QuickSpec groups terms using testing during conjecture enumeration. Hipster applies theory exploration to definitions already present in Isabelle/HOL developments to find useful induction lemmas. They are related to Genesis's observation-based enumeration and knowledge reuse. Genesis archives held-out research episodes and verifier decisions within generated contexts. [Johansson and Smallbone 2021](https://doi.org/10.4204/EPTCS.341.1) · [Johansson 2017](https://doi.org/10.1007/978-3-319-66107-0_1)

## Learning, symbolic abstraction, and synthesis

Aygün and colleagues examine synthetic theorem sources and later use intermediate failed-search data in a separate published hindsight study. Wang and Deng train a theorem generator to supply prover training. Peano makes mathematical reasoning accessible through constrained formal actions. AlphaGeometry uses synthetic geometry data to train a neural auxiliary-construction policy alongside a symbolic deduction engine. Genesis uses local typed construction experiments and a frozen symbolic prover to isolate conjecture-policy changes. [Synthetic Theorems](https://arxiv.org/abs/2006.11259) · [Hindsight Experience Replay](https://proceedings.mlr.press/v162/aygun22a.html) · [Wang and Deng](https://proceedings.neurips.cc/paper/2020/hash/d2a27e83d429f0dcae6b937cf440aeb1-Abstract.html) · [Peano](https://doi.org/10.1098/rsta.2022.0044) · [AlphaGeometry](https://doi.org/10.1038/s41586-023-06747-5)

DreamCoder learns reusable program abstractions and a search policy. Ruler uses equality saturation to compactly infer rewrite rules. Genesis stores checked mathematical statements and typed definitions for explicit reuse, with bounded structural fingerprints rather than learned program-library induction or equality-saturation semantics. [DreamCoder](https://doi.org/10.1145/3453483.3454080) · [Ruler](https://doi.org/10.1145/3485496)

## Conjecturing and iterative learning

MINIMO combines type-directed conjecturing and self-play with hindsight relabeling. STP trains conjecturer and solver roles together, and Self-Guided Self-Play adds a learned guide to combat conjecturer collapse. The Genesis experiment freezes symbolic proof search and examines checkpoint changes on matched formal snapshots. LeanConjecturer extracts contexts from Mathlib for LLM conjecture synthesis. Genesis instead uses its own generated contexts under a restricted foundation. [MINIMO](https://arxiv.org/abs/2407.00695) · [STP](https://proceedings.mlr.press/v267/dong25h.html) · [Self-Guided Self-Play](https://arxiv.org/abs/2604.20209) · [LeanConjecturer](https://arxiv.org/abs/2506.22005)

UseFor distinguishes theorem reuse from its effect on future proof success. Genesis evaluates a formally checked lemma through paired withholding and proof-work measurement in fresh development experience. Agrawal and colleagues benchmark small edits to verified statements and downstream prover gains. Their comparison motivated the mutation control introduced during v0.6.5. [UseFor](https://openreview.net/pdf/023eb56eadd5685c15a6489e0fddd540279b8c45.pdf) · [Automated Conjecturing](https://ayush1801.github.io/assets/papers/automated_conjecturing_2026.pdf)

The published conference, journal, workshop, or consulted preprint version is identified in [REFERENCES.bib](REFERENCES.bib). The [provenance matrix](RESEARCH_PROVENANCE.md) tracks influence and chronology.

## Goal-directed lemma invention

v0.7 connects scoped proof obstacles to independently checked auxiliary propositions. LFind motivates generalizing repeated typed structure, CCLemma motivates searching for connectors between reachable terms, and Hipster motivates invoking exploration when proof search is stuck. The v0.7 comparison also records differences from MathlibLemma's external-library objective. [Methods, sections and attribution](V07_RELATED_WORK.md)

## Compositional curriculum in v0.7.1

Keysers et al. distinguish divergence of atomic components from divergence of their compositions (Section 2, ICLR 2020). Genesis tracks carrier, operation, binder and construction components separately from their joint signature. Its categorical audit establishes only the absences and overlaps measured by those descriptors. The experiment does not import their datasets or compute the full distribution-based compositionality benchmark. [Keysers et al.](https://openreview.net/forum?id=SygcCnNKwr)

AlphaGeometry uses synthetic deduction and finds sufficient premises by tracing dependencies backward from a conclusion. Dependency differences identify auxiliary constructions for the complete solution. Genesis constructs explicit equational consequences, computes reverse dependencies to remove the helper and any results using it, and independently tests whether admitting the helper changes a bounded search. This does not minimize an entire proof or synthesize geometry problems. [Trinh et al., Fig. 3 and Methods](https://www.nature.com/articles/s41586-023-06747-5)

DreamCoder learns reusable program components and uses them to synthesize further learning tasks. Genesis explores the same reuse question using independently checked equational declarations, typed proof constructors, and intervention-based costs. It runs no Bayesian program induction or wake–sleep learner in the collection pilot. [Ellis et al.](https://doi.org/10.1098/rsta.2022.0050)

## Constructive theory formation in v0.8

Colton, Bundy and Walsh describe HR's concept generation from earlier concepts, empirical observations, and conjecture checking. Colton's dissertation extends the description into a loop in which proof and model-search outcomes feed future concept selection. Genesis borrows this experimental shape. It proposes typed predicates from generated operations, prioritizes sampled variation and limited composition, and puts every admitted result through pinned Lean. Its panels are bounded observations over generated carriers, and it has no OTTER or MACE integration. [IJCAI paper](https://ijcai.org/proceedings/1999/112) · [Dissertation](https://era.ed.ac.uk/items/907e65a9-0410-4e9f-9923-58e572aec62d)

Peano studies tactics extracted from solutions. DreamCoder’s abstraction phase compresses earlier programs into callable library components. Genesis extracts typed witness search orderings from checked proof traces. A pattern records a term’s head category and local argument positions. Each application runs the same primitive search and emits a full certificate. This prototype does not learn general tactic programs or induce a higher-order Bayesian library. [Peano](https://arxiv.org/abs/2211.15864) · [DreamCoder](https://arxiv.org/html/2006.08381)

MINIMO’s type-directed synthesis guides the use of an explicit, sorted proposition grammar in Genesis. Genesis uses fixed bounded symbolic production and inherited term search in this release. UseFor motivates testing downstream reuse and an improvement relative to a reduced context. Here the outcomes are Lean-checked completion and measured work under paired withholding. [MINIMO](https://arxiv.org/html/2407.00695v2) · [UseFor workshop paper](https://openreview.net/pdf/023eb56eadd5685c15a6489e0fddd540279b8c45.pdf)

## Compositional witness diagnosis in v0.8.1

Osera and Zdancewic separate contextual term enumeration from type-directed example refinement, then search refinement trees using iterative deepening (§§4.2–4.4). Polikarpova, Kuraj and Solar-Lezama decompose refinement specifications to prune partial programs (§§2–3). These mechanisms informed the proposed bottom-up and goal-directed controls. The historical diagnostic kept a narrower question: once the expression is supplied, what logical obligation still needs proof? [Osera and Zdancewic](https://www.cis.upenn.edu/~stevez/papers/OZ15.pdf) · [Polikarpova et al.](https://people.csail.mit.edu/polikarn/pldi16-artifact/pldi16-submitted.pdf)

MINIMO’s type-directed construction (§3) motivates separating a well-typed proposal from a successful proof. AlphaGeometry's synthetic proof traceback and dependency differences motivated the prospective separation of visible expressions, hidden proof ingredients and audited downstream contribution. v0.8.1 used existing Genesis proof traces and explicit scopes. The oracle never trained a model or entered a competitive proposer. [MINIMO](https://arxiv.org/html/2407.00695v2) · [AlphaGeometry](https://doi.org/10.1038/s41586-023-06747-5)

## v0.17 constructive infilling and goal-directed research

AlphaGeometry uses auxiliary constructions to make progress where its symbolic deductor stalls. The v0.17 analogue removes terms from internally produced forward derivations and checks whether a generated term discharges the original obligations. Genesis uses typed recursive observers and an independently audited Lean proof. [Trinh et al.](https://research.google/pubs/solving-olympiad-geometry-without-human-demonstrations/)

Piepenbrock and colleagues combine structural encodings with generated clause instantiations in first-order proving. Genesis preserves positional variable identities and typed term structure in an explicit prefix grammar. The constructor uses its existing transformer and independently closes the resulting obligations. [Piepenbrock et al.](https://doi.org/10.1016/j.jsc.2024.102375)

MINIMO uses hindsight relabeling to turn successful internal deductions into learning examples. ProofEvolve explicitly preserves usable proof fragments across failed searches. Genesis verifies, closes and deduplicates partial deductions before admitting them to a withholding-controlled memory. [Poesia et al.](https://arxiv.org/html/2407.00695v2) · [Ye et al.](https://arxiv.org/abs/2608.26334)

DeepSeek-Prover-V2 uses recursively checked subgoal decomposition as part of its cold-start proof pipeline. Genesis adopts explicit subgoal states and separately checked closure while keeping every model and training example internal. The v0.17 experiments use prior Genesis weights and supervised infilling. [Ren et al.](https://arxiv.org/abs/2504.21801)

## v0.18 Autonomous Mathematician

- Johansson et al. separate exploratory enumeration from proof-oriented invention in Hipster. Genesis compares untargeted candidates against failure-triggered generalization under the same kernel audit. [Hipster](https://arxiv.org/abs/1405.3426)
- Johansson and Smallbone describe QuickSpec's behavioral grouping of enumerated terms. Genesis uses bounded internal observations to propose equality candidates and independently audits each proposed proof or refutation. [Conjectures, Tests and Proofs](https://arxiv.org/abs/2109.03721)
- The Equational Theories Project distinguishes proved implications from certified countermodels. Genesis adopts that evidence distinction in its own finite carriers and definitions. The project's published law set and evidence remain outside the engine. [Equational Theories Project](https://arxiv.org/abs/2512.07087)
- Brendel et al. use valuations to synthesize implication lemmas for difficult proof states. Genesis begins with exact repeated-subterm generalization and local equality premises. It does not import their valuation corpus, tactic or benchmark. [Synthesizing Implication Lemmas](https://web.cs.ucla.edu/~todd/research/pub.php?id=oopsla25b)
- Ye et al. retain checked subproof schemas across problems. Genesis retains exact verified theorem certificates and measures later dependency edges by withholding. It uses no external model or proof benchmark. [ProofEvolve](https://arxiv.org/abs/2608.26334)

## v0.19 Learning from Mathematical Failure

- Bundy et al. use structured differences to guide induction toward reuse of its hypotheses. Genesis inspects residual term structure and attempts explicit congruence and generalization. It does not implement rippling's annotated rewrite calculus. [Rippling](https://doi.org/10.1016/0004-3702(93)90079-Q)
- Walsh uses difference matching on diverging inductive proofs to propose useful lemmas and generalizations. Genesis records blocked scoped obligations and independently checks candidate repairs and their effect. Its bounded branch diagnosis is a heuristic and does not infer a formal divergence theorem. [A Divergence Critic for Inductive Proof](https://arxiv.org/abs/cs/9604101)
- Singher and Itzhaky use deductive synthesis to build lemmas bottom-up. Genesis evaluates an untargeted theory-exploration control alongside proof-state-derived synthesis. Genesis retains finite filtering and does not reproduce TheSy's deductive algorithm. [Theory Exploration Powered by Deductive Synthesis](https://arxiv.org/abs/2009.04826)
- Hipster distinguishes candidate generation from proof-directed lemma invention. Genesis holds its explicit certificate engine fixed between those modes and traces admission and subsequent reuse. [Hipster](https://arxiv.org/abs/1405.3426)
- The Equational Theories Project maintains separately certified implications and refutations. Genesis applies the same evidentiary distinction to failed repairs and finite observations without importing external equations, proof certificates or countermodels. [Equational Theories Project](https://arxiv.org/abs/2512.07087)

## v0.20 Mathematical Learning Factory

- Walsh derives auxiliary lemmas and generalizations from an induction failure. Genesis records a blocked typed proof state produced by an exact knowledge intervention and checks any proposed remedy separately. [A Divergence Critic for Inductive Proof](https://arxiv.org/abs/cs/9604101)
- Singher and Itzhaky derive compositional facts through deductive synthesis. Genesis instead forms typed joins over locally proved equalities and uses Lean plus paired search to measure usefulness. [Theory Exploration Powered by Deductive Synthesis](https://arxiv.org/abs/2009.04826)
- Poesia et al. use hindsight labels to turn proof search into learning experience. Genesis stores reduced and restored states as supervised transition examples, with a data gate before optimizer updates. [Learning Formal Mathematics From Intrinsic Motivation](https://arxiv.org/abs/2407.00695)
- Ye et al. retain checked proof DAG fragments across mathematical problems. Genesis uses audited theorem ancestry to delete a lemma and its transitive descendants, then verifies a separate restoration. [ProofEvolve](https://arxiv.org/abs/2608.26334)

## v0.21 The Mathematical Agent

- MINIMO motivates type-directed proposal generation and alternating conjecture and proof attempts. Genesis uses typed local action generation and a frozen conjecture-versus-skeptic probe, with no reinforcement learning or borrowed examples. [Learning Formal Mathematics From Intrinsic Motivation](https://arxiv.org/abs/2407.00695)
- INT generates problems and proofs jointly and controls what changes across generalization splits. Genesis generates recursive algebra definitions and scoped certificates together, then screens development and reserved programs. The mathematical domain, proof grammar and verification authority are Genesis's own. [INT](https://arxiv.org/abs/2007.02924)
- HOList separates the prover environment, eligible actions, proof search and learned guidance. Genesis uses that separation with explicit Lean proof terms, verified local theorem access and a bounded backtracking controller. [HOList](https://proceedings.mlr.press/v97/bansal19a.html)

## v0.22 learner-driven experience

- Ross, Gordon and Bagnell collect supervision on learner-visited states in DAgger. Genesis rolls out a frozen learner, restores a typed proof checkpoint to try alternatives, and admits productive trajectories after Lean verification. No external expert supplies action labels. [AISTATS 2011](https://proceedings.mlr.press/v15/ross11a.html)
- Anthony, Tian and Barber alternate tree planning with learned generalization in Expert Iteration. Genesis uses one bounded collection and supervised replay round, with ordinary teacher supervision as a matched control. [NeurIPS 2017](https://papers.nips.cc/paper_files/paper/2017/hash/d8e1344e27a5b08cdfd5d027d9b8d6de-Abstract.html)
- Florensa and colleagues generate goals near a policy's competence boundary. Genesis has a typed generator and a bounded competence-conditioned probe, with certified counterexamples stored separately from proof supervision. [ICML 2018](https://proceedings.mlr.press/v80/florensa18a.html)
- Xu and colleagues compare and select complementary solvers in SATzilla. Genesis compares random and learned proposal order with the same symbolic fallback, using a common wall deadline. The proof search uses no fitted SAT-style hardness predictor. [JAIR 2008](https://doi.org/10.1613/JAIR.2490)
- Jiang, Grefenstette and Rocktäschel prioritize levels by learning potential. Genesis instead measures changes in proof completion on independent training-side programs and compares adaptive replay to uniform selection within matched sequence bins. [ICML 2021](https://proceedings.mlr.press/v139/jiang21b.html)

## v0.23 reasoning programs

- AlphaDev uses executable instruction sequences and measures actual runtime and correctness. Genesis adopts execution-based evaluation and accounts for native-proof costs. It uses no reinforcement learning in this campaign. [Nature 2023](https://doi.org/10.1038/s41586-023-06004-9)
- AlphaEvolve uses program mutation and evaluator feedback. Genesis uses typed tree edits, independently verified completion and a diverse archive. Its only neural model is trained locally from verified Genesis programs. [Primary preprint](https://arxiv.org/abs/2506.13131)
- Stitch learns library abstractions from shared program structure. Genesis abstracts audited action tapes to local selectors and learns programs with control flow. It tests transfer and computation in addition to reusable syntax. [POPL 2023](https://doi.org/10.1145/3571234)
- TacMiner extracts reusable tactics using tactic dependency graphs. Genesis starts with observed proof-state transitions, typed proof steps and a much smaller grammar. Addressed strategy ancestry is recorded separately from theorem dependencies. [Primary preprint](https://arxiv.org/abs/2503.24036)
- BliStrTune evolves theorem prover strategies hierarchically. Genesis evolves bounded executable programs in an interactive proof state, with a paired ancestral-library withholding arm. [CPP 2017](https://doi.org/10.1145/3018610.3018619)
- DreamCoder grows a hierarchy of reusable abstractions and uses neural guidance for program exploration. Genesis separates accumulated callable strategies from a single supervised strategy generator and tests both prospectively. [Primary preprint](https://arxiv.org/abs/2006.08381)

## v0.24 mathematical landmarks

- Hoffmann, Porteous and Sebastiá define landmarks and reason about ordering constraints. Genesis treats proposed theorems as candidate intermediates. It tests dependency using native audit and controlled withholding, since membership in one reference proof gives no necessity result across all proofs. [JAIR 2004](https://doi.org/10.1613/JAIR.1492)
- Richter and Westphal use landmarks as a heuristic for cost-sensitive planning in LAMA. Genesis uses typed goal features and explicit accounting of proof work, certificate costs and entire deadlines. It does not import LAMA or reproduce its search schedules. [JAIR 2010](https://doi.org/10.1613/JAIR.2972)
- Levy and colleagues study hierarchies with distinct goals and subgoals. The requested preprint was withdrawn. The related ICLR publication supports the methodological comparison. Genesis retains independently verified intermediate proofs and measures their later use without running reinforcement learning. [Requested preprint](https://arxiv.org/abs/1805.08180) · [ICLR paper](https://blogs.cuit.columbia.edu/p/files/2019/02/Learning-Multi-level-Hierarchies-with-Hindsight.pdf)
- HyperTree Proof Search models an inference as a hyperedge whose proof obligations each need closure. Genesis adopts an AND-OR dependency graph with a symbolic, bounded executor. Temporary rewrite connections propose dependencies and are never theorem admissions. [NeurIPS 2022](https://proceedings.neurips.cc/paper_files/paper/2022/hash/a8901c5e85fb8e1823bbf0f755053672-Abstract-Conference.html)
- DeepSeek-Prover-V2 presents recursive subgoal decomposition paired with learned proof search. Genesis separates proposition, dependency and proof interventions, and gates any learned experiment on independently qualified symbolic evidence. [Primary preprint](https://arxiv.org/abs/2504.21801)

## Genesis 2 concept invention

The concept-first study relates observational refinement to Angluin's query models and Paige and Tarjan's finite partition algorithms. It uses exact symbolic refinement as an empirical control. HR and DreamCoder supply precedents for iterative concept and library formation. AI Feynman and the disentanglement literature motivate explicit reporting of priors and utility beyond compression. The [research positioning](GENESIS2_ARCHITECTURE.md#research-positioning) records the primary sources, distinctions and limits. [Angluin](https://doi.org/10.1016/0890-5401(87)90052-6) · [Paige and Tarjan](https://doi.org/10.1137/0216062) · [AI Feynman](https://doi.org/10.1126/sciadv.aay2631) · [Locatello et al.](https://proceedings.mlr.press/v97/locatello19a.html)
