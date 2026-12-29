# v0.7 dataset quality and gate decision

Prospective enrollment sealed 30 fresh typed contexts across training, validation and final test. All enrolled four targets, yielding 48 training, 24 validation and 48 final-test targets. The final-test outcomes remain unopened. Membership was fixed before target proofs. The targets came from observational enumeration over new checked operations, with no supplied helper proof or hand-written theorem target. [Context and target seal](runs/v070-lemma/prepared/seal.json)

## Exposure and independence

Operation-body hashes include input/output structure and transitive references normalized across declaration names. Fresh operation ancestries are disjoint from the v0.6.3 through v0.6.6 construction archives and from other v0.7 contexts under this structural comparison. Exact target keys canonicalize binder permutations, renaming and equality orientation. There were zero exact keys shared across contexts. Separately, a coarse proof-goal graph erases contextual identifiers and detected cross-role overlap for 102 of 120 targets, or 85%. Forty of 43 prospective useful episodes came from those shared skeletons. Of those 40, four helpers additionally exceeded the bounded decoder fragment. The three remaining prospective positives came from two training contexts. Validation supplied zero independent positives.

The coarse fingerprint captures a structural dependence risk. The study treats it conservatively because neither semantic equivalence nor independent proof skeletons can be established by the fingerprint. The exact final-test proofs were kept sealed. Within-family reuse is independently adjudicated within its context and should not be read as structural transfer evidence.

## Complementary withholding curriculum

Eight historical v0.6.6 training-side examples used vetted earlier lemmas in native-audited downstream proofs. The intervention removes the selected lemma and recursively excludes dependent declarations, then rechecks the surviving corpus in Lean. In these eight cases the closure required removing the selected lemma alone. Five matched tasks accelerated after a fresh proof and checked admission of the omitted lemma, two became provable within the cap and one used the lemma without the required work gain. All seven useful results passed independent replay. These are historical curriculum diagnostics. The frozen v0.6.6 model was never evaluated against these withheld targets, and the examples do not qualify as prospective evidence. [Withholding ledger](runs/v070-lemma/withholding/episodes.json)

The export separates proof-free observations and visible typed context, lemma labels, and provenance. The proof and hidden proposition are absent from the model-visible input files. Ten rows are preserved for future review, comprising three eligible prospective rows and seven historical withholding rows. They confer no fit authorization. [Dataset manifest](runs/v070-lemma/dataset/manifest.json)

## Gates

| Check | Registered | Observed |
| --- | ---: | ---: |
| Replayed useful prospective interventions across contexts | ≥2 in ≥2 contexts with ≥1 enabling | 43, including 32 enabling |
| Independent training episodes | ≥24 across ≥8 training contexts and ≥12 prospective positives | 3 prospective across 2 contexts |
| Independent validation positives | ≥8 across ≥4 validation contexts | 0 |
| Test contexts with at least three sealed targets | ≥8 | 12 |
| Cross-role skeleton overlap | ≤20% | 85% |
| Baseline development solve rate | 15%–75% | 15.28% |

Stage 1 passes. Stage 2 fails on independent supervision and skeleton diversity, even with ample room for target-level improvement. The failure is not a failure of a trained inventor. No such model was fit and the reserved comparison remained sealed.
