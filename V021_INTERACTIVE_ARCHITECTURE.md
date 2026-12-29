# v0.21 interactive mathematical agent

The Java environment exposes observation, legal action types and scoped constraints, typed action execution, checkpoint and restore. The search controller uses immutable checkpoints to backtrack over open obligations. A checkpoint binds the initial proposition, definition program and known theorem digests. The replayable action tape and exact terminal proof certificate are retained for independent checking.

Actions normalize with audited computation rules and local equality hypotheses, perform induction over a selected variable, generalize other variables in the induction motive, construct a typed equality bridge, apply an instantiated hypothesis or verified theorem, propose a closed auxiliary theorem, or instantiate an existential witness. A conditional theorem action creates each premise as a separate goal. A recursor action exposes all constructor obligations and all available recursive hypotheses. Learned invention is independently proved before admission to the local library. A constructed proof earns a mathematical success only after the pinned Lean kernel and dependency auditor check the exact declaration.

The proof-first generator implements recursive constructor-algebra transforms and accumulator identities. It constructs paired recursive definitions and their explicit proof schedules together. List and tree folds use a generalized accumulator motive. Their base branch can contain arithmetic induction. The tree algebra has two recursive hypotheses, and some composed trajectories consume a previously certified lemma. Additional derivations exercise quantified witnesses and composition through two scoped equality premises.

A proof trajectory has separate fields for audited status, complete goals, tool work, wall time and actual dependencies. Training eligibility uses native validity. A certificate may contain a useful theorem reference without establishing that its absence would block the goal. The optional paired knowledge audit records those two results independently. No claim of necessity is assigned to an unevaluated trajectory.

The policy uses the existing DJL/native PyTorch decoder with dynamic local variable, theorem and operator slots. Supervision predicts action types and parameters, successor proof-state tokens, and a bounded-completion outcome. Candidate term and proposition syntax is generated from masked typed vocabulary positions. Neural search can still expend budget on inapplicable actions, and the environment can reject them. Both model and symbolic search use the same executor and terminal Lean verification.

The Research Laboratory uses the frozen selected checkpoint. External submissions have a separate workspace and do not enter supervised data. The interface shows action trajectories and opens the exact audited Lean certificate.

[Protocol](V021_RESEARCH_PROTOCOL.md) · [Training and assessment](V021_SCIENTIFIC_VALIDATION.md) · [Research Laboratory](http://127.0.0.1:8110/)
