package genesis;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static genesis.Syntax.*;
import static genesis.Syntax.Variable.*;

final class LeanEmitter {
    static String definition(Definition d) {
        return "noncomputable def f%d (a b : U) : U :=\n  U.rec (motive := fun _ => U) %s (fun (p r : U) => %s) b\n"
            .formatted(d.id(), term(d.base()), term(d.step()));
    }

    static String theorem(Theorem t) {
        String binders = t.equation().binders().stream().map(LeanEmitter::variable).collect(Collectors.joining(" "));
        String arguments = binders.isEmpty() ? "" : " (" + binders + " : U)";
        return "theorem t%d%s : %s :=\n  %s\n".formatted(t.id(), arguments, equation(t.equation()), proof(t.proof()));
    }

    static String section(List<String> declarations) {
        return "\nnamespace Genesis\n\n" + String.join("\n", declarations) + "\nend Genesis\n";
    }

    static String variable(Variable variable) {
        return variable == Z ? "uZ" : variable.name().toLowerCase(Locale.ROOT);
    }

    static String term(Term term) {
        return switch (term) {
            case Zero ignored -> "U.z";
            case Var(var name) -> variable(name);
            case Succ(var child) -> "(U.s " + term(child) + ")";
            case Call(var id, var left, var right) -> "(f%d %s %s)".formatted(id, term(left), term(right));
        };
    }

    static String equation(Equation equation) {
        return term(equation.left()) + " = " + term(equation.right());
    }

    static String proof(Proof proof) {
        return switch (proof) {
            case Refl(var term) -> "(Eq.refl " + term(term) + ")";
            case Compute(var equation) -> "(show " + equation(equation) + " from rfl)";
            case Trans(var first, var second) -> "(Eq.trans " + proof(first) + " " + proof(second) + ")";
            case Symm(var inner) -> "(Eq.symm " + proof(inner) + ")";
            case Congr(var context, var inner) -> "(congrArg (fun (h : U) => " + term(context) + ") " + proof(inner) + ")";
            case ConceptLemma(var id, var arguments) -> arguments.isEmpty() ? "c" + id :
                "(c" + id + " " + arguments.stream().map(LeanEmitter::term).collect(java.util.stream.Collectors.joining(" ")) + ")";
            case Lemma(var id, var arguments) -> arguments.isEmpty() ? "t" + id :
                "(t" + id + " " + arguments.stream().map(LeanEmitter::term).collect(Collectors.joining(" ")) + ")";
            case Hypothesis ignored -> "ih";
            case Induction(var equation, var variable, var base, var step) ->
                "(U.rec (motive := fun (w : U) => %s) %s (fun (k : U) (ih : %s) => %s) %s)"
                    .formatted(equation(equation.substitute(variable, new Var(W))), proof(base),
                        equation(equation.substitute(variable, new Var(K))), proof(step), variable(variable));
        };
    }

    private LeanEmitter() {}
}
