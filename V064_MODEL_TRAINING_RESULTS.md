# v0.6.4 model training results

**DEVELOPMENT-ONLY.** The 10,596-parameter Java/DJL controller and 1,028-parameter linear scorer use their existing architectures. Fresh initializations used seed 6409301. The pairwise-only and same-menu joint variants had 16 updates across four epochs. The extended joint and linear variants had 84 updates, incorporating 17 auxiliary pointwise menus. Weight and Adam-moment files are written atomically. The joint loss combines completion cross-entropy, squared error on log bounded work and ranking loss on labeled comparisons. Auxiliary inputs contribute only completion and cost losses.

| Method | Completion Brier 6414 / 6415 | Cost MAE 6414 / 6415 | Verified choices |
| --- | ---: | ---: | ---: |
| Pairwise only | 0.248 / 0.246 | 124.2 / 85.8 | 2 / 2 |
| Joint, same menus | 0.241 / 0.227 | 123.5 / 85.1 | 2 / 2 |
| Joint, extended pointwise | 0.240 / 0.229 | 61.8 / 40.2 | 2 / 2 |
| Linear, extended pointwise | 0.234 / 0.218 | 121.0 / 82.5 | 2 / 2 |

The pairwise-only completion and cost outputs are diagnostic readings from unsupervised heads. Extended joint supervision improved work prediction relative to same-menu joint supervision on both check groups. The linear scorer had lower Brier error in both groups. All trained variants chose the same two verified conjectures, using 51 and 45 work units. Complexity and observed-variation heuristics made the same choices. Interest found two verified properties using 267 and 166 units. Registered random found one. The joint policy used ranking plus half the completion probability and a small log-cost penalty.

These are group-level results for two internal training-role lineages. The range across those two groups is reported directly. A reliable group-level uncertainty interval, calibrated predictions and prospective transfer require broader and separately qualified evaluation. The observed pointwise improvement did not improve ranking on the check. [Curves, checkpoints and predictions](runs/v064-behavior/development-fit) · [Fit commitment](runs/v064-behavior/fit-registration.sha256)
