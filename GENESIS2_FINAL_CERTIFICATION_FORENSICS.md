# Genesis 2 final certification forensics

**Decision. Close the Boolean-formula research direction.** Strong symbolic screening had already found the five enrolled equivalences. Two complementary proof-producing algorithms supplied independently verified certificates for all five. Both large reductions at width 40 cleared the original descriptive usefulness threshold on the already committed workload. This resolves the open certification question for these pairs. It gives no evidence that observation selection was needed to find the representations.

## Scope and trust

The enrollment rule admitted **every** already-open symbolic-arm pair whose original explicit-split certificate plan stopped at 1,536 nodes without a native submission. The rule yielded one pair at width 28, two at width 32, and two at width 40. The old trial data and proposal roster were authenticated before reading. The roster, formula sides, binder scopes and already-committed workload were identical across the three forensic outputs. No proposal generation, semantic search over new hypotheses, new proof target, experiment-choice replay, or training ran. The previous negative study outcomes stand. [Original validation](GENESIS2_EXPERIMENTATION_VALIDATION.md) · [Frozen narrow protocol](GENESIS2_FINAL_FORENSIC_PROTOCOL.md) · [Compositional comparator registration](GENESIS2_COMPOSITIONAL_FORENSIC_ADDENDUM.md)

The verified conclusions are equalities of the **original expressions with their original universally quantified variables**. Lean uses its existing pinned foundation and structural dependency auditor. The decision-diagram producer and signed tableau are untrusted proof constructors. Diagram agreement, a closed Java tableau and workload agreement are never used as evidence in the Lean kernel by themselves. Generic Boolean certificate rules are compiled from the declared two-constructor recursor, then checked as dependencies. All five successful native receipts carry empty axiom and forbidden-dependency lists.

## Results and complete costs

The original constructor again censored all five before submission. The replay consumed 1,536 split nodes per pair. Its short construction times compare unfinished search with complete proofs. It had zero verification cost because it produced no certificate.

Natural-order decision diagrams reached the 10,000 emitted-step limit on all five pairs. Syntax-first ordering constructed candidates for all five with the nested local proof emitter, but every native call returned a three-second timeout. The initial local emitter also treated the atomic identity involving a selector node as definitional. The revised emitter proves that identity by the bit recursor and emits reusable named lemmas over a shared assignment type. This is the one registered mechanical correction. It obtained two width-32 acceptances, with the remaining three still verifier-censored. Both attempts and the original source snapshot are preserved. [Original ledger](runs/genesis2-final-forensics-first/run/result.json) · [Corrected ledger](runs/genesis2-final-forensics-corrected/run/result.json)

The distinct compositional comparator used signed gate implications. It split on disjunctive assumptions, closing on contradictory signs, including contradictions between shared compound subexpressions. It verified the width-28 and both width-40 pairs; both width-32 attempts hit the 10,000-node construction limit. The two width-40 attempts needed only one and two such splits, respectively. Neither method uniformly dominates the other. [Tableau ledger](runs/genesis2-compositional-first/run/result.json)

| Pair | Accepted certificate | Construction | Native submission and audit | Total elapsed | Full Lean source | Archived workload visits |
|---|---|---:|---:|---:|---:|---:|
| 210303/0, width 28 | Signed tableau | 16.58 ms | 1.410 s | 1.446 s | 43,683 B | 199 → 194 |
| 210304/0, width 32 | Shared diagram, syntax-first | 1.33 ms | 2.601 s | 2.609 s | 220,107 B | 414 → 372 |
| 210304/1, width 32 | Shared diagram, syntax-first | 1.07 ms | 2.327 s | 2.334 s | 225,788 B | 414 → 385 |
| 210306/0, width 40 | Signed tableau | 0.42 ms | 1.647 s | 1.658 s | 40,661 B | 266 → 115 |
| 210306/1, width 40 | Signed tableau | 0.27 ms | 1.688 s | 1.694 s | 48,504 B | 266 → 202 |

Inclusive time is measured per attempt and includes producer, serialization and audit overhead. The source-byte column includes the full auditable package. Native submission and audit dominates successful wall time. Failed construction and native verification remain charged in the ledgers. The three forensic invocations elapsed 22.30 s, 16.99 s and 13.03 s respectively, including serial failures, startup and all five pairs. The original symbolic study timed broader candidate screening at approximately 22.50 ms, 4.70 ms and 6.09 ms for widths 28, 32 and 40, respectively. Those are historical whole-world screening costs, measured separately from today's proof implementation. Summing only a successful proof path understates full forensic acquisition cost. [Machine-readable comparison](runs/genesis2-compositional-first/analysis.json)

The width-40 representations reduced demand-driven visits by **56.8% and 24.1%**, above the old 20% threshold. Both hold for arbitrary assignments by the certified equality. The visit counts replay the originally committed eight inputs; they do not prove an elapsed or amortized gain after paying verification. No fresh wrapped statements were submitted. [Width-40 0 certificate](runs/genesis2-compositional-first/run/210306-0/native/Candidate.lean) · [Width-40 1 certificate](runs/genesis2-compositional-first/run/210306-1/native/Candidate.lean) · [Example width-32 certificate](runs/genesis2-final-forensics-corrected/run/210304-0/syntax-first/Candidate.lean)

## Interpretation

Certification was an engineering bottleneck in the original comparison. Resolving it strengthens the symbolic explanation. The best recovered representations were already available to the direct symbolic arm, and two entirely symbolic proof formats suffice to verify the frozen docket. The bounded original proof constructor therefore understated symbolic capability. That observation does not revise the closed experiment-choice result or identify what a trained agent could have learned.

These are five already-open pairs from three generated programs, not a population test or a universal result about Boolean equivalence. Natural-order construction and the remaining native timeouts expose genuine representation and serialization effects. The tableau exploited existing expression sharing to solve the two large reductions; no exhaustive assignment enumeration was necessary. The performance contrast is one reason to close this specific research direction rather than scale it.

## Reproduction and integrity

Use `bash scripts/genesis2-final-forensics.sh freeze runs/genesis2-final-forensics-REPRODUCTION` and `bash scripts/genesis2-final-forensics.sh run runs/genesis2-final-forensics-REPRODUCTION` to reproduce the corrected compiler on the original proposal archive. The compositional runner uses the authenticated corrected-run docket and distinct output directory. Its two modes are `bash scripts/genesis2-compositional-forensics.sh freeze runs/genesis2-compositional-REPRODUCTION` and `bash scripts/genesis2-compositional-forensics.sh run runs/genesis2-compositional-REPRODUCTION`. Use the following read-only command for the as-run comparison.

```bash
python3 scripts/genesis2-final-forensics-report.py runs/genesis2-final-forensics-first runs/genesis2-final-forensics-corrected runs/genesis2-compositional-first
```

Both historical Genesis 2 manifests, the v0.28 manifest and all three forensic manifests verified. The Java 21 Maven suite passed all 96 regression tests using the offline dependency cache. The isolated `main` branch remains at v0.28.

[Original attempt manifest](runs/genesis2-final-forensics-first/evidence.sha256) · [Original emitter snapshot](runs/genesis2-final-forensics-first/as-run-compiler.java) · [Corrected attempt manifest](runs/genesis2-final-forensics-corrected/evidence.sha256) · [Compositional manifest](runs/genesis2-compositional-first/evidence.sha256) · [Strategic reassessment](GENESIS_STRATEGIC_REASSESSMENT.md)
