# v0.13 first Level 1 reinforcement learning campaign

The locked 5.04M checkpoint independently verified 38 of 64 acquisition exercises. All update arms started from identical weights and optimizer moments. The update experiment retained four trainable arms and a frozen comparison.

- Synthetic continuation draws 24 historical checked demonstrations per update.
- Expert iteration samples its own verified trajectories and repeats successful examples to fill a 24-row batch.
- Masked REINFORCE samples 24 fresh exercises from the registered competence-adaptive curriculum at temperature 0.55.
- Masked REINFORCE with replay adds four historical examples with a fixed positive log-likelihood weight in each masked policy update.

Every sampled action records the exact legal mask used in its log probability. Advantages are centered across the current on-policy batch and scaled by sequence length. Complete independently verified trajectories receive reward one plus a bounded efficiency bonus up to 0.05. Invalid, unresolved and resource-censored attempts receive zero completion reward. The learner authenticates the native certificate source and audit before assigning reward. Each exercise key is eligible once per arm. Unverified partial achievements were retained only as traces.

The inherited optimizer uses Adam with learning rate 0.00035 for supervised updates and 0.00005 for policy updates. Thus equal update counts compare the implemented treatment packages. They do not isolate the effect of the reinforcement objective at identical learning rates or examples seen. Policy replay also adds four demonstrations per update. All treatment endpoints are frozen at round 12 before evaluating identically budgeted typed inference on the independent familiar cohort.

[Prospective policy registration](V013_POLICY_REGISTRATION.md) · [Qualification](runs/v013-scale/policy/gate.json) · [Typed policy implementation](genesis-learning/src/main/java/genesis/learning/Campaign013.java)

## Observed policy outcomes

| Treatment | New exercises attempted | Verified acquisitions | Optimizer updates | Verified assessment |
|---|---:|---:|---:|---:|
| Frozen typed reference | — | — | 0 | 37/64 |
| Continued synthetic supervision | — | — | 12 | 38/64 |
| Expert iteration | 288 | 118 | 12 | 35/64 |
| Masked policy gradient | 288 | 121 | 12 | 38/64 |
| Masked policy gradient with replay | 288 | 121 | 12 | 38/64 |

The two policy arms closed the same 38 targets. Continued supervision also closed 38, with two successes unique to each treatment. Pure RL gained one goal over the frozen reference. The paired eight-lineage interval for that gain was 0.00 to 4.69 percentage points. The Level 1 pipeline acquired and independently checked new trajectories and trained both masked policies. The comparison does not establish a weight-based improvement attributable to reinforcement learning.

[Assessment and rollout artifacts](runs/v013-scale/policy) · [Frozen checkpoint commitments](runs/v013-scale/policy/freeze.json)
