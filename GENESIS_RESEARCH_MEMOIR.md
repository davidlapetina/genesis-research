# Genesis
## A research memoir on certified mathematical discovery and the limits of cumulative learning

**Research record.** Genesis 1 ended at v0.28 (`ca8f6fb`). Genesis 2 ended at `6fc018a`. This memoir synthesizes those frozen results. It introduces no new evaluation or claim of scientific qualification.

## 1. Abstract

Genesis investigated whether a computational agent could start with a small mathematical foundation, discover useful mathematics from internally generated experience, and use its acquisitions to improve subsequent reasoning. Genesis 1 combined verified symbolic discovery with learned proof policies, cumulative libraries, and reusable procedures. Genesis 2 tested certified representation changes and the value of choosing mathematical experiments. The project demonstrated reproducible components of formal discovery and bounded learned and procedural advantages. It did not establish reproducible autonomous cumulative reasoning improvement. Exact controls explained the most persuasive representation gains, and experiment-selection signals did not identify an advantage over strong symbolic alternatives. Retrospective forensics certified five previously censored Boolean equivalences with explicit symbolic proofs. The engineering correction narrowed the outstanding explanation without providing evidence of a learning loop. The project was suspended. Included proof inputs support independent replay, while several historical campaign results remain documented without sufficient archived inputs for exact reproduction.

## 2. Motivation

An agent that repeatedly solves independent problems may become a better prover without becoming a better mathematical investigator. A theory-building system would also choose promising questions, retain discoveries in a form that transfers, and exploit those acquisitions to open further investigations. Genesis used Lean to keep the distinction between candidate, conjecture, and certified statement operational. The scientific challenge was to make the value of a discovery identifiable among concurrent changes in knowledge, proof rules, compute and model weights.

The original charter began from a constructive inductive universe. Human mathematics could enter as a methodological reference or an isolated evaluation label. Discovery was restricted to the declared foundation and generated material. This made a positive result easier to attribute to the procedure under study, while imposing substantial inductive biases through the permitted operations, forms of proof, data generators, and control policies. [Research charter](RESEARCH_CHARTER.md) · [Original mandate](GENESIS_MASTER_PROMPT.md) · [Continuity addendum](GENESIS_CONTINUOUS_LEARNING_ADDENDUM.md)

## 3. Scientific hypothesis and estimands

The strong hypothesis was a feedback mechanism. An acquisition would improve verified reasoning on independent problems and make a **later useful acquisition** possible or less expensive. A formal proof scores correctness. A knowledge-withholding experiment asks whether access to an existing object changes later reach. A weights-only comparison asks whether training improved a policy at identical knowledge and resource allowances. An autonomous loop requires evidence connecting both generations of acquisition. These outcomes can differ.

Experiments consequently distinguished applicability from proof closure, coverage from efficiency, procedural transfer from a new theorem, and direct symbolic completion from learned generation. The strongest comparison relevant to an amplification claim is a budget-matched alternative that has the same mathematical information and can exploit it with the best available conventional method. A weaker control can still support a scoped result if its identity is preserved.

## 4. Related literature

Colton's HR exemplifies concept formation with conjectures, counterexamples and proofs. Hipster combines symbolic exploration with proof-assistant integration. Wang and Deng motivate proof-first data, while Polu and Sutskever and Lample et al. provide precedents for learned proof generation and multi-goal search. Minimo studies intrinsic conjecturing and proving. DreamCoder supplies a comparison for learned libraries that extend a language. Genesis adapts such mechanisms in a bounded axioms-based setting and separately asks whether the resulting assets have downstream leverage. [HR](https://era.ed.ac.uk/items/907e65a9-0410-4e9f-9923-58e572aec62d) · [Proof-first learning](https://arxiv.org/abs/2002.07019) · [Generative proving](https://arxiv.org/abs/2009.03393) · [HyperTree proof search](https://arxiv.org/abs/2205.11491) · [Minimo](https://arxiv.org/abs/2407.00695) · [DreamCoder](https://doi.org/10.1145/3453483.3454080)

Genesis 2's observational refinement belongs near Angluin's query-and-counterexample models and Paige and Tarjan's partition algorithms. Bryant's ordered decision diagrams provided a strong symbolic explanation for the Boolean study. Active-learning research motivated measuring observation choice separately from classification. The representation-learning literature cautions that priors and downstream utility require separate treatment. The resulting studies compare local implementations and scoped mechanisms. They do not reproduce the original methods in all settings. [Angluin](https://doi.org/10.1016/0890-5401(87)90052-6) · [Paige and Tarjan](https://doi.org/10.1137/0216062) · [Bryant](https://doi.org/10.1109/TC.1986.1676819) · [Settles](https://research.cs.wisc.edu/techreports/2009/TR1648.pdf) · [Locatello et al.](https://proceedings.mlr.press/v97/locatello19a.html)

## 5. Formal foundations and verification

The first universe defined a custom inductive type with zero and successor, and permitted equality, recursion and induction. Later experiments generated typed conservative definitions, including list and tree structures and finite algebras. Operational semantics and bounded evaluations support discovery and candidate rejection. A finite sample or failure to prove a statement is kept separate from a certified refutation.

Java writes an exact Lean submission against an approved foundation and explicit predecessors. Lean elaborates and kernel-checks it with `--trust=0`. The structural auditor traces transitive dependencies and rejects forbidden constants, axioms, unsafe declarations and mismatched roots. An interrupted or timed-out audit yields no admission. The trust boundary includes pinned platform binaries and Lean core files, Java and the local execution environment. Its local content commitments do not constitute distributed attestation. [Methodology](METHODOLOGY.md) · [Trust boundary](GENESIS_TRUST_BOUNDARY.md)

## 6. Genesis 1 architecture

The Java engine separates typed syntax, proposal generation, semantic evaluation, proof production, the Lean adapter, and persistent state. Its universe ledger keeps earlier declarations available after independent restoration. It records proposals, unsuccessful attempts, proofs and dependency attribution. The learning module uses DJL/native PyTorch to fit from-scratch models on internally generated trajectories. The Observatory displays evidence and can isolate external mathematical recognition from pure discovery.

The architecture deliberately made candidates cheap to generate and expensive to admit. This enabled experiments on resume, provenance, premise use and independent certification. Native verification can dominate small experiments, and work counters attached to different engines measure different operations. Both effects became scientific concerns rather than just implementation details. [Architecture](docs/ARCHITECTURE.md) · [Research log](docs/RESEARCH_LOG.md)

## 7. Chronological evolution

| Phase | Why it was undertaken and what changed |
|---|---|
| Reference through v0.3.1 | Establish a repeatable baseline, then replace provisional proofs with independent admission. Add persistent universes, typed definitions, structure-aware curricula and leakage audits. |
| v0.4a–v0.6.6 | Test whether a model can use self-generated supervision and whether bounded transfer survives independent confirmation. Small pilots showed engineering feasibility, while stronger opportunity and confirmation gates rejected promotion of specific policies. |
| v0.7–v0.8.1 | Investigate invention of auxiliary lemmas and constructive witnesses. Oracle diagnostics showed that some witness benchmarks were actually equality obligations in disguise. |
| v0.9–v0.10 | Train a proof generator, then test guided search, supervised expert iteration, frontier distillation and operand resolution. The evidence shifted attention from action ranking to mathematical state and proof construction. |
| v0.11–v0.14 | Scale verified data, grounded inference and neural models. Study theorem memory, procedural reuse, full-corpus passes and bounded policy optimization. Independent controls rejected a general learning advantage. |
| v0.15–v0.18 | Investigate typed transfer, abstraction and constructive intelligence. A storage incident made artifact authentication and explicit loss accounting essential. Strong symbolic controls separated competent learned construction from reasoning amplification. |
| v0.19–v0.23 | Move toward learning from failed reasoning, counterfactual repair, interactive proof trajectories and executable strategy evolution. Dependent proofs, supervision and policy improvements proved to be separate phenomena. |
| v0.24–v0.28 | Study planning and dependency bottlenecks, then step back through a project-level audit. Preregister a two-round acquisition test. v0.27 stopped at calibration, and v0.28 qualified only one of two mechanisms. |
| Genesis 2 | Change the unit of inquiry from proof actions to representations and experimental decisions. Retain the verifier, but test candidate language, causally useful observations and exact symbolic explanations. |

The full [chronological log](docs/RESEARCH_LOG.md) preserves local as-run details and intermediate failures. Git commit subjects identify snapshots. Protocol and report dates provide the more granular timeline.

## 8. Learning experiments

Early work could reproduce generated arithmetic laws and train typed policies, yet the training-to-discovery gap persisted. The v0.5.5 typed curriculum comparison measured 36/48 versus 9/48 on its curriculum, but 9/16 versus 9/16 on archived autonomous goals. v0.6.6's independent confirmation counted 527 credited conjectures against 510 for the stronger frozen checkpoint, a 3.3% relative gain with a paired 95% interval of −2.7% to +10.0%. The interval excluded the registered 20% gain. These contrasts motivated proof-first training and stronger controls. [v0.5.5](GENESIS_V055_VALIDATION.md) · [v0.6.6](GENESIS_V066_VALIDATION.md)

v0.9 trained a generative proof model on internally generated, independently verified derivations. The corrected development run verified six of 36 goals, including three direct-symbolic misses. v0.9.1 qualified its within-mechanism comparison on 36 fresh targets. The direct symbolic, frozen v0.9, improved complete-program, guided, and hybrid arms verified 10, 8, 15, 29, and 32. The result belongs to those starting contexts, comparators and budgets. The local v0.9.1 run archive was unavailable during publication preparation. [v0.9](V09_SCIENTIFIC_VALIDATION.md) · [v0.9.1 protocol](V091_RESEARCH_PROTOCOL.md) · [v0.9.1 decision](V091_SCIENTIFIC_VALIDATION.md)

The next question was whether acquiring its own proofs improved the model. In v0.9.2 the frozen arm solved 21/40 and acquired-only, replay and synthetic updates each solved 22/40 on the fresh assessment. Extended search could increase frozen reach, so v0.9.3 isolated expensive trajectories. Sparse acquisition stopped that pilot before training. v0.9.4 expanded collection and completed its comparison without meeting the improvement criterion. v0.10 then diagnosed expression construction without simply scaling a failed recipe. On 30 development goals the frozen model closed five, strategy assistance closed 15, and operand assistance closed 28. The intervention isolated engineering potential, and the factorized search feasibility gate remained closed. [Expert iteration](V092_SCIENTIFIC_VALIDATION.md) · [Frontier pilot](V093_SCIENTIFIC_VALIDATION.md) · [Scaled comparison](V094_SCIENTIFIC_VALIDATION.md) · [Operand diagnostic](V010_SCIENTIFIC_VALIDATION.md)

The v0.11 grounded engine supplied 1,536 verified roots and 10,646 scoped fitting positions. The validation-selected learner and empty-knowledge grounded control each closed 46/48 development goals. Stored-knowledge retrieval reduced coverage in four arms. The factory grew to 10,240 training roots in v0.12 and 100,352 in v0.13. In v0.13's 64-target assessment, frozen typed generation verified 37, both policy arms and synthetic continuation 38, expert iteration 35, and the strongest symbolic control 48. v0.14 continued to 251,904 new roots and considered balance across competencies. In its separate 100-update experiment, synthetic continuation closed 56 familiar and 30 composition goals, compared with 43 and 11 for the masked policy. The larger policy stage stayed closed. [v0.11](V011_SCIENTIFIC_VALIDATION.md) · [v0.12](V012_SCIENTIFIC_VALIDATION.md) · [v0.13](V013_SCIENTIFIC_VALIDATION.md) · [v0.14](V014_SCIENTIFIC_VALIDATION.md)

Scale itself was a result with its own denominator. The v0.16 archive reached one million admitted roots, whereas the fixed complete-pass comparison consumed 343,410 eligible roots. Continued exposure gained a net seven of 64 compositional goals and lost a net three of 64 familiar goals. A v0.17 construction generator reached 41/96 against 2/96 frozen and 96/96 for optimized symbolic inversion. The strongest symbolic result changed the interpretation of learned competence. v0.21 later trained from 289 fitting roots and reached 21/34 on development, with 25/34 for hybrid. In the prospective v0.22 67-goal assessment teacher and uniform experience closed the same 46, adaptive experience 47, frozen 44, and the strongest random hybrid 65. The weight-improvement gate failed. [v0.16 training](V016_FOUNDATION_MODEL_TRAINING.md) · [v0.17](V017_SCIENTIFIC_VALIDATION.md) · [v0.21](V021_SCIENTIFIC_VALIDATION.md) · [v0.22](V022_SCIENTIFIC_VALIDATION.md)

## 9. Mathematical discovery and knowledge reuse

The reference corrected run independently verified two generated arithmetic operations and 40 theorem declarations. `Genesis.t14` in the historical Java run expressed associativity of the first generated operation. Recognition as familiar arithmetic used a separate evaluation outside the pure generator. Persistent Java experiments authenticated proofs reused across sessions and epochs, including actual audited dependency edges. [Early research log](docs/RESEARCH_LOG.md) · [Mathematical examples](docs/V052_MATHEMATICAL_EXAMPLES.md)

The v0.18 paired trial gives a useful later example. Cumulative access unlocked three distinct arithmetic targets after duplicate cross-territory goals were collapsed. The isolated dependency audit reproduced those gains. Untargeted symbolic exploration nevertheless matched directed exploration and the broad gate failed. In v0.19 a corrected targeted critic proved 6/24 versus 3/24 untargeted, and persistence added one proof with a verified dependency attribution. A tree floor prevented prospective qualification. The v0.20 counterfactual factory produced four useful repairs from 466 source attempts, concentrated in one composition type. These show conditional usefulness and the cost of obtaining appropriate supervision. [Theory exploration](V018_SCIENTIFIC_VALIDATION.md) · [Repairs](V019_SCIENTIFIC_VALIDATION.md) · [Factory](V020_SCIENTIFIC_VALIDATION.md)

## 10. Reasoning procedure acquisition

The Multiverse probes recorded typed transport and generational provenance for executable procedures. v0.16 generated 42 procedures from 223 audited roots and compared four arms on 144 independent destination goals. Every arm solved the same 108. The transfer arm had 33 native-attributed uses, 706 expanded primitive steps and 38.78 ms search CPU, versus 620 steps and 21.01 ms in optimized primitive search. A verified call and a lower count of calls were insufficient evidence for amplification. v0.23's two evolutionary strategy variants and strongest controls tied at 21/36, and ancestral-library withholding changed no proof outcomes. [Multiverse validation](V015_SCIENTIFIC_VALIDATION.md) · [Abstraction](V016_SCIENTIFIC_VALIDATION.md) · [Strategy evolution](V023_SCIENTIFIC_VALIDATION.md)

Explicit dependency management had bounded value. In v0.24, backward planning on 24 prospective goals across eight recursive programs proved 18 versus 16 for the frozen reference. The two added sequence proofs each used five verified auxiliaries. The paired 95% definition-program bootstrap interval spanned 0 to 20.83 percentage points. v0.25 held graph, executor and 3,200 ms budget fixed on eight opened long-horizon cases. It found zero stable scheduling gains and one stable loss. Tree prerequisites could be proved, but graphs omitted an edge. Inserting that edge reached terminal verification on four cases. All four ran out of shared verification time. [Planning protocol](V024_PROSPECTIVE_REGISTRATION.md) · [Planning results](V024_SCIENTIFIC_VALIDATION.md) · [Fixed-graph forensics](V025_FORENSIC_VALIDATION.md)

v0.27 asked whether one acquired procedure enables another. Its frozen 3,200 ms, 4,096-work control solved 7/11 tuning and 8/9 confirmation goals, exceeding the registered 70% confirmation ceiling. No acquisition round ran. v0.28 revised the benchmark and found recursive local leverage. A list-fold donor qualified a procedure that generalized concrete accumulator arguments in three held-out tree-fold programs. Automatic and forced access verified 6/6 versus 3/6 withholding. The scoped control already verified 6/6. The joint gate and efficiency claim failed. The included [tree-fold certificate](examples/verified/Genesis1Fold.lean) independently checks one of those gains. [v0.27 registration](V027_PROSPECTIVE_REGISTRATION.md) · [v0.27 result](V027_SCIENTIFIC_VALIDATION.md) · [v0.28 protocol](V028_RESEARCH_PROTOCOL.md) · [v0.28 result](V028_SCIENTIFIC_VALIDATION.md)

## 11. Fundamental blind spots and v0.26 audit

The v0.26 audit identified a missing causal feedback test and measured concrete failures of the learner interface. A v0.23 generator mapped 36 assessment problems to seven distinct prompts. A v0.21 archive had 87 of 212 distinct training value prompts with both success and failure labels. The label did not identify which policy produced the outcome. These findings do not establish that representation defects caused the earlier nulls. They establish that those exact comparisons cannot settle how a sufficiently informative interface would perform.

The audit also identified a recurring generator–solver coupling. Generating data with a known proof mechanism is efficient and valuable for verification. A benchmark built largely from the same mechanisms can leave little headroom for identifying structural generalization. Conversely, unsolved problems without useful interventions permit no learning claim. The audit recommended interventions on later capability, with strong withholding and inlining controls. [Fundamental audit](V026_FUNDAMENTAL_RESEARCH_AUDIT.md)

## 12. Transition to Genesis 2

The continuation from `main` to `genesis2` preserved Java/Lean infrastructure and historical research gates. The change was substantive. Instead of learning a policy for proof actions, the initial experiment proposed executable observation-based representations with certified transport. The next experiment selected observations for their potential to change subsequent mathematical outcomes. Both compared against exact symbolic alternatives and made no neural updates. [Genesis 2 architecture](GENESIS2_ARCHITECTURE.md)

## 13. Concept invention and evolving representations

The first Genesis 2 study generated four anonymous transition systems with fixed action and observation types. Candidate encoders were refined by counterexamples and independently checked for action commutation and observation preservation. Induction over action words gave a universal transfer statement. In one lifted world the system certified a 24→8→4 chain and five independent second-round queries. Feasibility required two qualifying worlds. One qualified. Exact refinement on the raw world and active discovery with the parent withheld obtained the same child partition and proved the same five queries at lower inclusive cost. The representation was real and reusable. The parent was not necessary. The experiment tested a registered, narrow observational quotient language and no cross-world transport. [Registration](GENESIS2_RESEARCH_PROTOCOL.md) · [Scientific validation](GENESIS2_SCIENTIFIC_VALIDATION.md)

## 14. Autonomous experimentation

The second experiment used two compact Boolean generators, six programs of widths 7, 9, 28, 32, 36 and 40, and 282 typed proposals. Four paired forks per program changed the first observation, then shared continuation and certification limits. No high-width world yielded a different useful outcome across the four forks. In the nine-variable world all choices and the symbolic control certified the same contraction. The eight-context demand-driven workload dropped from 97 to 43 visits. The no-observation arm missed it, but a shared second observation prevents isolating the first choice's effect.

The strongest symbolic comparison classified 279/282 proposals. Several equivalent high-width candidates exhausted certificate construction before reaching Lean. In the subsequent withheld/restored comparison both arms spent the observation budget ranking experiments and made no selected observation. That follow-up is unresolved. The result is a negative test of this registered recipe, not of all active mathematical learning. [Protocol](GENESIS2_EXPERIMENTATION_PROTOCOL.md) · [Result](GENESIS2_EXPERIMENTATION_VALIDATION.md)

## 15. Final certification forensics

The final retrospective docket contained exactly the five already-open symbolic equivalences for which the original 1,536-node constructor censored. Initial shared expression proofs timed out. A corrected syntax-first decision-diagram emitter used small named lemmas and certified both width-32 pairs. A separate signed tableau certified the width-28 and two width-40 pairs within the original three-second native timeout. The methods were complementary. All successful Lean audits reported empty axiom and forbidden-dependency lists.

The two width-40 results reduced the same archived workload from 266 to 115 and 202 visits, respectively. Strong symbolic screening had already found both representations. Completing their certificates strengthened the symbolic explanation and closed the Boolean-formula direction. These costs concern five previously opened pairs, not a population test or prospective learning gain. One [exact native submission](examples/verified/Genesis2Boolean.lean) is included in the publication tree. [Forensic protocol](GENESIS2_FINAL_FORENSIC_PROTOCOL.md) · [Cost comparison](GENESIS2_FINAL_CERTIFICATION_FORENSICS.md)

## 16. Consolidated contributions and negative results

The project demonstrated audited conjecture and proof generation, persistent dependency-aware reuse, synthetic training, bounded learned guidance, targeted proof repair, typed transport, reusable procedures, representation certification and native proof recovery. Original project work includes the concrete persistent evidence pipeline and experimental combinations of these systems. It does not claim invention of partition refinement, Boolean tableaux, decision diagrams, dependency graphs, supervised learning, or established mathematical identities.

Negative findings were scientifically informative. Portfolio diversity explained some apparent neural advantages. Sampled-valid witnesses could conceal hard equality. Proof and model exposure could overlap despite seemingly distinct data splits. Reuse sometimes changed the proof route without affecting reach or total work. Valid semantic compression could be exactly rediscovered from the original language. Native verification could dominate elapsed time, and larger search ceilings were irrelevant when the necessary operation was missing. [Contribution inventory](FINAL_SCIENTIFIC_ASSESSMENT.md)

## 17. Limitations

Generated domains embodied human-designed primitives, templates and search biases. Proof-backed tasks give useful supervised targets and feasibility guarantees, while they can understate open-ended mathematical difficulty. Calibration failures included both floors and ceilings. Training updates and datasets varied across campaigns, so cross-stage percentages cannot be pooled as though randomly assigned to one common population. Independent units often were definition lineages or worlds, not token choices, attempts, or proofs.

The release also has a provenance limitation. Local run archives are excluded by Git. Some early runs and checkpoints were unavailable in this checkout, and a documented deletion/storage incident left an unrecovered v0.13 tail and checkpoint. A later corpus or replay must not be relabeled as the original. Source replay, successful certificate checking, archive integrity and campaign reproducibility are different evidence levels. [Archive history](V016_ARCHIVE_INTEGRITY.md) · [Reproduction guide](REPRODUCIBILITY.md)

## 18. Why the hypothesis remains unproven

The required finding was a reproducible causal chain. A new capability acquired at one stage enables another useful acquisition, and adequate controls fail to achieve the same later capability under matched economics. Scoped improvements in proof construction or knowledge use reached important parts of this chain. v0.27 never reached its two-round acquisition stage. Genesis 2 reached a parent–child chain once, and the stronger raw-language controls matched it more cheaply. The formula-choice study found no qualified first-choice utility and no learned update. The tested campaigns therefore cannot support autonomous cumulative improvement.

## 19. Alternative interpretations

A more expressive world could create genuine openings where existing tools cannot derive useful representations cheaply. The record establishes restricted environments but does not establish that environment expansion alone would fix the learning objective. More precise state representations could remove demonstrated aliases, yet their ability to change held-out proof outcomes remains untested. Additional compute can improve a censored search, although v0.28's broader work and wall ladder changed no solve sets and the Boolean forensics made the symbolic control stronger. The broad possibility of mathematical intelligence emerging from another pathway remains open.

## 20. Potential future directions

The strategic review distinguishes three alternatives. A **transmissible mathematical practice** would require repair and learning across fresh agents, tested against an equally capable fixed communication protocol. A **coevolving mathematical ecology** would test whether previous discoveries enlarge which mathematical environments become investigable, with coupling withheld as the decisive intervention. **Verified revision of scientific practice** would test whether an agent can construct and justify a new way to generate questions or use evidence without modifying the trust kernel. Each needs a falsifiable causal claim, an affordable independent endpoint and prior evidence of headroom. These are review topics, not a research program authorized by this memoir. [Strategic reassessment](GENESIS_STRATEGIC_REASSESSMENT.md) · [Lakatos-style argumentation](https://doi.org/10.1016/j.artint.2017.02.006) · [POET](https://arxiv.org/abs/1901.01753) · [Gödel machines](https://arxiv.org/abs/cs/0309048)

## 21. Conclusion

Genesis is suspended because the tested approaches failed to establish reproducible autonomous cumulative reasoning improvement.

This is not evidence that the original scientific hypothesis is impossible.

## 22. Bibliography and attribution

The [complete bibliography](REFERENCES.bib) provides machine-readable primary publication records. Representative sources are linked in the related work above. The [research provenance matrix](RESEARCH_PROVENANCE.md) distinguishes direct methodological influence, independent implementation, comparator design and reports consulted later. [CITATION.cff](CITATION.cff) describes the software citation. Project code and documentation use the [MIT license](LICENSE). Dependency and archival redistribution have separate terms.

- Angluin, Dana. 1987. “Learning Regular Sets from Queries and Counterexamples.” *Information and Computation* 75(2), 87–106. [Publication](https://doi.org/10.1016/0890-5401(87)90052-6)
- Bryant, Randal E. 1986. “Graph-Based Algorithms for Boolean Function Manipulation.” *IEEE Transactions on Computers* C-35(8), 677–691. [Publication](https://doi.org/10.1109/TC.1986.1676819)
- Colton, Simon. 2001. *Automated Theory Formation in Pure Mathematics*. Doctoral thesis, University of Edinburgh. [Primary record](https://era.ed.ac.uk/items/907e65a9-0410-4e9f-9923-58e572aec62d)
- Ellis, Kevin, et al. 2021. “DreamCoder: Bootstrapping Inductive Program Synthesis with Wake-Sleep Library Learning.” PLDI, 835–850. [Publication](https://doi.org/10.1145/3453483.3454080)
- Lample, Guillaume, et al. 2022. “HyperTree Proof Search for Neural Theorem Proving.” NeurIPS. [Preprint](https://arxiv.org/abs/2205.11491)
- Paige, Robert, and Robert E. Tarjan. 1987. “Three Partition Refinement Algorithms.” *SIAM Journal on Computing* 16(6), 973–989. [Publication](https://doi.org/10.1137/0216062)
- Poesia, Gabriel, et al. 2024. “Learning Formal Mathematics From Intrinsic Motivation.” NeurIPS. [Preprint](https://arxiv.org/abs/2407.00695)
- Wang, Mingzhe, and Jia Deng. 2020. “Learning to Prove Theorems by Learning to Generate Theorems.” NeurIPS. [Preprint](https://arxiv.org/abs/2002.07019)

## 23. Technical and experimental appendices

### A. Snapshot and evidence identities

Genesis 1 is frozen at `main` commit `ca8f6fb556f30563df56d9428532850cce0e67e4`. Genesis 2 is frozen at `genesis2` commit `6fc018a187b15b9075774ab86b8b920f55439`. The public snapshot retains these archival identifiers for provenance. Both targets remain in the private research repository. The initial prototype and validation steps before the first Git commit survive in tracked documentation and their named local archives, where available.

### B. Reproduction levels

The [reproduction guide](REPRODUCIBILITY.md) gives source-only tests and proof replay, open archive checks, and prerequisites for the original study drivers. A published certificate with a verified source digest and independent kernel check supports the specific mathematical claim. Manifest verification authenticates bytes and is not a study rerun. Original campaigns need their exact inputs, settings and historical assets. Record limitations and use fresh output roots.

### C. Operational controls

Retain initial weights and information sets for paired comparisons. Record search, inference, failed attempts, and native checks separately. Keep training, calibration, assessment and unopened reserves isolated. Seal timelines before opening outcomes. Use independently defined programs or lineages as units for uncertainty, and scope mechanistic proofs separately from inferential comparisons.

### D. Further records

[Complete chronological log](docs/RESEARCH_LOG.md) · [Historical operational manual](GENESIS_HISTORICAL_USAGE.md) · [Blind-spot audit](V026_FUNDAMENTAL_RESEARCH_AUDIT.md) · [Publication readiness and archive inventory](PUBLICATION_READINESS.md)
