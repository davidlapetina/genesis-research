# v0.5.3 controlled structural experiments

## Registration

The registered study uses seeds 731 and 1901 for distinct ordered signature recipes 12 and 29. Each run contains four planned stages. Every stage enrolls nine decision opportunities, including opportunities with an empty frontier. The state identity combines the verified input snapshot with its scheduled phase and stage. Repeated snapshots can have different eligible actions when the phase changes. A separate count collapses observations by input snapshot alone.

The shared control S and alternatives G–K start with the same foundation and the same fresh corpus. S uses six shared offer slots per stage while G partitions the work into independently configurable construction, conjecture, proof, generalization and reuse allowances. Construction ends before property exploration in the separated schedule. Each state executes up to the first two admissible offers on separate verified-prefix branches. This deterministic sampling gives no coverage of higher-ranked unsampled offers. The first sampled action alone decides the live continuation. Both the common wall ceiling and the actual work consumed matter to interpretation.

The A and D baselines are frozen v0.5.1 and v0.5.2 artifacts. Their historical arm hashes match the frozen executables. Across the two archived seeds A checked 51 admissions with zero typed theorems. D checked 85 admissions including 20 typed theorems. They used the previous epoch-based schedule and do not supply a matched individual-state causal estimate for G–K. The additional S control makes the within-version budget comparison with a common experiment implementation.

The protocol used a 256 MiB JVM heap, 1 GiB sampled Lean RSS ceiling, 90 seconds per process and 128 MiB sampled per-run output ceiling with a hard individual-file limit. All twelve experimental runs completed. The protected evaluation and test families remained unexecuted. K followed the factor arms and is labeled an exploratory combination. It included J’s alternative grammar and therefore does not estimate a combination chosen solely from positive factor outcomes.

[Registered plan](../profiles/v053-study.json) · [Frozen program hashes and source archive](../runs/v053-reference) · [Frozen A/D results](../runs/v053-reference/archived-baseline-comparison.json)

## Individual-state outcomes

The productive state endpoint requires a distinct checked property among the executed actions. It excludes mere construction, recognized definitional/reflexive equality, and direct schema instances. M1 and M2 are still reported as foundational properties. A checked cross-carrier universal diagram and an admitted schema are scored separately as M3 and M4. A productive alternative is an executed verified property other than the selected continuation action. This gives a bounded observed success ceiling. It does not resolve unsampled offers.

| Arm | Productive opportunities | Empty frontiers | Checked scored properties | Productive alternatives | M3 diagrams | M4 schemas | Later M5 applications | Wall s | Scored properties/s |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| S · Shared | 2/72 | 46 | 2 | 0 | 0 | 0 | 0 | 40.46 | 0.049 |
| G · Separated | 14/72 | 20 | 20 | 6 | 6 | 0 | 0 | 56.12 | 0.356 |
| H · Early pruning | 14/72 | 20 | 20 | 6 | 6 | 0 | 0 | 57.28 | 0.349 |
| I · Parameterization | 16/72 | 14 | 22 | 6 | 6 | 2 | 2 | 71.12 | 0.309 |
| J · Alternative signatures | 14/72 | 20 | 14 | 12 | 0 | 0 | 0 | 52.76 | 0.265 |
| K · Exploratory combination | 14/72 | 20 | 14 | 12 | 0 | 0 | 0 | 60.63 | 0.231 |

G retains property work precisely where S’s earlier construction offers consume its shared supply. G improves throughput in both active recipes at the registered allocations. The allocations and branch work differ, so this is evidence for the tested schedule and reserve sizes. It does not isolate a universal benefit of alternation at equal total executed work. Collapsing repeated opportunities by verified input digest leaves 2 productive of 26 distinct S snapshots and 14 of 44 G snapshots, counting the two trajectories separately. The experiment is small and the active recipes lie in one conservative leakage component. Statistical generalization to independent family populations remains untested.

J and K had more productive **alternatives** but no M3 diagrams. The added payload constructor made several of the generated cross-map equations false. Across the two active families J and K each recorded 16 top-level counterexamples, compared with 10 in G. The two I runs found one shared M4 statement instantiated over different concretely generated carriers, with two later M5 applications. All eight monomorphic withholding trials also proved the same goals and passed Lean. The study observed no bounded enabling from the schema. M4 instance trials repeated one noncommitted witness in each trajectory. There were six distinct local applications across the two I runs when counted by premise diagram and universe.

[Full individual state and resource tables](../runs/v053-comparison/results.json) · [Resource and diversity aggregation](../runs/v053-acceptance/aggregate-v2.json) · [Native certificate examples](V053_GENERALIZATION_CERTIFICATES.md)

## Redundancy and cost

Exact positional expressions, orientation or alpha-normalized equations, exact repeated recursive branch descriptions, definitional aliases, and already checked schema instances have distinct redundancy reasons. The eta-alias test requires the same ordered signature and exact forwarding of all arguments. The equality conversion filter uses typed definitional reduction. Coarse proof-pattern similarity is only a diversity diagnostic, and cross-carrier commuting diagrams did not certify mutual inverse maps. The study performed no equivalence pruning based on those diagrams or heuristic similarity.

G made 88 top-level executions across the two trajectories and encountered eight alias redundancies during execution. H preflight prevented those eight executions. H recorded fourteen preflight exclusions in total, including six exact expressions outside the executed G subset. The proof-work total was 5,242 steps in each arm. Redundancy bookkeeping cost about 19 ms across G and 33 ms across H after removing duplicated timer components. H did not improve wall time or proof work in this study. The small reduction is attributable to eliminating wrapper attempts before execution rather than avoiding expensive Lean checks.

There were twelve coarse checked proof patterns in G, H and I, eight in J and K, and two in S. Across each arm’s two runs there were sixteen ordered checked signature encodings including sampled alternative branches. Several of these signatures match when constructor order is ignored. These counts describe the implemented grammar only.

## Resources and reproducibility

- Completed run wall times ranged from 19.4 to 35.9 seconds. All arms used the pinned ARM64 Lean 4.19.0 binary, unchanged foundation and unchanged v0.5.2 structural auditor. Peak sampled Lean RSS was 772 MiB and sampled process-tree RSS was 939 MiB. The supervisor samples process RSS and aggregate bytes. Short spikes remain possible between samples.
- Saved evidence occupies about 3.7–11.3 MiB per run. Native admission checks including explored continuations and ablation receipts consumed 17.6–33.9 seconds per trajectory. Batch reconstruction of the committed prefix took approximately 0.47–0.69 seconds. Branching and verifier execution dominate generation and retrieval.
- Typed retrieval time is measured inside the claim index scan, matching and premise discharge. Summed over the two runs it was about 17 ms in G and H and 22 ms in I. Proposal construction plus eligibility took about 17–60 ms per trajectory. These small numbers do not estimate scale behavior.
- Independent full branch replay validated I-12, I-29 and H-12. The replay verifies original approvals and outputs anew before exporting typed data. Reconstruction timings and resource measurements are retained separately. The Observatory rendered four archived reference exports alongside v0.5.3 state and certificate data in about 0.43 seconds and produced about 2.8 MiB of HTML.

[Replay command receipts and encoded datasets](../runs/v053-acceptance/replayed) · [Rendered Observatory](../runs/v053-acceptance/observatory.html)
