# v0.14 guided self-play

Genesis separates three roles. A conjecturer assembles mathematically typed candidates from its internal grammar. On eligible draws the frozen 5.04M transformer ranks a pair using conditional token scores, measured only on the proposition prefix. The prover generates and locally checks executable proof continuations, with independent Lean admission. A compact guide estimates probability of completion from proposal features learned on v0.13 expert-acquisition outcomes.

The two frozen learning cycles compare guide-ranked and uniform selection from each common candidate pool. Both use the same per-lineage number of proof attempts and the same inference/verification budgets. The guide prioritizes predicted probabilities near 0.55 and includes a small structural term-complexity bonus. All proposed statements are checked for exact archival duplication and type correctness. A separate adaptive probe turns verified forward facts from cycle one into fresh generalized questions by dropping a premise. It supplies neither the parent theorem nor its proof to the prover.

The model and guide use only internal mathematical material. Completion likelihood and mathematical usefulness are separate variables. A bounded library-withholding probe estimates the latter without conflating it with formal expressiveness or pooled proof wins.

[Role implementation](src/main/java/genesis/Role014.java) · [Experience probe registration](V014_EXPERIENCE_ADDENDUM.md) · [Self-guided self-play](https://arxiv.org/abs/2604.20209)

## Realized cycles

Each of two independent internal cycles proposed 64 screened questions and tested 32 guide-selected and 32 uniformly selected questions. Every arm verified zero independently proposed conjectures. Finite probes found one sampled counterexample in the first pool and four in the second. The adaptive pass formed 16 distinct weakened-premise questions from the verified forward library. All exhausted the proof budget. Neither guided selection nor feedback from the forward library yielded independent proof acquisitions on these panels.

The corpus absorbed the verified forward artifacts with their receipts and dependency provenance. No cycle-two weight update was admitted under the downstream usefulness condition. The separately qualified policy-learning trial used proof-backed teacher-withheld exercises instead of this unplanted stream.
