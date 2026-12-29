# v0.9 reasoning benchmark

The corrected developmental benchmark uses 36 generated, distinct-key propositions with withheld verified demonstrations. It also checks 12 independently sampled conjectures with no planted proof. All arms start from the same lineage-local rechecked definitions and verified theorem. The primary metric counts distinct target propositions with a complete Lean-verified proof.

| Control or model | Development proved / 36 | Unplanted proved / 12 | Development wall time per verified goal |
|---|---:|---:|---:|
| Uniform grammar generation | 0 | 0 | — |
| Existing direct symbolic prover | 10 | 0 | 579 ms |
| Bounded systematic prefix search | 1 | 0 | 7,418 ms |
| Nearest-size proof template replay | 2 | 0 | 629 ms |
| Random neural model | 0 | 0 | — |
| Trained neural model | 6 | 0 | 707 ms |

Three propositions were proved by both the direct and trained arms, three by the trained arm alone, seven by the direct arm alone and 23 by neither. The trained arm produced 6 verified, 224 invalid and 20 incomplete attempts. Its median successful program contained 12 tokens and six certificate nodes. The direct prover had 19 unresolved and seven work-censored trials. The systematic control exhausted its registered resources on 35 of 36 development goals.

The common ceiling was 4 seconds per arm per goal, eight submitted candidates and 96 tokens per generated program. Direct search also used the existing constructive work cap and the systematic arm used its registered expansion cap. Timing included model calls, construction, typed validation, failed attempts, and submitted Lean verification. Shared context rechecking and one-time model loading were outside the timed interval. Recorded work is typed-search units for the direct prover, prefix expansions for systematic search, token emissions for the sampling arms and template checks for retrieval. These are method-specific units. The per-goal wall ceiling facilitates comparison but the observed consumption varies. [Per-attempt evidence](runs/v09-qualified-witness/benchmark/trials.json)

## Witness construction and closure

The historical shape `∃ w, w = s ∧ w = t` is equivalent to `s = t`, by transitivity in one direction and choice of `s` in the other. The code classifies both orientations of this pattern as an equality-obligation wrapper. The first v0.9 pilot was also too easy to shortcut by peeling constructors to expose a visible witness. The corrected benchmark instead withholds a constructor-built input whose application to the verified fold gives the stated behavior over a variable seed.

On nine corrected held-out witness targets, the model emitted 72 candidate terms across eight attempts per target. All 72 were outside the visible statement subterms, 24 exactly matched the teacher’s term across six goals, and **zero** produced a complete checked proof. Exact match is an engineering diagnostic. A different term with a valid proof would also count. No arm closed these nine targets. The procedure measures emitted witness expressions and closure separately. Symbolic arms that found no complete certificate supplied no model-like witness trace to this comparison. [Witness evidence](runs/v09-qualified-witness/analysis.json)
