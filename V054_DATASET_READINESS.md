# v0.5.4 typed data readiness

The pilot produced four independently replayed training-side datasets using the `typed-counterfactual-2` schema. The `encoded.json` files are evidence containers. They are outside the existing learner’s accepted schemas and contain outcome-side fields that a training feature view must omit. The decoder uses only state and offer data available at the time of selection.

| Evidence | Count |
| --- | ---: |
| Enrolled state opportunities | 72 |
| Empty frontier opportunities | 22 |
| States with offers | 50 |
| Eligible offers | 117 |
| Offers with positive sampling support | 117 |
| Executed offers | 87 |
| Unexecuted with unknown outcome | 30 |
| Verified | 56 |
| Redundant | 10 |
| Counterexamples | 21 |
| States with at least two observed alternatives | 36 |
| States with different observed statuses | 9 |
| Property states with both a verified and a different bounded outcome | 8 |
| Scored verified properties in the coverage pilot | 8 |

Verification counts include construction and definitional properties. The eight mixed property states measure observed action discrimination. They are not independent samples and their count does not establish a trainable signal. Provenance includes exact inputs, typed symbols, Lean dependencies, receipt SHA-256 commitments, consumed work and the complete action set. Outcomes survive independent regeneration and byte comparisons with the approved Lean toolchain. Time observations are retained separately from deterministic mathematical fields.

## Coverage and objectives

A state with up to three eligible actions executes all its actions. For larger sets, the registered seeded uniform sample chooses two admissible actions without replacement. The evidence stores exact design probabilities (k/n), sampled flags and realized execution separately. Unexplored actions receive null outcome labels, with their original probability and mask. The four uncensored coverage runs had positive support for all eligible offers. Resource-capped scheduling trials had unexecuted or censored branches and were kept outside this dataset.

Every sampled branch starts from the same verified snapshot as its alternatives. Only the chosen symbolic branch can advance the active path. Type and operation branches can produce an isolated continuation with up to two steps. The first step for a type constructs an operation, and the next step attempts a proof over that operation. Auxiliary map operations can receive a generated property continuation. Continuations never modify the primary trajectory.

| Objective | Recorded evidence | Current suitability |
| --- | --- | --- |
| A · Action selection | 87 executed action rows, four replayed recipes, mixed outcomes in nine observed competing states | Best next candidate if partition quality and informative paired states improve. Current support is too small to qualify. |
| B · Proof guidance | 31 recorded claim/strategy rows with retrieval trace and proof costs | Insufficient competing proof strategies per fixed goal. Recorded proof work and receipts are research labels. |
| C · Abstraction | Zero new labeled pilot abstraction actions. Historical withholding has separately verified applications | The current pilot cannot support an abstraction policy. The historical fixtures do not fill the missing held-out cohort. |
| D · Long-term discovery value | 44 action rows with one- or two-step continuation evidence | Too short to estimate cross-cycle utility. Counterexamples, verified results and absent continuation remain separate. |

None of the four executed recipes was an evaluation or test family. There are zero validated held-out groups and no eligible existing checkpoint to inherit. This is a quantitative NO-GO for neural evaluation using these data. [Counts by objective](runs/v054-acceptance/dataset-summary.json) · [Encoded pilot branches and independent receipts](runs/v054-pilot) · [Track qualification](V054_LEAKAGE_AND_TRANSFER_PROTOCOL.md)
