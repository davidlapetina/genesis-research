# Genesis v0.5.1 trust boundary

## Approved execution environment

The trust configuration lives in release source in `genesis.integrity.LeanTrust`. It is independent of every run directory and of the values a run claims in its manifest. This release approves the observed macOS ARM64 Lean 4.19.0 build at revision `6caaee842e94`, its executable, the complete relative-path and content digest of the core `.olean` files, and four packaged native libraries. It also approves the exact `Foundation.lean` bytes and two existing pure auditors. New platforms or verifier versions require an explicit release review and new pins. Discovery and the built-in Observatory witness checker use the same release pins. `GENESIS_LEAN` selects a location for those approved bytes.

| Approved input | SHA-256 |
| --- | --- |
| Lean executable | `5c1fe58db7d10b1cd0ddff1a1cbc49db2396fff9c6c983cc3b49f1c5c1ae241b` |
| Core `.olean` tree | `67a82d6ea30f54a67bdd0bc58c8fd9c4fe5a25acac2bac550f131add43d4c2dd` |
| Genesis foundation | `4d15b49fa76dc6d13d38d12070efa58c49f527bdd923748e05ce21434e2925f3` |
| Baseline auditor | `ed3ec1e3087a53a20142eb63d1c975c3f060d7ca58d5cd21047357c29cf4ca3c` |
| Concept auditor | `961349a3d8c8f34a20e5cab3f9b5a477ed434980fcef16ab3f144293d68f4129` |

The trusted computing base includes approved release code, Java and its runtime, the OS/process launcher and filesystem primitives, the pinned Lean and native libraries, and the authority holding the registered research plan. The learner also trusts the installed DJL/PyTorch runtime for inference. Verifier subprocesses discard Lean and dynamic loader override environment variables. The run plan explicitly supplies expected JAR digests, and a research root records those commitments together with the plan and bootstrap. Keep reference archives and run authorization records under separate access controls from ordinary experimental writers.

The threat model includes malformed inputs, individual tampered artifacts or phase receipts, stale metadata, inconsistent hashes, unapproved verifier substitution before execution, and ordinary process interruption. An operator able to replace the application, JVM, OS, approved toolchain after fingerprinting, or the whole authorization history can subvert the local trust boundary. The release uses content commitments and independent replay. It provides no remote attestation, distributed consensus or defense against concurrent writes by a privileged host administrator. Files are flushed before selected atomic publications. Power-loss durability across filesystem directory entries remains untested.

## Mathematical admission and replay

1. Java generates a typed candidate and renders its exact declaration in an exact approved prefix. Lean checks the declaration with `--trust=0`. The native auditor traverses dependencies and reports the declaration, its kind, transitive constants, axioms and forbidden dependencies.
2. The structured receipt comprises the ledger event, verifier outcome, source, diagnostics, exit status, and the content-addressed declaration and proof bytes. The ledger regenerates the expected submission with the precise verified predecessor declarations and compares it byte for byte. It independently parses the stored diagnostics and compares the decision with the recorded result. A hash-valid receipt for another statement or prefix fails.
3. A receipt can bind evidence, while proof authority comes from Lean replay. Restoration re-elaborates admitted declarations and checks the dependency decisions again. An interrupted, incomplete or timed-out submission supplies no admission.
4. `universe-audit-export` matches the entire exported experience stream to the checked ledger and checkpoint. It independently replays all declarations and reconstructs and checks the exact exported Lean corpus. The public audit accepts valid historical exports without granting their engine a current operational authorization.
5. The research learner independently restores each originating live state via the pinned core, regenerates the offered frontier and executes its recorded counterfactual branches. Mathematical status, exact checked proof digests, finite results, dependencies, work counts and rewards must match. Completed products are sealed for reuse. Wall time is an observation from the original trusted execution, with mathematical replay excluding volatile clock readings. A legacy bootstrap is allowed only at its release-pinned dataset hash with matching split bytes. It contributes no newly eligible training state.

Anonymous family-instance certificates still use the existing typed emitter and kernel elaboration. Their dependency policy is enforced through the approved emitted family and exact input replay. Dedicated named dependency roots for arbitrary instance proof syntax remain outside this phase.

## External evidence

The Observatory rebuilds the exact exported `Corpus.lean` from its pinned foundation and declaration objects, then uses a fixed transport generator for the built-in addition case. A report validates a supplied formal witness by regenerating and replaying that known proof shape. The fresh checker matches exact declaration, external declaration/revision, proof source, digest, witness roots, and assumption/dependency audit. The renderer never runs arbitrary source supplied by an annotation. It displays the newly derived relation and mapping. Structural and unverified labels have no mathematical authorization.

This path verifies the approved Lean-core correspondence only. Mathlib, Formal Papers and Formal Conjectures catalogs remain unvalidated against real pinned checkouts. Annotation records never become pure admissions, rewards, training rows or promotion evidence.
