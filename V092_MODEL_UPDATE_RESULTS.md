# v0.9.2 model update results

A common validation decision selected **12 optimizer steps and 768 sampled training tokens** per trained arm. Steps 12 and 24 tied on verified validation proofs in every arm. On the eleven-goal validation cohort, replay and synthetic updates verified seven each, and acquired-only and exploratory hindsight updates verified eight each. All started from the exact selected v0.9.1 checkpoint and Adam moments.

| Training treatment | Common replay lessons drawn | Other lessons drawn | Hindsight lessons drawn | Guided final proofs / 40 |
|---|---:|---:|---:|---:|
| Frozen | 0 | 0 | 0 | 21 |
| Replay | 61 | 59 | 0 | 22 |
| Synthetic | 61 | 16 | 0 | 22 |
| Acquired only | 61 | 23 | 0 | 22 |
| Exploratory hindsight | 61 | 23 | 2 | 21 |

The equal token budget produced different repetition rates. Native acquisition required inference and verification that historical replay did not. Synthetic teacher verification accounted for 6.52 seconds across its 16 accepted proofs, compared with 10.27 seconds including neural search and verification for Stream A. Historical replay used existing certificates. Equal inference budgets were applied to the scientific endpoint, and the end-to-end supervision collection costs are separate records.

The acquired-only checkpoint gained one goal relative to frozen weights and proved exactly the same 22 goals as replay and synthetic training. Its paired gain was **+2.5 percentage points**, with a seed-cluster 95% resampling interval of **0 to +7.1 points**. The predeclared +10 point threshold and positive lower-bound requirement were missed. The preservation panel stayed at 6 of 6 in every arm. Training loss and validation counts did not establish self-improvement. [Selected checkpoints](runs/v092-expert/update/selected.json) · [Evaluation analysis](runs/v092-expert/analysis.json)
