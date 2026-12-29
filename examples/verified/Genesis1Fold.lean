import Lean

open Lean Elab Command

namespace GenesisAudit

private def foundation : List Name :=
  [`Genesis.U, `Genesis.U.z, `Genesis.U.s, `Genesis.U.rec,
   `Eq, `Eq.refl, `Eq.rec, `Eq.ndrec, `Eq.symm, `Eq.trans, `congrArg, `rfl, `letFun]

private def constants (e : Expr) : List Name :=
  match e with
  | .const n _ => [n]
  | .app f a => constants f ++ constants a
  | .lam _ t b _ | .forallE _ t b _ => constants t ++ constants b
  | .letE _ t v b _ => constants t ++ constants v ++ constants b
  | .mdata _ b => constants b
  | .proj n _ b => n :: constants b
  | _ => []

structure Report where
  protocol : Nat := 1
  declaration : String
  kind : String
  accepted : Bool
  dependencies : List String
  axioms : List String
  forbidden : List String
  deriving ToJson

private def walk (env : Environment) (allowed : List Name) (fuel : Nat)
    (todo : List Name) (seen axioms forbidden : NameSet) :
    Except String (NameSet × NameSet × NameSet) :=
  match fuel, todo with
  | _, [] => .ok (seen, axioms, forbidden)
  | 0, _ => .error "dependency traversal budget exhausted"
  | fuel + 1, n :: rest => do
    if seen.contains n then
      walk env allowed fuel rest seen axioms forbidden
    else
      let some info := env.find? n | throw s!"missing declaration {n}"
      let seen := seen.insert n
      let forbidden := if allowed.contains n && !info.isUnsafe && !info.isPartial then forbidden else forbidden.insert n
      let axioms := match info with
        | .axiomInfo _ => axioms.insert n
        | _ => axioms
      let refs := constants info.type ++ ((info.value? true).toList.flatMap constants)
      let refs := match info with
        | .inductInfo val => val.ctors ++ refs
        | .recInfo val => val.rules.flatMap (fun rule => rule.ctor :: constants rule.rhs) ++ refs
        | _ => refs
      walk env allowed fuel (refs ++ rest) seen axioms forbidden

private def names (s : NameSet) : List String :=
  (s.toList.map Name.toString).mergeSort (· ≤ ·)

elab "#genesis_audit " version:num root:ident "expect" expectedKind:str "[" prior:ident,* "]" : command => do
  unless version.getNat == 1 do
    throwError "unsupported Genesis audit protocol"
  let env ← getEnv
  let target := root.getId
  let some info := env.find? target | throwError "unknown audit target {target}"
  let kind := match info with
    | .defnInfo _ => "definition"
    | .thmInfo _ => "theorem"
    | .inductInfo _ => "inductive"
    | _ => "unsupported"
  let declared := target :: (prior.getElems.toList.map (·.getId))
  let generatedPrimitives := declared.flatMap fun name =>
    match env.find? name with
    | some (.inductInfo val) =>
      if val.all == [name] then
        let recursor := name ++ `rec
        match env.find? recursor with
        | some (.recInfo info) =>
          if info.all == [name] && info.rules.map (·.ctor) == val.ctors then recursor :: val.ctors
          else val.ctors
        | _ => val.ctors
      else []
    | _ => []
  if kind == "inductive" && !generatedPrimitives.any (fun n =>
    match env.find? n with
    | some (.ctorInfo ctor) => ctor.induct == target
    | _ => false) then
    throwError "expected a single generated inductive"
  let allowed := declared ++ foundation ++ generatedPrimitives
  let .ok (seen, axioms, forbidden) := walk env allowed 100000 [target] {} {} {}
    | throwError "dependency traversal failed"
  let report : Report := {
    declaration := target.toString
    kind
    accepted := kind == expectedKind.getString && kind != "unsupported" &&
      axioms.isEmpty && forbidden.isEmpty
    dependencies := (names seen).filter (· != target.toString)
    axioms := names axioms
    forbidden := names forbidden
  }
  logInfo m!"GENESIS_AUDIT { (toJson report).compress }"

end GenesisAudit

set_option maxHeartbeats 200000
namespace Genesis

inductive U : Type where
  | z : U
  | s : U → U

end Genesis

namespace Genesis

noncomputable def plus : U → U → U := fun x y => U.rec y (fun _ r => U.s r) x
theorem compute0 (x0 : U) : (plus U.z x0) = x0 := rfl
theorem compute1 (x0 : U) (x1 : U) : (plus (U.s x0) x1) = (U.s (plus x0 x1)) := rfl
noncomputable def times : U → U → U := fun x y => U.rec U.z (fun _ r => plus y r) x
theorem compute2 (x0 : U) : (times U.z x0) = U.z := rfl
theorem compute3 (x0 : U) (x1 : U) : (times (U.s x0) x1) = (plus x1 (times x0 x1)) := rfl
inductive Seq : Type where
  | nil : Seq
  | cons : U → Seq → Seq
noncomputable def cat : Seq → Seq → Seq := fun x y => Seq.rec y (fun h _ r => Seq.cons h r) x
theorem compute4 (x0 : Seq) : (cat Seq.nil x0) = x0 := rfl
theorem compute5 (x0 : U) (x1 : Seq) (x2 : Seq) : (cat (Seq.cons x0 x1) x2) = (Seq.cons x0 (cat x1 x2)) := rfl
noncomputable def rev : Seq → Seq := fun x => Seq.rec Seq.nil (fun h _ r => cat r (Seq.cons h Seq.nil)) x
theorem compute6  : (rev Seq.nil) = Seq.nil := rfl
theorem compute7 (x0 : U) (x1 : Seq) : (rev (Seq.cons x0 x1)) = (cat (rev x1) (Seq.cons x0 Seq.nil)) := rfl
noncomputable def mapS : Seq → Seq := fun x => Seq.rec Seq.nil (fun h _ r => Seq.cons (U.s h) r) x
theorem compute8  : (mapS Seq.nil) = Seq.nil := rfl
theorem compute9 (x0 : U) (x1 : Seq) : (mapS (Seq.cons x0 x1)) = (Seq.cons (U.s x0) (mapS x1)) := rfl
noncomputable def sumS : Seq → U := fun x => Seq.rec U.z (fun h _ r => plus h r) x
theorem compute10  : (sumS Seq.nil) = U.z := rfl
theorem compute11 (x0 : U) (x1 : Seq) : (sumS (Seq.cons x0 x1)) = (plus x0 (sumS x1)) := rfl
inductive Tree : Type where
  | leaf : U → Tree
  | fork : Tree → Tree → Tree
noncomputable def mirror : Tree → Tree := fun x => Tree.rec Tree.leaf (fun _ _ l r => Tree.fork r l) x
theorem compute12 (x0 : U) : (mirror (Tree.leaf x0)) = (Tree.leaf x0) := rfl
theorem compute13 (x0 : Tree) (x1 : Tree) : (mirror (Tree.fork x0 x1)) = (Tree.fork (mirror x1) (mirror x0)) := rfl
noncomputable def flatten : Tree → Seq := fun x => Tree.rec (fun h => Seq.cons h Seq.nil) (fun _ _ l r => cat l r) x
theorem compute14 (x0 : U) : (flatten (Tree.leaf x0)) = (Seq.cons x0 Seq.nil) := rfl
theorem compute15 (x0 : Tree) (x1 : Tree) : (flatten (Tree.fork x0 x1)) = (cat (flatten x0) (flatten x1)) := rfl
noncomputable def sumT : Tree → U := fun x => Tree.rec (fun h => h) (fun _ _ l r => plus l r) x
theorem compute16 (x0 : U) : (sumT (Tree.leaf x0)) = x0 := rfl
theorem compute17 (x0 : Tree) (x1 : Tree) : (sumT (Tree.fork x0 x1)) = (plus (sumT x0) (sumT x1)) := rfl
inductive WU (p : U → Prop) : Prop where
  | intro : (x : U) → p x → WU p
noncomputable def frontA : Tree → U → U := fun a => Tree.rec (fun _ k => (plus (U.s (U.s (U.s k))) U.z)) (fun _ _ l r k => l (r (plus (U.s U.z) (U.s (U.s (U.s k)))))) a
theorem compute18 (x0 : U) (x1 : U) : (frontA (Tree.leaf x0) x1) = (plus (U.s (U.s (U.s x1))) U.z) := rfl
theorem compute19 (x0 : Tree) (x1 : Tree) (x2 : U) : (frontA (Tree.fork x0 x1) x2) = (frontA x0 (frontA x1 (plus (U.s U.z) (U.s (U.s (U.s x2)))))) := rfl
noncomputable def frontB : Tree → U → U := fun a => Tree.rec (fun _ k => (U.s (U.s (U.s k)))) (fun _ _ l r k => l (r (plus (U.s U.z) (U.s (U.s (U.s k)))))) a
theorem compute20 (x0 : U) (x1 : U) : (frontB (Tree.leaf x0) x1) = (U.s (U.s (U.s x1))) := rfl
theorem compute21 (x0 : Tree) (x1 : Tree) (x2 : U) : (frontB (Tree.fork x0 x1) x2) = (frontB x0 (frontB x1 (plus (U.s U.z) (U.s (U.s (U.s x2)))))) := rfl
theorem acquiredAux : ∀ (x0 : Tree) (x1 : U), (frontA x0 x1) = (frontB x0 x1) := fun x0 x1 => (Tree.rec (motive := fun x0 => ∀ (x1 : U), (frontA x0 x1) = (frontB x0 x1)) (fun v1f0 x1 => (Eq.trans (Eq.trans (Eq.trans (Eq.trans (Eq.trans (compute18 v1f0 x1) (compute1 (U.s (U.s x1)) U.z)) (congrArg (fun cong0 => (U.s cong0)) (compute1 (U.s x1) U.z))) (congrArg (fun cong0 => (U.s cong0)) (congrArg (fun cong1 => (U.s cong1)) (compute1 x1 U.z)))) (U.rec (motive := fun x1 => (U.s (U.s (U.s (plus x1 U.z)))) = (U.s (U.s (U.s x1)))) ((Eq.trans (congrArg (fun cong0 => (U.s cong0)) (congrArg (fun cong1 => (U.s cong1)) (congrArg (fun cong2 => (U.s cong2)) (compute0 U.z)))) (Eq.refl (U.s (U.s (U.s U.z)))))) (fun v5f0 v5h0 => (Eq.trans (Eq.trans (congrArg (fun cong0 => (U.s cong0)) (congrArg (fun cong1 => (U.s cong1)) (congrArg (fun cong2 => (U.s cong2)) (compute1 v5f0 U.z)))) (congrArg (fun cong0 => (U.s cong0)) v5h0)) (Eq.refl (U.s (U.s (U.s (U.s v5f0))))))) x1)) (Eq.symm (compute20 v1f0 x1)))) (fun v2f0 v2f1 v2h0 v2h1 x1 => (Eq.trans (Eq.trans (Eq.trans (Eq.trans (Eq.trans (Eq.trans (compute19 v2f0 v2f1 x1) (v2h0 (frontA v2f1 (plus (U.s U.z) (U.s (U.s (U.s x1))))))) (congrArg (fun cong0 => (frontB v2f0 cong0)) (v2h1 (plus (U.s U.z) (U.s (U.s (U.s x1))))))) (congrArg (fun cong0 => (frontB v2f0 cong0)) (congrArg (fun cong1 => (frontB v2f1 cong1)) (compute1 U.z (U.s (U.s (U.s x1))))))) (congrArg (fun cong0 => (frontB v2f0 cong0)) (congrArg (fun cong1 => (frontB v2f1 cong1)) (congrArg (fun cong2 => (U.s cong2)) (compute0 (U.s (U.s (U.s x1)))))))) (Eq.refl (frontB v2f0 (frontB v2f1 (U.s (U.s (U.s (U.s x1)))))))) (Eq.symm (Eq.trans (Eq.trans (compute21 v2f0 v2f1 x1) (congrArg (fun cong0 => (frontB v2f0 cong0)) (congrArg (fun cong1 => (frontB v2f1 cong1)) (compute1 U.z (U.s (U.s (U.s x1))))))) (congrArg (fun cong0 => (frontB v2f0 cong0)) (congrArg (fun cong1 => (frontB v2f1 cong1)) (congrArg (fun cong2 => (U.s cong2)) (compute0 (U.s (U.s (U.s x1))))))))))) x0 x1)
end Genesis

namespace Genesis

theorem procedureResult : ∀ (x0 : Tree), (frontA x0 (U.s U.z)) = (frontB x0 (U.s U.z)) := fun x0 => (acquiredAux x0 (U.s U.z))
end Genesis
#genesis_audit 1 Genesis.procedureResult expect "theorem" [Genesis.plus, Genesis.compute0, Genesis.compute1, Genesis.times, Genesis.compute2, Genesis.compute3, Genesis.Seq, Genesis.cat, Genesis.compute4, Genesis.compute5, Genesis.rev, Genesis.compute6, Genesis.compute7, Genesis.mapS, Genesis.compute8, Genesis.compute9, Genesis.sumS, Genesis.compute10, Genesis.compute11, Genesis.Tree, Genesis.mirror, Genesis.compute12, Genesis.compute13, Genesis.flatten, Genesis.compute14, Genesis.compute15, Genesis.sumT, Genesis.compute16, Genesis.compute17, Genesis.WU, Genesis.frontA, Genesis.compute18, Genesis.compute19, Genesis.frontB, Genesis.compute20, Genesis.compute21, Genesis.acquiredAux]
