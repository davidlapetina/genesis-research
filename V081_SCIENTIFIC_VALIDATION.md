# Genesis v0.8.1 scientific validation

All 14 historical witness failures were reconstructed. The original shallow menu omitted 21 nested source terms and seven otherwise shallow terms with nonfirst arguments. All 28 omitted expressions were well-typed. Supplying each one explicitly verified **0 of 14** original targets at both registered allowances. The remaining obligation in every case was a nonreflexive equality between the two source expressions.

| Research question | Decision |
|---|---|
| H1 · Does inadequate compositional coverage explain the historical failures? | **Coverage defect established; coverage alone insufficient.** Zero successes with the terms supplied, against the preregistered threshold of eight. |
| H2 · Do new synthesis policies help within matched resources? | **Unassessed.** The synthesis branch stopped at the historical diagnostic. Fresh comparison prerequisites were not established. |
| H3 · Do witness proofs provide useful learning or reusable knowledge? | **Unassessed; readiness NO-GO.** No checked historical witness proof or acquisition qualified. |

The focused residual diagnostic used the original typed solver and a stronger existing multi-goal portfolio. Twenty-six of 28 typed residual searches finished below their leaf caps without constructing a proof. Two hit the leaf cap. The multi-goal portfolio reached work, state or depth cutoffs on all 28 oriented residuals. None reached Lean admission, and no sampled mismatch was found. This identifies proof construction after witness substitution as the remaining bottleneck under these resources. It leaves ground truth and the benefit of any specific new proof mechanism open.

**Stop the witness expansion branch for this milestone.** A follow-up should first qualify internally generated existential targets whose residual obligations are independently proved, then measure hidden term construction and prospective proof feasibility on separate cohorts. The current evidence does not justify a broader solver change, model fit or production promotion. All historical STOP and NO-GO decisions and unopened cohorts are preserved.

## Integrity and reproduction

All 49 existing Java core tests passed, and the separately run explicit-witness test passed through pinned Lean. The learner module passed its 13 tests and the Observatory module passed its test. Lean tests, the historical JavaScript reference, smoke, universe, v0.2/v0.3 stages, v0.5.1 integrity and v0.5.2 recovery passed. Native replay verified 34 historical induction fixtures and 20 archival corpus exports. Historical review recomputed five non-promoting decisions. Historical archive checksums through v0.8 passed. The Observatory smoke exercised both filters and expression trees for all 14 targets and 28 supplied terms. Real proof certificates would render from authenticated receipts. This campaign produced zero native candidate submissions.

Reproduce from the repository root with Java 21 and the existing Lean 4.19.0 installation. Use a fresh directory.

```bash
study=runs/v081-reproduction
mkdir "$study"
cp runs/v081-witness/oracle.jar runs/v081-witness/genesis.jar "$study/"
java -Xmx384m -cp "$study/oracle.jar" genesis.WitnessOracle081 "$study/oracle"
java -Xmx384m -cp "$study/genesis.jar" genesis.WitnessResidual081 "$study/oracle/oracle.json" "$study/residual"
python3 scripts/v081-summary.py "$study" > "$study/summary.json"
mvn -o -f genesis-observatory/pom.xml package
java -jar genesis-observatory/target/genesis-observatory.jar witness "$study/witness.html" "$study"
node scripts/v081-observatory-check.cjs "$study/witness.html"
```

[Research protocol](V081_RESEARCH_PROTOCOL.md) · [Failure analysis](V081_WITNESS_FAILURE_ANALYSIS.md) · [Oracle diagnostic](V081_ORACLE_DIAGNOSTIC.md) · [Interactive Observatory](runs/v081-witness/witness.html) · [Evidence manifest](runs/v081-witness/evidence.sha256)
