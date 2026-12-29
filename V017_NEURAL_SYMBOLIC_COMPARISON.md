# v0.17 neural-symbolic comparison

| Treatment | Proof-backed verified / 96 | Unplanted verified / 24 | Proof-backed model calls |
|---|---:|---:|---:|
| Optimized symbolic inversion | 96 | 3 | 0 |
| Bounded symbolic term enumeration | 16 | 0 | 0 |
| Seeded typed random ordering | 16 | 0 | 0 |
| Frozen neural term generator | 2 | 0 | 25,280 |
| Trained neural constructor | 41 | 1 | 19,782 |
| Targeted hybrid | 96 | 3 | 0 |
| Withheld teacher injection | 96 | — | 0 |

The trained model outperformed its frozen counterpart and the unguided controls. The optimized symbolic baseline closed every proof-backed task and three unplanted goals. The hybrid used the same constructions and byte-identical complete Lean inputs on all 96 proof-backed targets. Its apparent native wall-time difference is operational variation, because both procedures used 960 inspections and the hybrid made zero calls there. No computational amplification qualifies.

The trained model's inability to close any two-stage target despite a complete teacher oracle is a distinct negative finding. The evaluation does not establish a general claim against learned construction in other settings.

[Matched recorded outcomes](runs/v017-construction/analysis.json)
