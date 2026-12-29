# v0.7.1 curriculum root-cause analysis

The v0.7 failure had two causes. The observation generator reached a narrow, repetitive surface. Its final size-first selection further concentrated results in the same shapes. The reconstruction used archived construction records, statement ASTs and development proof traces authenticated against the v0.7 inventory. The 48 sealed proof outcomes remained unopened.

| Fixed construction surface or selection | Targets sharing a coarse skeleton across roles | Distinct skeletons |
|---|---:|---:|
| Canonically deduplicated observational candidates across statuses | 4,107 / 4,503 | 486 |
| Eligible intervention pool before final selection | 1,144 / 1,311 | 188 |
| Historical size-first selection | 102 / 120 | 38 |
| Fingerprint-first selection on the same eligible pool | 84 / 120 | 49 |
| 128 fixed-seed random selections on the same pool | Mean 81.8 / 120; range 67–95 | — |
| Small statements first on the same pool | 111 / 120 | 19 |
| Large unary statements first | 103 / 120 | 34 |
| Large binary statements first with unary fallback | 82 / 120 | 53 |

- **Enumeration and observation.** All 150 surfaces reached their expression-generation bound, at 96,000 terms, 5,022 observed classes and 11,831 structurally distinct representatives in total. The archived statuses included 1,633 definitional equalities, 1,502 plausible offers in the menu, 1,292 plausible offers outside it, 166 structural duplicates, and 76 challenge counterexamples. These counts locate losses in the pipeline. The history does not identify a causal effect of observational grouping on its own because it contains no matched run without grouping.
- **Size and binder selection.** The historical selector chose 114 outer-constructor targets of 120, compared with 663 of 1,311 eligible and 56 of 120 under fingerprint-first selection. The two-binder priority retained 91 binary targets versus 25 historically. Changing only the selector helped, but every measured policy remained far above the registered 20% strict cutoff.
- **Operations and induction.** The historical surface used six generated base operations and two composition slots per world. Slot 115 occurred in 1,126 of 1,311 eligible targets and 99 of 120 selected. Only one- and two-binder scopes were enumerated. The exact constructor case sequence `(0, 1, 2)` appeared in 33 of 72 development traces.
- **Helper mechanisms.** Of 43 solved v0.7 development episodes, 21 admitted helpers came from the reachable connector generator and 22 from shared-subterm generalization. Nineteen additional target solutions were credited to indirect connectors in the historical evaluation. Thirty accepted-development helpers were unary and 13 were binary. The restricted helper grammar compounds label similarity even when the target fingerprint differs.

The pilot therefore changes how targets are constructed, keeps unplanted exploration separate, and measures both exact and coarse exposure. Reproduce the audit with `python3 scripts/v071-root-cause.py runs/v070-lemma runs/v071-root-cause-recheck.json`. Machine-readable evidence is in `runs/v071-curriculum/root-cause.json`.
