# Genesis v0.7.1 scientific validation

Proof-first generation produced 72 independently checked synthetic exercise targets. The causal intervention supplied 24 positive rows, of which 14 survived the registered dependence and exposure screen. The shortfall was distinct training signal from new helpers, despite complete target and helper verification. Collection stopped at the first-wave gate.

| Decision | Result |
|---|---|
| 1. Curriculum-generation feasibility | **Demonstrated at engineering scale.** Four retained construction mechanisms and 14 informative examples across seven worlds. **NO-GO** for fitting under the registered data gate. |
| 2. Within-mechanism neural learning | **NO-GO.** Eight screened training examples versus the 12-example expansion gate, and below the 36-example fit gate. |
| 3. Compositional generalization | **NO-GO.** Prospective combinations were reserved. There is no fitted policy or independently qualified target/helper holdout. |
| 4. Strict structural transfer | **NO-GO.** The original v0.7 independence standard is retained. The new construction-only screen cannot certify proof structures or helper isolation. |
| 5. Cumulative symbolic reasoning | **Immediate usefulness demonstrated.** The invention arm solved 15/24 versus 10/24 with more total work and time. No later reuse or amortization was observed. |
| 6. Autonomous neural self-improvement | **NO-GO.** No new checkpoint or learning cycle was authorized by the gate. |

No new evaluation outcome was opened, no model was selected or fitted, and no production policy was promoted. The original v0.6.6 STOP decision, failed v0.7 dataset gate, 48 unopened v0.7 test outcomes, and all frozen checkpoints remain in force.

## Reproduction and integrity

The study used the existing Lean 4.19.0 binary, Temurin 21.0.2, Maven 3.9.11, and four concurrent JVM workers on Darwin arm64. The core Maven suite passed 47 tests, the DJL learner suite passed 13, and the Observatory module passed its test. The native Lean suite, historical JavaScript reference, smoke, universe, v0.2/v0.3 stages, v0.5.1 integrity and v0.5.2 recovery checks passed. Native replay checked all 34 induction fixtures and 20 archival corpus exports. Historical review recomputed five non-promoting results. The v0.5.5, v0.6.3 through v0.6.6 and v0.7 evidence inventories rechecked. The Observatory smoke validated all 72 proof-first panels, the filters, three track indicators, six matched streams, and 255 certificate links. The native evidence audit authenticated the 72 pair trials, 14 screened dataset rows and all 24 matched targets.

From the repository root, reproduce using a fresh local output directory. The registered engine is available in the local archive. Using that exact engine preserves the sealed commitments. Output paths and timing-dependent resource fields vary on rerun.

```bash
mvn -o -DskipTests package
study=runs/v071-reproduction
mkdir "$study"
cp runs/v071-curriculum/genesis.jar "$study/genesis.jar"
python3 scripts/v071-root-cause.py runs/v070-lemma "$study/root-cause.json"
java -Xmx512m -cp "$study/genesis.jar" genesis.Curriculum071 prepare "$study/prepared" profiles/v071-curriculum.json
python3 scripts/v071-study.py "$study"
python3 scripts/v071-audit.py "$study"
mvn -o -f genesis-observatory/pom.xml package
java -jar genesis-observatory/target/genesis-observatory.jar curriculum "$study/curriculum.html" "$study"
node scripts/v071-observatory-check.cjs "$study/curriculum.html"
```

[Research protocol](V071_RESEARCH_PROTOCOL.md) · [Observatory](runs/v071-curriculum/curriculum.html) · [Evidence manifest](runs/v071-curriculum/evidence.sha256)

## Recommendation

Stop this campaign at the registered gate. Before considering a later neural milestone, require a fixed-size proof-first pilot to produce new, directly demonstrated helper mechanisms beyond structural induction wrappers and to show independent later uses of helpers on unplanted targets. The present data do not support investing in more seeds or larger models.
