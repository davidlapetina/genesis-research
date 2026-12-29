# v0.5.5 curriculum benchmark and discovery bridge

## Registered final comparison

All 48 presealed exercises were tested under the same eight-action maximum, up to eight admissible alternatives per state, permitted context and independent Lean checks. Random selection used the registered seed. The symbolic action baseline ranks legal rewrites by target-term resemblance, compactness and preference for checked lemmas. It is an action-level symbolic comparator in the curriculum environment. The full existing typed prover is tested separately in the discovery bridge. Linear and typed scores came from the frozen validation-selected checkpoints.

| Method | Complete Lean proofs | Completion rate | Action steps measured | Native completion submissions |
| --- | ---: | ---: | ---: | ---: |
| Random admissible | 3/48 | 6.3% | 166 across 40 measured runs | 3 |
| Symbolic action guidance | 9/48 | 18.8% | 161 across 40 measured runs | 9 |
| Learned linear | 7/48 | 14.6% | 178 across 48 runs | 7 |
| Typed graph | 36/48 | 75.0% | 282 across 48 runs | 36 |

The typed model completed 27 more proofs than symbolic action selection and used checked generated lemmas in 16 of its completed proofs. The six group counts for typed versus symbolic were 8–0, 7–1, 5–2, 6–3, 6–1 and 4–2. The exact one-sided sign test gives (1/64) under independent exchangeable group signs. The six groups share typed world recipes and the curriculum construction mechanisms, so that number is a within-registration descriptive check and does not establish a population-wide effect.

| Reference actions | Starts | Random | Symbolic | Linear | Typed |
| --- | ---: | ---: | ---: | ---: | ---: |
| 4 | 4 | 0 | 1 | 1 | 3 |
| 5 | 13 | 1 | 5 | 2 | 12 |
| 6 | 17 | 2 | 1 | 2 | 13 |
| 7 | 10 | 0 | 1 | 1 | 5 |
| 8 | 4 | 0 | 1 | 1 | 3 |

The seven- and eight-action rows include problem lengths that extend beyond the development generation range. They measure performance on new typed proof problems drawn from related mechanisms. Carrier recipes are all represented in development. Cross-recipe extrapolation and arbitrary symbolic reasoning remain untested.

The typed evaluation batches measured 3.02 s inclusive of their native work, of which 2.81 s was native validation. Linear batches measured 6.98 s, including native validation of 2.64 s and scorer startup in the first learned block. The recovered group 61 random and symbolic measurements lack reliable proof-action and wall timing. The other five groups measured 2.17 s and 2.25 s respectively. The committed proof counts are complete. These measurements do not support a fair end-to-end speed claim.

## Frozen-test continuation

The initial final-test process bound the exact frozen weights to the one-shot test marker and committed the group 61 references plus random and symbolic results. PyTorch extraction failed because the operating system individual-file ceiling was lower than one bundled native component. Neither learned scorer returned a test action before failure. The first process, output directories, native receipts and spent marker were retained.

A one-time registered continuation recovered the 16 previously scored random and symbolic results by matching exact target headers to native receipts. It reopened no completed policy trial and reran no previously submitted reference proof. It used the exact same test seal and frozen weights to execute only unfinished conditions. A native scorer startup check used a development graph. The continuation preserved sampled Lean RSS, output storage and wall ceilings, and lifted the individual-file ceiling that prevented extracting the bundled runtime. It completed in 21.29 s. Recovered means missing telemetry, not imputed timings. [Original failure](runs/v055-campaign/processes/final-java/stderr.log) · [Continuation protocol](profiles/v055-test-continuation.md) · [Final receipts](runs/v055-campaign/final-continuation/final.json)

## Archived autonomous discovery bridge

A separately registered bridge enrolled the first four admissible property opportunities from each of four untouched v0.5.3/v0.5.4 study ledgers. The model received no curriculum reference, derivation metadata or historical successful proof. It only saw the admitted prefix, current goal and eligible rewrites. The baseline was the existing typed symbolic prover. The assisted arm spent up to five charged model actions before running the same residual symbolic search inside the common 192-step budget, with at most one independent native check per goal and condition.

| Method | Verified results | Charged proof steps | Model actions | Recorded earlier-theorem use |
| --- | ---: | ---: | ---: | ---: |
| Existing symbolic prover | 9/16 | 1,273 | 0 | 1 |
| Model prefix plus existing prover | 9/16 | 1,272 | 1 | 1 |

The available curriculum rewrite actions were rarely applicable in these archived autonomous contexts. The assisted policy neither produced another verified result nor increased recorded theorem use. It incurred additional policy overhead. These are replayed mathematical goals, with no autonomous corpus changes. The test demonstrates a transfer gap between curriculum action selection and autonomous discovery. [Bridge plan](profiles/v055-discovery-bridge.json) · [Matched branch receipts](runs/v055-acceptance/bridge/results.json)
