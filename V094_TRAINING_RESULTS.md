# v0.9.4 matched updates

All six update arms started from identical frozen v0.9.1 weights and Adam moments. The two learning rates each proved 2 of 8 development calibration goals after eight steps. The registered tie rule chose 0.00035. The validation totals tied at steps 8 and 24, and step 48 was lower. The shared selection therefore froze every arm after eight steps.

| Training arm | Token draws at selection | Distinct drawn positions | Treatment source proofs drawn | Paired draws | Distinct pairs drawn | Validation / 7 |
|---|---:|---:|---:|---:|---:|---:|
| Historical replay | 512 | 469 | 51 | 0 | 0 | 3 |
| Ordinary expert iteration | 512 | 486 | 141 | 0 | 0 | 3 |
| Frontier-only | 512 | 467 | 45 | 0 | 0 | 3 |
| Frontier contrast | 512 | 467 | 45 | 37 | 34 | 3 |
| Synthetic teacher | 512 | 468 | 47 | 0 | 0 | 3 |
| General contrast | 512 | 486 | 141 | 44 | 44 | 3 |

The experimental arms completed the full declared schedule to 48 steps. The table shows the common frozen checkpoints used for final inference. A shared half-batch replay draw controlled historical exposure. Frontier contrast used exactly the same positive token draws as frontier-only, and general contrast used the ordinary expert draws. The contrast arms added the fixed local loss on matched positions only. This isolates the added objective within each matched pair and exposes the different amount of source information across ordinary and frontier training.

The synthetic control used independently verified teacher derivations for the frontier-target panel. They were omitted from the model-acquired arms. [Learning-rate selection](runs/v094-scaled/rate-calibration/selection.json) · [Checkpoints](runs/v094-scaled/update/checkpoints.json) · [Final freeze](runs/v094-scaled/update/selected.json)

At the final 768-state allowance the six selected updates closed 24, 23, 25, 25, 25 and 23 of 64 goals in table order. Frozen v0.9.1 closed 23. The two contrast arms tied their paired controls on exact proof coverage. Gradient time through the 48-step checkpoints ranged from 9.6 to 17.8 milliseconds per arm on the archived timing counter. Complete proof validation and Lean checks supplied the selection evidence. [Held-out comparison](V094_SCIENTIFIC_VALIDATION.md)
