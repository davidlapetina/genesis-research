# v0.14 mathematical training mixture

The comparison uses exact authenticated proof rows from Genesis's v0.12 and v0.13 training sets. The historical pool includes the existing 10,240 roots. The current pool uses every eighth row within each verified v0.13 training shard, yielding 12,544 candidates. The concurrently collected v0.14 roots are kept outside these fits. Separate development validation shards establish a historical and a new-generator loss.

The frozen v0.13-to-v0.12 historical loss ratio was 7.39. The reciprocal v0.12-to-v0.13 new-generator ratio was 68.38. Both exceeded the 1.25 calibration cutoff. The registered rule selected 50% historical proof tokens for the balanced arms. This fixed two-reference calibration adapts data-domain weighting from DoReMi. [NeurIPS](https://proceedings.neurips.cc/paper_files/paper/2023/hash/dcba6be91359358c2355cd920da3fcbd-Abstract-Conference.html)

Each batch uses up to four trajectories. Equal traversal of shuffled strata balances environment, mechanism, registered proof difficulty, dependency-count range and primitive proof-work range. Dependency count is a degree proxy. The corpus analysis separately records certificate nesting depth. The last row is cut at each phase's exact target-token bound, and context tokens carry zero training loss. The old and new guards screen exact declaration-aware statement keys. Exact mathematical equivalence across distinct bases can survive this screen.

The comparison uses one unchanged 5.04M model shape. C continues the frozen v0.12 checkpoint on new-only experience. D continues from the same weights on balanced replay. E starts from the frozen v0.13 full-pass checkpoint and uses the same balanced replay. Each arm uses independently ordered sampling seeds 140513 and 140657. The two qualified inherited weight states remain fixed. Random-start A and B were outside this bounded comparison.

[Execution registration](V014_EXECUTION_REGISTRATION.md) · [Calibration artifact](runs/v014-cumulative/mixture-calibration.json)

## Realized training

| Treatment and sampler seed | Proof targets | Historical proof targets | Unique rows | Updates | Historic validation loss | New-generator validation loss |
|---|---:|---:|---:|---:|---:|---:|
| C 140513 | 131,072 | 0 | 3,415 | 1,131 | 0.619 | 0.572 |
| C 140657 | 131,072 | 0 | 3,403 | 1,129 | 0.664 | 0.623 |
| D 140513 | 131,072 | 65,559 | 3,917 | 1,273 | 0.230 | 0.729 |
| D 140657 | 131,072 | 65,538 | 3,902 | 1,270 | 0.223 | 0.706 |
| E 140513 | 131,072 | 65,559 | 3,917 | 1,273 | 0.148 | 0.245 |
| E 140657 | 131,072 | 65,538 | 3,902 | 1,270 | 0.165 | 0.240 |

Each run stores its 65,536-target checkpoint and later checkpoints. The two schedules sample different trajectories within the same strata. Both D/E pairs consume exactly the same examples and targets at each matched seed. Rounded historical exposure is about 50% in all four balanced fits. No arm traversed its complete eligible pool. These results characterize bounded continuation rather than multi-pass convergence.
