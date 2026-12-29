# v0.5.2 checked mathematics and derivations

The names below are the emitted declaration identifiers. They refer to different declarations in different runs. The examples describe formal relationships inside the corpus.

## Independent type and induction

In D with seed 0, the engine generated a type with two nullary constructors and one recursive unary constructor. Its first fold reconstructed the constructor tags. It enumerated propositions by pairing terms from the fold’s signature with compatible variables and constructor contexts. Lean checked the universal equality by the generated type’s own recursor.

```lean
inductive c1701 : Type where
  | j0 : c1701
  | j1 : c1701
  | j2 : c1701 → c1701

theorem c1703 (v0 : c1701) : c1702 v0 = v0
```

The statement listing omits the proof. The full artifact includes the two base cases and the equality congruence using the recursive hypothesis. The kernel receipt names `Genesis.c1701.rec`, the generated constructors, and the fold `Genesis.c1702`. No `Genesis.U` declaration is in this theorem’s audited closure. The later `c1704` applies `c1703` to `c1702 v0` and `c1705` uses it under the recursive constructor. Both are formally checked. [Exact D corpus](../runs/v052-followup/D-0/export/Corpus.lean) · [Proof and retrieval ledger](../runs/v052-followup/D-0/export/experience.jsonl)

## Cross-epoch abstraction reuse

The same run’s `c2701` has an additional binary recursive constructor. The fold `c2702` uses both recursive results in that branch. Lean checked the universal `c2707` over all four branches during epoch 2. In epoch 3 the ordinary typed proof path retrieved `c2707` with the substitution `v0 ↦ v0` while proving the constructor-context equality.

```lean
theorem c2707 (v0 : c2701) : c2702 v0 = v0
theorem c3708 (v0 : c2701) : c2701.j2 (c2702 v0) = c2701.j2 v0
```

The checked `c3708` proof uses `congrArg (fun v => c2701.j2 v) (c2707 v0)`. Its receipt and Lean body have the direct `c2707` dependency. The matched withholding run returned unresolved. The result is a formally derived consequence with a distinct statement, and the bounded ablation measures the implemented prover’s capability on that consequence. [Ablation and independent Lean inspections](../runs/v052-followup/D-0/result.json)

## Relations and a bounded S6 check

A generated map `c2703 : c2701 → c1701` determines a relation `c2705 (x : c2701) (y : c1701) : Prop := c2703 x = y`. In D, `c2709` proves a closed instance between the base constructors. E and F produce three closed cross-carrier instances per seed. The two-epoch S6 fixture additionally proves two quantified conditional properties across the two carriers. For example, in the S6 snapshot, `c2709` proves this proposition by equality congruence using its premise.

```lean
theorem c2709 (v0 : c2701) (v1 : c1701) :
  c2703 v0 = v1 → c2704 (c2703 v0) = c2704 v1
```

The S6 experiment establishes a conditional monomorphic claim connecting two generated types. Parameterization over arbitrary carriers and generalized induction across carrier families remain open. [Exact S6 corpus](../runs/v052-acceptance/s6-conditionals/export/Corpus.lean) · [Independent replay](../runs/v052-acceptance/s6-conditionals/replay.json)

## Historical family and duplicate

In the v0.5 pilot for family 18, the family `c3503` was verified at ledger event 62. The same equation reappeared as `t17` at event 196. A scratch replay independently verified the 42 admissions before `t17` and passed the actual historical goal through the production v0.5.2 index. It selected `c3503` as an alpha/orientation-equivalent duplicate. With only that concept withheld, the cross-category index reported no duplicate. A separate named test certificate for `t17` applied `c3503` directly and passed native dependency auditing. The original `t17`, its proof, and its original credit remain preserved. [Historical source ledger](../runs/v05-autonomous-pilot/cycle-005/observations/family-18-0-export/experience.jsonl) · [Replay fixture and result](../runs/v052-acceptance/historical-duplicate/result.json)
