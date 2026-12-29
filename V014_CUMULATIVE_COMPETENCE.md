# v0.14 cumulative mathematical competence

Retention and composition are reported on different cohorts. Each fresh cohort has 64 checked targets from eight lineages. Exact declaration-aware keys are screened against both training corpora and the v0.13 development panels. The two starting checkpoints establish the distribution mismatch before any continued training.

| Frozen reference | Familiar proofs / 64 | Composition proofs / 64 |
|---|---:|---:|
| v0.12 5.04M | 39 | 0 |
| v0.13 5.04M | 34 | 46 |

The qualification rule requires a balanced treatment to verify at least 37 familiar goals and four compositions on its weaker sampler seed. Applied per axis, the test distinguishes retention from gaining competence on newly generated compositions. The new-only C and balanced D comparison begins at identical weights, so a change in familiar competence between their final checkpoints measures the effect of this replay treatment under matched proof-token exposure. E starts closer to the current generator and tests whether replay can recover historical competence without losing the new compositions.

Both supervised phases preserve exact optimizer checkpoints, actual token counts and the number of unique rows consumed. The relative loss of a source checkpoint on the other distribution is a frozen-model difference. A decrease after continued training on the same historical evaluation cohort is evidence of forgetting under that treatment.

[Proof evidence](runs/v014-cumulative/analysis.json) · [Experiment controls](V014_DATASET_MIXTURE.md)

## Observed continued-training proofs

| Fit and sampler seed | Familiar / 64 | Composition / 64 |
|---|---:|---:|
| C 140513 | 13 | 0 |
| C 140657 | 11 | 0 |
| D 140513 | 16 | 0 |
| D 140657 | 32 | 0 |
| E 140513 | 41 | 5 |
| E 140657 | 42 | 10 |

Replay reduced historical forgetting when continuing from v0.12. D still fell below the historical retention threshold on both seeds. E cleared both registered readiness thresholds and improved familiar completion over its own frozen starting weights. E's composition score fell from 46 to 5 or 10 after continuation. This identifies a tradeoff against the v0.13 starting checkpoint even though E met the absolute gate against the historical reference. The mixed corpus and this training schedule did not preserve the full set of starting competencies.

[Audited competence gate](runs/v014-cumulative/competence-gate.json)

Against the frozen v0.13 composition model, E lost 41 and 36 previously solved composition targets for the respective seeds, with zero gains on those paired comparisons. The corresponding descriptive lineage intervals span −76.56 to −50.00 and −70.31 to −43.75 percentage points. This separates demonstrated forgetting from the different performance of the two frozen references.
