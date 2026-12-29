# Publication-readiness review

**Disposition. Local source-first release candidate. External publication awaits owner approval.** The project license is MIT, selected by the owner. This review does not authorize a push, visibility change, archive upload, or reserve access.

## Source and release identity

| Ref | Purpose |
|---|---|
| `main` at `ca8f6fb556f30563df56d9428532850cce0e67e4` | Frozen Genesis 1 v0.28. |
| `genesis2` at `6fc018a187b15b9075774ab86b8b920f55439` | Frozen Genesis 2 research results and final forensics. |
| `public-release` | Privacy-reviewed source snapshot with documentation, MIT license, and two historical proof replays. Its parentless commit uses project-only Git metadata. |

The two endpoints and their local remote-tracking refs matched during inspection. The work started from the complete local history of both tracks, 37 historical commits and 1,157 distinct reachable/reflog blobs. No existing release tags were found. The two research endpoints are private archival references. An optional public tag belongs on the source snapshot only.

## Checklist

| Status | Check and finding |
|---|---|
| Passed in inspected history | `git fsck --full --no-reflogs` reported no object issue. No binary blobs were found in the historical tracked inventory. The largest historical blob was 208,996 bytes, a text evidence index. |
| Pattern scan passed, bounded scope | Scanned all 37 reachable/reflog commits and 1,157 blobs for common token shapes, private-key headers, embedded URL credentials, JWTs and plausible credential assignments. No match. No external credential validator was used, and this result cannot exclude custom formats, exports, or unrelated remote refs. |
| Mitigated in snapshot | Original history contains personal Git metadata and internal filesystem paths. The snapshot uses a generic project identity and replaces local paths with portable instructions or references to the private archive, and removes personal identifiers from the historical handover. Scholarly author attribution is retained. |
| Checked, archive excluded | No bundled binary or primary publication PDF appeared in the historical tracked inventory. Cached runtimes, optional artifacts and separate backups were excluded from a public rights decision. Review any separately requested distribution at its exact version and platform. |
| Source license confirmed | The owner selected MIT. [LICENSE](LICENSE) and [CITATION.cff](CITATION.cff) cover the project release. [Third-party notices](THIRD_PARTY_NOTICES.md) records upstream runtime and archive boundaries. |
| Archive integrity checked | All 91,342 eligible entries in the 26 top-level `runs/*/evidence.sha256` manifests matched, about 29.26 GB hashed. The check excluded 161 entries marked sealed/reserve or equivalent by path and did not open reserve outcomes. No eligible hash mismatches or missing entries occurred within these manifests. This does not inventory every historic ad hoc manifest or validate separate backup volumes. |
| Source-visible examples checked | Both published example sources matched their original manifests and receipts and independently replayed through pinned Lean. They contain no local absolute mount paths. |
| Link scope | The original tracked Markdown scan found 252 locally present archive links and 324 unavailable archive links. No missing relative source-document target was detected in that baseline scan. All `runs/` links remain local unless their exact evidence is approved and distributed. Historical references retain their names and publication-facing docs use tracked examples and explicit availability labels. |
| Scientific claims reviewed | The [memoir](GENESIS_RESEARCH_MEMOIR.md) and [final assessment](FINAL_SCIENTIFIC_ASSESSMENT.md) preserve comparator, cohort, gates and limitations. The repository claims scoped competence and forensic verification, while autonomous cumulative reasoning improvement remains unestablished. |

The credential scan was performed locally on content and commit metadata without printing matched values. The links check covers Markdown relative destinations outside fenced examples. It does not assert availability of every external DOI or audit every GitHub issue, CI log, fork, LFS object, release asset or private archive. Those are part of owner-side preflight if the existing remote is to be made public. [GitHub visibility considerations](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/setting-repository-visibility)

The [sanitized audit inventory](docs/publication-evidence.json) records per-manifest counts and excludes identity values and reserve contents. The learner and Observatory suites completed 16 and one tests, respectively. All 96 core tests passed in the archive-bearing workspace. A source-only checkout completed 95 core tests and skipped the single intentionally archive-dependent Laboratory test. The publication branch adds that explicit skip without changing its assertions or the archive checks when the manifest is present. The source-built Java resume smoke, native trust smoke, and both proof input replays passed in the clean source tree. The v0.28 reporter and the three open Genesis 2 report commands reproduced their archived analyses byte for byte.

## Evidence availability

| Result | Current readiness and archive status |
|---|---|
| Native verification and Java resume behavior | Source-based smoke and regression paths, independent of historical runs. |
| v0.28 recursive generalization | Original local manifest matched all 591 entries. One exact opened proof is included and rechecked from source. Comparative measurements need the full local archive. |
| Genesis 2 first experiment, formula-choice run and final forensics | Original local manifests matched eligible files. Read-only calculations and certificate digests can be replayed given authorized archives. One exact final certificate is included. |
| v0.14–v0.27 later studies | Many opened run directories have authenticated local evidence. Per-method reproduction still depends on exact parent artifacts. The [research log](docs/RESEARCH_LOG.md) and individual protocols identify them. |
| v0.9.1 qualification | The report and source survive. The documented `runs/v091-guided` directory was unavailable in this workspace. Carry its reported claim and limits. Exact replay awaits the original authorized archive. |
| v0.12/v0.13 scaling and early losses | Recovery reports preserve authenticated subsets and original commitments. A historical v0.13 tail and checkpoint are unavailable. Earlier campaign links for some v0.5/v0.6 runs are also locally missing. Never represent a regenerated run as recovered original evidence. [Archive history](V016_ARCHIVE_INTEGRITY.md) |
| Sealed reserves | Excluded from the source-first release. Kept in original controlled storage. No reserve outcome was opened for this review. |

Full local packages also include generated corpora, historical native artifacts, optimizer snapshots, logs, and mixed manifest scopes. Broad redistribution requires an explicit allowlist, privacy and rights review, and its own checksums. For an approved public dossier use opened protocols, exact inputs and receipts, aggregate outcomes and explicit exclusion records. Review the corpus for embedded path and history metadata, and ensure published artifacts cannot reveal sealed content.

## Publication instructions after approval

1. Use a fresh, empty destination repository. Keep the original repository and its historical branches, tags, issues, and attachments private.
2. Confirm that the proposed source snapshot has one root commit, the expected source tree, and generic project author and committer metadata. Keep archive attachments, checkpoints, and native binaries outside this source-only release.
3. Once the owner has approved the destination and publication, push only the audited snapshot to its public default branch. The command below uses a separately supplied destination URL.
4. Verify a fresh anonymous clone and both proof examples before announcing. An optional release tag may point to the public snapshot and can be created on the public destination.

```sh
git rev-list --count public-release
git push "$PUBLIC_REMOTE_URL" refs/heads/public-release:refs/heads/main
```

Publication requires owner approval of the fresh destination. Any separately proposed artifacts require their own privacy and redistribution review. Missing historical assets still limit exact reproduction of the experiments that depend on them.
