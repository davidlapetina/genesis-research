# Proposed Java/DJL typed action model

## First objective

Predict which admissible **property investigation action** will lead to a distinct non-definitional checked property on its frozen mathematical state under a fixed verifier/proof budget. Use the existing symbolic planner to enumerate actions and keep Lean as the sole proof authority. Start with this restricted action-selection task. Proof guidance, abstraction and downstream utility require separate future objectives and fixtures.

The model input consists of the verified prefix, currently offered conjecture, legal strategy and resource profile, and action mask. Exclude source outcomes, action receipts, traces from executed alternative proofs, future admissions, downstream labels, state sequence IDs and the identity of the source dataset. Local numeric theorem identifiers are graph references only.

## Structure and implementation

Use Java 21 and the existing DJL native PyTorch backend. The reference `Policy` already defines LINEAR, MLP, REFERENCE and TYPED architectures. This proposal introduces a new input contract rather than treating historical encoding as interchangeable. All learnable weights start from seeded random initialization. No embedding or mathematical language model is imported.

- Encode terms, binder owners, variables, carriers, constructors, operation signatures, inputs and outputs, relation instances, premises, theorem roots, dependency edges and candidate strategy nodes. Add ordered edges for argument positions, variable-to-binder identity, premise links, constructor fields, input/output sorts and theorem references. Two occurrences of the same variable point to one binder node. Symbols shared between actions point to the same context nodes inside a state. Typed edges and dependency paths remain explicit.
- Use 24 node types at width 32 and 16 edge roles at width 8. Two message-passing layers each form a width-32 message from the sender, receiver and role embedding. Aggregate by masked incoming mean, apply a learned self projection and normalization, and retain ordered term edges. Type and edge tables have 896 parameters. The two layers have 6,912 parameters including biases and normalization.
- Score each action with a shared head over the candidate action node, its goal node and pooled verified context, giving a width-96 input. A width-32 hidden layer and scalar readout add 3,137 parameters. The initial proposed total is **10,945 parameters**. Use explicit padding and admissibility masks, reject all-invalid states before inference, and never expose ineligible logits to a chooser or objective.
- Materialize node, edge and action tensors in Java after validating typed de Bruijn-style binder links and DAG edges. Record the encoding version and relation-role table in checkpoint lineage. A head may reuse the state representation across alternatives while keeping action-specific goal nodes and masks. Build unit tests for alpha rename stability, variable sharing, argument permutation sensitivity, typed edge differences, duplicate action IDs and mask invariance before training authorization.

Compare random admissible selection, existing symbolic interest, a linear scorer with deterministic structural features, and the existing neural reference when it can be evaluated through a compatible authenticated adapter. The typed model is another candidate in that comparison. Historical weights from an incompatible encoder do not establish a reference result. Parameter growth is deferred until a matched dataset and error analysis justify it.

[Learning-readiness report](V054_DATASET_READINESS.md) · [Training and authorization protocol](V054_TRAINING_PROTOCOL.md)
