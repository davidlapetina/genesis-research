# v0.5.5 typed proof-action model

The model is a small Java/DJL graph scorer using the existing native PyTorch backend. Its **16,961 parameters** start from random initialization with the registered seed. It embeds a 48-channel node view in width 32, performs two width-32 neighborhood updates, then scores each candidate from its action node, current goal-state summary, target term and eight action scalars. The action head is width 48 with a scalar output. Operand position, proof relations, type constraints, reverse incidence and binder links have explicit edges. The neighborhood tensor has four relation channels. Exact role incidences and position weights retain information within those channels. All out-of-mask scores are excluded before selection.

| Block | Parameters |
| --- | ---: |
| Input projection 48→32 | 1,568 |
| Two graph updates 160→32 | 10,304 |
| Action head 104→48→1 | 5,089 |
| Total | 16,961 |

The linear baseline has eight scalars and a bias, nine fitted parameters in total. Both train from fresh random seeds on the same recorded positive versus bounded-unresolved comparisons. Neither reads a reference-action feature or inherits a checkpoint. The optimizer stores first and second moments and exact step counters. The current model ranks offered proof actions; it has no ability to invent new generative inference rules or establish proof validity by confidence.

The DJL scorer is an offline line protocol. It receives one graph and the requested frozen method and emits one admissible action index. Java maintains the proof state and Lean checks candidate proofs. Training, validation, and final-test environments share the same graph schema. The original policy promotion format and production methods are untouched. [Frozen training artifacts and weights](runs/v055-campaign/model)
