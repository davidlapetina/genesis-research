# v0.5.2 controlled symbolic experiments

## Registration and endpoints

The frozen v0.5.1 executable, complete pre-change working-tree archive and their hashes are in [runs/v052-reference](../runs/v052-reference). The [initial registration](../profiles/v052-experiment.json) specified two seeds, four epochs per arm, a 256 MiB JVM heap, supervisor ceilings of 384 MiB Lean RSS and 128 MiB of output per run, 90 seconds per command, and at most ten structural offers per epoch. Every run started with the same byte-identical foundation. Historical proposal limits, proof-work limits, and Lean heartbeats were matched for the original search. Structural arms additionally used the registered ten-offer, 384-step typed portfolio. The end-to-end ceiling was common. The arms consumed different amounts of work.

The original supervised experiment stopped at the Lean RSS limit before any admissions in all twelve runs. These are execution failures with zero completed frontiers. Retained per-command peaks, including incomplete startup samples, ranged from 414 to 747 MiB in that attempt. On this pinned Lean distribution, `-M 384` also failed in a separate preflight because the Lean executable reported an unknown `max_memory` option. The [separate follow-up registration](../profiles/v052-experiment-rss-followup.json) raised only the supervisor RSS limit to 1 GiB before any mathematical outcomes were collected. Both result sets are retained. [Original resource failures](../runs/v052-comparison-monitored/results.json) · [Follow-up registration](../runs/v052-followup/registration.json)

A frontier is a planned epoch of its assigned trajectory. Its primary productivity flag requires at least one independently replayed theorem that is syntactically distinct within the corpus, whose sides Lean could not identify by definitional equality, and whose admission was neither a recognized corpus instance nor a closed relation witness. The typed flag additionally requires a typed claim. Every planned epoch is included. This is a coarse program-specific endpoint. It permits logically related consequences, and it differs from the v0.5 oracle’s question about whether any eligible action at a fixed individual state succeeds. Statement shapes use coarse AST structures and positional binders. They do not measure semantic diversity or mathematical novelty.

## Follow-up results

Both seeds completed all four epochs in all six arms, with independent Lean corpus inspection and journal replay. The reporting pass also excludes direct typed lemma instantiations with an audited citation from the productivity score. The original runner tallies remain in the raw results. The numbers are sums across the two seeds except for frontiers, measured out of eight, and wall time, in seconds across eight epoch commands. Wall includes process startup, verification and corpus restoration. Exports and report generation are measured separately.

| Arm | Definitions | Non-definitional scored theorems | Typed claims | Closed cross-carrier witnesses | Productive frontiers | Typed productive frontiers | Epoch wall s |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| A · Frozen v0.5.1 | 8 | 43 | 0 | 0 | 8/8 | 0/8 | 59.6 |
| B · Corpus retrieval | 8 | 41 | 0 | 0 | 8/8 | 0/8 | 61.4 |
| C · Cross-category redundancy | 8 | 42 | 0 | 0 | 8/8 | 0/8 | 55.7 |
| D · Generated-type proof search | 22 | 55 | 20 | 2 | 8/8 | 6/8 | 93.2 |
| E · Diversified generation | 52 | 47 | 11 | 6 | 8/8 | 3/8 | 86.7 |
| F · Exploratory combination | 52 | 46 | 11 | 6 | 8/8 | 3/8 | 90.5 |

B retrieved a checked family instance in each seed with the same total admissions as A. C recorded five cross-category suppressions in each seed. It separately admitted six and seven certified derivations of existing knowledge, respectively, including cases requiring definitional alignment. This accounting explains why C’s raw admissions exceeded A despite suppressions. The exact historical `c3503`/`t17` case was reproduced on a replayed prefix outside these fresh starts. [Full per-run results](../runs/v052-followup/results.json) · [Historical duplicate ablation](../runs/v052-acceptance/historical-duplicate/result.json)

D exposed the highest typed productive frontier rate. E admitted more operations and cross-carrier relations, but consumed its proposal allowance on more scaffolding and found fewer typed properties. The overall epoch flag was already saturated by A. The controlled comparison therefore established additional categories of attainable proofs and left a general increase in the probability of productive starts unproven. F was run after A–E and treated as exploratory because the component results were mixed. The two seeds share some generated structural signatures and proof trajectories. Neither the absolute count nor the small paired comparison supports a statistical efficacy claim.

## One-factor screen

The [one-factor registration](../profiles/v052-strategy-screen.json) used one seed, two epochs and a reduced common ordinary search budget. It is an exploratory comparison within the typed engine. Each row enables one flag over the same structural control. All sixteen planned frontiers ran and were retained.

| Strategy | Typed productive frontiers | Typed claims | Scored theorems | Counterexamples |
| --- | ---: | ---: | ---: | ---: |
| Structural control | 2/2 | 7 | 6 | 0 |
| More varied typed signatures | 2/2 | 4 | 5 | 3 |
| Alternative recursive branches | 2/2 | 5 | 6 | 5 |
| Additional function arity | 2/2 | 7 | 8 | 2 |
| Additional composition | 2/2 | 6 | 7 | 1 |
| More cross-carrier map offers | 2/2 | 7 | 6 | 0 |
| Prioritize relation witnesses | 2/2 | 7 | 6 | 0 |
| Prioritize contexts with existing results | 2/2 | 6 | 6 | 0 |

No flag improved the frontier rate in this saturated screen. The arity flag generated the largest scored count and cost about 16.0 seconds across two epochs, compared with about 10.5 seconds for the control. Treat this as a work-allocation observation on a single trajectory. [Screen results](../runs/v052-acceptance/screen-summary.json)

## Dependency utility and matched ablations

The independent inspection reads Lean’s elaborated declaration types and bodies. It counts unique directed edges from each later declaration to an earlier generated definition, from checked theorem bodies to earlier generated theorems, and separately to declarations present only in the transitive dependency audit. Constructor and recursor references map to their owning generated types. The report lists the actual edges. A family instance or cross-category derivation is separately labeled even if its proof adds another edge. Candidate citations and similarity contribute no verified reuse credit.

| Arm | Direct definition edges | Direct theorem edges | Transitive-only edges | Maximum generated dependency depth |
| --- | ---: | ---: | ---: | ---: |
| A | 65 | 44 | 3 | 3 |
| B | 65 | 42 | 7 | 3 |
| C | 88 | 52 | 20 | 3 |
| D | 131 | 58 | 7 | 4 |
| E | 164 | 45 | 10 | 3 |
| F | 187 | 53 | 27 | 3 |

The matched within-state ablation removes the cited earlier claim from retrieval and reruns the same typed proof strategies against the same goal and 384-step allowance. Other prior facts remain available. Full-run proofs carry native Lean receipts. Of 16 pairs, 14 remained solvable within the tested search and two became unresolved. Both unresolved pairs are the same typed construction in the two D trajectories. The proof of `c3708` took 12 search steps and directly cited `c2707` from the preceding epoch. With `c2707` withheld the portfolio stopped after 72 steps without a proof. This establishes a bounded enabling effect for a constructor-context consequence of the universal property. It does not establish mathematical necessity or two independent structural discoveries. [Checked example](V052_MATHEMATICAL_EXAMPLES.md) · [Ablation records](../runs/v052-acceptance/comparison-summary-v2.json)

## Resource measurements

- Sampled Lean RSS peaked at 775 MiB across the successful follow-up. Summed process-tree RSS peaked at 917 MiB. RSS may double-count shared pages. The macOS supervisor samples every 200 ms and terminates the child process group on excess. It adds a hard single-file limit and samples aggregate output bytes. Brief spikes between samples and platform-independent hard aggregate limits remain untested.
- Final per-run evidence occupied about 6.2–10.8 MiB including the export and independent replay artifacts. The biggest exported prefix had 61 admissions. The first epoch restored no declarations. At epoch four the prefix was 22–51 declarations, batch reconstruction took approximately 0.6–1.2 seconds, and ledger loading took about 0.16–0.58 seconds. These ranges depend on process and filesystem conditions.
- Native verification consumed 15.6–38.4 seconds per trajectory over four epochs. Wall time was roughly 1.28–2.04 seconds per scored theorem across the arms. The historical empirical evaluator performed 4.7–4.9 million term evaluations per run. It records work counts, and the typed engine separately records checked finite samples and proof steps. The legacy retrieval timer reported roughly 22–61 ms per run. Typed retrieval is included in proof work and lacks its own isolated timer.
- Export, including the native restoration and materialization of the scientific report files, took about 2.4–5.2 seconds. Rendering the 13-export Observatory took about 0.9 seconds and wrote an 11 MiB HTML report. macOS denied the optional kernel query for further `time` metrics in that render. Process-wall figures include local test activity, sampling and I/O. Use them as resource observations rather than latency claims.
- The system retains a complete checked prefix in each proof input. Verification and storage therefore grow with both admissions and attempted proofs. Four epochs provide limited evidence about the shape of the growth curve.

[Per-epoch timing and costs](../runs/v052-acceptance/comparison-summary-v2.json) · [Rendered Observatory](../runs/v052-acceptance/observatory-v2.html) · [Render timing](../runs/v052-acceptance/regressions/typed-observatory-time.log)
