# v0.23 mathematical strategy programs

A strategy is a typed tree executed against the interactive proof state. It has no target identifiers, Lean text or arbitrary code. Leaves normalize, induct, generalize, select and instantiate a theorem, propose a bridge or witness, or request an auxiliary proposition. Scope and sort constraints come from the v0.21 environment. Structural selectors can inspect the active carrier and available binders. The theorem selector can try applicable local or verified library facts. Bridge and witness selectors draw from typed expressions in the current state.

Conditional nodes inspect pending obligations, depth, hypotheses, or witness mode. A bounded repeat runs its child while the state progresses. Subgoal descent follows the changing queue of obligations under the same instruction and depth limits. A choice executes a branch from a checkpoint and restores that checkpoint before the alternative when the first branch fails or makes no progress. Compose full continuations inside each branch for backtracking across several steps. A call resolves a content-addressed strategy from the earlier-generation library. Instructions, actual proof actions and expanded calls are recorded separately.

Auxiliary proposals use typed subexpressions of the live goal. Scope closure and independent Lean verification are required before the interpreter makes the proposition available for use. A terminal theorem requires a new pinned Lean audit with its actual context and dependency footprint. The proof-backed feasibility implementation is isolated from declaration selection and emits explicit equalities, recursors and congruence terms. Its certificates are stored separately and never used as strategy labels.

The execution ceiling is 1,200 ms, with a 96-instruction cap, up to 64 attempted primitive actions per strategy and a bounded call/recursion stack. A strategy receives up to 800 ms in a portfolio before the shared fallback. The VM meters native verification, failed attempts, and end-to-end wall time. The existing auxiliary search can return after the portfolio deadline. The ledger records the overrun and does not count late closure.

## Evolution and learning

Static programs abstract local action slots from authenticated prior and new Lean-verified proof paths. No fixed goals enter the executable language. Mutation can remove a subtree, generalize a binding selector, compose two earlier programs, introduce a proof-state guard, iterate and recurse over subgoals. The archive retains candidates in cells formed by root opcode, size band and families solved. Each cell compares verified completion, transfer breadth, work and program size. Selected programs can miss the intended target and their outcomes remain in the ledger.

Each neural run starts a small transformer from random weights and trains on full strategy programs that independently verified their proofs on acquisition and development targets. The model generates typed instruction trees, with grammar masks enforcing arity, arguments and recursive depth. It generates entire programs and replacement subtrees. Another arm uses the same inferential primitives, selection criteria and execution budget with symbolic variation. In the hierarchy arm earlier programs are available as callable objects. The withholding control keeps the final programs and weights unchanged while removing their addressed library.

## Reproduction

From the repository root with Java 21, the existing DJL native cache and the pinned Lean installation, use a fresh output directory.

```sh
bash scripts/v023-study.sh build
bash scripts/v023-study.sh runs/v023-strategies prepare
bash scripts/v023-study.sh runs/v023-strategies calibrate
bash scripts/v023-study.sh runs/v023-strategies develop
bash scripts/v023-study.sh runs/v023-strategies final
bash scripts/v023-study.sh runs/v023-strategies diagnostic
python3 scripts/v023-report.py runs/v023-strategies
```

Preparation commits independent recipes and ordered targets before calibrating. Development reads the source and calibration targets. The final stage checks frozen strategy hashes before loading the prospective targets. The separate reserve contains recipes only. Per-target results and separate audit receipts are resumable. Rerunning native timed experiments can vary under operating-system scheduling. Preserve the observed artifacts when reporting a particular run.
