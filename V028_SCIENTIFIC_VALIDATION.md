# Genesis v0.28 scientific validation

**Decision. The recursive panel qualified locally. The two-family benchmark and learning-opportunity gates failed.** A verified generalization procedure raised recursive confirmation from 3/6 to 6/6, with a paired gain on each of three held-out tree-fold programs. The scoped symbolic control reached 6/6 without the procedure. Preserve the v0.27 STOP decision. Cumulative acquisition remains untested.

The [frozen protocol](V028_RESEARCH_PROTOCOL.md) and [input manifest](runs/v028-opportunity/frozen-inputs.sha256) were fixed before measurement at source revision `5b3fef2` plus the manifested v0.28 source. No historical reserve, training, or second-round acquisition was opened.

## Benchmark qualification

The docket used two donor programs, four tuning programs and six independently defined confirmation programs. The acquired library and generator settings were frozen before confirmation. All 12 tuning targets and 12 scheduled confirmation targets had isolated Lean-verified feasibility certificates. Comparative arms received typed goals and definitions without those certificates, intermediate proof terms or feasibility traces. Every trial started a fresh proof state with no access to the other targets' results.

| Mechanism | Ordinary-budget tuning on selected setting | Frozen confirmation, symbolic withholding | Automatic procedure access | Isolated forced procedure access | Decision |
|---|---:|---:|---:|---:|---|
| Recursive accumulator reasoning | 2/4 | 3/6 | 6/6 | 6/6 | Headroom and local leverage |
| Scoped equality and congruence composition | 4/4 | 6/6 | 6/6 | 6/6 | Ceiling. Confirmation diagnostic only. |

Both scoped settings solved 4/4 at the ordinary allowance. Across all scoped tuning classes, including the unselected two-context composition, the symbolic control solved 6/6 at every tested budget. Adding typed contexts and changing from arithmetic to list and tree carriers increased structural variety without escaping the same readily accessible equality-closure mechanism.

Both recursive settings solved 2/4 on selected tuning trials, and the tie-break froze the concrete-accumulator setting. Each recursive confirmation program used a different accumulator update or a different branching order. Each supplied a universal fold comparison and one concrete accumulator instance. The two goals in a program shared a generalized proof dependency. The unit of replication is the program, and the three gains share one procedure schema. They are evidence of bounded cross-program reuse from a list-fold donor to independently defined tree folds. They do not measure transfer across mechanism families or the invention of a new abstraction language. Constructive witnesses and unplanted goals were outside this docket. [Selection](runs/v028-opportunity/measurements/selection.json) · [Frozen confirmation targets](runs/v028-opportunity/measurements/confirmation-targets.json) · [Gate](runs/v028-opportunity/measurements/gate.json)

## What the interventions established

The two procedure schemas were designed before the run. Verified donor trajectories qualified their use. The recursive donor verified a generalized induction proof and a separate application fixture. The scoped donor built and certified a proof using a typed path through local premises and congruence. The donor proofs stayed outside receiver inputs. Each transposed application rebuilt the proof from the destination definitions and verified its explicit term. The bank contains two donor-root receipts. The recursive application fixture added two native submissions, including its auxiliary. [Library](runs/v028-opportunity/measurements/library.json) · [Recursive trace](runs/v028-opportunity/measurements/donors/recursive-trace.json) · [Scoped trace](runs/v028-opportunity/measurements/donors/scoped-trace.json)

- **Useful procedure present.** The ordinary symbolic portfolio proved the universal fold comparison in all three recursive confirmation programs but ended without a verifier submission on each concrete instance. The procedure abstracted the concrete argument into a variable, independently derived and certified the generalized theorem, then applied it to the original argument. This is a bounded contrast on the same target and knowledge state. An ordinary symbolic synthesizer implementing the same abstraction could plausibly match it. The comparison isolates access to that operation in this portfolio.
- **No selection gap in this small library.** Automatic and forced access verified the same targets, and all their procedure attempts succeeded. Automatic selection used a deterministic typed shape check with two distinct schemas. This result gives little evidence about selection under competing applicable procedures.
- **Scoped headroom was absent.** Forced scoped application succeeded even though the symbolic control already closed every target. The experiment cannot distinguish richer procedure expressiveness from existing competence in this family. No useful bank member was absent on the verified recursive tasks. Missing procedures, ambiguous selection and an inadequate language remain possible in harder environments.
- **Room for a future learning problem is narrower than room for a useful tool.** Choosing a generalized induction motive was causally useful here, but the paired target construction made its candidate obvious and automatic selection sufficed. Prospective learning would need independent, demonstrably consequential alternatives for abstraction or binding. This evidence supports improving the symbolic reasoning interface before a learned selector.

## Work and verification

The tuning grid crossed 4,096 and 32,768 charged work units with 3.2 and 12.8 seconds. The symbolic control solved the same two of six recursive tuning targets and all six scoped targets in every cell. Each of the four unresolved recursive targets at the largest allowance finished below its total work and wall ceilings without submitting to Lean. Some consumed more rule tests at the larger work allowance without reaching a new proof path. This points to the available reasoning operations or internal search policy as the immediate limit on these cases. It does not show that arbitrary future search increases cannot help. This docket did not recreate v0.27's work-censored witness cases, which remain separate evidence.

| Confirmation aggregate, ordinary budget | Median charged work per target | Elapsed, all 6 targets | Native submission and verification time |
|---|---:|---:|---:|
| Recursive withholding | 2,622 | 1.558 s | 1.551 s |
| Recursive forced procedure | 99.5 | 4.695 s | 4.644 s |
| Scoped withholding | 88 | 2.950 s | 2.947 s |
| Scoped forced procedure | 14.5 | 3.025 s | 2.998 s |

The recursive procedure used fewer instrumented work units and proved more targets. It spent more total time certifying three new proofs and their independently rebuilt auxiliaries. At equal scoped coverage, fewer instrumented units did not reduce elapsed time. The ledger counts direct rewrite tests, interactive term visits and graph operations differently. Those raw counts describe the work performed by each engine. They are not interchangeable measures of reasoning cost. No end-to-end efficiency advantage qualified. The two banks took about 2.015 seconds in donor submissions and audit, including the application fixture.

A separate native probe submitted byte-identical scoped proof sources under 100 and 3,200 ms deadlines. The smaller allowance returned `UNKNOWN` after 117 ms with a verifier timeout. The ordinary allowance verified the proof in 473 ms. Thus wall time can censor a known complete proof, while more wall time will do nothing for a run that returns without a certificate. Both work and native deadline limits are needed for interpretation. [Resource analysis](runs/v028-opportunity/analysis.json) · [Verification probe](runs/v028-opportunity/measurements/verification-probe/probes.json)

## Reproduction and limits

Use `bash scripts/v028-study.sh freeze runs/v028-REPRODUCTION` and `bash scripts/v028-study.sh run runs/v028-REPRODUCTION` with a fresh name. The read-only command `python3 scripts/v028-report.py runs/v028-opportunity` reproduces the summary from the opened run. There were 48 tuning and 48 confirmation attempts, 71.28 seconds elapsed, and 60.60 seconds aggregate user plus system CPU. The evidence occupies about 3.1 MiB. The native index records 120 verified submissions, including setup and repeated checks, and one deliberate timeout. All counted positive trials have accepted certificate roots. [Evidence manifest](runs/v028-opportunity/evidence.sha256) · [Tuning trials](runs/v028-opportunity/measurements/tuning.json) · [Confirmation trials](runs/v028-opportunity/measurements/confirmation.json)

The 591-entry evidence manifest, frozen inputs and prior v0.27 calibration manifest verified. The Java 21 Maven suite passed all 96 tests using the existing offline dependency cache. No changes were made to the historical prover sources or Lean trust boundary to run this experiment.

The fresh programs use approved definitions, hand-designed recipe classes and two procedure schemas. The study has six confirmation goals per family, no held-out mechanism transfer, and no claim about a sampled population. Its positive scope is independently certified proof reach under a specific reusable generalization operation. It did not qualify broad benchmark headroom, proof-efficiency improvements, autonomous procedure invention, or cumulative reasoning acquisition.

**Recommendation. Retain the recursive generalization result and pivot the environment or procedure grammar before another acquisition campaign.** Further tuning of these scoped equality recipes would primarily vary inputs to an already strong closure algorithm. A more informative environment would expose competing abstractions with independently verified consequences and enough room for improvement under the strongest symbolic control. Preserve the separate mathematical-work and verifier budgets. Do not reopen cumulative acquisition or learning from this run.
