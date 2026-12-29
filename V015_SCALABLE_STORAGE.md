# v0.15 scalable mathematical storage

The storage format is a content-addressed overlay. It retains complete uncompressed source bytes behind stable SHA-256 identities, gzip payloads, and small training-shard records. The verifier input and receipt remain distinct from encoded training examples. The existing original archives are read-only inputs. An archive load fully decompresses selected objects and checks their original byte hashes. Reusable basis metadata is stored once per digest. No lossy tokenization replaces the original proof.

During initial packing, the owner deleted historical run directories to free space. The v0.12 training rows and their exact proof sources from 80 committed shards were already packed. So were 149 v0.13 training shards. The remaining 47 v0.13 training shards and the original v0.13 checkpoint were unavailable at recovery. The overlay preserved all committed bytes and resumed against the surviving v0.14 inventory. The original complete v0.12 and v0.13 run directories cannot be reconstructed from this subset.

| Recovered source | Training roots represented |
|---|---:|
| v0.12 | 10,240 |
| v0.13 prefix | 76,288 |
| v0.14 | 251,904 |
| Total physically represented | 338,432 |
| Eligible after exact screening | 335,218 |

The overlay stores 3,637 authenticated objects. Original unique-object bytes total 2,982,495,461 and gzip bytes total 130,510,041, a 22.85× payload reduction before metadata. Streamed proof roots contribute 10,280,969 eligible proof targets. This establishes lossless storage savings. It does not equate exact-byte source deduplication to semantic diversity.

[Recovery registration](V015_ARCHIVE_RECOVERY.md) · [Corpus manifest](runs/v015-multiverse/corpus/manifest.json) · [Fresh compressed-writer feasibility](V015_FRESH_TRANCHE.md)

## Fresh compact-write demonstration

The fresh writer completed all 16 shards with 8,192 new verified roots. It committed every native source, diagnostic, receipt, row file and original relative path before reclaiming its own plaintext working directory. Unique uncompressed objects totaled 95,620,533 bytes and gzip objects totaled 4,240,927 bytes, a 22.55× payload reduction. The staged run recorded 361.6 seconds in its committed wall-time ledger. Earlier timeouts interrupted native verification and are retained separately. The ledger rate of 22.7 roots per second excludes the uncommitted time of failed attempts.

An exact decoded v0.12 proof-source object replayed through pinned Lean with all audit entries accepted. The writer kept surviving historical files unchanged. The compressed write path makes disk capacity less limiting for a million-root run. Sustained generation and full-pass training remain beyond this feasibility budget. [Fresh tranche](runs/v015-multiverse/fresh/summary.json) · [Decoded replay](runs/v015-multiverse/compressed-replay)
