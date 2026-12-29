package genesis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.Typed.*;

/** Certificate-bearing exploration of the approved first-order fragment.
 * The explanation graph is inspired by Rossel and Goens. Lean checks the emitted certificate independently.
 */
final class Grounded011 {
    enum Action { CHAIN, CONGRUENCE, SYMMETRY, PAIR, WITNESS, NORMALIZE, PREMISE, THEOREM, INTRODUCE }
    enum Choice { INFERRED, AMBIGUOUS, CONSTRUCTED }
    record Meta(int slot, int sort, int scope) {}
    record Obligation(Proposition goal, int scope, List<Proposition> premises) {}
    record Step(Obligation focus, List<Obligation> pending, Action action, Choice choice, int premise,
                Term operand, List<Integer> theorems, Boolean solved) {}
    record Fact(Equality equality, Certificate proof, int local) {}
    record Lemma(int id, Proposition statement) {}
    record Fragment(Obligation focus, Certificate certificate) {}
    record Result(Certificate certificate, int work, boolean exhausted, int invalidOperands, List<Step> steps,
                  List<Fragment> fragments) {}
    record Ranking(float[] premises, float[] operands) {}
    interface Advisor { Ranking rank(Obligation focus, List<Obligation> pending, List<Lemma> library); }
    private record Edge(Term target, Certificate proof, int local) {}
    private record Reached(Term term, Certificate proof) {}
    private record Signature(int count, List<Equality> premises, Equality goal) {}

    static Certificate local(int slot) { return Certificate.step(Rule.LOCAL, slot, 0, 0); }

    static Certificate equality(Proof proof, Certificate... premises) {
        return new Certificate(Rule.EQUALITY, 0, 0, 0, List.of(), proof, List.of(premises));
    }

    static Certificate chain(Certificate left, Certificate right) {
        return equality(new Chain(new Hypothesis(0), new Hypothesis(1)), left, right);
    }

    static Certificate symmetric(Certificate proof) {
        return equality(new Symmetry(new Hypothesis(0)), proof);
    }

    static Certificate lift(int slot, int depth, Certificate proof) {
        Term context = new Variable(slot);
        for (int i = 0; i < depth; i++) context = succ(context);
        return depth == 0 ? proof : equality(new Congruence(U, slot, context, new Hypothesis(0)), proof);
    }

    static Certificate witness(Term value, Certificate body) {
        return new Certificate(Rule.WITNESS, 0, 0, 0, List.of(value), null, List.of(body));
    }

    static Proposition close(Proposition goal, int variables, List<Proposition> facts) {
        for (int i = facts.size() - 1; i >= 0; i--) goal = new Implies(facts.get(i), goal);
        return Constructive.close(java.util.Collections.nCopies(variables, U), goal);
    }

    static Certificate close(Certificate proof, int variables, int facts) {
        for (int i = facts - 1; i >= 0; i--) proof = Certificate.step(Rule.ASSUMPTION, i, 0, 0, proof);
        for (int i = variables - 1; i >= 0; i--) proof = Certificate.step(Rule.FORALL, i, 0, 0, proof);
        return proof;
    }

    static Result prove(Proposition goal, List<Lemma> library, int limit, long millis, int ordering) {
        return prove(goal, library, limit, millis, ordering, null);
    }

    static Result prove(Proposition goal, List<Lemma> library, int limit, long millis, int ordering, Advisor advisor) {
        new Scope(List.of()).validate(goal, List.of(), 0);
        var search = new Search(library, limit, millis, ordering, advisor);
        var certificate = search.prove(new Obligation(goal, 0, List.of()), List.of());
        return new Result(certificate, search.work, search.work >= limit || search.timeExpired(), search.invalid,
            List.copyOf(search.steps), List.copyOf(search.fragments));
    }

    static boolean specializes(Proposition general, Proposition specific) {
        var g = signature(general);
        var s = signature(specific);
        if (g == null || s == null || g.premises().size() != s.premises().size()) return false;
        var substitution = new HashMap<Integer,Term>();
        for (int i = 0; i < g.premises().size(); i++) {
            if (!match(g.premises().get(i), s.premises().get(i), g.count(), s.count(), substitution)) return false;
        }
        return match(g.goal(), s.goal(), g.count(), s.count(), substitution);
    }

    private static Signature signature(Proposition source) {
        int count = 0;
        var premises = new ArrayList<Equality>();
        while (source instanceof All all && all.sort() == U) {
            count++;
            source = all.body();
        }
        while (source instanceof Implies implication && implication.premise() instanceof Atom p) {
            premises.add(p.equality());
            source = implication.conclusion();
        }
        return source instanceof Atom atom ? new Signature(count, List.copyOf(premises), atom.equality()) : null;
    }

    private static boolean match(Equality pattern, Equality target, int count, int scope, Map<Integer,Term> substitution) {
        return match(pattern.left(), target.left(), count, scope, substitution) &&
            match(pattern.right(), target.right(), count, scope, substitution);
    }

    private static boolean match(Term template, Term target, int count, int scope, Map<Integer,Term> substitution) {
        if (template instanceof Variable ref && ref.index() < count) {
            var hole = new Meta(ref.index(), U, scope);
            if (!inScope(target, hole.scope())) return false;
            var old = substitution.putIfAbsent(hole.slot(), target);
            return old == null || old.equals(target);
        }
        if (!withChildren(template, List.of()).equals(withChildren(target, List.of()))) return false;
        var lhs = children(template);
        var rhs = children(target);
        if (lhs.size() != rhs.size()) return false;
        for (int i = 0; i < lhs.size(); i++) if (!match(lhs.get(i), rhs.get(i), count, scope, substitution)) return false;
        return true;
    }

    private static boolean inScope(Term term, int scope) {
        if (term instanceof Variable variable) return variable.index() >= 0 && variable.index() < scope;
        if (!(term instanceof Constructor ctor) || ctor.sort() != U || ctor.ordinal() != ctor.args().size() ||
            ctor.ordinal() < 0 || ctor.ordinal() > 1) return false;
        return children(term).stream().allMatch(child -> inScope(child, scope));
    }

    private static final class Search {
        final List<Lemma> library;
        final int limit, ordering;
        final long deadline;
        final Advisor advisor;
        final List<Step> steps = new ArrayList<>();
        final List<Fragment> fragments = new ArrayList<>();
        int work, invalid;

        Search(List<Lemma> library, int limit, long millis, int ordering, Advisor advisor) {
            this.library = List.copyOf(library);
            this.limit = limit;
            this.ordering = ordering;
            this.advisor = advisor;
            deadline = System.nanoTime() + millis * 1_000_000L;
        }

        boolean timeExpired() { return System.nanoTime() >= deadline; }

        boolean tick() {
            if (work >= limit || timeExpired()) return false;
            work++;
            return true;
        }

        Certificate prove(Obligation state, List<Obligation> pending) {
            if (!tick()) return null;
            var facts = state.premises();
            int scope = state.scope();
            return switch (state.goal()) {
                case All all -> unary(state, pending, Rule.FORALL, scope, new Obligation(all.body(), scope + 1,
                    facts.stream().map(f -> weaken(f, scope)).toList()));
                case Implies i -> unary(state, pending, Rule.ASSUMPTION, facts.size(),
                    new Obligation(i.conclusion(), scope, extend(facts, i.premise())));
                case Both pair -> {
                    var second = new Obligation(pair.right(), scope, facts);
                    step(state, pending, Action.PAIR, Choice.INFERRED, -1, null, null);
                    var a = prove(new Obligation(pair.left(), scope, facts), extend(pending, second));
                    var b = a == null ? null : prove(second, pending);
                    yield b == null ? null : Certificate.step(Rule.CONJUNCTION, 0, 0, 0, a, b);
                }
                case Some some -> {
                    var opts = new LinkedHashSet<Term>();
                    var fixed = witnessEquation(some.body(), scope);
                    if (fixed != null) opts.add(fixed);
                    else {
                        for (int slot = 0; slot < scope; slot++) {
                            Term t = new Variable(slot);
                            for (int i = 0; i < 5; i++) { opts.add(t); t = succ(t); }
                        }
                        Term t = zero();
                        for (int i = 0; i < 5; i++) { opts.add(t); t = succ(t); }
                    }
                    Certificate result = null;
                    var candidates = new ArrayList<>(opts);
                    if (advisor != null && fixed == null && candidates.size() > 1) {
                        var scores = advisor.rank(state, pending, library).operands();
                        candidates.sort(java.util.Comparator.comparingDouble((Term term) -> score(scores, operand(term))).reversed());
                    }
                    for (var term : candidates) {
                        if (!tick()) break;
                        var child = prove(new Obligation(instantiate(some.body(), scope, term), scope, facts), pending);
                        step(state, pending, Action.WITNESS, fixed == null ? Choice.CONSTRUCTED : Choice.INFERRED,
                            -1, term, child != null);
                        if (child != null) { result = witness(term, child); break; }
                    }
                    yield result;
                }
                case Atom atom -> {
                    var proof = equational(state, pending, atom.equality());
                    if (proof != null) fragments.add(new Fragment(state, proof));
                    yield proof;
                }
                case Constructive.Relation ignored -> null;
            };
        }

        Certificate unary(Obligation state, List<Obligation> pending, Rule rule, int slot, Obligation child) {
            step(state, pending, Action.INTRODUCE, Choice.INFERRED, -1, null, null);
            var proof = prove(child, pending);
            return proof == null ? null : Certificate.step(rule, slot, 0, 0, proof);
        }

        Certificate equational(Obligation state, List<Obligation> pending, Equality target) {
            var ctx = new Typed.Context(List.of());
            if (normalize(ctx, target.left(), 24).equals(normalize(ctx, target.right(), 24))) {
                step(state, pending, Action.NORMALIZE, Choice.INFERRED, -1, null, true);
                return equality(new Convert(target));
            }
            var facts = new ArrayList<Fact>();
            for (int i = 0; i < state.premises().size(); i++) {
                if (state.premises().get(i) instanceof Atom a) facts.add(new Fact(a.equality(), local(i), i));
            }
            if (advisor != null && facts.size() > 1) {
                var scores = advisor.rank(state, pending, library).premises();
                facts.sort(java.util.Comparator.comparingDouble((Fact fact) -> score(scores, fact.local())).reversed());
            }
            for (var lemma : library) {
                if (!tick()) return null;
                var exact = use(lemma, target, state.scope(), facts);
                if (exact != null) {
                    step(state, pending, Action.THEOREM, Choice.AMBIGUOUS, lemma.id(), null, true);
                    return exact;
                }
            }
            return saturate(state, pending, target, facts);
        }

        Certificate use(Lemma lemma, Equality target, int scope, List<Fact> localFacts) {
            var sig = signature(lemma.statement());
            if (sig == null) return null;
            var substitution = new HashMap<Integer,Term>();
            if (!match(sig.goal(), target, sig.count(), scope, substitution)) return null;
            return require(lemma.id(), sig, scope, substitution, localFacts, new ArrayList<>(), 0);
        }

        Certificate require(int id, Signature sig, int scope, Map<Integer,Term> substitution,
                            List<Fact> localFacts, List<Certificate> proofs, int offset) {
            if (offset == sig.premises().size()) {
                var arguments = new ArrayList<Term>();
                for (int slot = 0; slot < sig.count(); slot++) {
                    var value = substitution.get(slot);
                    if (value == null) return null;
                    arguments.add(value);
                }
                var proof = new Certificate(Rule.VERIFIED, id, 0, 0, arguments, null, List.of());
                for (var child : proofs) proof = Certificate.step(Rule.APPLICATION, 0, 0, 0, proof, child);
                return proof;
            }
            for (var fact : localFacts) {
                for (boolean reverse : List.of(false, true)) {
                    if (!tick()) return null;
                    var trial = new HashMap<>(substitution);
                    var eq = fact.equality();
                    var actual = reverse ? new Equality(eq.right(), eq.left()) : eq;
                    if (!match(sig.premises().get(offset), actual, sig.count(), scope, trial)) continue;
                    var proof = require(id, sig, scope, trial, localFacts,
                        extend(proofs, reverse ? symmetric(fact.proof()) : fact.proof()), offset + 1);
                    if (proof != null) return proof;
                }
            }
            return null;
        }

        Certificate saturate(Obligation state, List<Obligation> pending, Equality target, List<Fact> facts) {
            var graph = new HashMap<Term,List<Edge>>();
            int maxDepth = Math.min(20, Math.max(height(target.left()), height(target.right())) + 3);
            // Put base explanations first. The traversal expands only discovered endpoint classes.
            for (int level = 0; level <= maxDepth; level++) {
                for (int index = 0; index < facts.size(); index++) {
                    if (!tick()) return null;
                    var fact = facts.get((index + ordering) % facts.size());
                    var eq = fact.equality();
                    if (height(eq.left()) + level > maxDepth || height(eq.right()) + level > maxDepth) continue;
                    var left = wrap(eq.left(), level);
                    var right = wrap(eq.right(), level);
                    var proof = lift(state.scope(), level, fact.proof());
                    graph.computeIfAbsent(left, ignored -> new ArrayList<>()).add(new Edge(right, proof, fact.local()));
                    graph.computeIfAbsent(right, ignored -> new ArrayList<>()).add(new Edge(left, symmetric(proof), fact.local()));
                }
                var proof = explain(state, pending, target, graph);
                if (proof != null) return proof;
            }
            return null;
        }

        Certificate explain(Obligation state, List<Obligation> pending, Equality target, Map<Term,List<Edge>> graph) {
            var queue = new ArrayDeque<Reached>();
            Set<Term> seen = new HashSet<>();
            seen.add(target.left());
            queue.add(new Reached(target.left(), null));
            while (!queue.isEmpty()) {
                var from = queue.removeFirst();
                for (var edge : graph.getOrDefault(from.term(), List.of())) {
                    if (!tick()) return null;
                    if (!seen.add(edge.target())) continue;
                    Certificate path = from.proof() == null ? edge.proof() : chain(from.proof(), edge.proof());
                    if (edge.target().equals(target.right())) {
                        step(state, pending, from.proof() == null ? Action.PREMISE : Action.CHAIN,
                            Choice.AMBIGUOUS, edge.local(), from.term(), true);
                        return path;
                    }
                    queue.addLast(new Reached(edge.target(), path));
                }
            }
            return null;
        }

        void step(Obligation state, List<Obligation> pending, Action action, Choice choice, int premise, Term operand, Boolean solved) {
            steps.add(new Step(state, pending, action, choice, premise, operand, library.stream().map(Lemma::id).toList(), solved));
        }
    }

    static Term wrap(Term base, int depth) {
        for (int i = 0; i < depth; i++) base = succ(base);
        return base;
    }

    static int height(Term term) {
        int n = 0;
        while (term instanceof Constructor c && c.ordinal() == 1) { n++; term = c.args().getFirst(); }
        return n;
    }

    private static double score(float[] scores, int index) {
        return index >= 0 && index < scores.length ? scores[index] : -1_000;
    }

    private static int operand(Term term) {
        int depth = height(term);
        for (int i = 0; i < depth; i++) term = children(term).getFirst();
        int base = term instanceof Variable v ? v.index() + 1 : 0;
        return base * 9 + depth;
    }

    private static Term witnessEquation(Proposition goal, int slot) {
        if (goal instanceof Both both) return witnessEquation(both.left(), slot);
        if (!(goal instanceof Atom atom)) return null;
        var w = new Variable(slot);
        var eq = atom.equality();
        if (eq.left().equals(w) && inScope(eq.right(), slot)) return eq.right();
        if (eq.right().equals(w) && inScope(eq.left(), slot)) return eq.left();
        return null;
    }

    private Grounded011() {}
}
