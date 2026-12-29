package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import static genesis.Typed.*;

/** Constructor-free abstraction of a checked unary composition diagram. */
final class Parametric {
    record Schema(int iterations, List<Integer> sourcePremises) implements Concept.Shape {
        Schema {
            checkDepth(iterations);
            sourcePremises = List.copyOf(sourcePremises);
            if (sourcePremises.size() < 2 || sourcePremises.stream().distinct().count() != sourcePremises.size()
                || sourcePremises.stream().anyMatch(id -> id < 1)) throw new IllegalArgumentException("Expected distinct source premises");
        }
    }

    record Diagram(int input, int output, int before, int map, int after, int premise, boolean reversed) {
        Diagram {
            if (input < 1 || output < 1 || input == output || before < 1 || map < 1 || after < 1 || premise < 1) {
                throw new IllegalArgumentException("Expected a checked cross-carrier diagram");
            }
        }

        Statement statement(int iterations) {
            Term variable = new Variable(0);
            Term left = variable;
            Term right = call(map, variable);
            for (int i = 0; i < iterations; i++) {
                left = call(before, left);
                right = call(after, right);
            }
            return new Statement(List.of(input), new Equality(call(map, left), right), List.of(), 0);
        }
    }

    record Instance(int schema, Diagram diagram, int iterations) implements Concept.Shape {
        Instance {
            checkDepth(iterations);
            if (schema < 1 || diagram == null) throw new IllegalArgumentException("Missing checked schema or diagram");
        }
        List<String> references() {
            return java.util.stream.IntStream.of(schema, diagram.input(), diagram.output(), diagram.before(),
                diagram.map(), diagram.after(), diagram.premise()).distinct().mapToObj(n -> "Genesis.c" + n).toList();
        }
        String canonical(IntFunction<String> names) {
            return Typed.canonical(new Claim(diagram.statement(iterations), null), names);
        }
    }

    static Apply call(int id, Term term) { return new Apply(id, List.of(term)); }

    static Diagram observe(int premise, Statement claim, Context context) {
        if (claim.sorts().size() != 1 || claim.sorts().getFirst() < 1 || !claim.premises().isEmpty()
            || claim.relation() != 0) return null;
        for (boolean reversed : List.of(false, true)) {
            Term left = reversed ? claim.goal().right() : claim.goal().left();
            Term right = reversed ? claim.goal().left() : claim.goal().right();
            if (!(left instanceof Apply h) || !(right instanceof Apply g)
                || h.args().size() != 1 || g.args().size() != 1
                || !(h.args().getFirst() instanceof Apply f) || !(g.args().getFirst() instanceof Apply map)
                || h.function() != map.function() || !f.args().equals(List.of(new Variable(0)))
                || !map.args().equals(List.of(new Variable(0)))) continue;
            int input = claim.sorts().getFirst();
            int output = context.type(left, claim.sorts());
            if (input != output && context.type(right, claim.sorts()) == output) {
                return new Diagram(input, output, f.function(), h.function(), g.function(), premise, reversed);
            }
        }
        return null;
    }

    static List<Diagram> eligible(Context context) {
        var result = new ArrayList<Diagram>();
        for (Map.Entry<Integer, Claim> entry : context.claims.entrySet()) {
            var diagram = observe(entry.getKey(), entry.getValue().statement(), context);
            if (diagram != null) result.add(diagram);
        }
        return List.copyOf(result);
    }

    static boolean supported(List<Diagram> diagrams, Context context) {
        return diagrams.stream().map(d -> List.of(signature(d.input(), context), signature(d.output(), context)))
            .distinct().count() >= 2 && diagrams.stream().map(Diagram::input).distinct().count() >= 2;
    }

    private static List<List<Integer>> signature(int sort, Context context) {
        return context.data.get(sort).stream()
            .map(fields -> fields.stream().map(field -> field == sort ? SELF : field).toList()).toList();
    }

    static String leanSchema(String name, Schema schema) {
        int n = schema.iterations();
        return "theorem " + name + " (A B : Type) (f : A → A) (h : A → B) (g : B → B)\n"
            + "    (p : ∀ x : A, h (f x) = g (h x)) (x : A) : h (" + iterate("f", "x", n)
            + ") = " + iterate("g", "(h x)", n) + " :=\n  " + proof(n) + "\n";
    }

    private static String proof(int n) {
        if (n == 1) return "(p x)";
        return "(Eq.trans (p (" + iterate("f", "x", n - 1) + ")) (congrArg g " + proof(n - 1) + "))";
    }

    private static String iterate(String name, String argument, int depth) {
        return depth == 1 ? name + " " + argument : name + " (" + iterate(name, argument, depth - 1) + ")";
    }

    static String leanInstance(String name, Instance instance) {
        var d = instance.diagram();
        String premise = d.reversed() ? "(fun z => Eq.symm (c" + d.premise() + " z))" : "c" + d.premise();
        return "theorem " + name + " (x : c" + d.input() + ") : c" + d.map() + " ("
            + iterate("c" + d.before(), "x", instance.iterations()) + ") = "
            + iterate("c" + d.after(), "(c" + d.map() + " x)", instance.iterations()) + " :=\n  c"
            + instance.schema() + " c" + d.input() + " c" + d.output() + " c" + d.before() + " c" + d.map()
            + " c" + d.after() + " " + premise + " x\n";
    }

    private static void checkDepth(int n) {
        if (n < 2 || n > 3) throw new IllegalArgumentException("Invalid bounded composition depth");
    }

    private Parametric() {}
}
