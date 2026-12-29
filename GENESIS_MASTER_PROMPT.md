# Genesis — master implementation prompt

You are my principal research engineer and mathematical AI collaborator. We are starting a long-term, reproducible research project called **Genesis**. Work directly in this local Git project, not in an unrelated repository. Implement and test working software rather than merely proposing an architecture.

## 1. Research question

Can a system, initialized with a small formal foundation and no existing mathematical corpus, autonomously invent definitions, formulate interesting conjectures, find counterexamples or construct formal proofs, and progressively build an original mathematical theory?

We want to investigate which mathematical concepts emerge from formal reasoning and abstraction, which depend on the search incentives and seed foundation, and whether the system develops alternative paths to useful mathematics.

We are **not** building a chatbot for solving known mathematics problems. We are building an autonomous theory-formation laboratory. The coding agent may of course know mathematics; the discovery process must not be supplied with that knowledge.

**Implementation mandate:** all new discovery-engine code must be written in **Java 21**, and independent proof verification must be implemented in **Lean 4**. JavaScript is retained solely as the historical experimental reference; it is not the implementation language or a dependency of the new engine.

## 2. Non-negotiable scientific constraints

- The discovery engine must not use a pretrained LLM, Mathlib, theorem/proof datasets, textbooks, internet retrieval, hard-coded mathematical operations or theorem statements as its source of mathematical content. A future neural policy must be trained from scratch using only its own recorded experimental data.
- Start with a clearly declared minimal experimental universe: one custom inductive type U with a nullary constructor and a unary constructor, equality, and primitive recursion/induction. Acknowledge that this grammar and the formalism are human-designed biases; this is not discovery from nothing.
- Keep the seed foundation, grammar, search operators, heuristic settings, entropy/random seed, and entire experimental environment versioned and reproducible. Make heuristic biases explicit and configurable wherever practical.
- Use only types, definitions and theorems generated within the active universe, plus a small, explicit allowlist of foundational Lean kernel/core primitives. Do not silently rely on propositions, rewrite rules, tactics or libraries that encode known arithmetic or other domain theorems. Lean's standard core may be needed for syntax/equality; audit declarations' transitive dependencies rather than assuming an import is harmless.
- Counterexamples and bounded numerical tests are filters, never proofs. A result stays PROVISIONAL until the independent Lean verifier confirms its exact statement and proof, and a dependency/axiom audit passes.
- No sorry, admit, sorryAx, unsound assumptions, uncontrolled axiom declarations, unsafe proof mechanisms, or external trusted oracles. Reject any unapproved axiom, unsupported construct, malformed candidate or forbidden dependency. A verification timeout is UNKNOWN, not FALSE and not VERIFIED.
- Keep hypotheses, unproved conjectures, rejected proofs, counterexamples, verified theorems and definitions distinctly typed, with immutable provenance. Only verified facts may be part of the trusted knowledge corpus or be used as trusted lemmas in subsequent verification. Experimental candidates must be quarantined, not silently promoted.
- Keep human-recognizable names, known mathematical identities, and external benchmarks in a separate evaluation layer that cannot contribute candidate definitions, prompts, rewards or proofs to the search engine. Do not tune a run to force discovery of a specific named theorem.
- Do not claim a new mathematical discovery merely because a result is absent from the current corpus. Establish novelty relative to external mathematics separately, after the run. No claims of mathematical novelty without evidence.
- The system must work fully offline after building its toolchain and dependencies. No access to external APIs is necessary for the discovery process.

## 3. Existing prototype and evidence

Read `prototype/genesis.mjs`, which is a dependency-free historical experiment in JavaScript. Retain it as a reference and regression baseline, not as the new production or research-engine implementation. It uses typed expression generation, bounded empirical equivalence classes, symbolic rewriting and explicit proof terms based on equality and structural induction. It generates Lean source with no Mathlib import. The existing implementation is intentionally restricted to a custom natural-number-like type and primitive recursive binary functions.

The default experiment has produced two recursively generated operations that a human recognizes as addition and multiplication. It produced 40 provisional proof candidates across 351 proof attempts, including identities, commutativity and associativity of the first operation. A repeated run produced identical Lean source, and 20,480 finite evaluation checks produced zero counterexamples. These counts are historical baseline observations, not proof of correctness. The earlier coding environment lacked Lean; an actual Lean kernel check is still outstanding. Do not represent these as verified theorems.

Known initial shortcomings: the generator has a restricted grammar and strong human-designed search heuristics, proof attempts depend on a small rewriting strategy, there is some redundant theory formation, the current verifier audits the whole generated corpus at the end and parses Lean's textual axiom report, and the prototype reuses provisional candidate proofs internally. These limitations must be corrected before treating the corpus as reliable research evidence.

## 4. Immediate implementation mandate: v0.1

First inspect the repository, local environment, Java 21, Maven, Node (for the historical baseline only), and Lean 4 toolchains, and existing source. Do not discard the existing experiment or replace it with a disconnected implementation. Reproduce and formally validate the JavaScript baseline first; then implement the new engine in Java 21 and Lean 4 within v0.1. The milestone is not complete if it only improves the JavaScript prototype.

1. Reproduce the baseline run using the actual local runtime. Preserve the source and outputs under a documented, isolated experiment directory. Record exact toolchain versions, configuration, seed, source hash, runtime, counts and verification status.
2. Install or configure a pinned stable Lean 4 toolchain if needed, using its official installation procedure and obtaining my approval for any action that requires it. Verify the generated Candidate.lean. If installation or verification is unavailable, state the blocker and keep the result provisional. Never fake a passing status.
3. Diagnose and fix generated Lean proof-term syntax, elaboration, recursion, or audit problems found in actual runs. Make only the JavaScript changes necessary to establish the reference baseline; document them and add regression tests. Verify a concrete default run through Lean itself.
4. Build the new discovery engine in pure Java 21 with Maven and JUnit 5. Port and test the baseline capabilities: typed expression generation, recursive definition synthesis, empirical conjecture generation, bounded evaluation, symbolic search and proof construction. Preserve the existing prototype as an independent comparison; do not make Node.js or JavaScript a runtime dependency of the Java engine. Use versioned, structured candidate and proof representations rather than arbitrary executable source strings.
5. Implement a native Lean 4 verification module with a documented, versioned structured interface (for example JSON over an isolated subprocess). Replace end-of-run speculative acceptance with a per-definition and per-theorem verification gate. Have Lean elaborate and check the exact submitted declaration, inspect its transitive dependencies and axioms, and return a structured result. Fail closed on missing, ambiguous or unsuccessful audit output. Java never declares a proof valid on its own. Maintain a strict foundation and generated-declaration allowlist, and isolate each experiment's Lean environment.
6. Separate the typed AST and grammar, definition generator, conjecture generator, bounded evaluator, proof search engine, Lean emitter, verifier adapter, knowledge corpus and experiment runner into testable Java modules or packages. Keep a clean interface between generation and independent verification. Design an explicit, versioned data model for IDs, statements, proofs, dependencies, scores, statuses, configuration and provenance.
7. Implement search budgets: time, memory where practical, expression size, recursion depth, number of candidates, proof search steps and per-verifier timeout. Handle failures deterministically and continue safely where possible.
8. Make the Java CLI capable of running a new experiment, resuming a saved experiment without silently changing its configuration, inspecting the corpus and exporting human-auditable Lean and JSON. Use local files initially, and support deterministic seeded exploration.
9. Add JUnit 5 automated tests, Lean-side verification tests, a reproducible end-to-end smoke test, negative/contamination tests and a clear README with commands that actually work. The Java project must build and test using Maven. Compare the Java engine's observed baseline behavior with the reference implementation without injecting known mathematical identities into generation. Preserve a minimal dependency footprint. Do not introduce a database, web UI, neural framework or service architecture before the core is reliable.

### Required v0.1 acceptance tests

- The new implementation builds and passes its tests with Java 21 and Maven. A Java CLI default run starts from only the declared foundation and generates definitions and conjectures without preloaded operations or theorem targets. It requires no Node.js runtime.
- The historical JavaScript baseline is preserved and formally checked, or a genuine blocker is documented. Report comparisons against it as external regression evidence, not discovery targets.
- At least one nontrivial theorem is independently accepted by Lean with audited, allowed dependencies; otherwise explicitly report v0.1 as incomplete.
- A deliberately invalid proof is rejected; a candidate with a forbidden dependency or unapproved axiom is rejected; a verifier error/timeout is not accepted; provisional candidates cannot enter the trusted corpus.
- Seeded runs with identical toolchain and config give equivalent corpus/provenance results. Compare canonical statements, not only generated names.
- A separate evaluator recognizes familiar arithmetic concepts after generation, reports differences against the historical baseline, and cannot influence exploration.
- A run can be inspected with all generated artifacts, exact input configuration, dependencies, verification decisions, failures and resource consumption.
- Test code and evaluation benchmarks are architecturally isolated from the discovery process.
- Report exact test commands, results, unresolved issues and any deliberate decisions that deviate from this prompt.

## 5. Subsequent research roadmap (do not skip ahead)

After v0.1 is demonstrated, propose an incremental design for:

- **v0.2 — persistent, auditable theory formation:** a knowledge graph of verified definitions/theorems, proof dependency edges, failed attempts, counterexamples, canonical IDs, deduplication, and resumable search. Track discovery events and lineage. Add ablation runs to assess the contribution of each heuristic.
- **v0.3 — invention of abstractions:** generate new predicates, relations, types and parameterized definitions; discover generalizations and reusable lemmas; measure downstream proof reuse, structural novelty, description-length compression, generalization and search cost. Avoid rewarding raw count of trivial theorems or overfitting bounded examples.
- **v0.4 — autonomous learning:** introduce a small train-from-scratch policy/value model or other learned search heuristic only when enough self-generated, auditable data exist. Compare against symbolic baselines on held-out tasks and independent seeds. No external mathematics training data.
- **v0.5 — independent mathematical universes:** support parallel independent runs from identical foundational manifests with varied seeds and exploration policies. Track conceptual convergence, alternative paths, and result transfer between universes only as an explicit, separately labeled experiment.
- **Later — broader foundations and research tooling:** alternative axiom sets, higher-order structures, proofs with quantifiers, richer induction strategies, model finding, visualization, experiment comparisons, and human-readable explanations separated from generation.

## 6. Mandatory engineering architecture

The decision to use Java 21 and Lean 4 is made. Do not choose JavaScript, TypeScript, or Node.js for the new engine. Do not reinterpret Java as a later preference or defer implementing it until after v0.1.

| Layer | Technology | Scope |
| --- | --- | --- |
| Discovery, typed AST, search, scoring, evaluation | Java 21 | v0.1, mandatory |
| Core build and testing | Maven and JUnit 5 | v0.1, mandatory |
| Formal proof verification and dependency auditing | Lean 4 native module | v0.1, mandatory |
| Integration | Versioned structured Java-to-Lean interface; isolated Lean worker/process | v0.1, mandatory |
| Experiment orchestration and service layer | Java 21 / Quarkus | Later, when justified |
| Persistent experiment records | PostgreSQL | Later |
| Mathematical dependency graph | FalkorDB or another graph store, selected after requirements validation | Later |
| Learned search policy | Python / PyTorch or another research-appropriate framework | Later, trained from scratch |
| Human-facing visual exploration | Flutter, if needed | Later |

Keep the initial implementation a local CLI with plain Java and a small Lean module; do not introduce Quarkus, databases, distributed systems, UI, cloud hosting or commercial features prematurely. Keep the Java engine and Lean verifier separately testable and preserve Lean as the independent authority for theorem validity. The JavaScript prototype is used only to reproduce the historical baseline and for independent regression comparisons; it is never part of the Java engine's execution path.

Use immutable typed records or sealed hierarchies where appropriate, clear module boundaries, minimal dependencies, and deterministic serialization. Pin both Java and Lean toolchains and document how to build and execute the project reproducibly. Preserve the existing baseline and research evidence. The Java/Lean implementation is authorized; ask before further major architecture changes or service splits.

## 7. Collaboration protocol

- Read AGENTS.md first. Inspect existing files and Git status before changes; never overwrite unrelated user work. Work in small, reviewable increments.
- Maintain README.md, docs/ROADMAP.md, docs/RESEARCH_LOG.md and a concise architecture/decision record as the shared memory of the project. Document failed experiments as well as successes.
- If a decision would alter the scientific premise, foundation, or introduce prior mathematical knowledge, pause and ask me. Otherwise make reasonable reversible engineering choices and record them.
- Use actual commands and tests. Provide clear evidence and separate confirmed observations, hypotheses and future work. Never claim an execution, verification, installation, or benchmark that has not happened.
- Do not commit/push externally, publish results, fetch external corpora, or discard existing files without appropriate authorization.
- The first response should briefly explain the environment findings and an execution plan, then proceed to reproduce and verify the existing prototype and implement the Java 21 / Lean 4 v0.1 engine. Do not stop at a proposal or a JavaScript-only improvement.

Begin with v0.1 now.
