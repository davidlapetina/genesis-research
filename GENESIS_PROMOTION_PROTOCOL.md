# Genesis v0.5.1 promotion protocol

A promotion changes the authorized policy for the next cycle. The default is the pinned symbolic policy `procedural-family-1-size`. Historical confirmation and aggregate-only APIs are read-only evidence and cannot set the new active policy. A registered plan version 2 supplies the expected core and Observatory JAR hashes, exploration and planned evaluation families with seeds, equality frontier width, proof-work cap, resource caps and minimum components and distinct starts.

## Ordered lifecycle

| Phase | Evidence required to finish |
| --- | --- |
| Explore | Approved executable and prior authorized live ledger head. Atomic epoch intent, checked final journal checkpoint and model-bound request and choice if a learned policy is already authorized. |
| Experience | Independently replayed exports and counterfactual receipts, with immutable dataset files and branch membership. Archived bootstrap data enters at its pinned hash. |
| Screen | Actual evaluation families must exactly match the prospective plan. Reconstruct whole connected components from trajectory, snapshot, family, action and dependency keys and exclude historical or training exposure. Match the fixed frontier width and proof-work cap. The lock lists individual branch digests. |
| Train | Reconstruct dataset membership and reward labels. Check distinct novel states against prior model exposure, require two new action-key components and multiple action encodings, and require adequate independent evaluation. Empty novelty produces `TRAINING_SKIPPED / NO_NEW_ELIGIBLE_EXPERIENCE`. Independent evaluation deficiency prevents autonomous fitting and promotion. Controlled historical retraining is separately labeled in checkpoint initialization metadata. |
| Evaluate | Freeze validation selection and candidate weights, exact incumbent or symbolic version, ancestry, prior policy decision, dataset, lock, protocol, baseline roster, and budgets. Independently re-infer policy choices from the checked weights on the locked rows. Compare saved choices and aggregates against that replay. |
| Report | Publish the decision and reporting artifacts. The Observatory receives completed data only, and its content cannot affect the policy choice. |

## Decision rule

`Promotion.replay` checks the registered binding and independently regenerates the policy choices and metrics. It compares all persisted reporting fields that drive the evaluation, excluding only volatile inference instrumentation. `Gate.adjudicate` then recomputes counts, utility and work from the locked observations and re-derived selected action indices. It consumes no caller-supplied aggregate metrics.

The required baselines are interest and size ordering, plus the active incumbent if learned. Use the first occurrence of a mathematical snapshot in lexical branch-path order. All registered families must appear and the deduplicated cohort must meet the independently connected component and distinct-start minima. The candidate must beat every declared baseline on both primary admissions and summed utility over the same starts. It must avoid primary-admission regression in every component and match or improve interest on symbolic work and recorded branch time per admission. The comparator evaluates primary and continuation work from the original branch receipts. Missing, unresolved, invalid or contradictory evidence cannot promote. An integrity error stops the transition.

The exact selected weight hash, checkpoint ancestry and available evidence are distinct from the ordinary public experimental `policy-commit` command. An autonomous run only commits a choice from its currently authorized checkpoint and reconstructs that choice on resume. A successful manual commit does not grant authorization to a future autonomous run.

## Restart and provenance

The run manifest anchors the phase chain. A phase receipt contains the previous receipt hash and exact artifact digests. Every skipped phase is checked again. The learner validates independently reconstructed training membership and the evaluation lock on resume. It recomputes the allowed active transition in order and checks saved decisions against that result. Existing directories without valid product seals cannot skip a product. Checkpoint publication stages weights, metadata and its receipt together. A stray incomplete staging directory has no authorization. Local file permissions and a separately retained plan are part of the authority boundary described in [trust boundary](GENESIS_TRUST_BOUNDARY.md).

Matched branch timing differs from cold pipeline latency. The current gate addresses the former and records the relevant registered budgets. A prospective, cluster-powered efficacy and cold-time study is a separate open action. The original v0.5 rejected candidates can be reprocessed with `historical-review`. That command recomputes the old evidence and has no path to change an authorized policy state.
