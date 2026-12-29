package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static genesis.Typed.*;

final class TypedLean {
    static String sort(int id) { return id == U ? "U" : "c" + id; }
    private static String variable(int i) { return "v" + i; }
    private static String hypothesis(int i) { return "hyp" + i; }

    static String declaration(Concept.Proposal proposal) {
        String name = proposal.name();
        return switch (proposal.shape()) {
            case Data data -> {
                var out = new StringBuilder("inductive ").append(name).append(" : Type where\n");
                for (int i = 0; i < data.constructors().size(); i++) {
                    out.append("  | j").append(i).append(" : ");
                    data.constructors().get(i).forEach(id -> out.append(id == SELF ? name : sort(id)).append(" → "));
                    out.append(name).append('\n');
                }
                yield out.toString();
            }
            case Operation op -> {
                String value = op.body() == null ? fold(op) : term(op.body());
                yield "noncomputable def " + name + bind(op.inputs()) + " : " + sort(op.output()) + " :=\n  " + value + "\n";
            }
            case Relation relation -> "def " + name + bind(relation.sorts()) + " : Prop :=\n  " + eq(relation.equation()) + "\n";
            case Claim c -> {
                var statement = c.statement();
                String goal = statement.relation() > 0
                    ? app("c" + statement.relation(), statement.relationArgs().stream().map(TypedLean::term).toList())
                    : eq(statement.goal());
                String premises = statement.premises().stream().map(p -> "(" + eq(p) + ") → ").collect(Collectors.joining());
                String proof = lambda(IntStream.range(0, statement.premises().size()).mapToObj(TypedLean::hypothesis).toList(),
                    proof(c.proof()));
                yield "theorem " + name + bind(statement.sorts()) + " : " + premises + goal + " :=\n  " + proof + "\n";
            }
            default -> throw new IllegalArgumentException("Expected typed declaration");
        };
    }

    private static String fold(Operation op) {
        int arity = op.inputs().size();
        var branches = new ArrayList<String>();
        for (int i = 0; i < op.branches().size(); i++) {
            var fields = branchSorts(op, op.signature().get(i));
            var params = IntStream.range(arity, fields.size()).mapToObj(TypedLean::variable).toList();
            branches.add("(" + lambda(params, term(op.branches().get(i))) + ")");
        }
        return "(" + sort(op.inputs().getFirst()) + ".rec (motive := fun _ => " + sort(op.output()) + ") "
            + String.join(" ", branches) + " v0)";
    }

    private static String bind(List<Integer> sorts) {
        return IntStream.range(0, sorts.size()).mapToObj(i -> " (" + variable(i) + " : " + sort(sorts.get(i)) + ")")
            .collect(Collectors.joining());
    }
    static String eq(Equality eq) { return term(eq.left()) + " = " + term(eq.right()); }
    static String term(Term term) {
        return switch (term) {
            case Variable v -> variable(v.index());
            case Constructor c -> app(c.sort() == U ? c.ordinal() == 0 ? "U.z" : "U.s" : sort(c.sort()) + ".j" + c.ordinal(),
                c.args().stream().map(TypedLean::term).toList());
            case Apply f -> app("c" + f.function(), f.args().stream().map(TypedLean::term).toList());
        };
    }
    private static String app(String operator, List<String> args) {
        return args.isEmpty() ? operator : "(" + operator + " " + String.join(" ", args) + ")";
    }
    private static String lambda(List<String> variables, String body) {
        return variables.isEmpty() ? body : "fun " + String.join(" ", variables) + " => " + body;
    }
    static String proof(Proof p) {
        return switch (p) {
            case Convert c -> "(show " + eq(c.equality()) + " from rfl)";
            case Use u -> {
                var args = new ArrayList<>(u.arguments().stream().map(TypedLean::term).toList());
                u.premises().forEach(premise -> args.add(proof(premise)));
                yield app("c" + u.concept(), args);
            }
            case Hypothesis h -> hypothesis(h.index());
            case Symmetry s -> app("Eq.symm", List.of(proof(s.inner())));
            case Chain c -> app("Eq.trans", List.of(proof(c.first()), proof(c.second())));
            case Congruence c -> app("congrArg", List.of("(fun (" + variable(c.hole()) + " : " + sort(c.sort())
                + ") => " + term(c.context()) + ")", proof(c.inner())));
            case Eliminate e -> {
                var branches = e.branches().stream().map(branch -> {
                    var binders = new ArrayList<>(branch.fields().stream().map(TypedLean::variable).toList());
                    branch.hypotheses().forEach(i -> binders.add(hypothesis(i)));
                    return "(" + lambda(binders, proof(branch.proof())) + ")";
                }).toList();
                yield "(" + sort(e.sort()) + ".rec (motive := fun " + variable(e.variable()) + " => " + eq(e.motive())
                    + ") " + String.join(" ", branches) + " " + variable(e.variable()) + ")";
            }
        };
    }

    private TypedLean() {}
}
