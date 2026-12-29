import Init

namespace Genesis

inductive U : Type where
  | z : U
  | s : U → U

end Genesis

namespace Genesis

noncomputable def f18_1 (a b : U) : U :=
  U.rec (motive := fun _ => U) (U.s (U.s (U.s (U.s (U.s (U.s a)))))) (fun (p r : U) => (U.s r)) b

noncomputable def f18_5 (a b : U) : U :=
  U.rec (motive := fun _ => U) (U.s (U.s (U.s (U.s a)))) (fun (p r : U) => (f18_1 U.z r)) b

noncomputable def f25_1 (a b : U) : U :=
  U.rec (motive := fun _ => U) (U.s (U.s (U.s (U.s (U.s (U.s (U.s (U.s a)))))))) (fun (p r : U) => (U.s (U.s r))) b

noncomputable def f25_3 (a b : U) : U :=
  U.rec (motive := fun _ => U) (U.s (U.s (U.s (U.s (U.s a))))) (fun (p r : U) => (f25_1 (U.s r) U.z)) b

noncomputable def f25_7 (a b : U) : U :=
  U.rec (motive := fun _ => U) (U.s (U.s (U.s (U.s a)))) (fun (p r : U) => (f25_3 (U.s r) U.z)) b

theorem offset18 (r : U) : f18_1 U.z r = U.s (U.s (U.s (U.s (U.s (U.s r))))) := by
  induction r with
  | z => rfl
  | s r ih => exact congrArg U.s ih

theorem equalTranslation (a b : U) : f18_5 a b = f25_7 a b := by
  induction b with
  | z => rfl
  | s b ih =>
    change f18_1 U.z (f18_5 a b) = f25_3 (U.s (f25_7 a b)) U.z
    rw [offset18, ih]
    rfl

end Genesis

#print axioms Genesis.equalTranslation
