# v0.9.2 reasoning benchmark

The primary panel comprised 40 native-verified targets across five independent lineages. The frozen guided arm solved 21, a realized baseline of 52.5%, inside the registered headroom band. Every weight set used the same target-local reread and audited mathematical basis, 1,600 ms, 768 checked states and at most four native submissions. Acquired statements stayed out of context.

| Weights | Guided / 40 | Qualified hybrid / 40 | Sampling / 15 | 384-state guided / 15 | 768-state guided / 15 |
|---|---:|---:|---:|---:|---:|
| Frozen | 21 | 26 | 4 | 8 | 9 |
| Replay | 22 | — | 3 | 8 | 9 |
| Synthetic | 22 | — | 1 | 7 | 9 |
| Acquired only | 22 | 27 | 3 | 8 | 9 |
| Exploratory hindsight | 21 | — | 3 | 8 | 9 |

The secondary slice used the first three screened targets per lineage and contained scoped reasoning tasks only. On that slice, allocating the frozen model 3,200 states and 3,200 ms increased proof count to 13 of 15, versus 9 at the primary allowance. The difference is a search-budget result. The actual hybrid gain was one proof with updated weights, under the same 40% direct allocation. No memory-augmented comparison was run.

The one additional guided proof shared by acquired, replay and synthetic weights was a recursor-and-reuse target reached at the 768-state boundary. The acquired model checked 21,141 states and rejected 5,869 prefixes versus 21,259 and 6,008 for frozen weights on the primary panel. Total timed cost was 9.78 versus 9.42 seconds, including native submissions. Milliseconds per verified proof were approximately 445 versus 448.

On independent unplanted evaluation, all five arms proved the same one corpus mutation. Five goals had sampled refutations and six remained unresolved. Every arm proved all six preservation goals. Model performance on unplanted conjectures and preservation was therefore unchanged by this update. [Matched proof traces](runs/v092-expert/outcomes/trials.json) · [Analysis](runs/v092-expert/analysis.json)
