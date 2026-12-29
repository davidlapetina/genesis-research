# Genesis

Genesis investigates a question about mathematical learning. **Can an agent starting from a small formal foundation discover useful mathematics, then use what it has acquired to improve its ability to discover more?** The project tested that question with generated mathematical environments, from-scratch models, strong symbolic controls, and independent Lean verification.

**Research status.** Genesis is suspended because the tested approaches failed to establish reproducible autonomous cumulative reasoning improvement. This is not evidence that the original scientific hypothesis is impossible.

## Two research tracks

| Track | Architecture | Endpoint |
|---|---|---|
| Genesis 1 | Java 21 symbolic discovery, typed proof search, persistent theorem and derivation archives, and DJL/PyTorch policies trained from scratch on internally generated supervision. | `main`, v0.28, `ca8f6fb556f30563df56d9428532850cce0e67e4` |
| Genesis 2 | Java 21 concept experiments. Generated finite transition systems supported certified representation changes. Compact Boolean expressions supported paired interventions on which experiment was performed. The track made no weight updates. | `genesis2`, final research commit `6fc018a187b15b9075774ab86b8b920f55439` |
| Public source snapshot | Reader documentation, software, historical reports, and audited proof examples from the Genesis 2 endpoint. | `public-release` |

The frozen research commits identify the original private archives. The public snapshot starts its own Git history and includes the research reports and the reproducible source that cleared the privacy review.

```mermaid
flowchart LR
    F["Small formal foundation"] --> G1["Genesis 1<br/>Conjectures, search and learned guidance"]
    F --> G2["Genesis 2<br/>Observations and candidate representations"]
    G1 --> V["Pinned Lean kernel and dependency audit"]
    G2 --> V
    V --> E["Verified artifacts and recorded failures"]
    E --> C["Independent controls<br/>Freeze, withhold, restore or replay"]
```

All search engines and learners propose candidates. The pinned Lean kernel checks exact declarations, and a separate structural audit checks their dependencies. Finite tests, timeouts, and incomplete proofs have separate statuses. Evaluation data and external theorem recognition are isolated from discovery and training. A matched comparison can establish bounded usefulness. Proof validity by itself does not establish novelty, transfer, or self-improvement. [Scientific methodology](METHODOLOGY.md) · [Trust boundary](GENESIS_TRUST_BOUNDARY.md)

## Main findings

| Comparison | Result and scope |
|---|---|
| v0.9.1 neural proof search | On 36 fresh within-mechanism goals, learned guided search verified 29 and the hybrid verified 32, compared with 10 for the existing direct symbolic arm. This was a qualified result against the registered comparator. [Validation](V091_SCIENTIFIC_VALIDATION.md) |
| v0.22 learner experience | Teacher and uniform experience both solved the same 46/67 targets. Adaptive experience solved 47/67 versus 44/67 frozen and missed its gate. The strongest random hybrid solved 65/67. [Validation](V022_SCIENTIFIC_VALIDATION.md) |
| v0.24 landmark planning | Backward planning improved 16/24 to 18/24, with two extra verified sequence proofs. The paired interval included zero, and no efficiency advantage qualified. [Validation](V024_SCIENTIFIC_VALIDATION.md) |
| v0.28 reusable procedure | Donor-qualified generalization improved recursive confirmation from 3/6 to 6/6 across three independently defined tree-fold programs. The scoped symbolic control reached 6/6, so the two-mechanism experiment did not qualify. [Validation](V028_SCIENTIFIC_VALIDATION.md) |
| Genesis 2 representations | One world yielded a certified 24→8→4 representation chain. Exact symbolic refinement and withholding reached the same child partition and proved the same five round-two problems at lower total cost. [Validation](GENESIS2_SCIENTIFIC_VALIDATION.md) |
| Genesis 2 experiment choice and forensics | No high-width program yielded a qualified first-choice utility contrast. Retrospective symbolic proof construction then certified all five previously censored selected equivalences, including the two useful 40-variable reductions already found by symbolic screening. [Experiment](GENESIS2_EXPERIMENTATION_VALIDATION.md) · [Forensics](GENESIS2_FINAL_CERTIFICATION_FORENSICS.md) |

The case for suspension comes from the controls. Verification, symbolic proof search, a saved theorem, or a more compact representation can deliver real benefits within a given task. The campaigns did not establish a reproducible causal loop in which one acquisition enabled a further useful acquisition beyond strong controls. The [research memoir](GENESIS_RESEARCH_MEMOIR.md) follows the decisions and failures in context. The [strategic reassessment](GENESIS_STRATEGIC_REASSESSMENT.md) explains the standard for any restart.

## Verify two mathematical examples

The publication tree includes two **byte-identical historical proof submissions**. Each contains the original declarations and audit command. The first is a concrete-accumulator equality derived from a more general statement about recursive tree folds. The second certifies that a generated 40-variable Boolean expression is extensionally equal to a much smaller expression. These are verified results about generated structures, not claims of mathematical novelty.

- [Genesis 1 tree-fold certificate](examples/verified/Genesis1Fold.lean)
- [Genesis 2 Boolean certificate](examples/verified/Genesis2Boolean.lean)
- [Source hashes, declaration names, and original paths](examples/verified/manifest.json)

## Build and reproduce

Use Java 21, Maven 3.9.11, Python 3.11 or later, Bash, and Lean 4.19.0 (commit `6caaee842e94`). The original integrated Java verifier requires the approved **macOS ARM64** toolchain bytes. Selecting another Lean binary with the same version string does not satisfy its platform pin. The standalone examples check the reported version and commit and do not replace the integrated pin.

```sh
elan toolchain install leanprover/lean4:v4.19.0
export GENESIS_LEAN="$(elan which lean)"
mvn package
bash scripts/lean-test.sh
python3 scripts/replay-public-examples.py
```

Once Maven's dependency cache is populated, `mvn -o package` builds without contacting repositories. Install `jq` for `bash scripts/smoke.sh`, which compares uninterrupted and resumed Java discovery in a fresh run directory. The [reproduction guide](REPRODUCIBILITY.md) gives tested commands, expected outputs, portability limits, and the difference between source replay and exact archive reproduction.

Git excludes `runs/`. Several reports preserve links to those original archive locations, and many milestone drivers require exact checkpoints, binaries, or manifests from earlier runs. A source clone provides the software, study code, protocols, historical reports, and example certificates. It cannot reconstruct missing historical artifacts. [Evidence inventory and release checks](PUBLICATION_READINESS.md)

## Repository navigation

| Path | Purpose |
|---|---|
| [Core Java](src/main/java/genesis) and [Lean](lean) | Foundations, discovery, proof production, native trust boundary and historical study implementations. |
| [Learning module](genesis-learning) | Java/DJL models, proof policies, training and qualification code. |
| [Observatory](genesis-observatory) | Local visualization and independently checked recognition interfaces. |
| [Prototype](prototype) and [evaluation](evaluation) | Original JavaScript reference and separate mathematical recognition. |
| [Scripts](scripts) and [research log](docs/RESEARCH_LOG.md) | Replays, study drivers, exact protocols and chronological outcomes. |
| [Research inventory](FINAL_SCIENTIFIC_ASSESSMENT.md) and [final roadmap](docs/ROADMAP.md) | Demonstrated capabilities, negative results, open questions and milestone navigation. |
| [Bibliography](REFERENCES.bib) and [provenance](RESEARCH_PROVENANCE.md) | Literature, methodological influence and boundaries between external references and discovery data. |

Older operational instructions and local archive examples are preserved in [historical usage](GENESIS_HISTORICAL_USAGE.md).

## License and citation

Genesis project source and documentation are available under the [MIT License](LICENSE). Upstream software and independently reviewed research artifacts retain their own terms. See [Third-party notices](THIRD_PARTY_NOTICES.md).

Use [CITATION.cff](CITATION.cff) for software citation. When citing a scientific result, identify the exact research revision, protocol, cohort, control, and evidence manifest. See [contribution guidance](CONTRIBUTING.md) for archival corrections while research is suspended.
