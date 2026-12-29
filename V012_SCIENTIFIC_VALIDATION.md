# v0.12 scientific validation

**Decision.** The 10k engineering stage and substantial developmental pretraining completed. The selected model cleared six of 32 Lean-verified development proofs. It failed the registered RL entry gates and did not open the scientific evaluation reservation.

| Development arm | Lean-verified / 32 |
|---|---:|
| Grounded symbolic control | 0 |
| Grounded with fallback retrieval | 0 |
| Random transformer | 0 |
| Pretrained transformer, pure decoding | 6 |
| Pretrained transformer with symbolic assistance | 6 |
| Supplemental 1.05M, 2,000 roots, pure decoding | 3 |
| Supplemental 5.04M, 10,240 roots, pure decoding | 14 |

The six pure proofs span four fold and two mixed-sort goals. The grounding control's floor makes this an engineering comparison. The panel was held out from training, but it does not qualify as a benchmark of unseen reasoning mechanisms or an advantage over a calibrated symbolic control. The v0.11 frozen reference remains archived and has no qualified result in the new grammar. The 64 independently generated conjecture rollouts contained zero verified proofs. Expert iteration, masked-policy updates and their comparison remain unrun.

The fixed supplemental capacity comparison gained eight net proofs over the original full-pool decoder. Its paired eight-lineage interval includes zero. Test the 5.04M checkpoint on fresh unplanted targets and against stronger symbolic controls. Expand the number of materially distinct inference mechanisms before routinely collecting 100,000 roots. Revisit policy optimization after independent verified rollout yield qualifies.

No historical decision, checkpoint or sealed reserve was altered. No model or theorem was promoted or published. [Protocol](V012_RESEARCH_PROTOCOL.md) · [Machine-readable evidence](runs/v012-scale/analysis.json) · [Observatory](runs/v012-scale/observatory.html) · [Evidence manifest](runs/v012-scale/evidence.sha256)

## Integrity

All 86 Maven tests and native Lean trust checks passed. Independently rechecked 34 induction fixtures, 20 archived mathematical exports and five non-promoting historical gates. Verified 78,256 historical artifact hashes. The study also re-opened its own committed factory and optimizer checkpoints under unchanged digests. Source archives, the as-run JARs, verified proof artifacts and the local Observatory are retained with the evidence manifest. [Regression outputs](runs/v012-regressions) · [Resume review](runs/v012-scale/resume-review.txt)
