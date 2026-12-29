# v0.9 training results

A 51,867-parameter generative model was trained from random weights on **123** checked training demonstrations and **2,260** non-singleton token choices. The separate validation lineage contained 27 examples and 524 choices. The six-arm proof comparison used frozen epoch-16 weights.

| Measure | Epoch 1 | Epoch 16 |
|---|---:|---:|
| Corrected training cross-entropy | 1.0301 | 0.1457 |
| Corrected validation cross-entropy | 0.9576 | 0.8665 |
| Weight updates | 36 | 576 |

The best observed validation cross-entropy was 0.6626 at epoch 8. The prespecified epoch-16 checkpoint was used. The recorded in-process fit took 0.57 seconds after initialization. The random and trained checkpoints are both archived with their optimizer state and hashes. [Training curve and weight hashes](runs/v09-qualified-witness/model/fit.json)

The frozen checkpoint generated Lean-verified proofs of 6 of 36 development propositions, compared with 0 for the same randomly initialized model and 10 for the existing direct symbolic prover. It proved two goals each at levels 1, 2 and 3. It proved zero at levels 4 and 5 and zero on 12 unplanted goals. The model generated an exact copy of the withheld teacher witness on 24 of 72 witness attempts, but none closed a corrected witness proposition.

The original pilot produced 14 verified learned proofs on 37 propositions, including five witness closures. Four of those closures used a term visible in the target. The pilot also admitted a direct extraction shortcut at the benchmark-design level. Both fits were developmental. [Pilot results](runs/v09-development/analysis.json) · [Corrected reasoning comparison](V09_REASONING_BENCHMARK.md)
