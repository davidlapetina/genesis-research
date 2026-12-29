# Genesis v0.7 scientific validation

**Symbolic invention feasibility passed. The independent learning-data gate failed.** The proof-state-driven inventor produced Lean-verified helpers that let the existing prover solve 43 of 72 predeclared development targets. Full-budget direct symbolic search solved 11. These results establish a capability of the fixed prover with symbolic lemma invention. The neural hypothesis remains untested.

| Mechanism | Decision |
| --- | --- |
| Mathematical invention feasibility | Passed in the tested fragment. All 43 useful interventions replayed independently. Thirty-two enabled proofs beyond full-budget direct search and 11 accelerated a shorter baseline proof. |
| Symbolic knowledge accumulation | Demonstrated locally. One of 18 downstream probes verified a distinct goal using a checked lemma acquired for another target in the same context. No deeper cumulative chain was measured. |
| Learned mathematical invention | Unevaluated. The frozen v0.6.6 control was used in development, but the independent data gate blocked a new goal-conditioned fit and its test comparison. |
| Autonomous neural self-improvement | Unevaluated. The prerequisite initial model comparison did not open. |
| Production policy | Promotion prohibited. |

B's 43 solves include 22 indirect connectors and 21 typed generalizations of their targets. Keeping only indirect connectors still yields 19 gains over the 1,440-unit direct control. B spent more formal work and wall time to obtain them. The 16-target frozen-generator subset yielded one, eight and two verified targets for A, B and C respectively. These are development results. [Lemma study](V07_LEMMA_INVENTION_STUDY.md) · [Per-context results](runs/v070-lemma/summary.json)

The learning block is **insufficient independent supervision**, with 85% cross-role coarse skeleton overlap, three eligible prospective examples from two training contexts, and zero eligible validation examples. The 12 test contexts contain 48 sealed target statements and no opened native proof outcomes. Baseline development solved 15.28%, leaving ample headroom. Seven historical withholding examples provide causal curriculum evidence without unlocking training. [Dataset analysis](V07_DATASET_QUALITY.md) · [Model-input and label inventory](runs/v070-lemma/dataset/manifest.json)

## Reproduction and integrity

The experiment began over Git revision `557630808afbb1423d869f563906d5a60f7bff82` with the preserved v0.6.6 worktree. The locally archived source, binaries, registered profiles, world and archive hashes, tables, exact Lean files, contextual work, verification costs and negative cases are sealed. The original v0.6.6 STOP decision remains unchanged. This bounded study stops at Stage 2. Stages 3–5 and their conditional learning report were not authorized by the evidence.

Use Java 21, Maven 3.9.11, and pinned Lean 4.19.0 at commit `6caaee842e94`. The frozen comparison runs the archived DJL 0.34.0 / native PyTorch 2.7.1 CPU checkpoint. The driver used four family workers on local macOS arm64. Use fresh destinations and the archived binaries below for exact source bindings.

```bash
r=runs/v070-lemma
java -Xmx512m -cp "$r/genesis.jar" genesis.LemmaFeasibility prepare "$r/prepared" profiles/v070-lemma.json
python3 scripts/v070-study.py "$r" direct
python3 scripts/v070-study.py "$r" invention
python3 scripts/v070-study.py "$r" withholding
python3 scripts/v070-study.py "$r" summary
java -Xmx384m -cp "$r/diagnostic.jar" genesis.LemmaInterventionAudit "$r"
python3 scripts/v070-dataset.py "$r"
java -jar "$r/observatory.jar" invention "$r/invention.html" "$r"
node scripts/v070-observatory-check.cjs "$r/invention.html"
```

All 47 core Java tests, 13 learner tests and one Observatory test passed. The native Lean suite, historical prototype, smoke and universe recovery, v0.2/v0.3 stages, v0.5.1 integrity and v0.5.2 recovery passed. Native replay checked 34 historical induction fixtures and 20 archived corpus exports. All five historical promotion decisions remained rejections. Frozen v0.5.5, v0.6.5 and v0.6.6 evidence rechecked. The interactive invention view passed filter, detail and certificate-link checks. [Regression receipts](runs/v070-lemma/regressions) · [Artifact manifest](runs/v070-lemma/evidence.sha256)

[Registered protocol](V07_RESEARCH_PROTOCOL.md) · [Related work](V07_RELATED_WORK.md) · [Architecture](V07_ARCHITECTURE.md) · [Obstacle analysis](V07_PROOF_OBSTACLE_ANALYSIS.md) · [Limitations](V07_LIMITATIONS.md) · [Interactive Observatory](runs/v070-lemma/invention.html)
