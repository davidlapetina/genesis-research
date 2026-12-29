# v0.12 synthetic data factory

Each lineage has a deterministic seed and declared environment. The generator constructs forward derivations and extracts propositions. It applies the normalized root screen before submitting Lean batches of at most 64 candidate declarations. New proof rows retain the exact statement, proof program, certificate, source digest, receipt and dependency list.

Two workers verify different lineages concurrently. Each worker writes inside an isolated attempt directory. A proof shard is named by its content digest and carries a separate native dependency index. The final atomic commit records their hashes and the typed environment hash. Restart checks every committed artifact before taking the next scheduled lineage, and leaves incomplete attempts available for audit. Source code retains one permitted native-batch bisection and records any failed parent batch.

The study deliberately stopped after ten shards and resumed. The second invocation finished the remaining 78. A subsequent zero-new-shard resume preserved the factory summary digest. The factory uses candidate proof and statement roots without importing existing proof examples.

The independent conjecturing stream sampled 64 targets on eight registered validation-side lineages without teacher proofs. It is separate from the fitted forward corpus. No conjecture outcome was used to allocate training examples or select a checkpoint. [Factory summary](runs/v012-scale/factory-summary.json) · [Resume check](runs/v012-scale/resume-review.txt)
