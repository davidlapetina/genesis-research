open Lean Elab Command Meta

elab "#inspect_genesis " target:ident : command => do
  let some info := (← getEnv).find? target.getId | throwError "missing declaration"
  let names (xs : Array Name) := (xs.toList.map Name.toString).mergeSort (· ≤ ·)
  let axioms ← Lean.collectAxioms target.getId
  let definitional ← liftTermElabM do
    forallTelescope info.type fun _ body => do
      match body.eq? with
      | some (_, a, b) => withTransparency .all (isDefEq a b)
      | none => pure false
  let body := (info.value? true).map Expr.getUsedConstants |>.getD #[]
  logInfo m!"AUDIT_INSPECT {((Json.mkObj [
    ("name", toJson target.getId.toString),
    ("typeRefs", toJson (names info.type.getUsedConstants)),
    ("valueRefs", toJson (names body)),
    ("axioms", toJson (names axioms)),
    ("unsafe", toJson (info.isUnsafe || info.isPartial)),
    ("definitional", toJson definitional)
  ]).compress)}"
