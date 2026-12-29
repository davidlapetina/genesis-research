# v0.5.5 bounded typed learning campaign

The registered Track B benchmark passed readiness before the fitter started. Java independently regenerated and rechecked development evidence, matched the exact training and validation bytes, and issued a research-only authorization. The 386 informative training states and 89 validation states exceeded the 150 and 30 engineering minima. The final targets had been reserved before development. No historical weights were inherited.

The Java/DJL fit used the registered seed 550903 and 18 epochs for each learned baseline. It minimized pairwise softplus loss between a verified completion action and an observed bounded-unresolved action from the same state. Recorded demonstrations were not optimized directly. Each epoch was sealed with the model, optimizer and update count. Selection ranked validation top-action utility first, then pairwise validation loss, then earlier epoch. No final-test labels entered tuning.

| Model | Parameters | Selected epoch | Optimizer updates | Validation actions correct | Validation pairwise loss |
| --- | ---: | ---: | ---: | ---: | ---: |
| Linear | 9 | 18 | 6,948 | 54/89 | 0.6597 |
| Typed graph | 16,961 | 8 | 3,088 | 86/89 | 0.1308 |

The fit completed in approximately 4.36 seconds on the local DJL/PyTorch environment. Its log includes all epochs, including the later typed checkpoints whose validation utility fell below epoch 8. Both selected checkpoints were reloaded into separate model instances. The next fixed update produced byte-identical parameter and optimizer files in each comparison. This demonstrates deterministic restart for that update under the recorded runtime, without asserting cross-platform determinism.

Frozen weights, initial weights, per-epoch checkpoints, curves, authorization and exact hashes are retained. The weights never entered a production choice or promotion command. The experiment ran once before the frozen final-test attempt. [Model bundle and training curve](runs/v055-campaign/model) · [Fit log](runs/v055-acceptance/fit.log) · [Optimizer restart evidence](runs/v055-campaign/model/resume.json) · [Authorization and field-level replay](runs/v055-campaign/qualification)
