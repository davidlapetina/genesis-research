package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static genesis.Typed.*;

final class TypedProofSearch {
    record Result(Proof proof, String method, int steps, List<String> retrieval, long retrievalNanos) {}
    record Counterexample(List<Term> inputs, Term left, Term right) {}
    record Finite(int checked, Counterexample counterexample) {}
    record TraceEvent(String kind, int variable, Integer constructor, Statement statement, Proof proof,
                      Equality residual, int work) {}
    private record Normal(Term term, Proof proof) {}
    private record Local(Equality equation, int index) {}
    private record Match(Equality equation, Proof proof) {}

    private final Context context;
    private final int budget;
    private final BooleanSupplier expired;
    private final boolean useCorpus;
    private final java.util.function.Consumer<TraceEvent> trace;
    private final LinkedHashSet<String> retrieval = new LinkedHashSet<>();
    private int steps;
    private long retrievalNanos;

    TypedProofSearch(Context context, int budget, BooleanSupplier expired, boolean useCorpus) {
        this(context, budget, expired, useCorpus, null);
    }

    TypedProofSearch(Context context, int budget, BooleanSupplier expired, boolean useCorpus,
                     java.util.function.Consumer<TraceEvent> trace) {
        this.context = context;
        this.budget = budget;
        this.expired = expired;
        this.useCorpus = useCorpus;
        this.trace = trace;
    }

    Result prove(Statement statement) {
        var locals = new ArrayList<Local>();
        for (int i = 0; i < statement.premises().size(); i++) locals.add(new Local(statement.premises().get(i), i));
        Proof direct = equality(statement.goal(), statement.sorts(), locals, useCorpus);
        event("direct", -1, null, statement, direct, null);
        if (direct != null && !exhausted()) return result(direct, "typed-normalization");
        if (locals.isEmpty()) {
            for (int variable = 0; variable < statement.sorts().size() && !exhausted(); variable++) {
                int sort = statement.sorts().get(variable);
                var proof = induction(statement, variable, sort);
                if (proof != null && !exhausted()) return result(proof, "typed-structural-induction");
            }
        }
        return result(null, exhausted() ? "typed-proof-bound" : "typed-unproved");
    }

    int consumedWork() { return steps; }

    boolean convertible(Statement statement) {
        return equality(statement.goal(), statement.sorts(), List.of(), false) != null && !exhausted();
    }

    private Result result(Proof proof, String method) {
        return new Result(proof, method, steps, List.copyOf(retrieval), retrievalNanos);
    }

    private Proof induction(Statement statement, int variable, int sort) {
        var constructors = context.data.get(sort);
        var branches = new ArrayList<Branch>();
        event("induction-start", variable, null, statement, null, null);
        for (int ordinal = 0; ordinal < constructors.size() && !exhausted(); ordinal++) {
            var constructor = ScopedCases.at(context, statement, variable, ordinal, true);
            var obligation = constructor.statement();
            var locals = new ArrayList<Local>();
            constructor.inductionHypotheses().forEach(h -> locals.add(new Local(h.equality(), h.index())));
            event("constructor-open", variable, ordinal, obligation, null, null);
            var proof = equality(obligation.goal(), obligation.sorts(), locals, useCorpus);
            event(proof == null ? "constructor-unresolved" : "constructor-closed", variable, ordinal, obligation, proof, null);
            if (proof == null) return null;
            branches.add(constructor.close(proof));
        }
        return branches.size() == constructors.size() ? new Eliminate(sort, variable, statement.goal(), branches) : null;
    }

    private Proof equality(Equality eq, List<Integer> sorts, List<Local> locals, boolean global) {
        if (eq.left().equals(eq.right())) return conversion(eq.left(), eq.right());
        for (var local : locals) {
            if (eq.equals(local.equation())) return new Hypothesis(local.index());
            if (eq.equals(reverse(local.equation()))) return new Symmetry(new Hypothesis(local.index()));
        }
        if (global) {
            long started = System.nanoTime();
            try {
                for (var entry : context.claims.entrySet()) {
                    if (!sameHeadPair(entry.getValue().statement().goal(), eq)) continue;
                    if (!tick()) return null;
                    Match match = match(entry.getKey(), entry.getValue().statement(), eq.left(), eq.right(), sorts, locals);
                    if (match != null) return match.proof();
                }
            } finally {
                retrievalNanos += System.nanoTime() - started;
            }
        }
        var a = normalize(eq.left(), sorts, locals, global);
        var b = normalize(eq.right(), sorts, locals, global);
        if (trace != null) event("normal-forms", -1, null, null, null, new Equality(a.term(), b.term()));
        return a.term().equals(b.term()) ? new Chain(a.proof(), new Symmetry(b.proof())) : null;
    }

    private Normal normalize(Term original, List<Integer> sorts, List<Local> locals, boolean global) {
        Term term = original;
        Proof proof = conversion(term, term);
        var seen = new HashSet<Term>();
        seen.add(term);
        int hole = sorts.size();
        while (tick()) {
            var children = children(term);
            Term next = term;
            Proof change = null;
            for (int i = 0; i < children.size() && !exhausted(); i++) {
                Term old = children.get(i);
                Normal reduced = normalize(old, sorts, locals, global);
                if (old.equals(reduced.term())) continue;
                var args = new ArrayList<>(children);
                args.set(i, reduced.term());
                next = withChildren(term, args);
                args.set(i, new Variable(hole));
                change = new Congruence(context.type(old, sorts), hole, withChildren(term, args), reduced.proof());
                break;
            }
            if (change == null) {
                next = context.reduce(term);
                if (!next.equals(term)) change = conversion(term, next);
            }
            if (change == null) {
                for (Local local : locals) {
                    var rule = decreases(local.equation()) ? local.equation() : reverse(local.equation());
                    if (rule.left().equals(term) && decreases(rule)) {
                        next = rule.right();
                        var h = new Hypothesis(local.index());
                        change = rule.equals(local.equation()) ? h : new Symmetry(h);
                        break;
                    }
                }
            }
            if (change == null && global) {
                long started = System.nanoTime();
                try {
                    for (var entry : context.claims.entrySet()) {
                        var statement = entry.getValue().statement();
                        var rule = decreases(statement.goal()) ? statement.goal() : reverse(statement.goal());
                        if (!decreases(rule) || !sameHead(rule.left(), term)) continue;
                        if (!tick()) break;
                        Match match = match(entry.getKey(), statement, term, null, sorts, locals);
                        if (match != null && nodes(match.equation().right()) <= nodes(term)) {
                            next = match.equation().right();
                            change = match.proof();
                            break;
                        }
                    }
                } finally {
                    retrievalNanos += System.nanoTime() - started;
                }
            }
            if (change == null || nodes(next) > 48 || !seen.add(next)) break;
            if (trace != null) event("normalization-step", -1, null, null, change, new Equality(term, next));
            proof = term.equals(original) ? change : new Chain(proof, change);
            term = next;
        }
        return new Normal(term, proof);
    }

    private void event(String kind, int variable, Integer constructor, Statement statement, Proof proof, Equality residual) {
        if (trace != null) trace.accept(new TraceEvent(kind, variable, constructor, statement, proof, residual, steps));
    }

    private Match match(int id, Statement statement, Term left, Term right, List<Integer> sorts, List<Local> locals) {
        for (boolean reversed : List.of(false, true)) {
            var eq = reversed ? reverse(statement.goal()) : statement.goal();
            if (!sameHead(eq.left(), left)) continue;
            var bindings = new HashMap<Integer, Term>();
            if (!bind(eq.left(), left, bindings)
                || right != null && !bind(eq.right(), right, bindings)
                || bindings.size() != statement.sorts().size()) {
                retrieval.add("c" + id + ":head-match:substitution-rejected");
                continue;
            }
            var args = new ArrayList<Term>();
            for (int index = 0; index < statement.sorts().size(); index++) {
                var actual = bindings.get(index);
                if (actual == null || context.type(actual, sorts) != statement.sorts().get(index)) break;
                args.add(actual);
            }
            if (args.size() != statement.sorts().size()) {
                retrieval.add("c" + id + ":typed-substitution-rejected:" + args);
                continue;
            }
            var evidence = new ArrayList<Proof>();
            for (Equality premise : statement.premises()) {
                var discharged = equality(substitute(premise, bindings), sorts, locals, false);
                if (discharged == null) break;
                evidence.add(discharged);
            }
            if (evidence.size() != statement.premises().size()) {
                retrieval.add("c" + id + ":premise-unresolved:" + args);
                continue;
            }
            retrieval.add("c" + id + ":typed-substitution-confirmed:" + args);
            var proof = new Use(id, List.copyOf(args), List.copyOf(evidence));
            return new Match(substitute(eq, bindings), reversed ? new Symmetry(proof) : proof);
        }
        return null;
    }

    static boolean bind(Term template, Term actual, Map<Integer, Term> bindings) {
        if (template instanceof Variable v) {
            Term old = bindings.putIfAbsent(v.index(), actual);
            return old == null || old.equals(actual);
        }
        if (!sameHead(template, actual)) return false;
        var a = children(template);
        var b = children(actual);
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!bind(a.get(i), b.get(i), bindings)) return false;
        return true;
    }

    private static boolean sameHeadPair(Equality a, Equality b) {
        return sameHead(a.left(), b.left()) || sameHead(a.right(), b.left());
    }
    private static boolean sameHead(Term pattern, Term actual) {
        return switch (pattern) {
            case Variable ignored -> true;
            case Constructor c -> actual instanceof Constructor other && c.sort() == other.sort() && c.ordinal() == other.ordinal();
            case Apply a -> actual instanceof Apply other && a.function() == other.function();
        };
    }

    private static boolean decreases(Equality eq) {
        int comparison = Integer.compare(nodes(eq.left()), nodes(eq.right()));
        if (comparison != 0) return comparison > 0;
        return key(eq.left(), Integer::toString).compareTo(key(eq.right(), Integer::toString)) > 0;
    }

    private static Equality reverse(Equality eq) { return new Equality(eq.right(), eq.left()); }
    private static Proof conversion(Term a, Term b) { return new Convert(new Equality(a, b)); }
    private boolean exhausted() { return steps >= budget || expired.getAsBoolean(); }
    private boolean tick() {
        if (exhausted()) return false;
        steps++;
        return true;
    }

    static Finite finite(Statement statement, Context context, BooleanSupplier expired) {
        var tuples = new ArrayList<List<Term>>();
        tuples.add(List.of());
        for (int sort : statement.sorts()) {
            var values = samples(context, sort, 2).stream().limit(5).toList();
            var expanded = new ArrayList<List<Term>>();
            for (var prefix : tuples) for (Term term : values) {
                var tuple = new ArrayList<>(prefix);
                tuple.add(term);
                expanded.add(List.copyOf(tuple));
            }
            tuples = expanded;
        }
        int checked = 0;
        for (var tuple : tuples) {
            if (expired.getAsBoolean()) break;
            var values = new HashMap<Integer, Term>();
            for (int i = 0; i < tuple.size(); i++) values.put(i, tuple.get(i));
            var evaluator = new TypedProofSearch(context, 128, expired, false);
            if (statement.premises().stream().anyMatch(p -> {
                var ground = substitute(p, values);
                return !evaluator.convertible(new Statement(List.of(), ground, List.of(), 0));
            })) continue;
            var eq = substitute(statement.goal(), values);
            Term left = evaluator.normalize(eq.left(), List.of(), List.of(), false).term();
            Term right = evaluator.normalize(eq.right(), List.of(), List.of(), false).term();
            if (!closedValue(left) || !closedValue(right)) continue;
            checked++;
            if (!left.equals(right)) return new Finite(checked, new Counterexample(tuple, left, right));
        }
        return new Finite(checked, null);
    }

    private static boolean closedValue(Term term) {
        return term instanceof Constructor c && c.args().stream().allMatch(TypedProofSearch::closedValue);
    }

    private static List<Term> samples(Context context, int sort, int depth) {
        if (depth < 0) return List.of();
        var values = new ArrayList<Term>();
        var ctors = context.data.get(sort);
        for (int i = 0; i < ctors.size(); i++) {
            var fields = ctors.get(i);
            var samples = fields.stream().map(field -> samples(context, field, depth - 1)).toList();
            if (samples.stream().anyMatch(List::isEmpty)) continue;
            for (int variant = 0; variant < (fields.isEmpty() ? 1 : 2); variant++) {
                var args = new ArrayList<Term>();
                for (var choices : samples) args.add(choices.get(variant % choices.size()));
                var term = new Constructor(sort, i, args);
                if (!values.contains(term)) values.add(term);
            }
        }
        return List.copyOf(values);
    }
}
