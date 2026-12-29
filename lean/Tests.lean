-- Concatenate Audit.lean, Foundation.lean, then this fixture.
namespace Genesis

theorem clean (x : U) : x = x := Eq.refl x
axiom contamination : U.z = U.s U.z
theorem tainted : U.z = U.s U.z := contamination
theorem transitive : U.z = U.s U.z := tainted
def outside (n : Nat) : Nat := Nat.succ n
theorem outsideUse : U.z = U.z := (fun (_ : Nat) => Eq.refl U.z) (outside Nat.zero)

end Genesis

#genesis_audit 1 Genesis.clean expect "theorem" []
#genesis_audit 1 Genesis.transitive expect "theorem" [Genesis.tainted, Genesis.contamination]
#genesis_audit 1 Genesis.outsideUse expect "theorem" [Genesis.outside]
