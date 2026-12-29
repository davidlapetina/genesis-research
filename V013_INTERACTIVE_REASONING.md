# v0.13 interactive proof reasoning

The Fold interpreter uses scoped obligations from the existing proof grammar. The mixed-sort stack interpreter reports typed operands, established facts, available scoped hypotheses, the focused proposition and open root or conjunction obligations. Existential closure still requires producing and checking the witness. The same causal decoder proposes operation and expression tokens against the fixed vocabulary. Its inputs are the mathematical goal, basis profile and generated prefix. The interpreter supplies legality and closure, while fixed references keep the exact scoping information available during each transition.

Both typed modes apply the same inspection gate. Checked prefixes remove invalid terms, sort mismatches and invalid scope references. The only legal finish once complete is the end token. Symbols needed to express intermediate constructions remain available. This process does not import teacher operands or use a solver to fill an incomplete neural proof. The persisted state is engineering evidence. The proposal and independently audited Lean certificate jointly identify each proved statement.

| Mode | Work allocation |
|---|---|
| Lexical greedy | Highest-scoring proof token in the environment vocabulary |
| Typed greedy | Highest-scoring locally valid continuation, with forced single choices |
| Typed beam | Bounded best-first over the same legal candidates, at most three children per expansion |
| Symbolic | Bounded equality explanation and constructive closure |
| Hybrid | First allocate half the time to symbolic closure, then typed greedy with the remaining allocation |

Each full neural arm can make up to 104 neural calls and inspect up to 2,600 prefixes. The per-goal proposal cap is 1.8 seconds and the verifier independently receives at most one complete certificate per goal. Proposal time and native batch verification cost are measured separately. Lean timeouts, unclosed prefixes and invalid programs receive distinct outcomes. Learned value estimates and Monte Carlo tree search did not have independently qualified targets in this campaign. The beam reports actual search effects under the common cap without that additional learned component.

[Implementation](src/main/java/genesis/Interactive013.java) · [Benchmark](V013_REASONING_BENCHMARK.md) · [Hybrid registration](V013_BENCHMARK_ADDENDUM.md)
