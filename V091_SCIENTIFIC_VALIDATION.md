# v0.9.1 scientific validation

| Hypothesis | Result |
|---|---|
| H1 · Structured state and supervision improve generation | **Supported within this experiment.** Structured inputs improved validation token loss at all matched sizes. The selected model proved 15 of 36 prospective within-mechanism targets with complete-program sampling, compared with 8 for frozen v0.9. That checkpoint comparison also changed the training corpus. |
| H2 · Checking and branching on partial proof states improves closure | **Supported within mechanisms.** Guided search proved 29 of 36, against 15 for sampling the same checkpoint, 16 with bounded repair and 10 for the strongest symbolic control. |
| H3 · Learned and symbolic reasoning complement each other | **Supported within mechanisms.** The actual budgeted hybrid proved 32 of 36, compared with 29 for guided search and 10 for direct symbolic proof. It met the registered paired gain criterion. |
| H4 · Internally acquired proofs improve model weights | **Gate closed.** None of the seven arms proved any of the 12 separately sampled unplanted conjectures, so no model-acquired experience qualified for a weight update. |

The developmental cohort gave 11 of 18 for guided search, 12 for the hybrid and five for direct symbolic proof. The prospective within-mechanism comparison used a separate 36-goal cohort, frozen weights, three fresh seeds and the registered resource policy. Guided and hybrid both cleared the prespecified paired criterion against the direct prover. This evidence concerns the registered within-mechanism fragment. [Benchmark and intervals](V091_REASONING_BENCHMARK.md)

The compositional reserve contains 33 native-checked teacher proofs. Model scoring stayed unopened because no matched development arm closed the analogous corrected witness tasks. Strict structural transfer remains unqualified. The earlier witness diagnostic STOP, training-readiness NO-GO decisions and historical outcomes remain in force. There was no production promotion or publication.

## Integrity regressions

Passed 56 core Maven tests, 13 learner tests, one Observatory test, native Lean tests, the historical JavaScript reference, core smoke, universe recovery, v0.2/v0.3 stages, v0.5.1 integrity and v0.5.2 recovery. Native replay verified 34 historical induction fixtures and 20 archival exports. Five historical gate replays were non-promoting. The Observatory smoke checked cohort filters, separate hybrid paths and 52 authenticated development submissions. The v0.9 and v0.8.1 Observatory regressions also passed. [Regression outputs](runs/v091-regressions)

## Reproduction and integrity

```bash
bash scripts/v091-study.sh runs/v091-reproduction runs/v09-qualified-witness
```

The corrected v0.9 archive and its independently verified supervision are local inputs. The script replays the failures, collects the datasets, runs validation selection, freezes the model, builds a fresh reserve and evaluates track A only after screening. Runtime variation can affect native censoring near the wall caps. The evidence manifest covers data, weights, programs, receipts, comparison traces and the local Observatory.

[Research protocol](V091_RESEARCH_PROTOCOL.md) · [Training](V091_TRAINING_RESULTS.md) · [Limitations](V091_LIMITATIONS.md) · [Observatory](runs/v091-guided/observatory.html) · [Evidence manifest](runs/v091-guided/evidence.sha256)
