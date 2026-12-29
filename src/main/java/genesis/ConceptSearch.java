package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static genesis.Concept.*;
import static genesis.Syntax.*;
import static genesis.Syntax.Variable.*;

final class ConceptSearch {
    private static final List<Variable> SLOTS = List.of(X, Y, Z);

    record Candidate(Shape shape, List<Integer> origins) {}
    private record Motif(Term term, List<Integer> sources) {}
    private record Pair(Term a, Term b) {}

    static List<Candidate> plan(Options flags, List<Theorem> theorems, List<Definition> definitions,
                                List<Proposal> concepts) {
        if (theorems.isEmpty()) return List.of();
        var out = new ArrayList<Candidate>();
        var recent = theorems.subList(Math.max(0, theorems.size() - flags.window()), theorems.size());
        for (var prior : concepts) {
            switch (prior.shape()) {
                case Function f -> {
                    var folded = fold(prior.id(), f, recent);
                    if (folded != null) out.add(folded);
                    var t = recent.getFirst();
                    out.add(new Candidate(new Lift(prior.id(), f.parameters().size(), t.equation(), t.id()), List.of(t.id())));
                }
                case Relation r -> {
                    if (!prior.origins().isEmpty()) out.add(new Candidate(
                        new Witness(prior.id(), r, prior.origins().getFirst()), prior.origins()));
                    if (flags.conditional() && r.quantified().isEmpty()) {
                        out.add(new Candidate(new Conditional(prior.id(), r.equation()), prior.origins()));
                    }
                }
                default -> { }
            }
        }
        var motifs = motifs(recent);
        for (int arity : flags.functionArities()) {
            var picked = motifs.stream().filter(m -> m.term().variables().size() == arity && m.term().size() > arity + 1)
                .findFirst().orElse(null);
            if (picked == null) {
                var atoms = new ArrayList<Term>();
                atoms.add(new Zero());
                SLOTS.subList(0, arity).forEach(v -> atoms.add(new Var(v)));
                Term composed = Grammar.terms(atoms, definitions, 5, 800).stream()
                    .filter(t -> t.variables().size() == arity && t.size() > arity + 1).findFirst().orElse(null);
                if (composed != null) picked = new Motif(composed, List.of());
            }
            if (picked != null) {
                out.add(new Candidate(new Function(List.copyOf(picked.term().variables()), picked.term()), picked.sources()));
            }
        }
        if (flags.predicates()) relation(recent, 1, false, out);
        if (flags.relations()) relation(recent, 2, false, out);
        if (flags.quantified()) relation(recent, 2, true, out);
        if (flags.inductive() && concepts.stream().noneMatch(p -> p.shape() instanceof Data)) {
            int fields = Math.min(2, recent.stream().mapToInt(t -> t.equation().binders().size()).max().orElse(1));
            out.add(new Candidate(new Data(List.of(0, fields), recent.size() > 2), recent.stream().limit(2).map(Theorem::id).toList()));
        }
        if (flags.generalize()) {
            var known = new java.util.HashSet<String>();
            theorems.forEach(t -> known.add(t.equation().canonical()));
            for (int i = 1; i < recent.size(); i++) {
                var a = recent.get(i - 1);
                var b = recent.get(i);
                Equation eq = generalize(a.equation(), b.equation());
                if (eq == null || !known.add(eq.canonical())) continue;
                out.add(new Candidate(new Generalized(eq, null), List.of(a.id(), b.id())));
                if (out.stream().filter(c -> c.shape() instanceof Generalized).count() >= 2) break;
            }
        }
        return out;
    }

    private static void relation(List<Theorem> theorems, int arity, boolean quantify, List<Candidate> out) {
        theorems.stream().filter(t -> t.equation().binders().size() == arity).findFirst().ifPresent(t -> {
            List<Variable> bound = quantify ? List.of(t.equation().binders().getLast()) : List.of();
            out.add(new Candidate(new Relation(t.equation(), bound), List.of(t.id())));
        });
    }

    private static List<Motif> motifs(List<Theorem> recent) {
        var seen = new LinkedHashMap<String, Motif>();
        for (var t : recent) {
            add(t.equation().left(), t.id(), seen);
            add(t.equation().right(), t.id(), seen);
        }
        return seen.values().stream().sorted(Comparator.comparingInt((Motif m) -> m.sources().size()).reversed()
            .thenComparing(Comparator.comparingInt((Motif m) -> m.term().size()).reversed())).toList();
    }

    private static void add(Term term, int theorem, Map<String, Motif> motifs) {
        String key = term.key(new EnumMap<>(Variable.class), id -> "f" + id);
        var motif = motifs.computeIfAbsent(key, unused -> new Motif(term, new ArrayList<>()));
        if (!motif.sources().contains(theorem)) motif.sources().add(theorem);
        switch (term) {
            case Succ(var child) -> add(child, theorem, motifs);
            case Call(var id, var left, var right) -> { add(left, theorem, motifs); add(right, theorem, motifs); }
            default -> { }
        }
    }

    private static Candidate fold(int id, Function function, List<Theorem> theorems) {
        for (var theorem : theorems) {
            var equation = theorem.equation();
            for (var term : List.of(equation.left(), equation.right())) {
                var hit = foldIn(id, function, theorem, term);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static Candidate foldIn(int id, Function f, Theorem theorem, Term term) {
        var bindings = new EnumMap<Variable, Term>(Variable.class);
        if (ProofSearch.match(f.body(), term, f.parameters(), bindings)) {
            var arguments = f.parameters().stream().map(bindings::get).toList();
            return new Candidate(new Fold(id, theorem.equation(), term, arguments, theorem.id()), List.of(theorem.id()));
        }
        return switch (term) {
            case Succ(var child) -> foldIn(id, f, theorem, child);
            case Call(var ignored, var left, var right) -> {
                var hit = foldIn(id, f, theorem, left);
                yield hit == null ? foldIn(id, f, theorem, right) : hit;
            }
            default -> null;
        };
    }

    static Equation generalize(Equation a, Equation b) {
        var slots = new LinkedHashMap<Pair, Variable>();
        try {
            var left = generalize(a.left(), b.left(), slots);
            var right = generalize(a.right(), b.right(), slots);
            if (left.equals(right) || left instanceof Var && right instanceof Var) return null;
            return new Equation(left, right);
        } catch (TooManyParameters limit) {
            return null;
        }
    }

    private static Term generalize(Term a, Term b, Map<Pair, Variable> slots) {
        if (a instanceof Zero && b instanceof Zero) return a;
        if (a instanceof Succ x && b instanceof Succ y) {
            return new Succ(generalize(x.child(), y.child(), slots));
        }
        if (a instanceof Call x && b instanceof Call y && x.id() == y.id()) {
            return new Call(x.id(), generalize(x.left(), y.left(), slots), generalize(x.right(), y.right(), slots));
        }
        var pair = new Pair(a, b);
        return new Var(slots.computeIfAbsent(pair, unused -> {
            if (slots.size() >= SLOTS.size()) throw new TooManyParameters();
            return SLOTS.get(slots.size());
        }));
    }

    private static final class TooManyParameters extends RuntimeException {}

    private ConceptSearch() {}
}
