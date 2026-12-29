open Lean Elab Command

namespace ObservatoryAudit

private def refs (e : Expr) : List Name :=
  match e with
  | .const n _ => [n]
  | .app f a => refs f ++ refs a
  | .lam _ t b _ | .forallE _ t b _ => refs t ++ refs b
  | .letE _ t v b _ => refs t ++ refs v ++ refs b
  | .mdata _ b => refs b
  | .proj n _ b => n :: refs b
  | _ => []

structure Report where
  declaration : String
  direct : List String
  dependencies : List String
  axioms : List String
  unsafeOrPartial : List String
  deriving ToJson

private def visit (env : Environment) (fuel : Nat) (todo : List Name)
    (seen axioms unsafeNames : NameSet) : Except String (NameSet × NameSet × NameSet) :=
  match fuel, todo with
  | _, [] => .ok (seen, axioms, unsafeNames)
  | 0, _ => .error "dependency traversal budget exhausted"
  | fuel + 1, n :: rest => do
    if seen.contains n then visit env fuel rest seen axioms unsafeNames
    else
      let some i := env.find? n | throw s!"missing declaration {n}"
      let as := if i.isUnsafe || i.isPartial then unsafeNames.insert n else unsafeNames
      let ax := match i with
        | .axiomInfo _ => axioms.insert n
        | _ => axioms
      let names := refs i.type ++ (i.value? true).toList.flatMap refs
      let names := match i with
        | .inductInfo v => v.ctors ++ names
        | .recInfo v => v.rules.flatMap (fun rule => rule.ctor :: refs rule.rhs) ++ names
        | _ => names
      visit env fuel (names ++ rest) (seen.insert n) ax as

private def names (s : NameSet) : List String :=
  (s.toList.map Name.toString).mergeSort (· ≤ ·)

elab "#observatory_audit " root:ident : command => do
  let env ← getEnv
  let target := root.getId
  let some info := env.find? target | throwError "unknown target"
  let .ok (dep, ax, suspicious) := visit env 200000 [target] {} {} {}
    | throwError "independent dependency audit incomplete"
  let direct := refs info.type ++ (info.value? true).toList.flatMap refs
  let report : Report := {
    declaration := target.toString
    direct := names (direct.foldl (fun (s : NameSet) n => s.insert n) {})
    dependencies := (names dep).filter (· != target.toString)
    axioms := names ax
    unsafeOrPartial := names suspicious
  }
  logInfo m!"OBSERVATORY_AUDIT { (toJson report).compress }"

end ObservatoryAudit
