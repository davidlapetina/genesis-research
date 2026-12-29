# v0.22 experience acquisition and replay

The engine invokes the frozen v0.21 proof-first generator and typed neural decoder through a narrow adapter. The frozen engine, checkpoint and original artifacts remain immutable. Java owns the branching and cost ledger. The pinned Lean verifier owns the mathematical admission decision.

## Typed trajectories

The discovery process receives typed goals, the current program and independently checked starting premises. Hidden teacher programs are used by the factory for constructing and verifying proof-backed exercises and by the teacher-supervision comparison. The learner visits states using frozen neural proposals. Each sampled root can be restored and replayed from up to three distinct proposals under the same continuation deadline. Accepted transitions record their before and after checkpoints. Failed actions, bounded noncompletion and admitted results remain separate fields.

Replay eligibility requires a complete independently certified action path. Each different productive action contributes its own supervised example, including at a state with multiple successful actions. Repeated encoded copies are deduplicated. A verified proof root does not imply necessity of its actions. Independently closed scoped deductions receive their own certificate when supported. These deductions and independently proven auxiliaries remain diagnostic in this campaign. The verified root paths are the positive update source. Any failed-search partial result keeps its original outcome.

The exact proof and its declared mathematical context are verified by Lean, including any hypothetical intermediate theorem admitted during exploration. Assessment arms share a strict elapsed-time budget, including native verification. Proof-step and model-call counts are descriptive alongside elapsed time. The frozen auxiliary invention operation has a separate time bound. It is eligible in acquisition and excluded from every wall-matched assessment arm.

## Update and curriculum

All three treatments load v0.21 model weights and clear optimizer moments and update age. A historical half-batch includes one example per recursive family at every step. The other half contains teacher derivations or learner-acquired alternatives. A fixed sequence of common bins matches task class, total sequence length and labeled target length. This equalizes the scheduled optimizer updates, labeled tokens, total sequence lengths and padded attention work. Matching restricts the data to examples with a counterpart in both sources.

The uniform experience arm samples uniformly within these bins. The adaptive arm has a positive uniform component and can alter the within-bin mix through proof completion changes measured on independent training-side programs. Validation and prospective assessment are outside curriculum selection. A separate conjecture probe combines frozen typed generation with observed competence, expressions from verified exploration and a response to certified refutations. Refutations enter the skeptic record only.

Evaluation loads committed checkpoint hashes. A separate unplanted diagnostic generates neutral-prompt typed conjectures from the frozen model in fresh programs. Proof-backed and unplanted outcomes appear in separate tables. Neither diagnostic alters weights or mathematical memory.

## Reproduction

Run from the repository root with Java 21, the existing DJL native cache and the pinned Lean installation.

```sh
bash scripts/v022-study.sh build
bash scripts/v022-study.sh runs/v022-experience prepare
bash scripts/v022-study.sh runs/v022-experience controls
bash scripts/v022-study.sh runs/v022-experience run
bash scripts/v022-study.sh runs/v022-experience final
python3 scripts/v022-report.py runs/v022-experience
```

Per-target records and per-world receipts support resumption. An interrupted update can replay deterministically and compare an existing checkpoint's hash. A native wall deadline can vary with scheduling. Preserve the observed certificates, costs and statuses when comparing replays. Use a new run directory to reproduce a sealed run. Do not write to the historical v0.21 directory.

A control smoke encountered a verifier directory creation error before completing its first trial. The native audit now writes inside the allocated trial directory. Subsequent control outcomes use the corrected path. Full comparison snapshots generated during the control phase are preserved. Later comparisons retain compact action ledgers; acquisition keeps full snapshots in lossless compressed files.
