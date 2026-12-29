# v0.9 scientific validation

| Hypothesis | Result |
|---|---|
| H1 · Generate diverse useful verified proof pairs | **Supported within the registered fragment.** Lean verified 265 candidate derivations. The screen retained 186 distinct statement keys across five levels and 19 rule skeletons. The direct control closed 10 of 36 sampled development goals. |
| H2 · Learn to generate proofs of unseen propositions | **Developmental capability demonstrated.** The trained model scored 6 of 36 compared with 0 of 36 from its random initialization and 10 of 36 from the strongest symbolic control. Train-seen families, proof skeletons and mechanism compositions cover all 36 targets. The three scientific tracks remain unopened. |
| H3 · Improve weights through model-generated experience | **Gate closed.** The corrected comparison showed no benefit over the strongest symbolic control, no verified witness closure and no proof of an unplanted conjecture. The self-generated update cycle was not warranted. |

The pilot found 14 of 37 with learned generation and 10 of 37 with the direct control. Its witness extraction shortcut prompted a registered developmental amendment. The corrected run verifies the narrower claim that the model can generate complete multi-step proofs under known mechanisms and exposes a gap between witness expression generation and proof closure. It gives no evidence of strict structural transfer, autonomous discovery or autonomous improvement.

The v0.8.1 diagnostic result is preserved. Supplying the historical source witnesses verified 0 of 14 targets. The failed obligations were equalities. Its STOP and NO-GO decisions continue to apply. [Historical validation](V081_SCIENTIFIC_VALIDATION.md)

## Integrity regressions

The corrected build passed 53 core Maven tests, 13 learner tests and the Observatory test. Native Lean tests, the historical JavaScript reference reproduction, core smoke, universe recovery, v0.2/v0.3 stages, v0.5.1 integrity and v0.5.2 recovery passed. Native replay verified all 34 historical induction fixtures and 20 archival corpus exports. Historical review recomputed five non-promoting decisions. The v0.5.5 release ledger and the v0.6.0 through v0.8.1 evidence manifests checked successfully. The new Observatory smoke exercised cohort and level filters and authenticated 288 Lean submission links. A second fit reproduced the initial and final weight files byte for byte.

The first collection attempt exceeded the parser’s term-depth bound and was stopped before fitting. Its partial directory is retained. The corrected depth permitted the registered compositions. Older smoke scripts were rerun with pinned JAR copies after one invocation overlapped a mutable Maven build. [Regression outputs](runs/v09-regressions)

## Local reproduction

Use Java 21, Maven 3.9.11, pinned Lean 4.19.0 and the existing DJL native CPU runtime.

```bash
bash scripts/v09-study.sh runs/v09-reproduction
shasum -a 256 -c runs/v09-reproduction/evidence.sha256
```

[Research protocol](V09_RESEARCH_PROTOCOL.md) · [Corpus](V09_SYNTHETIC_PROOF_CORPUS.md) · [Training results](V09_TRAINING_RESULTS.md) · [Benchmark](V09_REASONING_BENCHMARK.md) · [Limitations](V09_LIMITATIONS.md) · [Observatory](runs/v09-qualified-witness/observatory.html) · [Evidence manifest](runs/v09-qualified-witness/evidence.sha256)
