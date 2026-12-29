# v0.5.5 proof-action dataset

| Partition | Tasks | Group recipes | Recorded competing states | Executed alternative branches | Informative states |
| --- | ---: | ---: | ---: | ---: | ---: |
| Training | 192 | 8 | 536 | 1,278 | 386 |
| Validation | 42 | 3 | 117 | 282 | 89 |
| Final test | 48 | 6 | Frozen policy rollout only | No training-side labeling | Excluded from fitting |

An informative state has at least one successful and one unresolved admissible action under the registered continuation budget. Each action starts from the same frozen proof state and is assessed by bounded isolated continuation. All claimed completions were re-elaborated and checked by Lean as named roots. Training contains 800 verified branches and 478 unresolved branches. Of the successes, 264 began with an action different from the reference demonstration at that state. Unresolved branches provide bounded utility labels and never assert that a proposition is false.

Only the first three states along the development reference path are enrolled as candidate training decisions, and the learner uses the 386 states with observed contrast. This is deliberate supervision. It biases training toward reachable progress states, so validation action ranking and final full rollouts answer different questions. Multiple states from the same proof and several tasks from the same generator group share structure. The 386 rows are not 386 independent mathematical families.

The feature view includes typed DAG nodes, variable binding identities, term and argument relationships, original premises, currently verified theorem signatures, goal/current terms, recent visited nodes, action roots, legality masks and remaining work. It excludes the demonstration index, proof, native roots, action utility outcomes, reference length, phase provenance, task/group ID and any future information. The path-following labels are stored in the separate label object and unused by fitting. Evaluation scores receive a graph only.

A second development pass regenerated every dataset row and matched the exact labeled dataset bytes, native source bytes, diagnostics and the frozen registration. All 1,064 checked roots for training and 224 for validation include native references, successful counterfactual paths and baseline completions. A proof episode has one final validation root even when it contains multiple transitions. [Qualification](runs/v055-campaign/qualification/authorization.json) · [Development dataset](runs/v055-campaign/development/training-data) · [Exact audit replay](runs/v055-campaign/qualification/replay)
