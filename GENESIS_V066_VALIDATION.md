# Genesis v0.6.6 confirmation

**Final recommendation: STOP THIS LEARNING ARCHITECTURE.** The new checkpoint produced 527 credited Lean-verified conjectures against 510 for the stronger frozen checkpoint, a 3.3% increase. The context-paired 95% interval was −2.7% to +10.0%. The interval excludes the registered 20% gain. The frozen comparator used 63.75% of the test ceiling, all 20 contexts completed, and no arm hit the wall deadline.

## Sealed test results

| Arm | Credited | Proof work | Process seconds | Credits per process second | Native submissions | Native seconds |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| A. Observational | 308 | 77,142 | 242.32 | 1.271 | 323 | 188.18 |
| B. Typed mutation | 118 | 22,531 | 120.36 | 0.980 | 118 | 69.89 |
| C. Frozen initial | 397 | 54,104 | 321.77 | 1.234 | 412 | 244.01 |
| D. Frozen updated | 510 | 77,760 | 392.19 | 1.300 | 524 | 312.89 |
| E. New update | 527 | 78,364 | 405.69 | 1.299 | 547 | 327.20 |

E exceeded C by 32.7%, with a paired interval of +22.2% to +43.6%. E beat D in ten contexts and delivered effectively the same process throughput. D is the relevant stronger learned comparator. The observed change supports neither the preregistered practical gain nor a meaningful end-to-end throughput increase. Process seconds include launch and snapshot recheck. They sum episode wall times across contexts, including concurrently executed episodes, and exclude the separately reported training fit.

| Arm | Proposals | Generation seconds | Shared filter seconds | Decoder round-trip seconds | Exact repeats | Direct use | Symmetric use | Definitional | Multi-operation credits | Cross-carrier operation credits |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| A | 854 | 3.18 | 0.69 | — | 57 | 15 | 0 | 0 | 205 | 127 |
| B | 3,200 | 0.20 | 1.52 | — | 2,328 | 0 | 0 | 2 | 97 | 55 |
| C | 3,200 | 9.39 | 1.94 | 8.05 | 1,677 | 7 | 8 | 0 | 281 | 161 |
| D | 3,200 | 9.42 | 1.84 | 8.08 | 1,729 | 5 | 9 | 0 | 372 | 187 |
| E | 3,200 | 9.56 | 1.84 | 8.21 | 1,840 | 9 | 11 | 0 | 380 | 200 |

Decoder round trips are a component of generation time and include serialization and transport. A separately reports its internal symbolic generation and screening in the raw evidence. The run excluded 36 direct applications and 28 symmetry-wrapped applications from discovery credit. Starting-corpus duplicates and prior exposure remain separate ledger outcomes. No credited target collided across test contexts.

E verified 25 conjectures whose ASTs exceeded at least one v0.6.5 expression bound, compared with 22 for D. It generated fewer such proposals than D, 72 versus 103. Its cross-carrier results reference operations that accept a carrier different from their output. Heterogeneous binders are a narrower measure, with five examples from A and three from B. The protocol did not make certified abstraction or broad generalization a test endpoint. [Per-context results](runs/v066-confirmation/final/summary.json) · [Structural analysis](runs/v066-confirmation/descriptive-evidence.json)

## Prospective experiment

Genesis tested one further update of the frozen v0.6.5 learned generator. The principal comparison is useful, distinct Lean-verified conjectures under matched resource caps, with a registered 20% gain required over both frozen learned checkpoints. The original v0.6.5 STOP result remains historical. This experiment uses 20 newly reserved test contexts and preserves the successful historical generator. [Protocol](docs/V066_PROTOCOL.md) · [Calibration amendment](docs/V066_CALIBRATION_AMENDMENT.md) · [Historical validation](GENESIS_V065_VALIDATION.md)

The first six-context development calibration produced 132 credits for C and 152 for D under a 30-search ceiling. The stronger model used 84.4% of the theoretical maximum. None of its episodes censored a candidate at the proof cap or hit the 50-second wall limit. Before test outcomes opened, the confirmation bound the same sealed contexts and methodology to a 40-search cap. Repeating calibration gave the same 132 and 152 credits, or 63.3% utilization for D. The 20% target and analysis stayed fixed. All test roles remained reserved through the amendment.

## Training, usefulness, and hindsight

In eight training-side contexts the frozen D policy supplied 115 distinct first-epoch independently verified goals, representing 835 construction decisions. The new checkpoint E ran four passes with seed 6609301, adding 28 Adam updates to the frozen parent. The fit took 2.07 process seconds on the local CPU. It kept the 156,224-parameter architecture and loaded the parent weights and optimizer state.

The UseFor-inspired withholding study tested eight selected downstream pairs. Three admitted lemmas met the registered condition of audited use plus material proof-work reduction. The search-work changes for those cases were 157 to 14, 105 to 12, and 254 to 24. Both variants proved those targets. No selected pair showed a proof enabled only by adding its lemma. The three positives fell below the preregistered four-example gate, so E used the all-results pool. This experiment establishes specific cost effects and leaves the comparative learning value of usefulness-only supervision unresolved. [Withholding evidence](runs/v066-confirmation/experience/probes.json) · [Training manifest](runs/v066-confirmation/experience/all/manifest.json) · [Checkpoint](runs/v066-confirmation/final/updated/fit.json)

The fresh hindsight replay inspected a still-unresolved training goal and certified two nullary constructor cases in Lean. Both closed specializations carried the parent binder in recorded scope, while the binder was unused in either equality. The discovery fragment requires its binders to occur in the equation. These cases therefore remained separate from generator supervision, and their original goal remained unresolved. The four v0.6.5 case certificates stay in the historical archive. MINIMO motivates relabeling failed search; this diagnostic checks scoped standalone obligations without training an additional policy. [New hindsight receipts](runs/v066-confirmation/hindsight/results.json) · [Historical hindsight](runs/v065-generation/hindsight/results.json)

## Open research preparation

The permanent research mandate is in [AGENTS.md](AGENTS.md). [CITATION.cff](CITATION.cff), [REFERENCES.bib](REFERENCES.bib), [the charter](RESEARCH_CHARTER.md), [related work](RELATED_WORK.md), [research provenance](RESEARCH_PROVENANCE.md), [research log](RESEARCH_LOG.md), [methodology](METHODOLOGY.md), [limitations](LIMITATIONS.md), and [third-party notices](THIRD_PARTY_NOTICES.md) are ready for owner review. The dependency inventory records original notice files, SHA-256 digests, native library presence and the shade warning about colliding notices. Binary redistribution clearance, code and model licensing, and future publication stay with the owner. This work was performed locally.

The first dispatcher failed before calibration due to a Python string literal. Its original source and failure receipt were preserved. The corrected runner started the preregistered calibration without changing its rules. The 40-search amendment was registered separately before any test outcome. The archived source, binaries, registered profiles, datasets, model ancestry, outputs, and owner-review inventory are covered by the [evidence manifest](runs/v066-confirmation/evidence.sha256).

The 44 core, 13 learner, and one Observatory Java tests passed, as did the pinned native suite and all 34 historical induction replays. The historical v0.6.5 evidence inventory and both preserved checkpoint hashes rechecked. This confirmation adds no production authorization. [Verification receipts](runs/v066-confirmation/regressions) · [Frozen ancestry](runs/v066-confirmation/frozen-ancestry.sha256)
