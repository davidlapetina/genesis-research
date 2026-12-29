# v0.6.3 controller results

**DEVELOPMENT-ONLY, scientifically unvalidated.** The registered scientific gate failed. One bounded engineering fit used 16 screened frontiers from the training role and left a separate fully observed training-role frontier for an internal check. Neither the validation role nor the sealed final-test role entered model fitting or selection. The unchanged DJL controller has 10,596 parameters and the same-feature linear scorer has 1,028. Both were initialized from registered seed 6309301 and completed four epochs, 64 updates each. The run kept initialization, weights, optimizer state and per-epoch results. It did not fit a proof-strategy policy.

| Method | Outcome on the one internal check | Observed proof work |
| --- | --- | ---: |
| Random, registered draw | Bounded unresolved | 384 |
| Complexity heuristic | Bounded unresolved | 254 |
| Observed-variation heuristic | Bounded unresolved | 254 |
| Interest heuristic | Lean-verified | 383 |
| Linear scorer | Bounded unresolved | 384 |
| Typed controller | Lean-verified | 383 |

The check offered five candidates, two verified. The typed controller ranked those two equally and selected the first through deterministic order. The other verified offer used 345 work units. The selected candidate's predicted work was about 220 units against 383 observed. Fitting loss fell from 3.01 to 1.38 for the typed controller and from 3.86 to 3.03 for the linear scorer. These are engineering observations about optimization and a single training-side menu. They do not establish calibration, transfer, neural superiority, better discovery or self-improvement. Production weights remain untouched.

The observational generator supplied enough useful competition for this small check, and remained well below the scientific volume gate. The evidence supports improving construction and behavioral selection before another trajectory collection. [Development checkpoints and curves](runs/v063-observation/development-fit) · [Predictions and actual outcomes](runs/v063-observation/development-predictions.json) · [Check data commitment](runs/v063-observation/development-registration.sha256)
