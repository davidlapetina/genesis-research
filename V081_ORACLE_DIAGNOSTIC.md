# Explicit-witness and residual proof diagnostics

For each historical goal with shape `∃ w, (w = s) ∧ (w = t)`, the oracle tried `s` and `t` separately. Substitution makes one conjunct reflexive. The other requires a checked proof of `s = t` or `t = s`. This reduces the historical failure to a concrete, independently examinable equality obligation.

| Diagnostic | Candidate investigations | Verified original targets |
|---|---:|---:|
| Explicit source, 320 total work and 96 per equality leaf | 28 | 0 / 14 |
| Explicit source, 960 total work and 288 per equality leaf | 28 | 0 / 14 |
| Existing typed solver on the isolated remaining equality, 288 work | 28 | 0 / 14 |
| Existing multi-goal portfolio, at most 64 states and 960 charged work | 28 | 0 / 14 |

The two oracle passes consumed 2,780 and 4,172 work units respectively. None produced a complete proof term for native submission. The isolated typed search reached its work limit twice; 26 searches ended below the cap with residual obligations unresolved. The fallback reached a registered work, state or depth cutoff in all 28 orientations and charged 26,514 units. No sampled counterexample to a supplied expression was found in the bounded check. That observation does not establish truth or show that a particular stronger proof mechanism would succeed.

The implementation submitted an explicit-witness positive control through the unchanged pinned Lean auditor and separately confirmed that a candidate with an unclosed obligation never receives a proof receipt. The positive control is an implementation test, outside the 14 archival outcomes. [Oracle evidence](runs/v081-witness/oracle/oracle.json) · [Residual evidence](runs/v081-witness/residual/residuals.json)
