# v0.7.1 proof-first synthetic curriculum

`Curriculum071` runs the pilot in the existing Java/Lean engine. The run has three independent entry points, `prepare`, `collect`, and `memory`. The latter two reject reserved test roles before running a proof search. Observational selection uses all registered binder menus, round-robins across binder count, operation count and outer constructor, and retains exact and coarse fingerprints alongside candidate classifications.

## Proof-first data path

1. Submit all generated carrier and operation definitions to the pinned Lean and dependency audit.
2. Run bounded attempts on plausible helper candidates on independent branches. Keep checked nontrivial helper proofs as teacher-side evidence.
3. Build a typed parent proof by recombining accepted helper declarations, then verify the resulting target natively. Audit the designated helper and any required peer.
4. Remove the designated helper and reverse dependency closure, including the constructed target. Recheck the visible corpus from scratch.
5. Attempt the target against the reduced context. Record the scoped obstacle, including constructor cases, failed strategies, induction hypotheses, residuals and reachable expressions. Run the independent multigoal portfolio as a stronger control when needed.
6. Re-acquire the helper from the visible corpus, rerun the target, audit the target’s dependency, and independently replay positive interventions.

The archived pair carries the teacher proof, hidden target/helper declarations, and physical certificate paths. Its learner-facing projection carries only the typed target, visible accepted declaration statements, and bounded trace projection. Labels and family metadata are in a distinct file. The projection preserves local variable indices and separates induction hypotheses by goal and constructor case. No model used the pilot export.

The memory comparator starts from the same predeclared unplanted target stream and never receives planted helpers. It discovers candidates only after the direct portfolio reaches an obstacle. A positive same-turn use and later use have separate identifiers and evidence. Later reuse is tested by rebuilding the corpus with the previous helper and reverse dependencies removed, holding other admitted knowledge constant.

This proof construction and intervention mechanism is original to Genesis. Trinh et al. informed the separation of derivation and exposed context through dependency traceback. Ellis et al. informed the design question of recombining discoveries into later practice. [Trinh et al.](https://www.nature.com/articles/s41586-023-06747-5) [Ellis et al.](https://doi.org/10.1098/rsta.2022.0050)
