# Genesis v0.8 scientific validation

The constructive environment verified 15 distinct conditional targets across three generated families with the original Lean foundation and auditor. It demonstrated that the equational-only proof interface was a real expressive constraint. The registered experiment did not establish the broader hypothesis that extending expressiveness this way would create more diverse, reusable reasoning experience. The observed conditionals shared local transitivity, and the witness search completed none of its registered targets.

| Decision | Result |
|---|---|
| 1. New reasoning mechanisms | **Partially demonstrated.** The campaign verified all 15 two-hypothesis targets, including nine requiring conjunctive elimination. Lean fixtures also verified witness construction and scoped existential elimination. The prospective witness criterion failed at 0/14 distinct standalone targets. |
| 2. Autonomous concept invention | **Definition feasibility demonstrated; usefulness NO-GO.** Nine independently checked predicates and their definitional consequences, with zero causal later uses. |
| 3. Useful procedural abstraction | **NO-GO.** The trace-based witness ordering had no checked witness examples to activate it and no eligible disablement comparison. |
| 4. Cumulative mathematical theory formation | **NO-GO.** Persistent corpora and native replay worked. Substantive theorem dependency depth and later reuse were both zero. The equational control floor prevents an efficiency conclusion. |
| 5. Neural learning readiness | **NO-GO** for within-mechanism, compositional and strict structural tracks. Zero informative existential decisions survived. |
| 6. Autonomous neural self-improvement | **NO-GO.** No new checkpoint or learning cycle. |

The decisive limitation was witness proposal coverage. The 106 standalone witness attempts in the fixed constructive arm contained neither original expression for any of the 14 targets. The current generator and solver therefore failed to supply useful, diverse learning experience. Stop at this feasibility decision. A future focused study would first need an independently tested witness proposer that reaches compositional terms and produces distinct causal reuse examples on unplanted targets. More seeds, model capacity, or repetitive logical wrappers are unsupported by these results.

## Trust, controls and reproducibility

Before investigation, a construction-only engineering run was interrupted to add bounded local equality connectivity. Its receipts are preserved. No outcomes had been opened and the registered design, budgets and criteria stayed fixed. All six final construction worlds, pinned foundation, auditor, binary and engine hashes were sealed before proof trials. The registered logic proof and definition checker never changed the trust allowlist. Construction-only test roles refused investigation. All v0.6.6 and later historical STOP and NO-GO decisions remain in force.

The Java core passed 49 tests, including two new native verification regressions. All 13 existing learner tests and the Observatory test passed. Native Lean tests, the historical JavaScript reference, smoke, universe, v0.2/v0.3 stages, v0.5.1 integrity and v0.5.2 recovery passed. Native checking replayed 34 historical induction fixtures and 20 archival exports. Historical review returned five non-promoting decisions. Historical hashes were checked through v0.7.1. The local Observatory rendered 24 trajectories and its filter smoke validated 148 Lean certificate links. The workspace remained private.

Reproduce from the project root using the registered local binary, pinned Lean 4.19.0, Java 21 and four JVM workers. Use a fresh directory because the campaign archives do not accept overwrites.

```bash
study=runs/v08-reproduction
mkdir "$study"
cp runs/v08-theory/genesis.jar "$study/genesis.jar"
java -Xmx512m -cp "$study/genesis.jar" genesis.Theory08 prepare "$study/prepared" profiles/v08-theory.json
python3 scripts/v08-study.py "$study"
python3 scripts/v08-summary.py "$study" > "$study/summary.json"
mvn -o -f genesis-observatory/pom.xml package
java -jar genesis-observatory/target/genesis-observatory.jar theory "$study/theory.html" "$study"
node scripts/v08-observatory-check.cjs "$study/theory.html"
```

[Research protocol](V08_RESEARCH_PROTOCOL.md) · [Theory development](V08_THEORY_DEVELOPMENT.md) · [Dataset readiness](V08_DATASET_READINESS.md) · [Interactive Observatory](runs/v08-theory/theory.html) · [Evidence manifest](runs/v08-theory/evidence.sha256)
