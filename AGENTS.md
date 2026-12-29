# Genesis repository instructions

Genesis is a first-principles autonomous mathematical theory-formation research project.

Read GENESIS_MASTER_PROMPT.md, GENESIS_CONTINUOUS_LEARNING_ADDENDUM.md and README.md before substantial implementation. Maintain docs/RESEARCH_LOG.md and document decisions and experimental provenance.

## Open and reproducible research

- Treat each release as an open research record. Document the hypothesis, related published research, consulted sources, original Genesis contributions, prospective registration, reproducible methodology, positive and negative results, limitations, and scientific conclusions.
- Verify bibliographic metadata against original publication records and maintain REFERENCES.bib. Cite consulted work in technical documentation and in relevant source-code documentation. Distinguish direct methodological inspiration, independently developed related techniques, post-implementation related work, experimental comparisons, and incorporated external code. Record when a source influenced the design and cite only sources actually consulted.
- Preserve historical registrations, checkpoints, data lineage, and null results. Keep citations, code attribution, and third-party redistribution obligations distinct. External literature may guide methodology and stays outside discovery and model data.

## Mandatory implementation stack

New engine code is Java 21 (Maven / JUnit 5); formal proof verification and dependency auditing are native Lean 4. JavaScript is retained only as the reference experiment and must not be a runtime dependency of the Java engine. Reproduce and verify the historical baseline, then deliver the Java/Lean implementation in v0.1. Quarkus and data stores come later.

## Scientific integrity

- Discovery starts from explicitly versioned foundations and generative/search rules only. No Mathlib, external mathematical corpora, pretrained LLM, hard-coded discovery targets or domain-specific theorem hints. Human-facing evaluation is isolated from discovery.
- Treat all proposed definitions, statements, and proofs as candidates until the appropriate independent Lean kernel/dependency gate succeeds. Never treat finite testing, failure to find counterexamples, an incomplete audit, or timeout as proof.
- Forbidden: sorry/admit/sorryAx, unapproved axioms, unsafe trust shortcuts, unapproved dependencies, and use of provisional lemmas as verified facts.
- Pin toolchain and record seed/configuration, exact source revision, generated artifacts, dependencies, resource budgets and all verification outcomes. Be explicit about inductive biases and limitations.
- Keep the initial baseline prototype intact unless a documented fix is necessary; use tests and reproducible runs before extending or porting it.
- Do not use knowledge of human mathematics to guide the discovery search. Known results may be recognized only by a separate post-run evaluator and tests.
- Work locally; no external publication, pushes, corpus download, or destructive repository changes without approval.
- Preserve per-universe identity, verified knowledge, and append-only experience across sessions. Recheck persisted declarations through Lean before reuse. Record the provenance of lemma retrieval and use, including failed attempts and unresolved verifier outcomes.
- Keep cumulative knowledge and learned reasoning distinct. Defer neural training until the learning milestone. Training data for the pure model must come from Genesis-generated experience.

## Working method

Inspect repository status and existing code before edits. Implement the smallest runnable increment, validate actual behavior, record exact commands and results, and update the research log. Report blockers and deviations honestly. Ask before changing the foundational experiment or making major architecture changes.
