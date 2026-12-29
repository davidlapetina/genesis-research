# v0.20 typed repair and transition model

The prototype uses the existing Java DJL/native PyTorch decoder with 124,928 parameters and fresh random initialization. A forward-pass probe verified 112 finite output logits with zero optimizer updates. The training command verifies the committed episode hash and rejects a closed qualification gate before constructing or updating a model.

The codec maps v0.19 scoped proof states into a bounded token representation. Symbols use per-case typed slots. Quantifiers, bound variables, operator signatures, premises, residual equalities and successor outcomes use fixed grammatical roles. Verified reduced-theory traces produce an auxiliary-proposition target and a separate action-conditioned proof-transition target. The hidden theorem's text and the teacher certificate are outside the repair prompt. Only proof decisions from Lean can label verified closure.

The generative interface emits new token sequences rather than choosing an entry from the symbolic critic's candidate set. The typed adjudicator rejects out-of-scope variables, unknown operations, ill-typed terms and circular proposals. An acceptable proposal still requires an independent Lean proof and a successful retry of the original goal. The prototype supports new equational and conditional propositions and a change of induction order. Its greedy token generator can also emit invalid sequences, so proof outcomes are separate from next-token predictions.

The two campaigns furnished four distinct positive repair episodes with eight compact repair and transition records. No supervised fit, checkpoint selection, trained symbolic comparison or reinforcement learning was executed. The native forward-pass probe is an engineering result.

[Typed episode inventory](runs/v020-factory/typed-episodes.json) · [Gate and provenance](runs/v020-factory/qualification.json)
