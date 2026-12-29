# v0.9.1 training results

Reused the 51,867-parameter v0.9 architecture and trained paired hashed and structured inputs from the two registered random initializations. Nested training sets contained 48, 96 or 144 complete proofs. The largest sets also included the same 11 independently checked scoped proofs. Validation cross-entropy uses all 35 validation demonstrations. Proof-level validation uses the same eight scoped propositions for every eligible checkpoint and requires full Lean closure.

| Complete training proofs | Legacy epoch 8 proofs across seeds | Structured epoch 8 proofs across seeds | Legacy epoch 8 loss range | Structured epoch 8 loss range |
|---|---:|---:|---:|---:|
| 48 | 0, 1 | 0, 0 | 0.638–0.693 | 0.494–0.501 |
| 96 | 0, 0 | 0, 0 | 0.556–0.581 | 0.374–0.383 |
| 144 | 0, 1 | 2, 1 | 0.485–0.509 | 0.286–0.312 |

The selected checkpoint used structured features, seed 91301, epoch 8 and 2,871 informative choices. It proved two validation goals, as did epoch 4 for the same fit. The lower epoch-8 validation loss broke the tie under the registered rule. Structured seed 91301 at size 96 went from one accepted proof at epoch 4 to zero at epoch 8 as token loss improved. The proof metric can select differently from cross-entropy. The token-only weight-decay probe recorded epoch-8 loss 0.2944 and was outside checkpoint selection. It omitted the 11 scoped examples, so its loss difference cannot isolate a weight-decay effect.

Taken together, the data support compact structured features as a developmental training change. The matched representation contrast is small on the proof panel and the complete-program proof gain against v0.9 on fresh goals was one target. On the prospective within-mechanism cohort, complete program generation proved 15 of 36 compared with 8 for frozen v0.9. The study does not separate the representational effect from supervision in the v0.9 versus v0.9.1 checkpoint comparison. [All checkpoints](runs/v091-guided/fit/checkpoints.json) · [Frozen checkpoint](runs/v091-guided/fit/selected.json)
