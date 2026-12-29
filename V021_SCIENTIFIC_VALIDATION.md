# v0.21 The Mathematical Agent validation

Genesis trained an interactive mathematical policy from randomly initialized weights and deployed the selected checkpoint in the local Research Laboratory. This is a developmental demonstration of supervised mathematical action learning and multistep proof construction.

## Corpus and training

The factory independently verified 357 distinct derivations across separate fitting, validation and development programs. Of these, 289 were fitting roots, with 313 distinct encoded state–action–successor records and 2,417 supervised sequences. Validation and development each contained 34 complete teacher derivations. The corpus includes nine recorded mechanisms, including nested list or tree accumulator induction, induction with two tree hypotheses, scoped conditional composition and constructive witnesses. The 2,000-root and 20,000-transition collection targets were not reached. A separate twelve-program scientific reserve was committed and remained unopened.

Counterfactual necessity was not an admission criterion. [Trajectory labels](runs/v021-agent/trajectory-labels.json) keep native mathematical validity, complete proof status, symbolic work, observed lemma use, paired leverage and withholding status separate.

The 126,464-parameter DJL/native PyTorch model was initialized from scratch and ran 512 supervised updates. Checkpoint selection used only independently verified validation proofs. The earliest best checkpoint was at update 128, with 6,764 emitted target tokens trained. Lower validation token loss at update 512 coincided with fewer verified validation proofs.

| Update | Small model verification | Wider model verification | Matched emitted training tokens |
|---|---:|---:|---:|
| 0 | 10/34 | 8/34 | 0 |
| 128 | 24/34 | 20/34 | 6,764 |
| 256 | 24/34 | 21/34 | 13,539 |
| 512 | 22/34 | 20/34 | 26,774 |

The auxiliary 263,424-parameter model used the same examples, order, update count and validation policy. Its selected checkpoint at 256 updates proved **19/34** development goals, versus **21/34** from the smaller model at its selected checkpoint. The wider model's lower token loss did not translate into better proof closure. This is a single-seed capacity comparison.

On validation action records, the selected small model predicted the teacher action type on **60/99**, versus **17/99** before training. Successor tokens matched **777/1,300** after training. The value decision matched **62/91**, versus **37/91** before training, with an observed Brier score of 0.266 versus 0.316 under the diagnostic target definition. These are prediction diagnostics. They do not determine whether an action or theorem is mathematically valid.

## Frozen development comparison

| Arm | Lean-verified | Attempted actions | Model calls | Fallback actions | Observed seconds |
|---|---:|---:|---:|---:|---:|
| Random legal proposal order | 22/34 | 412 | 0 | 0 | 15.31 |
| Optimized symbolic search | 19/34 | 443 | 0 | 0 | 13.58 |
| Untrained neural policy | 9/34 | 602 | 1,850 | 0 | 7.93 |
| Trained neural policy | 21/34 | 399 | 1,004 | 0 | 14.92 |
| Hybrid policy and symbolic fallback | 25/34 | 440 | 903 | 47 | 16.97 |

All arms received the same starting context and action/path caps. Their native calls and actual model/search costs differed. The elapsed totals are descriptive measurements from parallel local runs. They do not establish matched-CPU savings. The selected trained policy gained 12 paired goals and lost none against initialization. Its development outcome was one proof below random legal proposal order. The hybrid improved by three proofs against that random arm, with a descriptive lineage-resampled interval from **0 to 17.14 percentage points**. The sealed evaluation remained unopened.

The trained-only arm independently closed all six nested list and tree fold goals in development. It did not close the witness goals. Its longest verified development proof used six actions. A Laboratory smoke test ran the selected trained checkpoint on an external list-fold goal and retrieved a six-action audited certificate.

## Progressive levels

| Level | Decision |
|---|---|
| L1 · Valid action learning | **Demonstrated in development.** Independently verified executions and improved action prediction and proof completion relative to initialization. |
| L2 · Multistep proof completion | **Demonstrated in development.** The trained policy closed nested recursive goals with explicit Lean certificates. |
| L3 · Previously unseen problems | **Demonstrated within the development grammar.** The trained policy proved 21 of 34 exactly screened development targets. Broader scientific generalization remains unqualified. |
| L4 · Useful auxiliary invention | **Unqualified.** The typed invention action ran, but no model-proposed auxiliary theorem was admitted and used in a later verified proof in the matched comparison. |
| L5 · Later use of acquired knowledge | **Conditional GO within a shared recursive program.** Replayed and independently rechecked agent proofs enabled 6/12 selected later goals. Withholding those facts yielded 0/12. Each gain depended on its newly admitted theorem. |
| L6 · Autonomous weight improvement | **Unqualified.** The bounded self-play probe filtered five outputs and independently refuted seven. It yielded no positive proof trajectory for supervised replay, so the weights stayed frozen. |

The knowledge probe was registered separately after development outcomes to select cases where the agent had already acquired the prerequisite proof. It measures the consequence of later access in those cases. It does not show generalization into a different mathematical environment or weight-based self-improvement.

Historical reserves and the v0.20 decision remain preserved. No reinforcement learning or promotion was performed.

[Development metrics](runs/v021-agent/analysis.json) · [Selected checkpoint record](runs/v021-agent/model/selected.json) · [Knowledge withholding](runs/v021-agent/knowledge-withholding/results.json) · [Bounded self-play](runs/v021-agent/self-play/results.json)
