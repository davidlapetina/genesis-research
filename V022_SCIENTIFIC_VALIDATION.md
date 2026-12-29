# v0.22 scientific validation

## Frozen comparison before updates

Each arm had the same 1,600 ms per target on 42 freshly screened proof-backed goals from 16 definition programs. The timer covered neural inference, symbolic proposal and fallback work, invalid actions, and native proof verification. Each solve required a complete Lean certificate and dependency audit before the deadline.

| Method | Verified targets |
|---|---:|
| Random legal search, seeds 31, 83, 149 | 33, 28, 26 of 42 |
| Optimized symbolic search | 39/42 |
| Frozen v0.21 neural search | 25/42 |
| Random legal search with shared symbolic fallback, seeds 31, 83, 149 | 40, 39, 39 of 42 |
| Frozen v0.21 neural search with shared symbolic fallback | 38/42 |

The neural portfolio gained 13 proofs over frozen neural search alone. The random portfolio reached at least 39 on each seed. The control evidence does not establish a learned-guidance advantage.

## Experience and controlled training

The frozen agent yielded 65 independently verified target proofs across 90 fresh proof-backed acquisition goals and four definition families. Sixteen goals had at least two productive first actions. The system retained 191 distinct positive action and successor sequences. The separate teacher pool supplied 522 sequences. Lean verified 36 scoped intermediate deductions, including four from rollouts that did not close the original target. The eight competence-conditioned training-side unplanted conjectures were certified refutations and remained separate from positive proof training.

All treatment arms continued the same v0.21 weights for 96 optimizer updates with fresh Adam state. Each consumed 384 balanced historical samples and 384 treatment samples. The schedule matched 5,111 labeled target tokens, 29,326 input tokens and 5,346,496 padded attention positions. It covered 112 distinct teacher, 132 uniform experience and 131 adaptive experience treatment sequences. Each arm attained 18/28 validation proofs at step 32 and 20/28 at steps 64 and 96. All three selected step 64 by the registered earliest-best rule. The adaptive policy's independent training-side probe measured 22/33 at baseline, 21/33 at step 32, and 22/33 at step 64. Assessment outcomes remained closed through checkpoint selection.

## Prospective assessment

| Method | Verified targets | Paired change against frozen v0.21 | 95% program-block interval |
|---|---:|---:|---:|
| Frozen v0.21 neural search | 44/67 | — | — |
| Continued teacher supervision | 46/67 | +2.99 pp | 0.00 to 7.14 pp |
| Uniform verified agent experience | 46/67 | +2.99 pp | 0.00 to 7.14 pp |
| Adaptive verified agent experience | 47/67 | +4.48 pp | 0.00 to 11.27 pp |
| Optimized symbolic search | 62/67 | — | — |
| Random legal search, seeds 31, 83, 149 | 46, 45, 48 of 67 | — | — |
| Random plus symbolic fallback, seeds 31, 83, 149 | 64, 65, 64 of 67 | — | — |
| Frozen neural plus symbolic fallback | 64/67 | — | — |

The intervals resample all targets in a definition program together across 24 independent screened programs. Uniform experience and teacher supervision solved the same goals. Adaptive replay added one paired proof over each, a difference of +1.49 pp with a 95% interval of 0.00 to 4.62 pp. The control demonstrates that the task permits much higher coverage without a learned update. The 44/67 frozen neural result leaves room for the primary effect threshold.

On the separate historical validation diagnostic, the frozen policy proved 24/34 and each update proved 25/34. Each retained the 24 earlier successes. This is retention on the established validation grammar. On the separate prospective unplanted panel, all 12 conjectures were independently refuted by the skeptic. None of the four weight conditions proved any of them. The generator and skeptic experiment therefore supplies negative examples and no positive discovery evidence. The two acquisition-side auxiliary invention attempts remained unresolved. Verified scoped facts and successful proofs show useful supervision was available, while newly invented useful lemmas remained unqualified.

## Search work

| Neural-only condition | Model calls | Attempted actions | Recorded inference work | Wall seconds | Native verification seconds |
|---|---:|---:|---:|---:|---:|
| Frozen v0.21 | 22,260 | 10,427 | 45,285 | 27.516 | 22.431 |
| Teacher supervision | 16,458 | 8,491 | 37,156 | 26.335 | 22.769 |
| Uniform experience | 14,218 | 7,293 | 32,904 | 27.699 | 24.503 |
| Adaptive experience | 14,071 | 7,213 | 32,560 | 26.434 | 23.398 |

All four conditions completed 12 proofs of at least five actions. The experience treatments used fewer model calls and interpreted proof actions. The modest elapsed-time differences include native verification and do not establish an end-to-end computational advantage over the non-neural portfolio. The best non-neural portfolio covered 65/67 in 32.438 aggregate seconds. In acquisition, 97 of 222 controlled alternatives closed the goal. The 125 unresolved alternatives carry an unresolved search label and were excluded from positive proof-path supervision. Across the acquired search traces, 250 induction or generalized-induction actions were rejected by the interpreter.

## Decisions

| Question | Decision |
|---|---|
| Can the frozen learner acquire auditable reasoning trajectories and alternatives? | **GO.** The acquisition threshold was met across four recursive families. |
| Does uniform experience replay satisfy the preregistered neural improvement gate? | **NO-GO.** +2.99 pp, with a lower interval bound of zero. |
| Does agent experience outperform matched ordinary supervision? | **NO-GO.** Uniform replay and supervision solved identical targets. |
| Does adaptive selection provide a qualified advantage? | **NO-GO.** The one-goal gain remains inconclusive. |
| Is the portfolio advantage attributable to learned guidance? | **NO-GO for that claim.** The strongest random portfolio covered 65/67, versus 64/67 for the frozen neural portfolio, and all three random portfolios exceeded the neural portfolio on the initial control cohort. |
| Did the study demonstrate independently discovered useful lemmas or unplanted proofs? | **Unqualified.** The attempted inventions remained unresolved and the prospective skeptic certified 12 refutations. |

Preserve the learner-driven experience records and proof verification. Stop this replay recipe at the registered bounded campaign. The current result concerns the tested data, model and decoding regime. It provides no basis for reinforcement learning, renewed frontier distillation, promotion or publication.

[Registration](V022_RESEARCH_PROTOCOL.md) · [Methods](V022_EXPERIENCE_ARCHITECTURE.md) · [Limitations](V022_LIMITATIONS.md) · [Analysis](runs/v022-experience/analysis.json) · [Evidence manifest](runs/v022-experience/evidence.sha256)
