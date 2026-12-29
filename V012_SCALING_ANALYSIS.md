# v0.12 scaling analysis

The factory reached the 10,000-root engineering target with 10,240 distinct audited training roots. The second invocation verified 9,984 more training roots in 140.77 seconds after an initial ten-shard pilot, about 70.9 training roots per second. The corpus directories occupy 89.4 MB across 10,752 training and validation roots. This includes native sources, audit logs, dependency indexes and committed payloads. Model checkpoints are separate.

| Training roots | Linear factory time estimate | Linear corpus storage estimate | Observed status |
|---:|---:|---:|---|
| 10,240 | Measured pilot and resumed collection | 89.4 MB with validation | Complete |
| 100,000 | 23.5 minutes | 0.83 GB | Further diversity review required |
| 1,000,000 | 3.9 hours | 8.3 GB | Unrun |
| 10,000,000 | 39 hours | 83 GB | Unrun |
| 100,000,000 | 16 days | 830 GB | Long-term ambition |

These estimates reuse a single local throughput and corpus-storage measurement. They exclude training, additional checking, deeper certificate distributions, larger indexing structures and policy evaluation. The 17 observed certificate skeletons are an expressiveness and diversity bottleneck. A larger run on these templates alone would not meet the intended scaling objective.

The matched 1.05M full fit completed 3,072 updates in 42.9 recorded training seconds. The 5.04M fit took 164.4 seconds and improved validation loss. The 19.90M profile completed 32 updates in 7.3 recorded seconds on a retry after an initial nonfinite training failure. It produced a roughly 239 MB checkpoint including optimizer state. The profile does not establish stable long-run behavior. [Corpus throughput](runs/v012-scale/analysis.json) · [20M profile](runs/v012-scale/capacity-20m-profile/outcome.json)
