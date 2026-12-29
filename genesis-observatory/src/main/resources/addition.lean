namespace ObservatoryWitness
open Genesis

def toNat : U → Nat
  | U.z => 0
  | U.s x => (toNat x).succ

def fromNat : Nat → U
  | 0 => U.z
  | Nat.succ x => U.s (fromNat x)

theorem leftInverse (x : U) : fromNat (toNat x) = x := by
  induction x with
  | z => rfl
  | s x ih => exact congrArg U.s ih

theorem rightInverse (n : Nat) : toNat (fromNat n) = n := by
  induction n with
  | zero => rfl
  | succ n ih => exact congrArg Nat.succ ih

theorem preservesAddition (x y : U) : toNat (Genesis.@OP@ x y) = toNat x + toNat y := by
  induction y with
  | z => rfl
  | s y ih => exact congrArg Nat.succ ih

theorem injective (x y : U) (h : toNat x = toNat y) : x = y :=
  (leftInverse x).symm.trans ((congrArg fromNat h).trans (leftInverse y))

theorem statementEquivalence :
    (∀ x y : U, Genesis.@OP@ y x = Genesis.@OP@ x y) ↔
    (∀ x y : Nat, y + x = x + y) := by
  constructor
  · intro h x y
    have e := congrArg toNat (h (fromNat x) (fromNat y))
    simpa only [preservesAddition, rightInverse] using e
  · intro h x y
    apply injective
    simp only [preservesAddition]
    exact h (toNat x) (toNat y)

@WITNESSES@

end ObservatoryWitness

#observatory_audit Nat.add_comm
#observatory_audit ObservatoryWitness.leftInverse
#observatory_audit ObservatoryWitness.rightInverse
#observatory_audit ObservatoryWitness.preservesAddition
#observatory_audit ObservatoryWitness.statementEquivalence
#observatory_audit ObservatoryWitness.fromGenesis
#observatory_audit ObservatoryWitness.fromEstablished
