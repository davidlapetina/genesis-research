# Genesis v0.4a validation

The first Genesis policy trained from random initialization on Genesis-generated counterfactuals. It passed the engineering checks for checkpoint resume, masked inference, Java integration and independent Lean verification. It did not improve the number of verified discoveries over the interest heuristic on the locked family. The symbolic engine remains the default.

## Dataset correlation

The archived v0.3.1 collection had 10,000 decisions and 2,604 canonical encodings. Exact local AST serialization found 7,311 repeats. Binder-only normalization found 81 equality classes containing distinct raw equations among 8,007 equality rows, with 86 extra raw equations differing only by binder names. Broader canonicalization found 302 classes with multiple raw trees and 7,396 repeated encodings. Replacing generated symbol fingerprints with a single placeholder found 9,457 repeats under a coarser shape diagnostic. The latter is a measure of structural similarity.

There were 376 canonical declarations independently verified across universes, 115 shared audited dependency fingerprints and 1,721 shared audited statement–dependency pairs. Whole action sequences were distinct in all ten universes. Substantial content overlap occurred inside different trajectories.

| Action | Decisions | Outcome | Decisions |
| --- | ---: | --- | ---: |
| Prove equality | 8,007 | Verified | 1,320 |
| Define recursion | 1,656 | Redundancy filtered | 5,792 |
| Lift | 121 | Unproved | 1,342 |
| Function | 62 | Empirically filtered | 1,239 |
| Relation | 53 | Evaluation bound | 285 |
| Witness | 49 | Counterexample | 20 |
| Fold | 40 | Unknown | 2 |
| Data | 12 | | |

The original group of four was U1, U4, U7 and U10, which shared recursive structure policy 1. U1 and U4 shared 1,733 lineage keys, of which 124 were associated with verified decisions on both sides. For example, key `02adf02c…` was tied to verified equality and a lift in one universe and verified equality and a function in the other. The group of six was U2, U3, U5, U6, U8 and U9, spanning policies 2 and 3. U2 and U5 shared 995 keys, with 144 associated with verified decisions in both. The smaller U2–U3 bridge shared five keys, including the verified generated datatype at `63d500fb…`, as well as a proposed recursive definition at `86c6e244…` filtered in one universe and eventually verified in the other. The pairwise audit records all connecting keys, statuses and action types. Shared foundational declarations and common search rules are legitimate experimental controls. The grouping uses generated content and lineage. Canonical matching measures equivalence under the recorded structural encoding. It cannot certify absence of semantic equivalence between differently encoded theories.

## Procedural collection and partitions

Twelve structural configurations can be generated with a seed and variant. The pilot used variants 0, 1, 4, 6, 8 and 11, seeds `6143 + 811 × variant` and two epochs per universe. The declared biases vary constructor signatures, recursion and base depths, available arities, search transformation order, quantification, predicate conjunction and expression budgets. Generated type relations use a quantified proposition linking payloads of previously admitted types. Each universe retains its own audited corpus and records the foundation digest, structural fingerprint, seed-derived provenance and profile. Variant 4 independently admitted the generated types `c1005` and `c1006` and the relation `c2011` between their unary constructors in its exported corpus.

The campaign produced 542 original ledger decisions, 465 unique encodings and 119 unique state hashes. The counterfactual pilot restored five verified prefixes per universe. At each prefix it ran all 14 offered legal equality goals on independent forks and recorded an explicit masked slot with no outcome. The 420 measured primary trials represented 159 distinct actions. There were 50 verified outcomes, 340 redundancy rejections and 30 unproved outcomes. None produced a counterexample in this particular frontier, although the archived ledger contains 20. A fixed continuation used the same goal across actions from a prefix. A new lemma earned reuse credit only if Lean reported its use in the continuation proof. Each trial had a 384-step proof budget, bounded finite evaluation, a 20-second search deadline and a 5-second Lean check deadline.

| Partition | Variants | Groups | States | Trials | Verified |
| --- | --- | ---: | ---: | ---: | ---: |
| Train | 0, 6, 8, 11 | 2 | 20 | 280 | 33 |
| Validation | 1 | 1 | 5 | 70 | 10 |
| Locked test | 4 | 1 | 5 | 70 | 7 |

Group assignment used variant signatures before training. Whole universes were linked by their structural family, trajectory equivalence keys, candidate and continuation encodings, proof dependencies and shared corpus snapshots. The dataset builder verifies the source frontier and recorded candidate source hashes and rejects masked labels and unverified admissions. The training command only opens training and validation rows. Locked scoring requires the checkpoint selected by a validation-only manifest. Partition hashes and raw branches are retained for independent audit.

A second bounded collection used variant 0 at seed 7152 and variant 4 at seed 10396. The initial counterfactual pilot found 251 structural keys across action encodings and audited dependency fingerprints in 6,600 proof steps. The additional 140 branches added eight new snapshots and six new keys relative to the pilot in 2,313 proof steps. The rate fell from 38.0 to 2.6 new keys per thousand proof steps. This experiment stopped after that replication. More epochs under the same grammar have low measured marginal value.

## Model lifecycle and Level A engineering

The 133,991-parameter CPU PyTorch model encodes canonical typed equality terms and verified context separately using hashed tokens, learned embeddings and one-dimensional convolutions. Each action combines those encodings with term size, binder count and concept count. A hard mask excludes invalid actions from ranking and value pooling. Supervision consists of pairwise ranking by observed branch utility and heads for proof construction, Lean success, symbolic work, audited reuse and utility. The state head estimates mean observed frontier utility. Unknown actions are excluded from supervision. The reward credits verified mathematical work, concept coverage and subsequent audited reuse, with a work penalty. The measured rollout horizon is one continuation.

The initialization seed was 404, with PyTorch 2.11.0, Python 3.13.9 and AdamW at 0.002. Epoch 12 was selected by mean validation action utility (0.725073 versus 0.724969 at epoch 6), despite higher validation loss (2.148779 versus 1.171479). The checkpoint stores architecture, corpus snapshot hashes, dataset checksum, initialization, training settings, metrics, and parent weight hash. Six epochs plus six resumed epochs yielded a weights and optimizer file byte-identical to 12 uninterrupted epochs with matching metrics.

In five Java inference reruns on engineering states the checkpoint selected three independently verified primary proofs. Direct Lean `--trust=0` rechecks accepted all three with an empty forbidden dependency and axiom set. Java rejected a masked response and a tampered snapshot. The source checkpoint hash was identical before and after the integration exercise. In-sample ranking results are engineering diagnostics.

## Levels B and C

**B, within family.** The variant 0 replication yielded five candidate states. One shared its exact snapshot with the pilot. At width 14, masking 56 previously observed goal encodings or lineage keys across the remaining four left fewer than two novel legal choices in every state. A follow-up widened the frontier to 32 at those same prefixes without retraining. The stricter overlap filter masked 78 options and retained 50 eligible primary trials across four states. Of these, 48 were redundant and two unproved. All five selectors produced zero verified primary discoveries. Neural choices used 16 proof steps against interest ordering's 22 on these four states, with no discoveries to assess efficiency against. The widened run added 26 structural keys at 3,935 proof steps without adding snapshots. It improved coverage and yielded no evidence of improved discovery.

**C, cross family.** The selected checkpoint was frozen before scoring variant 4. In the second seed of variant 4, no candidate, continuation, audited dependency or source trajectory key intersected the train and validation exclusion set. Both evaluations used real branch results beginning from identical snapshots and caps for each selector. The random comparison used seeds 17, 71 and 443. The v0.2 reference applies its size ordering to the available equality frontier and shares the same branch solver as every other selector. This controls for proof-search differences and covers one-step selection rather than a full v0.2 campaign.

| Selector | Primary / follow-up verified, first seed | Steps / ms, first seed | Primary / follow-up verified, second seed | Steps / ms, second seed |
| --- | ---: | ---: | ---: | ---: |
| Random, range | 0 / 1 | 60–94 / 551–575 | 0–1 / 1 | 74–98 / 456–501 |
| v0.2 size order | 0 / 1 | 58 / 569 | 0 / 1 | 72 / 443 |
| Interest heuristic | 1 / 1 | 86 / 965 | 1 / 1 | 100 / 849 |
| Ridge on action and state features | 1 / 0 | 59 / 550 | 1 / 0 | 73 / 435 |
| Neural policy | 1 / 1 | 68 / 1,132 | 1 / 1 | 82 / 1,005 |

Each seed had five starts. Neural, ridge and interest all had a primary proof success rate of 20% in both. Neural and interest produced two distinct verified expression shapes per seed. The two had maximum verified dependency depth two and no audited reuse of their newly selected lemma in the fixed continuation. Neural choices took fewer symbolic steps than interest in both seeds (34 vs 43 and 41 vs 50 steps per verified declaration including continuation), while measured branch time was higher (566 vs 482.5 and 502.5 vs 424.5 ms per declaration). Branch time includes finite checking, symbolic search and Lean verification, and excludes restoration, inference and frontier generation. Timings are single observed measurements and sensitive to process startup and concurrent load. Generalization is outside the equality-only action set, so this experiment measured zero successful generalizations.

This supports a working group-isolated comparison with negative evidence for promotion. It covers one held-out family across two seeds, and the structural audit cannot decide general semantic equivalence. There is no credible positive claim of cross-family learning or within-family improvement. The first model’s performance on other action types, future epochs, abstraction and long-term reuse remains unknown.

## Reproduction and artifacts

Use Java 21, Lean 4.19.0, a Python environment with the pinned CPU PyTorch dependency, and the repository commands in the README. The archived runs keep the exact generated Lean sources and cohort manifests. Fresh runs receive new universe UUIDs, and OS scheduling changes measured times. Checkpoint replay is byte-identical on the same recorded dataset in the tested environment.

- Pilot and dataset under `runs/v04a-pilot-A8uBHiBW`. Dataset manifest SHA-256 `3590420cf6d91256ae5aa2eb1c1c5f4fc33f1bea8446231178a2b2287c4658ef`.
- Selected weights at `checkpoint-12/weights.pt` under the pilot. SHA-256 `b02749896ebe31e8eb81de182b6332fc81db1f951c7f3062220ae0f14cab9c89`.
- Executable SHA-256 `b2b32edb391ce7c4ce79417fd3f487819685ea90b75fbeb9e98c747cecc654c9`. The source digest manifest records the working tree used for the experiment.
- Archived correlation analysis at `runs/v04a-correlation/diagnosis.json`. Replication source data under `runs/v04a-family-replication` with comparisons in the pilot's `replication-evaluation.json`.
- Java engineering audit under the pilot's `engineering-dS12Hd8c`. Test, validation and engineering comparisons and hashes are linked from `checkpoint-12/evaluation-manifest.json`.
- Historical JS baseline reproduction, 13 Maven/JUnit tests, native Lean trust tests, the v0.1–v0.3 smoke scripts, the v0.3 policy study and the v0.3.1 A–G campaigns passed. Native Lean loaded the final exported corpus of all eight procedural universes with `--trust=0`.
