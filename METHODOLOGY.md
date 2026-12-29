# Methodology and reproduction

## Mathematical and software boundary

The exact initial object is Genesis's inductive type U with a nullary constructor and a unary constructor. Equality, congruence, reduction, recursion and induction operate through the pinned Lean kernel and the allowlisted dependency auditor. Generated types, operations and verified lemmas are introduced only through audited declarations. The experiment builds two additional bounded inductive carriers and appends two existing typed composition recipes to the six base operations. Empirical panels are proposal filters. [Foundation](lean/Foundation.lean) · [Auditor](lean/StructuralAuditV2.lean) · [Trust boundary](GENESIS_TRUST_BOUNDARY.md)

The autoregressive decoder uses 156,224 parameters with masked choices over a quantified equality AST. It progresses through variables and applications under the type and size bounds. Historical C and D are respectively the randomly initialized bootstrap trajectory and its v0.6.5 self-experience continuation. The v0.6.6 checkpoint resumes D with optimizer state and new verified experience. All weight, source and dataset hashes are recorded in the experiment artifacts. [Architecture](docs/V065_GENERATIVE_ARCHITECTURE.md) · [Frozen parent lock](runs/v065-generation/evaluation-lock.json)

The pinned build uses Java 21, Maven 3.9.11, Lean 4.19.0, Python 3 for orchestration, DJL 0.34.0 and native PyTorch 2.7.1. The archived learner is macOS arm64 CPU with four concurrent family workers and 384 MiB Java heaps per episode process and decoder process. The profile constrains each proof investigation and episode independently. A platform-specific JNI runtime must be available locally for alternative systems. [Software inventory](THIRD_PARTY_NOTICES.md)

## Local reproduction

From the repository root, with the previous research archives in place, build the packages offline. The archive retains the exact prepared-world and launcher binaries used for the 30-cap calibration and the corrected 40-cap run. Using those files preserves their hash commitments. Build the v0.6.6 working source separately for verification with Maven and the pinned Lean suite.

```bash
mvn -o package
mvn -o -f genesis-learning/pom.xml package
mvn -o -f genesis-observatory/pom.xml test
bash scripts/lean-test.sh
```

For replay, make fresh output directories and put the verified executables at the corresponding paths. The current pipeline ran the following phase order. Its paths below describe the archived run; use fresh destinations to reproduce it. The original dispatcher syntax repair and amended calibration receipt are preserved.

```bash
r=runs/v066-confirmation
s=$r/final
java -Xmx512m -jar "$r/genesis.jar" conjecture-prepare "$r/prepared" \
  profiles/v066-confirmation.json "$r/learner.jar" runs/v064-behavior
shasum -a 256 "$r/prepared/seal.json" > "$r/prepared.sha256"
python3 scripts/v066-study.py "$r" calibrate
python3 scripts/v066-study.py "$r" adapt
python3 scripts/v066-reseal.py "$r" "$s" profiles/v066-confirmation-final.json
python3 scripts/v066-study.py "$s" calibrate
java -Xmx512m -cp "$r/experience.jar" genesis.ConfirmationExperience "$r"
primary=$(jq -r '.primary' "$r/experience/selection.json")
java -Xmx384m -jar "$s/learner.jar" conjecture-fit "$s/updated" \
  "$r/experience/$primary" "$s/prepared/plan.json" runs/v065-generation/updated/decoder.weights
python3 scripts/v066-study.py "$s" test --experience "$r/experience"
java -Xmx384m -cp "$r/experience.jar" genesis.HindsightProbe "$r" "$r/hindsight"
```

The reseal step checks the original immutable world hashes and copies already-audited snapshot descriptors. Every episode independently rechecks its starting Lean context. Evaluation uses disjoint sealed worlds and excludes historical target hashes, support attempts and training-side exposure. Context-level resampling preserves paired comparisons. Measure elapsed process time separately from formal work, candidate construction, empirical filtering, decoder round trips and native verification. Wall limits and hardware contention can change observed completion order, so preserve raw receipts and machine configuration with counts.

[Original registration](docs/V066_PROTOCOL.md) · [Development-only amendment](docs/V066_CALIBRATION_AMENDMENT.md) · [Evidence inventory](runs/v066-confirmation/evidence.sha256)

## v0.7.1 synthetic episodes

Use paired Lean-checked interventions on automatically constructed targets. Record the original typed proof, helper, dependent-declaration closure and replay receipts; export only the visible declaration statements and bounded obstacle as features. Keep unplanted targets in a separate stream for the fixed-weight knowledge study. Apply separate within-mechanism, compositional and strict structural eligibility rules. See [the registered protocol](V071_RESEARCH_PROTOCOL.md) and [the generalization protocol](V071_GENERALIZATION_PROTOCOL.md).

## v0.8 constructive theory formation

Use typed proposition construction and independent Lean checks under the same foundational declarations and dependency audit. Measure the common equational control separately from new logical syntax. Run identical fixed targets alongside autonomous streams that may change as concepts accumulate. Register useful reuse, procedural ablation, and neural data thresholds before opening development results. [Protocol](V08_RESEARCH_PROTOCOL.md)

## v0.8.1 witness failure localization

Reconstruct the committed shallow menu and attempt prefix before changing candidate generation. Fix a scoped witness on independent diagnostic branches, measure the complete proof attempt, then isolate and search the remaining equality with registered controls. An observed type-correct candidate or finite agreement does not qualify as a verified learning label. [Protocol](V081_RESEARCH_PROTOCOL.md)
