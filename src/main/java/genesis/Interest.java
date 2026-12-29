package genesis;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static genesis.Syntax.*;

final class Interest {
    record Weights(int version, int novelty, int independence, int generalization, int reuse,
                   int compression, int effort, int downstream) {
        Weights {
            if (version != 1) throw new IllegalArgumentException("Unknown interest scoring version");
            for (int weight : new int[] {novelty, independence, generalization, reuse, compression, effort, downstream}) {
                if (weight < 0 || weight > 1000) throw new IllegalArgumentException("Interest weight outside [0, 1000]");
            }
        }

        static Weights defaults() {
            return new Weights(1, 5, 3, 4, 2, 1, 1, 4);
        }
    }

    record Signals(int newMotifs, int mixedConcepts, int nonContextual, int sharedBinders, int reusableOccurrences, int sizeReduction,
                   int expressionNodes, List<Integer> concepts) {}

    static final class Context {
        private final Set<String> seen = new HashSet<>();
        private final java.util.Map<Integer, Integer> use = new java.util.HashMap<>();

        Context(List<Definition> definitions, List<Theorem> theorems) {
            for (Definition d : definitions) {
                motifs(d.base(), seen);
                motifs(d.step(), seen);
                calls(d.base()).forEach(id -> use.merge(id, 1, Integer::sum));
                calls(d.step()).forEach(id -> use.merge(id, 1, Integer::sum));
            }
            for (Theorem t : theorems) {
                motifs(t.equation().left(), seen);
                motifs(t.equation().right(), seen);
                concepts(t.equation()).forEach(id -> use.merge(id, 1, Integer::sum));
            }
        }

        Signals observe(Equation eq) {
            var patterns = new HashSet<String>();
            motifs(eq.left(), patterns);
            motifs(eq.right(), patterns);
            patterns.removeAll(seen);
            var symbols = concepts(eq);
            var shared = eq.left().variables();
            shared.retainAll(eq.right().variables());
            int a = eq.left().size();
            int b = eq.right().size();
            return new Signals(patterns.size(), Math.max(0, symbols.size() - 1), contextual(eq) ? 0 : 1, shared.size(),
                symbols.stream().mapToInt(id -> Math.min(4, use.getOrDefault(id, 0))).sum(),
                Math.abs(a - b), a + b, List.copyOf(symbols));
        }
    }

    static int score(Signals s, Weights w) {
        return w.novelty() * s.newMotifs() + w.independence() * (s.mixedConcepts() + s.nonContextual())
            + w.generalization() * s.sharedBinders() + w.reuse() * s.reusableOccurrences()
            + w.compression() * s.sizeReduction() - w.effort() * s.expressionNodes();
    }

    private static boolean contextual(Equation equation) {
        return switch (equation.left()) {
            case Succ ignored -> equation.right() instanceof Succ;
            case Call(var id, var left, var right) when equation.right() instanceof Call call && call.id() == id ->
                left.equals(call.left()) || right.equals(call.right());
            default -> false;
        };
    }

    static Set<Integer> concepts(Equation equation) {
        var ids = calls(equation.left());
        ids.addAll(calls(equation.right()));
        return ids;
    }

    static Set<Integer> calls(Term term) {
        var result = new TreeSet<Integer>();
        visit(term, result);
        return result;
    }

    private static void visit(Term term, Set<Integer> result) {
        switch (term) {
            case Succ(var child) -> visit(child, result);
            case Call(var id, var left, var right) -> {
                result.add(id);
                visit(left, result);
                visit(right, result);
            }
            default -> { }
        }
    }

    private static String head(Term term) {
        return switch (term) {
            case Call(var id, var left, var right) -> "f" + id;
            case Succ ignored -> "successor";
            case Zero ignored -> "zero";
            case Var ignored -> "variable";
        };
    }

    private static void motifs(Term term, Set<String> patterns) {
        switch (term) {
            case Call(var id, var left, var right) -> {
                patterns.add(head(term) + "(" + head(left) + "," + head(right) + ")");
                motifs(left, patterns);
                motifs(right, patterns);
            }
            case Succ(var child) -> {
                patterns.add(head(term) + "(" + head(child) + ")");
                motifs(child, patterns);
            }
            default -> { }
        }
    }

    static boolean instance(Equation pattern, Equation candidate) {
        return instance(pattern.left(), pattern.right(), candidate.left(), candidate.right())
            || instance(pattern.left(), pattern.right(), candidate.right(), candidate.left());
    }

    private static boolean instance(Term patternLeft, Term patternRight, Term left, Term right) {
        var bindings = new java.util.EnumMap<Variable, Term>(Variable.class);
        return ProofSearch.match(patternLeft, left, List.of(Variable.values()), bindings)
            && ProofSearch.match(patternRight, right, List.of(Variable.values()), bindings);
    }

    private Interest() {}
}
