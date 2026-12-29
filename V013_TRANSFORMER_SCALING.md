# v0.13 transformer scaling

The four-layer causal program decoder retains the v0.12 vocabulary, typed goal serialization and checkpoint optimizer. A seeded permutation of length buckets uses every verified training row at least once before starting a new pass. All fitting uses DJL and native PyTorch on CPU. The runtime exposes no qualified GPU on this machine.

The volume endpoints are the matched 1,536 eight-row update checkpoint and one complete pass. Record actual examples because each bucket can finish with a partial batch. The 10K arms use the archived 10,240-row v0.12 union and the 100K arms use the v0.13 generator. This comparison changes both volume and generator distribution. The 1.05M versus 5.04M comparison at the same volume holds the training corpus and batch ordering fixed.

The 19.90M arm completed and reloaded all optimizer tensors after 128 updates. Its stability slice had 4,096 eligible roots. Finite tensors and a successful reload qualify this shape for profiling. The observed per-update cost projects a full 100K pass beyond the campaign budget. No substantial 20M training or million-root fitting was authorized after that profile.

Training loss is diagnostic. Complete proof success on previously unseen statement keys is reported separately. New fits are compared on the same exposure-screened subset of the 64-goal panel.

[Fit registration](V013_FIT_REGISTRATION.md) · [Optimizer implementation](genesis-learning/src/main/java/genesis/learning/Fit013.java) · [Development proof benchmark](V013_REASONING_BENCHMARK.md)

## Observed fits

| Fit | Unique roots at matched step | Draws at matched step | Matched validation loss | First-pass updates | First-pass validation loss | Recorded fit seconds |
|---|---:|---:|---:|---:|---:|---:|
| 1.05M historical 10K | 10,240 | 12,228 | 3.41873 | 1,286 | 3.24188 | 46.9 |
| 5.04M historical 10K | 10,240 | 12,228 | 4.08089 | 1,286 | 4.01853 | 211.1 |
| 1.05M v0.13 10K | 10,240 | 12,232 | 0.49934 | 1,287 | 0.58806 | 73.4 |
| 1.05M v0.13 10K, seed 130909 | 10,240 | 12,212 | 0.50023 | 1,287 | 0.53825 | 73.7 |
| 5.04M v0.13 10K | 10,240 | 12,232 | 0.44455 | 1,287 | 0.56681 | 168.6 |
| 1.05M v0.13 100K | 12,275 | 12,275 | 0.53737 | 12,551 | 0.25713 | 659.3 |
| 5.04M v0.13 100K | 12,275 | 12,275 | 0.37201 | 12,551 | 0.07095 | 1,410.6 |

Both full-corpus models consumed 100,352 unique rows, 2,855,530 proof targets and 9,501,290 total prediction tokens. The fixed matched update captures only 12.2% of those roots. The second compact seed tests only the same-generator 10K condition. The 19.90M stability run consumed 1,016 unique rows and 28,909 proof targets in 57.1 seconds. All recorded fit time across arms was 2,700.6 seconds.

The new-distribution comparison improves complete proofs as capacity and exposure increase on the composition panel. The historical 10K 5.04M fit remains stronger than the full-corpus 5.04M fit on the screened familiar assessment. Lower proof-token validation loss in the new generator does not predict retention of proofs from the earlier distribution. [Same-generator supplement](V013_VOLUME_CONTROL.md) · [Proof results](V013_REASONING_BENCHMARK.md)
