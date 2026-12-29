# v0.6 transfer gap analysis

Four fresh development trajectories from two registered grammar arms offered 84 ordinary property equalities at 32 property frontiers. All 84 had empty local-premise lists. Among the 144 total frontiers, 34 had no admissible offers. The replay retained every frontier and tested every admissible property offer, including offers the collector had never executed.

| Diagnostic | I | J | Total |
| --- | ---: | ---: | ---: |
| Admissible property offers | 42 | 42 | 84 |
| Goals with earlier verified typed theorems somewhere in context | 38 | 38 | 76 |
| Goals with an applicable lemma rewrite | 6 | 0 | 6 |
| Goals with a verified continuation after a forced rewrite | 6 | 0 | 6 |
| Goals with a verified continuation for a target absent from context | 0 | 0 | 0 |
| Goals with multiple actions in either interface | 0 | 0 | 0 |
| Oracle-verified goals with no admissible primitive action | 20 | 14 | 34 |
| Goals verified only after raising the symbolic work budget | 3 | 0 | 3 |

The legacy and expanded interfaces produced the same six first actions. All six referenced an exact statement already in the verified prefix. The enumeration work and first-action limits were never reached. All 34 verified zero-action cases used structural induction in the oracle. The engine introduced constructor cases and recursive hypotheses that the primitive state could not represent. Ranking had no opportunity to choose between actions. The three budget-sensitive cases were distinct from the six reachable rewrites.

The no-corpus oracle verified the same 40 goals as the full oracle in 1,536 work units per call. Six full-oracle certificates cited a verified typed theorem, while the no-corpus oracle found an alternate proof in each case. This measures bounded proof sufficiency on these offers. It leaves the proof-enabling value of retrieval in other contexts unresolved. Neither replay independently established the validity or falsity of the 44 unresolved goals.

The study registered a feasibility floor of 12 distinct informative goal fingerprints across two arms. The cohort had only three fingerprints under the coarse v0.5.5 structural-risk key, so that threshold alone could never qualify this particular collection. The decisive result is zero qualifying offers even before fingerprint deduplication. Fresh seeds and carrier instances can produce repeated mathematical templates. The result applies to this grammar and opportunity set. [Collection profile](profiles/v060-diagnostic-discovery.json) · [Development gate](profiles/v060-diagnostic-gate.json) · [Detailed results](runs/v060-transfer/report-final/summary.json)
