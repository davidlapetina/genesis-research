# v0.11 cumulative learning

## Knowledge with frozen weights

| Selection | Verified / 48 | Used stored theorem | Primitive work | Gains / losses versus empty |
|---|---:|---:|---:|---:|
| Empty knowledge | 46 | 0 | 1,491 | — |
| Random | 33 | 5 | 2,973 | 0 / 13 |
| Generality | 35 | 2 | 2,791 | 0 / 11 |
| Low reprovability | 27 | 1 | 3,657 | 0 / 19 |
| Downstream usefulness | 41 | 0 | 2,194 | 0 / 5 |

This paired development comparison holds the grounded prover, cap and late goal panel fixed. The usefulness-vs-empty difference was −5 closures, with a descriptive 95% six-lineage bootstrap interval of [−18.75, −2.08] percentage points. All four policies failed to expand observed reachable targets here. Search work was charged for failed retrieval and matching, and the current search attempts lemma application before its ordinary equality path. A separate verified composition stream demonstrates that stored facts can serve as dependencies. This reuse does not establish a matched-budget benefit.

## Weight learning with fixed knowledge

With empty knowledge and matched grounded work and wall allowances, the unassisted grounded solver and the learned ranker each verified the exact same 46 of 48 targets. The learned arm made 60 model calls and used 1,493 primitive work units versus 1,491 for the unassisted arm. Matched proof gains and losses were both zero. Development prediction improved with scale, but this experiment shows no improvement in subsequent proof closure from changing weights. No feedback loop trained on those outcomes.

The two mechanisms therefore have different observed results. Verified mathematical knowledge accumulated and supported reproducible direct reuse. Learned rankings improved against supervised labels. Neither improved full proof closure at the registered development budget. [Paired results](runs/v011-grounded/analysis.json)
