# v0.25 forensic diagnostic

**Decision.** The evidence does not justify a prospective scheduling experiment on the frozen candidate graphs. The stronger bottleneck in these cases was constructing a graph that makes independently provable prerequisites available to the lemmas that need them. Even when the missing tree edge was supplied, verification still exhausted the shared deadline.

## Fixed-graph scheduling comparison

The docket contains the eight already-open long-horizon v0.24 bidirectional cases, four sequence and four tree programs. Both arms used the authenticated v0.24 proof executor, the original graphs, identical memoization and rule-test limits, and 3,200 ms per graph execution. The comparator follows archived depth-first order. The alternative prioritizes plans with recorded prerequisites and visits children with more dependency alternatives first. Both assemble each proof context in its original declared prerequisite order. Two counterbalanced repeats used the same target per case. Graph generation and end-to-end fallback are outside both arms, so these results do not replace the historical v0.24 end-to-end outcomes.

| Order | Verified sequence replays / 8 | Verified tree replays / 8 | Proof attempts | Executor search, s | Verification phase, s | Total wall, s |
|---|---:|---:|---:|---:|---:|---:|
| Archived depth-first | 2 | 0 | 125 | 0.082 | 36.595 | 36.685 |
| Prerequisite-first | 0 | 0 | 145 | 0.073 | 41.359 | 41.440 |

Both verified archived-order replays came from the same sequence program. Prerequisite-first lost that case in both repeats and gained zero cases. The registered gate required at least two repeat-stable additional proofs including a tree proof, with zero repeat-stable losses. It failed. This is a result for the tested policies and graphs. Two repeats of one program do not provide two independent successes.

## Separating the bottlenecks

| Stage | Observed evidence | Interpretation |
|---|---|---|
| Identify useful statements | 27 of 28 reference auxiliary instances appeared in the v0.24 candidate pools. All 16 tree instances appeared. Sequence append-distribution appeared in 3/4 candidate pools and in 0/4 frozen graphs. | Broad statement generation was usually sufficient to expose these statements. Retaining them and connecting them to downstream obligations was harder. The missing sequence candidate remains a genuine proposal miss. |
| Independently prove the statements | All 16 fusion and append-distribution instances verified from the definitions alone. None of the 12 reversal and flattening instances closed alone. All 12 verified once supplied with the independently rebuilt append-distribution prerequisite. The executor verified all eight final targets with the previously rebuilt facts. | The relevant laws were provable with the current executor and suitable scope. This probe grants each attempt a separate 3,200 ms allowance and does not establish closure within one shared deadline. |
| Schedule and combine within the shared budget | All four tree graphs contained the flattening and append-distribution nodes, but every flattening node lacked the needed edge. Reordering the available plans gained no tree proof. | A schedule cannot pass a fact through a missing dependency under this executor's scope rules. Even with that edge repaired, there is a second bottleneck in total verification time. |

### Oracle edge diagnostic

After the unchanged-graph runs, an isolated oracle intervention added only the missing append-distribution prerequisite to the flattening plan on each tree graph. The prerequisite-first executor certified the flattening theorem through the added edge on **4/4** cases and reached final verification on **4/4**. All four final native checks timed out. The final calls ran for about **57–92 ms** before timing out, while successful final checks using the separately rebuilt libraries took **0.53–0.56 s**. The contexts of those final calls can differ, so this comparison describes the observed budget pressure and does not establish a minimum time requirement.

These are two distinct failure modes. Missing dependency edges blocked reuse in the frozen tree graphs, even though the relevant statements were already proposed. Adding that edge recovered the blocked intermediate proof, but the current graph traversal left too little time for final verification. The evidence supports investigating dependency construction and the number of native checks before proposing a prospective scheduler comparison. It does not show that the oracle edge is logically indispensable, or that a different schedule could never help.

## Reproduction and safeguards

Use a fresh output directory with the original v0.24 evidence locally available.

```sh
bash scripts/v025-forensics.sh build
bash scripts/v025-forensics.sh runs/v025-forensics-reproduction
python3 scripts/v025-report.py runs/v025-forensics-reproduction
```

The runner authenticates the archived trial index, verifier inputs and audited statement headers. It uses no reference proof body to generate any replayed proof. The oracle edge results are separate from the fixed-graph comparison. Prior decisions, weights, checkpoints and reserves remain preserved. No new targets, prospective campaign or training were opened.

[Protocol](V025_FORENSIC_PROTOCOL.md) · [Analysis](runs/v025-forensics/analysis.json) · [Detailed cases](runs/v025-forensics/cases.json) · [Evidence manifest](runs/v025-forensics/evidence.sha256)
