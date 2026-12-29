# Genesis — addendum: cumulative discovery and continuous self-improvement

Read this as a **supplement to GENESIS_MASTER_PROMPT.md**, not a replacement. The current agent may already be implementing v0.1. Inspect the repository, Git status, implemented capabilities and in-flight work first. Keep all existing valid implementation and tests. Integrate the following requirements incrementally; do not restart the project, discard working code, or redesign the entire architecture.

## 1. Clarify the intended outcome

Genesis must eventually be a train-from-scratch **mathematical AI model supported by an autonomous discovery environment and a formally verified, continuously growing mathematical memory**.

There are two distinct forms of improvement:

1. **Cumulative knowledge:** the system can discover, verify, retain and subsequently reuse mathematical objects, definitions and theorems from its own previous exploration.
2. **Learned reasoning:** a future train-from-scratch model acquires better search and discovery strategies by learning from its own recorded experience and periodically updating its weights.

Do not confuse one with the other. A larger corpus without weight updates is knowledge accumulation, not evidence that the neural model has learned. A neural checkpoint that merely accesses a larger corpus is not sufficient evidence of improved mathematical reasoning.

## 2. v0.1: mandatory cumulative and resumable discovery

Implement or verify a persistent, per-universe corpus. A new run session within an existing universe must continue from its existing verified knowledge rather than return to the original axioms. A fresh universe from foundational axioms must be an explicit, separate command/operation. Do not mix the histories of independent experimental universes.

Use the existing Java 21 / Maven / JUnit 5 engine and native Lean 4 verifier. Local versioned files and append-only logs are sufficient at v0.1; do not introduce a database, Quarkus, a distributed platform, or a neural training framework solely for this addendum.

### Corpus and proof reuse

For each admitted definition or theorem retain:

- Stable canonical identifier and original formal representation.
- Exact Lean declaration, proof artifact, verification decision, foundation/toolchain version and allowed-dependency audit.
- Direct/transitive dependencies or a reproducibly reconstructible dependency graph.
- Universe ID, run/session ID, discovery order, and immutable provenance.
- Links to the conjecture, proof attempt, experience events and corpus snapshot that produced it.

A candidate becomes usable as mathematical knowledge only after Lean has independently checked it and the dependency/axiom audit passes. Keep unproved or rejected candidates in distinct stores. A failed proof attempt must not be interpreted as a disproof.

Extend the generator and proof search to actually retrieve and reuse prior verified definitions and lemmas, including facts from earlier sessions of the same universe. Use a simple structural/type-based retrieval or indexing mechanism first. Record which lemmas are considered, selected and actually used. Do not simply load previous results into memory while the search ignores them. Distinguish references appearing in a verified proof from suggestions that were never used.

### Checkpoint and resume

Persist a checkpoint of each universe at explicit intervals and on orderly stop, with:

- Foundation manifest, grammar and search/reward configuration versions; executable/verifier/toolchain version.
- Verified corpus snapshot ID, ordered declaration manifest and artifact hashes.
- Pending candidate/proof work, exploration frontier, deduplication state, search statistics, persisted random-number-generator state where applicable, and search budgets.
- Last committed event ID, completed verification decisions, elapsed work and current model/policy identifier (symbolic policy in v0.1).

Write checkpoints atomically, maintain a recoverable event log, and ensure partially written or unverified declarations do not become trusted after interruption. Restore the Lean context from the verified declarations and ensure their integrity and compatibility with the pinned foundation and toolchain; recheck rather than trusting unverified cached artifacts. Reject incompatible resumes or migrate through an explicitly recorded procedure. Resuming must preserve provenance and must not silently change the configuration or replay committed discoveries as new knowledge.

Document actual CLI commands for creating a new universe, running/resuming it, checkpointing or stopping, inspecting its corpus and exporting its knowledge and experience. Do not assume one operating-system process must run indefinitely or that an experimental session must equal a calendar day.

## 3. Record experience from the first experiment

Introduce a versioned, machine-readable experience ledger. A future neural policy must be able to train on this data without reconstructing the entire history from console logs.

For each discovery or proof-search decision, record as applicable:

| Field group | Minimum information |
| --- | --- |
| Identity | Universe, run/session, event ID, parent event, step/sequence number, schema version |
| State | Relevant corpus snapshot, available foundational/generated symbols, current conjecture or proof goal/context, search frontier or sufficient reconstructible state |
| Action | Selected action and parameters, action type, proposed definitions/terms, selected lemmas and proof strategy; feasible alternatives when affordable |
| Outcome | Accepted, rejected, counterexample, unresolved, timeout or error; exact verifier/audit decision and produced artifact IDs |
| Cost | Search steps, evaluation or verification time, resource use when measurable |
| Lineage | Policy version, configuration, seed/RNG provenance, dependencies and linked outcomes |
| Reward evidence | Structural novelty relative to the corpus, later downstream proof reuse, generalization/compression evidence, verified progress and search cost |

Use references to immutable snapshots and content-addressed artifacts rather than serializing the entire mathematical universe into every event. Keep raw observed facts separate from derived reward scores. Preserve failed attempts and unresolved cases as learning experiences; never label a timeout as a false theorem. Keep a versioned, explicit scoring function so we can replay or compare rewards without rewriting history. Capture delayed credit when a previously discovered concept or lemma is later used in a verified proof.

The discovery engine is never allowed to receive known mathematical targets, Mathlib, external theorem datasets, or pretrained model knowledge. Human-facing benchmark/evaluation code remains isolated.

## 4. Future learned model and continuous training loop

Do **not** implement neural training prematurely. Get the symbolic engine, verification boundary, persistence and experience ledger working first. Then, in the designated learning milestone, implement a small model initialized with random weights and trained using only Genesis-generated experience. Select the architecture based on actual recorded data and measurable experiments; a policy/value model, transformer, graph neural network or another approach is acceptable. Python/PyTorch or another research-appropriate framework may be used for training, with a documented Java inference interface.

Support repeated cycles:

1. Freeze a corpus snapshot and current policy/model checkpoint.
2. Run exploration under recorded seeds, budgets and policy version.
3. Independently validate candidates through Lean and commit only allowed verified discoveries.
4. Append experience, failed attempts, costs and downstream rewards to the ledger.
5. Train a new candidate model from the prior model checkpoint using the authorized cumulative self-generated training data (the first model starts from random initialization).
6. Evaluate against the current model and a fixed symbolic baseline using identical information and compute budgets.
7. Promote the candidate checkpoint only after passing predefined integrity, performance and reproducibility criteria; otherwise retain the current model and preserve the failed experiment.
8. Resume discovery with the approved checkpoint and latest verified corpus.

Every checkpoint must have a unique ID, hash, parent checkpoint, model configuration, training configuration, dataset/experience manifest and corpus snapshot, metrics and promotion decision. Keep older checkpoints for comparisons and rollback. Never silently replace the running policy while a reproducibility-critical experiment is in progress.

Use only self-generated, auditable experiences for the pure model, with held-out internal tasks and independent seeds. Separate train and evaluation data by relevant lineage, time and equivalence groups to reduce leakage. Do not use any external benchmark result as a reward, tuning signal, training example or proof source for the pure discovery model. If used later, Mathlib, DeepMind Formal Papers and Formal Conjectures belong to an isolated external evaluation track with frozen checkpoints; they must never be imported into the pure universe.

## 5. Required additional v0.1 acceptance tests

Extend the existing test suite rather than replacing it.

1. **Persistence and resume:** run a universe in session A, checkpoint and stop it. Start session B in a new process. Verify that session B restores A's approved corpus, provenance, configuration and compatible search state. A separate fresh universe must contain only its own initial foundation.
2. **Actual cross-session proof reuse:** demonstrate an independently Lean-verified theorem in session B whose audited proof dependency graph references at least one independently Lean-verified theorem or generated definition discovered in session A. Prefer a verified theorem-to-theorem dependency as the stronger demonstration, and report which kind was achieved. A mere increase in corpus size, mock verification, a referenced-but-unused lemma, or a human-supplied theorem is insufficient. Choose a reproducible engine-generated test scenario; keep known targets and fixtures isolated from the actual discovery engine. If the engine cannot demonstrate cross-session reuse, report this acceptance criterion as incomplete.
3. **Trust boundary on restart:** interrupt/stop with a pending, invalid or unaudited candidate. On resume, prove that it is not present in the trusted corpus and cannot be selected as a trusted lemma. Test corrupt/incompatible checkpoints and fail closed.
4. **No duplicate promotion:** rerun/replay a completed step and prove that the same canonical declaration/event is not counted twice as a new verified discovery.
5. **Machine-readable experience:** export a small run's ledger, and validate the event schema, state/action/outcome links, snapshot IDs, costs and dependency provenance. Show that a verified proof can be traced to its earlier decision events and previous-session facts.
6. **Reproducibility:** demonstrate that a reproducible uninterrupted run and a checkpoint/resume of that same run are equivalent under a fixed configuration, policy, seed, toolchain and deterministic step budget. Distinguish wall-clock/runtime nondeterminism from mathematical results.

Report actual paths, commands, test outcomes, hashes/IDs and the Lean-audited dependency edge proving cross-session reuse. No fabricated results.

## 6. Future self-improvement acceptance test

When the learned model exists, compare:

- Fixed symbolic policy, older learned checkpoint and newer learned checkpoint using the **same frozen mathematical corpus**, tasks, allowed information, seed protocol and search budget.
- The same fixed policy on earlier and later corpus snapshots, under equivalent evaluation budgets, to measure the benefit of accumulated knowledge.
- The end-to-end evolving system, to measure the combined effect.

Predefine metrics such as number of distinct verified results, proof success rate, time/steps per verified result, and downstream concept/lemma reuse. Repeat across independent seeds and report variance and failures. Require actual measured improvements to claim learned reasoning improvement; do not infer it from more weights, more theorems or a larger dataset. Only promote an improved checkpoint if the specified evaluation and proof-integrity gates pass.

## 7. Immediate instruction to the active agent

Continue implementing the original master prompt. Inspect the current progress and map the above requirements onto existing modules. Add persistence, actual cross-session reuse and experience logging to the v0.1 acceptance plan now; defer learned model training until the foundations and recorded experience are reliable. Update AGENTS.md, README.md, docs/ROADMAP.md and docs/RESEARCH_LOG.md as necessary so these requirements survive future sessions.

Do not restart the project or introduce an unnecessary technology migration. First complete the current baseline and verification work, then implement the smallest reliable incremental changes needed for these additional acceptance tests. Produce an evidence-based progress report identifying what is already satisfied, what was implemented, what still fails and what remains for later milestones.
