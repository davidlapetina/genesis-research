# v0.9.3 scientific validation

| Question | Decision |
|---|---|
| H1 · Extended search exposes additional verified reasoning | **Supported.** Two clean pilot gaps span two mechanisms. Five additional held-out closures span three mechanisms under fixed weights. |
| H2 · Frontier-focused trajectories give better supervision | **Unassessed.** The pilot produced two Category C proofs against the registered four-proof expansion gate. No matched updates ran. |
| H3 · Locally invalid alternatives improve learning | **Unassessed.** Eight typed contrast pairs were retained from two proofs. The contrast fit gate stayed closed. |
| H4 · Weight updates improve reasoning or inference efficiency | **Unassessed.** The frozen ordinary and extended curves were measured. The study did not produce updated weights. |
| Computational amortization | **Unassessed.** Data-acquisition cost was measured. An updated matched-resource curve is absent. |
| Transfer to unplanted conjectures | **No frozen closure observed.** The independent stream yielded four sampled refutations and eight resource-censored targets. |

The pilot found a real search frontier at fixed weights and verified why the ordinary runs stopped. Its data were too sparse to identify a training effect. This is a dataset stop under the registered rules. Neither the held-out proofs nor old sealed outcomes were used to rescue the acquisition gate. The v0.9.2 no-self-improvement conclusion remains in force. There was no additional training cycle or promotion.

[Research protocol](V093_RESEARCH_PROTOCOL.md) · [Dataset](V093_DISTILLATION_DATASET.md) · [Budget curves](V093_REASONING_EFFICIENCY.md) · [Observatory](runs/v093-distill/observatory.html) · [Evidence manifest](runs/v093-distill/evidence.sha256)

## Local reproduction

```bash
bash scripts/v093-study.sh runs/v093-reproduction runs/v091-guided runs/v092-expert
```

The as-run core and learner JARs, original frozen weights, source hashes and native proof receipts are in the evidence directory. The final learner JAR includes a float32 correction caught by the unit test of the optional contrastive loss. The campaign never entered that training path. The correction does not change frozen inference or any recorded result.

## Integrity checks

Passed 60 core, 14 learner and one Observatory Maven test, native Lean and the historical smoke, recovery and trust regressions. Independently rechecked 34 induction fixtures and 20 archival exports, recomputed five non-promoting historical gates and verified 70,214 historical artifact hashes. The new Observatory authenticated 115 Lean links. The proof interpreter, feature encoder, guided search, direct prover and native adapter class bytes matched the archived v0.9.1 implementation. [Regressions](runs/v093-regressions)
