# v0.16 neural abstraction selection

The selector uses a separate copy of the frozen v0.15 transformer and the same vocabulary. An adapter serializes the goal, local hypotheses, candidate contracts and proof rule shape. Candidate addresses are resolved dynamically outside the vocabulary. The prediction is a supervised validity score. Independently verified procedure applications are positives, deterministic nonmatches are negatives, and censored cases are excluded. The learned score orders candidates before the existing typed matcher; neither weights nor symbolic labels admit proofs.

The training set contained 29 positive pairs from 11 lineages across equality and predicate mechanisms, and 528 deterministic nonmatch labels. Thirteen validation goals had a verified candidate. The fixed 192-update schedule chose step 48 on validation evidence. On the separate test, the learned ordering found 13 proofs in 48 goals. Both the original library order and specificity ordering found six at three matching checks per goal. Against specificity, the net gain of seven comprised nine gains and two losses, with a descriptive lineage bootstrap interval of 6.25 to 25.0 percentage points. The neural policy made 559 transformer calls, spent 1.83 seconds of scoring CPU and needed 122 matching checks versus 141 for specificity.

This is a ranking result at a fixed check allowance. It does not establish that the additional neural scoring saves time or beats a symbolic arm that spends the same resources on more matching. Independent proof certificates establish the qualified hits. Neural premise synthesis, interpretation generation and open-ended composition remain unevaluated.

[Registration](V016_NEURAL_REGISTRATION.md) · [Checkpoint selection](runs/v016-amplification/selector/curve.json) · [Evaluation evidence](runs/v016-amplification/selector/assessment.json)

An exploratory exhaustive replay over the same symbolic candidates found 21 of 48 proofs using 434 checks and 6.58 milliseconds of logged matcher wall time. It used the existing audited candidate dockets. Together with the neural scoring cost, it argues against an end-to-end leverage claim for this learned selector.
