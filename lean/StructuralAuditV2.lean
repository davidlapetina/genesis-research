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
