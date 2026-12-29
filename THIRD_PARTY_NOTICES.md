# Third-party inventory and redistribution review

This inventory describes the local build and its archived artifacts. The owner determines project licensing and publication. Scholarly citations in [REFERENCES.bib](REFERENCES.bib) document research provenance. They do not grant rights to redistribute code, PDFs, datasets or weights.

| Component | Pinned or resolved version | Local use and notice source |
| --- | --- | --- |
| Java Temurin and Maven | Java 21.0.2+13 and Maven 3.9.11 | External build and runtime tools. Obtain separately from their upstream distributions. |
| Lean | 4.19.0, commit 6caaee842e94 | Independent external kernel and auditor. The installed toolchain provides LICENSE and LICENSES. Preserve the actual toolchain notices if redistributed. |
| Jackson | databind/core 2.21.8, annotations 2.21 | JSON. Review upstream Apache 2.0 notices, including bundled parser/formatter notices present in jackson-core. |
| Deep Java Library | API and PyTorch engine 0.34.0 | Java model API and backend. Review the upstream Apache 2.0 license and native JNI artifact notices. [DJL](https://github.com/deepjavalibrary/djl/tree/v0.34.0) |
| PyTorch JNI and native CPU runtime | 2.7.1-0.34.0 JNI and 2.7.1 osx-aarch64 runtime in this run | Bundled native libraries include libtorch, libc10 and libomp. The PyTorch base license and embedded third-party components need separate coverage. [PyTorch v2.7.1 terms](https://github.com/pytorch/pytorch/blob/v2.7.1/LICENSE) · [LLVM policy](https://www.llvm.org/docs/DeveloperPolicy.html) |
| Other Java runtime dependencies | bcprov-jdk18on 1.82, JNA 5.17.0, Gson 2.13.1, error_prone_annotations 2.38.0, Commons Codec 1.17.1, Commons Compress 1.27.1, Commons IO 2.16.1 and SLF4J API 2.0.17 | Resolved in the learner shade report. Review the exact versioned POM and jar notices for each dependency. [Bouncy Castle license](https://www.bouncycastle.org/licence.html) |
| JUnit | 5.13.4 | Test dependency. Resolve from the Maven cache described by each module's POM. |

The shaded learner and core are **research artifacts pending redistribution review**. Maven Shade reported colliding LICENSE and NOTICE paths, so the file present at any one path does not establish full coverage. The historical inventory was recorded at `runs/v066-confirmation/dependency-audit`, which is unavailable in this checkout. For a future binary release, assemble version-specific attribution from the original artifacts and complete the nested native-library audit for each distributed platform. A source-focused release can use upstream dependencies resolved independently.

The Java and Lean research changes were written in Genesis. No incorporated paper implementation, external pretrained weights or external mathematical corpus was identified in the v0.6.6 experience lineage. Preserved v0.6.5 weights and Adam state came from the archived random-init Genesis run. New rows derive from native-verified, registered training contexts. The per-artifact manifests link exact sources and carry no license grant. The owner can review the archive for local filesystem names, logs, authorship, and data and model terms before any release. Papers remain links in the bibliography. The historical benchmark and research archives remain local.

## Source release review

The project owner selected [MIT](LICENSE) for Genesis project software and documentation. This grant does not assign licenses to third-party tools, dependency jars, installed runtimes, or separately held research archives. The source-first package references upstream packages through versioned Maven coordinates. It does not need to distribute an installed Lean toolchain, shaded application binary, DJL cache, model checkpoint, or native PyTorch library.

| Reviewed build area | How to handle it in this release |
|---|---|
| Root and Observatory Maven projects | Resolve Jackson and test dependencies upstream. Review the dependency POMs and original license notices for any jar ever distributed. |
| Learning Maven project | Resolve DJL, the platform's PyTorch JNI and native packages, Jackson, and Bouncy Castle upstream. Platform selection and nested native notices must be reviewed before sharing binaries. |
| Lean toolchain | Install upstream and match the pinned executable/core. Consult the supplied upstream license inventory if redistribution is considered separately. |
| Historical text and generated evidence | Keep paper references as links. Included proof inputs are unchanged selected Genesis-generated text from opened runs. Individual run packages, model weights, timings, private metadata and evaluation reserves require separate release review. |

A tracked-history content and filename scan found no binary or bundled paper artifact. This is a conservative inventory, not a rights clearance for every historical or ignored artifact. See the [publication checklist](PUBLICATION_READINESS.md) for the audited scope and unresolved release choices.

The local inspection used exact test classpaths and cached POM/jar notice metadata. Jackson and the DJL wrapper metadata identify Apache-2.0. JNA 5.17.0 lists LGPL-2.1-or-later and Apache-2.0 alternatives. JUnit Jupiter/Platform list EPL-2.0, with Apache-licensed companion test libraries. Bouncy Castle 1.82 carries its own license. Commons libraries and SLF4J contain separate notice files. A wrapper POM's license does not establish licensing of the embedded PyTorch native stack.
