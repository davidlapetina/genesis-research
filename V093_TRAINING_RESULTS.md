# v0.9.3 training results

The qualified starting model was the unchanged 51,867-parameter v0.9.1 checkpoint with its optimizer state. The core grammar, proof-state interpreter, feature encoder, guided queue, native verifier and direct prover remained fixed. The v0.9.2 checkpoint archive was retained intact.

| Registered arm | Recorded outcome |
|---|---|
| A · frozen | Completed all frozen acquisition and inference budgets |
| B · historical replay | Acquisition gate closed before fitting |
| C · ordinary expert iteration | Acquisition gate closed before fitting |
| D · frontier-only | Two qualified C proofs fell below the six-proof fit threshold |
| E · frontier and contrast | Eight pairs from two proofs fell below the local contrast gate |
| Fresh teacher control | Two separately checked C teacher programs retained and unused for fitting |

The prospective learning schedule registered 8, 24 and 48 steps of 64 tokens, 50% historical replay and shared proof-level validation selection. The campaign performed zero optimizer steps. There is no updated checkpoint, token-loss trajectory or efficacy estimate. Historical v0.9.2 checkpoints remain controls for their own recorded study. [Pilot gate](runs/v093-distill/pilot-gate.json) · [Frozen registration](runs/v093-distill/registration.json)
