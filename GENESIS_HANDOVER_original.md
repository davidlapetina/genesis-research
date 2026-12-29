# Genesis — research context and Codex handover

**Snapshot date:** 2026-12-29.

**Latest completed study:** v0.24 — Mathematical Landmarks and Long-Horizon Reasoning.

**Audience:** Genesis research maintainers.

**Purpose:** Carry forward the research reasoning, constraints, evidence and decisions without restarting development or transferring an old chat transcript. This is a living orientation document, not a new experimental registration, authorization to train, replacement for repository instructions, or claim that all results have been reproduced here.

## 1. Read this first

The existing Genesis repository is the authoritative implementation and evidence archive. Preserve completed milestones and use the registered evidence when reviewing the project.

Order of authority:
1. Current user direction and the actual repository's applicable AGENTS.md.
2. Versioned, committed experiment registrations, native verifier policy, actual source, run evidence, frozen gates and research log.
3. Original project mandate and continuous-learning addendum.
4. This handover as a cross-session summary and research decision aid.

On receiving this file, inspect Git status and current HEAD, read the current AGENTS.md, README, canonical docs/RESEARCH_LOG.md and latest v0.24 documents. Locate the as-run evidence and code using repository paths instead of assuming this chat's workspace matches the local repository. Reconcile any discrepancy against the actual artifacts; do not silently override an archived result. Report if work has advanced beyond v0.24.

## 2. Research north star

Genesis asks whether a system supplied only with a small explicitly declared formal foundation and human-designed generative/inferential machinery can progressively acquire mathematics: invent definitions, propose conjectures, find counterexamples, construct formal proofs, retain usable knowledge, develop reusable reasoning algorithms, and eventually improve how it reasons through its own experience.

**The intended end product is a mathematical AI model trained from scratch, supported by an autonomous experimental environment and a formally verified, continuously growing mathematical memory.** It is not simply a theorem prover, chatbot, external theorem-solving benchmark, larger synthetic dataset, or symbolic search system with a neural label.

Distinguish these outcomes throughout:
- Discovery: a proposed, genuinely new-to-Genesis statement, definition, proof, or reasoning program; novelty to mathematics is a different claim.
- Competence: producing correct actions, constructing proofs and generalizing to new problems under declared conditions.
- Cumulative knowledge: subsequent verified proof completion actually depends on earlier verified knowledge; establish causal contribution with matched withholding/restoration, not mere retrieval or dependency counts.
- Procedural learning: reusable learned or synthesized algorithms that execute on live states, not stored target-specific proofs.
- Learned reasoning: a weight change produces measurable advantages when tasks, mathematical context and controls are held fixed.
- Autonomous improvement: independently acquired experience gives a reproducible net benefit over previous weights and matched ordinary supervision, symbolic and random controls.
- Reasoning amplification: increased reach or lower total cost due to newly developed strategies or knowledge; hierarchy alone is not evidence.
- Open-ended generalization: new mechanisms, structures or foundations, not merely new names/seeds from the same generator.

A negative result is a valid research outcome. Preserve failure, stop failed recipes, and investigate bottlenecks before spending more compute. Do not treat each new milestone's implementation success as proof of the ultimate hypothesis.

## 3. Invariants and engineering boundaries

### Mathematical trust and contamination control

- Use native pinned Lean 4 as the independent authority on mathematical validity, including exact statements, complete proof terms and transitive axiom/dependency audits. Historical pin: Lean 4.19.0 (commit 6caaee842e94); check the actual current pin.
- Foundation began with a custom unary inductive carrier U, equality, constructors, primitive recursion and induction. Later conservative typed environments include arithmetic-like operations, sequences/lists, trees and finite/constructive structures. Every extension must be explicitly declared and versioned, not silently sourced from human mathematics.
- No Mathlib, external mathematical/proof corpora, pretrained weights or LLM assistance inside pure discovery; no externally sourced mathematics, planted named targets or human-known theorem hints in generation, reward, candidate construction or scoring. The coding agent can know mathematics to implement generic mechanisms, but the autonomous learner cannot inherit that knowledge via hidden data or special cases.
- An engineering grammar, selector, primitive, evaluator, teacher or proof template is an inductive bias. State that bias and what is shared across comparison arms. Do not claim learning from nothing or unrestricted generality.
- Finite testing is a counterexample/filtering mechanism, not proof of truth. A timeout, exhaustion, unknown, invalid candidate, or failed proof is not a disproof. Certified refutations, verified definitions, verified theorems, unresolved candidates and rejected audit records must remain distinguishable.
- No sorry, admit, sorryAx, unapproved axioms, uncontrolled imports, unsafe trust shortcuts or partially checked facts in the trusted corpus. Missing or ambiguous audit fails closed.
- Independent teachers and feasibility references certify the exact goal in quarantine. They are never exposed to prospective discovery, planner execution, fitting, model selection or reward. Retrospective oracle interventions stay diagnostic.
- Keep external named identities, theorem recognition, research papers and possible external datasets (e.g. Mathlib, DeepMind formal-papers/formal-conjectures, Equational Theories Project) in a separate frozen, human-facing comparison track if explicitly authorized. Never feed their content back into pure learning or inference. Maintain RESEARCH_PROVENANCE.md and citations if relevant.

### Engineering and reproducibility

- Discovery engine: Java 21, Maven, JUnit 5. Formal verification: pinned native Lean 4 via structured isolated interface. Neural work has used Java DJL/native PyTorch initialized from random weights; inspect current versions. Historical JavaScript prototype is reference/regression only, not a runtime dependency.
- Preserve modular typed representations, scope/sort checks, canonical IDs, immutable provenance, per-universe corpora, dependency graph, append-only experience ledger, exact verification receipts and atomic checkpoint/resume.
- Candidate statements and partial trajectories are quarantined. Admit only complete independently verified declarations. Recheck before reuse; track actual proof dependencies rather than suggested or loaded facts.
- Freeze source/toolchain/foundation, corpus, model, config, seed, ordered target manifest, outcome commitments, budgets and artifact hashes. Keep independent universe histories separate. Record RNG/checkpoint lineage; no duplicate promotion on resume.
- Record state/action/successor/outcome, alternatives, verifier decisions, costs, retries, model calls, failed work, reward evidence and later dependency reuse. Separate raw observations from derived reward.
- Preserve as-run binaries, checkpoints (including failures), machine-readable analysis, evidence manifests, exact reproduction commands, regressions and quarantined reserves.
- Do not overwrite or reopen sealed archives to repair a disappointing result. Amend protocol prospectively, label engineering corrections and retain both runs. No external publication, pushes, promotion, destructive changes, or major changes to scientific premise without user authorization.
- The Research Laboratory and Observatory are local interfaces for authenticated proofs, experiments and external typed conjectures in isolated territories. UI smoke tests and verifier replay are engineering evidence, not scientific generalization. No unnecessary service/database migration.

## 4. Scientific review method

For each new research proposal, clearly state: what previously failed; the hypothesized mechanism explaining that failure; what new capability or intervention differs materially; what would falsify the hypothesis; a small prospective pilot; independent controls, cost model, gates, and explicit STOP rule.

1. **Qualify before fitting.** Show feasibility independently without revealing proof paths; calibrate avoiding floors/ceilings. Use separate acquisition, calibration/validation, prospective test and reserve programs. Freeze prospective and reserve commitments before outcomes. Keep overlapping mechanisms, near-duplicate proof skeletons, equivalence groups, dependencies and family lineage visible in reports.
2. **Use strong controls.** Current optimized symbolic portfolio, legal random + same symbolic fallback, equal-resource direct executor, frozen checkpoint, matched ordinary supervision, and mechanism-specific withholding as appropriate. Shared starting definitions, verified context, information access and allowance. A neural-only gain over random initialization is competence evidence, not superiority over strong symbolic alternatives.
3. **Prove the result.** Count complete native-verified within-deadline certificates. Track direct strategy closures vs fallback closures; audit proof dependencies and alternative paths; proof correctness is separate from target feasibility and model prediction accuracy.
4. **Account for total work.** Include proposal generation, invalid actions, failed branches, retries, model calls, native proof checking, fallback, discovery/acquisition, training and storage. Distinguish online costs, historical sunk costs, amortized and end-to-end costs. Do not equate macro size, reference horizon, inconsistent engine work counters or fewer model calls with elapsed or logical-work savings. Resource-censored results stay unresolved.
5. **Use paired program-level comparisons.** Same target across controls; cluster bootstrap at independent definition/program/lineage level, not per goal or per seed as independent. Report gains/losses, absolute counts and confidence interval, both aggregate and family/mechanism breakdown. Multiple model seeds are not new test programs. Avoid extrapolating an observed exact tie to population equivalence.
6. **Separate claims and gates.** An engineering GO, conditional within-fragment GO, scientific GO, NO-GO, and unqualified/not assessed have distinct meanings. Respect the exact version's registered threshold. Never reinterpret unqualified as proved or disproved. Do not rescue a failed gate by changing the endpoint, expanding seeds retrospectively, or unsealing reserves.
7. **Promote only by predefined criteria.** Track all candidate and frozen checkpoints, data hashes, real token exposure, model seeds, proof-level selection, comparisons and no-go decisions. Where data do not qualify, retain the useful machinery and keep fitting, RL and promotion closed.

## 5. Research trajectory: lessons and dispositions

This history is an orientation, not a complete chronicle. The local canonical research log and corresponding version reports contain detailed registrations, cohorts, commands, limitations and evidence. Version numbering below follows the project documents.

| Version | Important result / lesson |
|---|---|
| v0.1–0.5.4 | Implemented native verifier, cumulative universes, experience capture, typed search, cross-epoch knowledge reuse, generated types/induction, initial neural scoring and generalization. Early neural policies often tied heuristics; some small controlled gains did not justify general promotion. |
| v0.5.5 | Typed curriculum selected a 16,961-parameter model: 36/48 independently checked proofs versus 9/48 symbolic in the registered setting; discovery replay tied 9/16. Meaningful scoped positive competence, not autonomous improvement. |
| v0.6–0.6.4 | Multi-goal induction, informative frontier work and generative feasibility; learned promotion/readiness repeatedly missed gates. |
| v0.6.5 | Learned conjecture generation: updated 140 vs frozen 137 (+2.2%); isolated trajectories updated 40 vs frozen 42. Missed registered 20% gain. STOP. |
| v0.6.6 | Independent confirmation: updated 527 vs frozen 510 (+3.3%, interval −2.7% to +10.0%) across 20 fresh contexts. Below threshold; STOP this learning architecture. Prior results stay closed. |
| v0.7 / 0.7.1 | Symbolic lemma invention solved 43/72 development targets vs 11 direct, with greater costs. Learning-data independence gate failed. Proof-first curriculum found 14 screened informative cases; insufficient fitting data and no verified later reuse. |
| v0.8 / 0.8.1 | Constructive scope expanded; 15/15 conditional targets but 0/14 standalone witness goals. Supplying omitted witness expressions still solved 0/14: residual equality proof construction, not witness enumeration alone, was the blocker. Witness branch stopped at diagnostic gate. |
| v0.9 / 0.9.1 | Corrected proof generation 6/36 vs 0 untrained and 10 symbolic. Structured state-guided branching later reached 29/36 and hybrid 32/36 vs 10 symbolic in a prospective within-mechanism comparison (a real positive result under that registration); no unplanted proof qualification or broader structural transfer. |
| v0.9.2–0.9.4 | Acquired experience did not establish weight-improvement advantage: v0.9.2 22/40 vs 21 frozen; v0.9.3 frontier pilot too sparse; v0.9.4 frontier 25/64 vs 23 frozen, tied synthetic teacher, below +8 pp threshold. Stop frontier distillation recipe and contrastive variants at tested settings. |
| v0.10 | Constrained operand construction enabled four rewrite goals, but cross-stratum, error-rate and training-readiness gates failed. |
| v0.11 | Grounded symbolic engine 46/48 development; learned rankers tied 46 and offered library reduced to 41. Four internally sampled unplanted proofs and engineering composition/refactoring were distinct evidence, not neural superiority. |
| v0.12–0.13 | Corpus scaling (10K then 100,352 verified roots) and larger models produced within-grammar competence. v0.13 hybrid 45/64 vs symbolic 48; masked policy, masked policy+replay and continued supervision tied 38/64. No RL-specific gain; 0/16 unplanted on composition-scale comparison; confirmatory reserve stayed sealed. |
| v0.14 | 251,904 new roots; retention improved over older checkpoints but joint retention+composition failed. Value guidance +1 proof with added work; no independently verified conjectures. RL trial did not qualify stronger claims. |
| v0.15 | Lossless recovery/streaming continuation, but deleted v0.12/v0.13 originals cannot be recreated as authentic evidence. Procedural transfer at a tight cap 20/24 vs 12 in held-out C; all arms tied at greater cap. Online work reduced while expanded logical work equal; no wall-time advantage. |
| v0.16 | 1 million verified roots; full-pass weight continuation improved composition (+10.94 pp) but familiar net −4.69 pp. 42 scoped procedures and 33 audited cross-universe mapped proofs; three generations certified, strongest primitive control tied on reach and spent less CPU/work. |
| v0.17 | Neural infilling 41/96 with 15 unseen typed tuples, but alternative-to-teacher attribution confined to one mechanism. Optimized symbolic inversion tied hybrid and beat trained; broad exposure, reasoning amplification and memory leverage NO-GO. |
| v0.18 | Directed exploration and untargeted symbolic both 53/90. Selected withholding diagnostic established three distinct audited arithmetic gains; after collapse +3.85 pp vs withholding with interval including zero. Acquisition cost eliminated observed online saving; no cross-territory cumulative advantage. |
| v0.19 | Corrected failure critic 6/24 vs 3/24 untargeted; persistent critic 7/24 vs 6 withheld, higher cost and tree calibration floor. Useful repair mechanism conditional GO; learned critic and transfer unqualified. |
| v0.20 | Only four useful independently verified repair episodes vs required 60. Stop that collection recipe; 124,928-param typed model prototype remained unfitted. Local laboratory demonstrated isolated and persistent reuse, not general scientific gain. |
| v0.21 | From-scratch 126,464-param interactive model improved over initialization: development 21/34 vs 9/34, random legal 22, optimized symbolic 19, hybrid 25. Wider 263,424-param model 19/34. Selected within-program later knowledge reuse 6/12 vs 0 withheld; not independently generalizing. Self-play yielded no positive trajectory; weights frozen. |
| v0.22 | Qualified experience collection; matched replay and adaptive experience failed neural improvement criteria. Stop action replay recipe. See details below. |
| v0.23 | Synthesized reusable typed strategy programs on unseen definitions, but every arm solved the identical 21/36. No gain from neural guidance or usable ancestral call hierarchy; no total-cost reduction. Close campaign. |
| v0.24 | Retrospective decomposition identifies statement discovery and executor fact-use as bottlenecks. Backward planner solves 18/24 vs strongest direct 16/24, with two alternate long-horizon sequence proofs. Retain mechanism as conditional GO, but tree coordination and neural gate remain unresolved/closed. |

The lesson is not "neural never works": scoped neural competence and some within-mechanism comparisons are positive. Rather, repeated improvements from training, replay, larger corpora, macro evolution and learned guidance have **not established robust autonomous amplification over the strongest relevant controls**. Avoid restarting the same experiment under new names.

### v0.22 — experience replay

- Same 1,600 ms total wall budget in frozen comparisons; acquisition of 65 verified proofs from 90 goals, 191 distinct positive action-successor sequences, with verified intermediate deductions and separate refutation evidence.
- Matched 96 updates per treatment, identical historical/replacement sample and token budgets; all selected step 64 by proof validation.
- Fresh assessment (67 goals across 24 programs): frozen neural 44, teacher continued 46, uniform agent experience 46, adaptive 47. Teacher and uniform identical; adaptive only +1 against them. Best random+symbolic 65/67, frozen neural+symbolic 64, optimized symbolic 62.
- All 12 prospective unplanted conjectures independently refuted; no positive discovery. Two auxiliary invention attempts unresolved. Lower inference/action counts did not establish end-to-end advantage.
- **Decision:** retain auditable experience acquisition; NO-GO for replay, adaptive improvement, learned portfolio attribution. No renewed replay, RL or production promotion.

### v0.23 — mathematical reasoning algorithms

Preserved v0.22 replay NO-GO; used typed strategy synthesis rather than action replay. The DSL/VM has typed leaves for normalization, induction/generalization, scoped theorem selection, bridging/witnesses and auxiliary requests; conditional, bounded repeat, subgoal descent, transactional choice/backtracking and content-addressed calls. Selectors depend on live state, not target IDs or arbitrary Lean text.

- 18 acquisition, 18 calibration, 36 prospective goals from 12 fresh definitions in unary recursion, sequences and trees; six reserve recipes unopened. All feasibility certificates independently audited; teachers excluded from discovery.
- Control calibration 11/18. Source verifier 10/18; seven action-tape abstractions. Two independent 118,784-param random DJL transformers, 66 training program examples over nine programs, 128 updates per seed (41 and 173). Three bounded evolution generations; frozen portfolios selected without test outcomes.
- Arms: random grammar, static trace abstraction, non-neural evolution, neural evolution, hierarchy; optimized symbolic, random+symbolic, bounded induction controls. All closed exactly the same 21/36, including 12 recursive compositions, eight parameter-induction goals and one multi-stage auxiliary goal. Paired observed change 0 pp, bootstrap [0,0] on this panel only.
- Static macros already closed 20 directly. One wholly neural program closed the same 20; the other seed's selected result came from symbolic recombination. Verified development runs used ancestors but final proofs used none; withholding changed zero outcomes.
- Common 1,200 ms end-to-end per-target allowance (late verified results censored). Random-plus-symbolic 14.06 s aggregate online; neural portfolios 14.04/14.10 s online, 76.67/61.62 s including acquisition. No 20% savings and no +10 pp coverage threshold.
- Four fresh accumulator diagnostics: fixed first motive 0/4, generalized 4/4, unrestricted portfolio 4/4. Expressiveness, not comparative gain.
- **Decisions:** GO reusable executable strategies inside grammar; NO-GO neural advantage and economics; hierarchy amplification and broad transfer unqualified. Stop at generation limit. Identified hard slice: 11 of 12 multi-stage goals unresolved.

## 6. Current checkpoint: v0.24 — mathematical landmarks

**Retain backward landmark planning and enhanced proof executor. Close this bounded campaign. Neural-training gate remains closed.**

### Forensic study: which bottleneck is real?

Only the twelve already opened v0.23 multi-stage goals are retrospective material, four each unary, sequence and tree. The complete reference certificates replayed under the unchanged auditor. No reference proof or proposition is permitted to leak into the fresh prospective planner or learning data.

| Intervention | Complete audited proofs /12 |
|---|---:|
| Frozen portfolio, ordinary 1.2 s | 1 |
| Frozen portfolio, extra 6 s | 3 |
| Complete reference replay, isolated | 12 |
| Verified auxiliaries, legacy executor | 8 |
| Same verified auxiliaries, strengthened proof-producing executor | 12 |
| Unordered auxiliary statements only, independently reproved | 12 |
| Correct dependency graph + statements, independently reproved | 12 |

This demonstrates within the tested fragment that the engine can express the proofs, and extended blind search alone does little. Useful intermediate statements matter; combining and applying them effectively (congruence, multiple rewrite directions, typed induction) is a second bottleneck. Given the right statements, the strengthened executor can independently prove them and the final theorem without teacher proof bodies; exact reference ordering added zero solves.

The 48 individual withholding probes removed the named fact plus supplied descendants; 31 became unresolved, 17 retained proofs. These are bounded library/algorithm effects, not logical minimality or an independent estimate. Notably all four tree cases lost closure under each four-fact removal. Some unary/sequence omissions were recoverable through different routes.

### Fresh prospective study

- 24 independently audited goals from eight previously unseen definition programs (four sequences, four trees); each has three horizons. Four unopened reserve recipes: two/family. Definition seeds start 241001; reserve 242001. Exclude prior v0.23 fingerprints; references stay isolated. Each horizon-two target also has a separately verified alternative proof.
- Reference horizons count intermediate facts in one certified decomposition, not intrinsic complexity, minimal proof length, serial chain depth or unique necessity. Record expression sizes and actual dependency DAG.
- All arms receive 3,200 ms total wall per target inclusive of planning, failures, verification, graph execution and fallback.

| Arm | H1 /8 | H2 /8 | H3+ /8 | Total /24 | Aggregate elapsed s |
|---|---:|---:|---:|---:|---:|
| Frozen portfolio | 8 | 8 | 0 | 16 | 9.618 |
| Strengthened direct executor | 8 | 4 | 0 | 12 | 6.846 |
| Forward exploration | 8 | 8 | 0 | 16 | 39.013 |
| **Backward planning** | **8** | **8** | **2** | **18** | **22.485** |
| Bidirectional planning | 8 | 8 | 0 | 16 | 43.085 |
| Bidirectional, memoization withheld | 8 | 8 | 0 | 16 | 41.499 |

Backward planning gained two fresh **sequence** long-horizon goals, lost none versus strongest direct control, +8.33 pp with 95% definition-program bootstrap interval [0,20.83] pp. Each added proof independently certified and used five auxiliary facts. The planner derived distribution over concatenation for each component map, proved each commutes with reversal, then applied fusion. The isolated reference fused first and moved the fused operation across reversal. This is evidence of alternative, coordinated mathematical discovery rather than teacher-path recovery. Five facts in a branching graph do not mean a serial five-step chain.

On hardest tree goals, bidirectional planning proposed relevant flattening/reversal facts, proved fusion and later the append-distribution prerequisite, but failed to certify and combine all dependencies before the deadline. First flattening attempts unresolved; later reversal attempts censored. Candidate identification was possible; compact plan selection, prerequisite scheduling, certification and budget allocation remain limiting. Bidirectional explored roughly four times as many candidates as backward; native checking accounted for 42.78 of its 43.08 aggregate seconds. In-goal memoization withholding changed no proof outcomes. No end-to-end efficiency advantage.

### Implemented planning mechanism

An AND/OR graph: OR nodes represent goal/scoped intermediate statement; AND edges represent alternative proof plans with requisite children. All children must verify independently before parent use. Reject cycles, unknowns, duplicates, ill-typed statements. Recheck authorized context and provenance before reuse. Hypothetical equations help identify dependency candidates but do not confer trust. Explicit proof-producing equality, recursor, congruence, directed reduction, bounded two-ended search, typed induction; native auditor unchanged.

- Forward enumeration generates typed fusion, transport and distribution equations and tests from declared definitions.
- Backward planning uses operation neighborhoods, failed branches, peeling shared contexts and closed/generalized residual statements to connect both sides with proposed equations.
- Bidirectional combines broad generation, goal-directed planning and fallback, but consumes too much budget in this setting.
- Finite screening rejects mismatches only. Prospective execution never reads forensic statements or reference proof bodies.

### Decision ledger

| Claim | Current disposition |
|---|---|
| Native expression and certification of hard reference proofs | GO within the fragment |
| Identifying and certifying useful intermediate goals | GO for two fresh sequence diagnostic gains |
| Backward planning as a retained reasoning mechanism | CONDITIONAL GO; interval includes zero, result confined to sequences |
| Broad cross-family reasoning amplification | Not qualified |
| Dependency ordering adds value over knowing statements | Not qualified in retrospective test |
| Cross-problem knowledge accumulation or caching | Not established; memoization test was in-goal only |
| End-to-end efficiency advantage | Not qualified; extra coverage cost additional time |
| Neural planner training | **NO-GO** |

**Registered neural entry gate (all required):**
- At least four paired gains versus strongest direct control.
- Certified useful chains of length at least two across two independent definition families.
- At least 24 qualifying proof decompositions from separate training programs.

v0.24 met none of these jointly; only two novel gains in one family and no qualified separate training cohort. Do not train, reopen replay/RL, evolve more neural strategies, promote or publish on the basis of these results.

**Reported integrity:** the v0.24 local completion report states all 113 Maven tests pass, all 1,591 evidence entries verify, historical decisions/checkpoints/reserves preserved. This handover did not independently rerun those tests or hash checks. Verify in the actual repository before relying on them for a new experiment.

### v0.24 source and reproduction anchors

Read the canonical repository versions (locations relative to repository root may differ):
- V024_RESEARCH_PROTOCOL.md
- V024_PROSPECTIVE_REGISTRATION.md
- V024_LANDMARK_PLANNING.md
- V024_SCIENTIFIC_VALIDATION.md
- V024_LIMITATIONS.md
- runs/v024-landmarks/analysis.json
- runs/v024-landmarks/evidence.sha256

As documented, reproduce in a **fresh output directory**, not by overwriting the archived run (substitute a new path in all phase calls):

    bash scripts/v024-study.sh build
    bash scripts/v024-study.sh runs/v024-landmarks-reproduction forensics
    bash scripts/v024-study.sh runs/v024-landmarks-reproduction prepare
    bash scripts/v024-study.sh runs/v024-landmarks-reproduction final
    python3 scripts/v024-report.py runs/v024-landmarks-reproduction

Reproduction of a recorded run is distinct from authorization to start a new collection or inspect unopened reserve outcomes. Check script interface and actual environment first.

## 7. Recommended direction to discuss next (not an approved v0.25)

The next question should be **what enables a system to select, certify, and compose useful prerequisite lemmas under an actual resource budget**, rather than simply making more proposals, fitting a larger model, or adding search time. v0.24 is a materially improved starting point because it localizes the failure and establishes two genuine alternate proofs on fresh definitions.

A narrow next research proposal could be framed around **proof-obligation scheduling and certified landmark composition**, particularly the unresolved tree coordination bottleneck:
- Use the opened hard cases only as a forensic docket: reconstruct trial ledger, when useful tree candidates were generated, their independently certified prerequisites, failed proofs, redundant branches and verification cost. Do not tune against unopened reserve data.
- Separate statement discovery from proof feasibility and dependency certification/scheduling. Measure whether useful candidates were actually available, whether their proof obligations were selected, and whether prerequisites could be reused in legal scope.
- Explore generic bounded scheduling that prioritizes prerequisites which unblock several candidate plans, shares canonical certified obligations within a target, limits candidate explosions and budgets room for final proof verification. These are proposed mechanisms, not findings, and must not encode the reference theorem answers.
- Compare with frozen v0.24 backward planning and original portfolio, strengthened direct executor, and resource-matched simpler scheduling/no-sharing controls. If a candidate DAG itself fails, do not claim a scheduler will fix it. Isolate candidate availability, scheduling and verified closure in diagnostics.
- Test on prospectively committed fresh programs with at least two families, independently audited feasible goals and useful headroom, under matched true end-to-end budgets. Test alternative routes and causal dependency use explicitly. Keep v0.24 reserves untouched.
- Retain the v0.24 neural gate unless the project owner explicitly approves a prospectively justified revision. Train a model only after qualifying distinct, independently verified planning supervision and nontrivial matched symbolic gains.
- If the pilot does not establish additional useful multi-family long-horizon proof reach or matched proof economics, stop that scheduling hypothesis rather than expanding compute or repeating replay. Analyze the cause first.

This is scientific direction for review, not a request for automatic implementation. The actual next milestone and numeric registration must be agreed before prospective outcomes are inspected. Keep the primary objective of Genesis in view: build a system that develops reasoning capabilities, not merely a more powerful manually designed theorem prover.

## 8. Collaboration and ongoing synchronisation

This handover is intended to move between ChatGPT and the existing local Codex session through the repository, without reconstructing the conversation or invalidating the agent's current session.

Suggested location: repository root as GENESIS_HANDOVER.md (or docs/ if the repository has a convention). Do not modify AGENTS.md silently. Optionally add a reference to this document only with user approval and respect the repository's existing conventions.

When continuing:
- Read the handover and actual repository instructions. Reconcile with local progress; preserve uncommitted changes and current work.
- Return a concise status report: last completed version, current capability, strongest matched control, exact gates passed/failed, data/reserve status, next scientific hypotheses and any blockers.
- If asked to conduct a new milestone, first register it and agree on gates, then implement the smallest reproducible pilot, execute, test, audit and report. Close bounded studies honestly.
- After each milestone, update the canonical research log and version-specific protocol, validation, limitations, architecture and evidence. Update this handover's latest-version block, decision ledger and next-direction status; preserve earlier findings. Cite content hashes/revisions where available rather than inventing them.
- To bring local results back to ChatGPT, share the latest handover plus actual version-specific validation/protocol/limitations and concise evidence summary. Do not need to upload the entire source tree or all raw trajectories for conversational review. To bring research advice into local Codex, provide the reviewed handover and the newly agreed protocol.
- Seek project-owner approval if a scientific premise, foundation, exposure rule, model promotion, reserve opening or external publication would change. Do not do it unilaterally.

## 9. Sources and scope of this handover

This synthesis uses the accessible historical project mandates (GENESIS_MASTER_PROMPT.md, GENESIS_CONTINUOUS_LEARNING_ADDENDUM.md and starter AGENTS.md), versioned scientific-validation and architectural documents for v0.7–v0.24 (including v0.20–v0.24 source documents), the earlier v0.1–0.6.6 research context, and the latest v0.24 completion report. The authoritative source remains the local Genesis repository and its exact evidence. This workspace has historical starter files and exported documents, not the current local working tree and executable archive. No independent proof replay, training run, test suite, or source-code inspection of the current local implementation was performed for this handover. The proposed next direction is a recommendation, not an authorized experimental protocol.

For a specific numerical or methodological claim, consult the corresponding V0xx_SCIENTIFIC_VALIDATION.md, V0xx_RESEARCH_PROTOCOL.md, limitations, analysis and evidence manifest. For v0.6.x consult the GENESIS_V05x/GENESIS_V06x_VALIDATION.md series and original research decisions. For external literature relationships consult RESEARCH_PROVENANCE.md and REFERENCES.bib; published literature is not a mathematical training source.

**Immediate disposition:** retain verified knowledge, reusable strategy VM, strengthened executor and backward landmark planner; preserve all historical negative decisions and frozen artifacts; keep neural planner training closed; discuss a rigorously bounded next study of landmark scheduling and proof composition.
