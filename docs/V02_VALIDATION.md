# Genesis v0.2 research validation

## Outcome

Genesis completed three consecutive exploration epochs under a reproducible profile. Lean accepted 3 generated definitions and 18 theorems. Six proofs directly reused verified theorems from earlier epochs. The exported corpus passed an additional Lean kernel check. The machine-readable dataset contains 233 decisions, including unsuccessful and redundancy-filtered attempts.

Batch restoration reduced the wall time to recheck the same 21-declaration prefix from 8.973 s to 0.543 s. The matched discovery comparisons found no increase in verified theorem count or structural theorem diversity from the portfolio or interest weights tested here. Interest ranking shifted search toward larger statements and reduced actual lemma reuse on this seed.

## Implementation and verification

- The versioned search profile controls the seed, grammar bounds, proposal caps, complexity growth, proof work, interest weights and restoration strategy. Compositions are built from generated function applications in the existing unary universe.
- The proof portfolio uses reusable rule-head indexes, goal-relevance ordering and alternative traversal orders for normalization and induction. A consistent structural substitution into an already verified theorem can reject a specialized duplicate before normalization. Structural canonicalization also removes orientation and variable-renaming duplicates.
- The graph derives from the verified ledger and retains evidence for candidates, proofs, discarded attempts and counterexamples. It supports dependence and reverse-dependence traversal, influence counts, lineage, depth and timelines.
- Batch restoration re-elaborates ordered declarations in a fresh native Lean process and checks every recorded audit. A failed or missing audit prevents the batch from hydrating the trusted context. New submissions still run through the per-candidate Lean gate.
- Dataset schema 1 exports state snapshots, candidate expressions, queue size and sampled alternatives, proof strategy, lemma selection, verifier outcomes, cost, raw scoring features and retrospective reuse. Validation checks original journal links and the referenced artifacts. The manifest binds the profile and dataset to a universe and snapshot.

| Command | Observed result |
| --- | --- |
| `mvn -o package` | 10 JUnit tests passed. A mixed valid/invalid batch test confirmed that no declaration from a failing batch becomes trusted. |
| `bash scripts/smoke.sh` | The v0.1-style standalone run and resume agreed on 370 events, two definitions and 40 audited theorems. |
| `bash scripts/universe-smoke.sh` | Cross-session reuse, corruption and timeout boundaries, isolation, duplicate promotion prevention and equivalent resume all passed. |
| `bash scripts/lean-test.sh && node prototype/reproduce.mjs` | Native negative fixtures passed. Lean audited both definitions and all 40 historical theorems. |
| `bash scripts/v02-smoke.sh` | Three matched runs, interest-profile resume equivalence, three completed epochs, graph traversal, dataset validation and corruption rejection, batch-versus-serial recheck, and final Lean export check passed. |

The full v0.2 run is in `runs/v02-SWxSotsu/`. The standalone, persistence and reference regressions are in `runs/smoke-hH5iX0Qx/`, `runs/universe-smoke-CjNCDo4E/` and `runs/reference-fVLPka/`. The research profile also paused at eight decisions and resumed to twelve in `runs/v02-research-profile/`, with two verified definitions and one theorem at that checkpoint.

## Matched exploration results

Three fresh universes used seed 0, the same grammar and time ceilings, 22 committed decisions each, and a 384-step cap per proof search. Each reached 18 proof searches. The proof comparison changes the strategy only. The ranking comparison changes the ranking only. Times are observed work, while the decision count and cap are controlled budgets.

| Profile | Verified theorems | Distinct theorem shapes | Redundancy-filtered | Unproved | Audited lemma-use edges | Mean expression nodes across accepted declarations | Symbolic work steps |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Normalization + size | 7 | 7 | 8 | 3 | 6 | 6.625 | 264 |
| Portfolio + size | 7 | 7 | 8 | 3 | 6 | 6.625 | 407 |
| Portfolio + interest | 7 | 7 | 2 | 9 | 0 | 9.125 | 583 |

The portfolio found one exact verified instance that normalization had classified by rewriting. It took more symbolic work, with equivalent output on the measured utility and diversity counts. The interest run encountered six fewer redundant conjectures and six more unresolved ones. Its larger statements did not improve the tested reuse or diversity measures. These are negative results for the tested weights and portfolio at this stage on this seed. The underlying reports are `proof-comparison.json` and `ranking-comparison.json`.

## Cumulative growth and dependence

The portfolio + size run grew from 9 to 13 to 21 admitted declarations across the three epochs. The final corpus has 17 operator-renamed theorem shapes and four concept combinations. Six theorems mention multiple generated concepts. Twelve proofs directly use earlier theorems and six cross an epoch boundary. The graph contains 615 nodes and 1,249 edges, with maximum dependency depth 4 in its declared convention.

In epoch three, `Genesis.t12` proves `f35 U.z x = f4 x x`. Its checked proof cites epoch one's `Genesis.t4`; Lean reports dependencies on both generated functions and the earlier theorem. See event 160 in `growth-export/ledger/000000000160.json`. Separately, `f13` was generated using `f4` in its recursive step. The most-used lemma was `Genesis.t4` with nine direct audited uses.

Before proof search, the frontier suppressed 5,942 alpha/orientation duplicates and 81 previously settled equations across observed round queues. These counts describe pair proposals, including repeated occurrences. Of 233 committed decisions, 157 were classified redundant after selection, including 44 exact verified instances. Twenty-three were unresolved and 32 definitions were empirically filtered. No submitted declaration was rejected or timed out in this bounded growth run. Redundancy classification does not establish semantic completeness.

## Performance

| Rechecked prefix | Serial wall | Batch wall | JVM heap after serial | JVM heap after batch |
| --- | ---: | ---: | ---: | ---: |
| 10 declarations | 4.014 s | 0.428 s | 141.7 MiB | 141.7 MiB |
| 21 declarations | 8.973 s | 0.543 s | 145.7 MiB | 146.7 MiB |

The frozen corpus benchmark measured 115 ms to load and validate the ledger and artifacts, including 14 ms for reading and checking the checkpoint projection. At 21 declarations, the batch source took about 0.50 ms to reconstruct and write, and the Lean subprocess plus audit validation took about 542 ms. These are wall-time samples from one benchmark with serial run first for each prefix. Heap readings are point samples from one JVM and are sensitive to garbage collection. They do not measure peak native Lean memory.

In the growth journal, 198 proof searches took 31.9 ms inside Java, including 15.2 ms for retrieval and matching. That is approximately 6,211 proof searches per second for that phase. Lean verification took 9.60 s across the submitted declarations. Logged action time averaged 464 ms per verified discovery, excluding startup and earlier-corpus restoration. Thus Java search throughput and full experiment throughput have different denominators. The exact timing and memory readings are in `restore-benchmark.json` and `growth-export/metrics.json`.

## Provenance and training readiness

- The archived engine SHA-256 is `78342416dc939ef0bcbd6307d79f41a13c7a3ae28d18bbbaa546269e3c46e382`.
- The source checksum manifest SHA-256 is `c3a09e0df9ee36eb1f10e3b6515352c6a732691f02f1c5022bb2674801b29194`.
- The final corpus snapshot ID is `8eb913a89e9d530e54c68f05bdfc6465240d08b356a003f9046d69b50d23ad74`.
- The `training.jsonl` SHA-256 is `ec7ef513598817e30c7c1584c60934c942b41bcdd30d3050421bc54cda8569fc`.

The dataset is ready for parser and feature-pipeline prototyping. Its 233 rows include only 21 verified discoveries from one shallow universe, and near-equivalent expressions recur across attempts. It is too small and correlated to assess learned proof search. A training evaluation would need broader independent seeds, held-out structural families and proof graphs, and measurements at larger corpus sizes. External assessment can consume exported artifacts separately. This milestone used only self-generated data and the pinned Lean foundation.

Restoration still replays the active epoch, and the graph is a memory-resident projection. The current benchmark covers 21 declarations and offers no scaling claim for large corpora. The unary binary-function grammar limits the generalization evidence to structural instances and variable coverage. The reward and length signals measure heuristic properties. A broader search and held-out comparisons are needed to test mathematical utility.
