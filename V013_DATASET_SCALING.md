# v0.13 verified dataset scaling

The factory sealed 100,352 training roots in 196 lineages and 2,048 validation roots in four independent lineage seeds. It stopped at the first whole worker wave above 100,000. The achieved count includes 75,264 mixed-sort and 25,088 Fold training roots.

| Training quantity | Count |
|---|---:|
| Proposed candidates | 111,677 |
| Rejected or out-of-grammar candidates | 1,848 |
| Duplicate statement keys screened out | 9,477 |
| Verified roots | 100,352 |
| Independently verified alternatives counted separately | 558 |
| Context tokens | 6,746,112 |
| Proof tokens including completion | 2,855,530 |

The two invocations took 32.79 seconds for the initial eight shards and 688.49 seconds to resume and reach 100K. Together that is about 139 training roots per elapsed second on this machine, including the validation batch. The sum of native worker verification time was 2,356.15 seconds across both roles. Worker time overlaps between four processes. The on-disk sum recorded in the lineage commits was 1,098,263,524 bytes. This is roughly 10.7 GB per million roots at this representation and does not account for checkpoint growth or a change in proof shape. The experiment retains the factory pilot, rejected counts, alternate proofs, committed source, native receipts and dependency indices.

A statement key combines the canonical goal and its declaration-basis fingerprint. No role shared a key with another collection role. Dropping basis identity yields 97,327 canonical training statements and 2,048 canonical validation statements, with 101 normalized cross-role matches. Those matches are reported because the same surface proposition across different mathematical worlds can still contribute structural exposure. The resulting validation sample is a development diagnostic.

The 100K run remains resumable at the immutable shard boundary. The first verification pilot and completed prefix are retained separately. The million-root stage was conditional on the trained proof results, exposure screening and available storage. It was not opened. [Factory summary](runs/v013-scale/factory-summary.json) · [Executable study](scripts/v013-study.sh) · [Diversity](V013_MATHEMATICAL_DIVERSITY.md)
