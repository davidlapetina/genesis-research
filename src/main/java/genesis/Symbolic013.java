package genesis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static genesis.Constructive.*;
import static genesis.Grounded011.chain;
import static genesis.Grounded011.equality;
import static genesis.Grounded011.local;
import static genesis.Grounded011.symmetric;
import static genesis.Grounded011.witness;
import static genesis.ProofProgram09.*;
import static genesis.Typed.*;

/** Bounded, model-free typed equality explanation and constructive closure. */
final class Symbolic013 {
    record Result(Certificate proof, int work, boolean exhausted, boolean retrievalAttempt) {}
    private record Edge(Equality eq, Certificate proof) {}
    private record Path(Term term, Certificate proof) {}
    private final Scope scope;
    private final long deadline;
    private final int cap;
    private int work;

    private Symbolic013(List<Concept.Proposal> known, int cap, long deadline) {
        this.scope = new Scope(known);
        this.deadline = deadline;
        this.cap = cap;
    }

    static Result compare(Factory013.Basis basis, Proposition goal, int work, long millis, boolean retrieval) {
        long end = System.nanoTime() + millis * 1_000_000L;
        var worker = new Symbolic013(basis.declarations().stream().filter(p -> !p.theorem()).toList(), work / 2, end);
        Certificate proof = worker.tryGoal(goal, List.of(), List.of(), 0);
        int charged = worker.work;
        boolean attempted = false;
        if (proof == null && charged < work && System.nanoTime() < end) {
            attempted = retrieval && basis.declarations().stream().anyMatch(Concept.Proposal::theorem);
            var context = new Scope(attempted ? basis.declarations() : basis.declarations().stream().filter(p -> !p.theorem()).toList());
            try {
                var old = new ConstructiveSearch(context, work - charged, () -> System.nanoTime() >= end, List.of(), null, 128).prove(goal);
                proof = old.certificate();
                charged += old.work();
            } catch (IllegalArgumentException ignored) {
                // Out-of-fragment goals stay unresolved.
            }
        }
        return new Result(proof, charged, charged >= work || System.nanoTime() >= end, attempted);
    }

    private boolean tick() {
        if (work >= cap || System.nanoTime() >= deadline) return false;
        work++;
        return true;
    }

    private Certificate tryGoal(Proposition goal, List<Integer> sorts, List<Proposition> premises, int depth) {
        if (depth > 14 || !tick()) return null;
        int local = premises.indexOf(goal);
        if (local >= 0) return local(local);
        switch (goal) {
            case All all -> {
                var body = tryGoal(all.body(), extend(sorts, all.sort()), premises.stream().map(p -> weaken(p, sorts.size())).toList(), depth+1);
                return body == null ? null : Certificate.step(Rule.FORALL, sorts.size(), 0, 0, body);
            }
            case Implies i -> {
                var body = tryGoal(i.conclusion(), sorts, extend(premises, i.premise()), depth+1);
                return body == null ? null : Certificate.step(Rule.ASSUMPTION, premises.size(), 0, 0, body);
            }
            case Both b -> {
                var a = tryGoal(b.left(), sorts, premises, depth+1);
                var other = a == null ? null : tryGoal(b.right(), sorts, premises, depth+1);
                return other == null ? null : Certificate.step(Rule.CONJUNCTION, 0, 0, 0, a, other);
            }
            case Some s -> {
                var options = new LinkedHashSet<Term>();
                terms(s.body(), sorts, s.sort(), options);
                for (var fact : premises) terms(fact, sorts, s.sort(), options);
                for (var t : ConstructiveSearch.terms(scope.typed, sorts, s.sort())) options.add(t);
                for (var t : options) {
                    if (!tick()) return null;
                    var body = tryGoal(instantiate(s.body(), sorts.size(), t), sorts, premises, depth+1);
                    if (body != null) return witness(t, body);
                }
                return null;
            }
            case Atom target -> {
                var facts = new ArrayList<Edge>();
                for (int i = 0; i < premises.size(); i++) {
                    var item = premises.get(i);
                    if (item instanceof Constructive.Relation r && scope.definitions.containsKey(r.id())) item = scope.unfold(r);
                    if (item instanceof Atom atom) facts.add(new Edge(atom.equality(), local(i)));
                }
                return explain(target.equality(), sorts, facts, 0, new HashSet<>());
            }
            case Constructive.Relation r -> {
                return scope.definitions.containsKey(r.id()) ? tryGoal(scope.unfold(r), sorts, premises, depth+1) : null;
            }
        }
    }

    private Certificate explain(Equality goal, List<Integer> sorts, List<Edge> facts, int depth, Set<Equality> active) {
        if (depth > 9 || !tick() || !active.add(goal)) return null;
        try {
            if (normalize(scope.typed, goal.left(), 12).equals(normalize(scope.typed, goal.right(), 12))) return equality(new Convert(goal));
            var direct = connect(goal, facts);
            if (direct != null) return direct;
            var l = children(goal.left());
            var r = children(goal.right());
            if (l.size() != r.size() || l.isEmpty() ||
                !withChildren(goal.left(), List.of()).equals(withChildren(goal.right(), List.of()))) return null;
            var arguments = new ArrayList<>(l);
            Certificate result = null;
            for (int i = 0; i < arguments.size(); i++) {
                if (arguments.get(i).equals(r.get(i))) continue;
                var a = arguments.get(i);
                var b = r.get(i);
                var child = explain(new Equality(a, b), sorts, facts, depth + 1, active);
                if (child == null) return null;
                arguments.set(i, new Variable(sorts.size()));
                int sort = scope.typed.type(a, sorts);
                var context = withChildren(goal.left(), arguments);
                var lifted = equality(new Congruence(sort, sorts.size(), context, new Hypothesis(0)), child);
                arguments.set(i, b);
                result = result == null ? lifted : chain(result, lifted);
            }
            return result;
        } finally {
            active.remove(goal);
        }
    }

    private Certificate connect(Equality target, List<Edge> facts) {
        var seen = new HashSet<Term>();
        var paths = new ArrayDeque<Path>();
        paths.add(new Path(target.left(), null));
        seen.add(target.left());
        while (!paths.isEmpty()) {
            var step = paths.removeFirst();
            for (var fact : facts) {
                if (!tick()) return null;
                var e = fact.eq();
                boolean forward = step.term().equals(e.left());
                if (!forward && !step.term().equals(e.right())) continue;
                Term next = forward ? e.right() : e.left();
                if (!seen.add(next)) continue;
                var cert = forward ? fact.proof() : symmetric(fact.proof());
                if (step.proof() != null) cert = chain(step.proof(), cert);
                if (next.equals(target.right())) return cert;
                paths.addLast(new Path(next, cert));
            }
        }
        return null;
    }

    private void terms(Proposition body, List<Integer> sorts, int sort, Set<Term> choices) {
        if (body instanceof Atom a) {
            terms(a.equality().left(), sorts, sort, choices);
            terms(a.equality().right(), sorts, sort, choices);
        }
        if (body instanceof Both b) {
            terms(b.left(), sorts, sort, choices);
            terms(b.right(), sorts, sort, choices);
        }
    }

    private void terms(Term term, List<Integer> sorts, int sort, Set<Term> choices) {
        if (!tick()) return;
        try {
            if (scope.typed.type(term, sorts) == sort) choices.add(term);
        } catch (IndexOutOfBoundsException | IllegalArgumentException ignored) {
            // The target may contain the unopened existential binder.
        }
        for (var child : children(term)) terms(child, sorts, sort, choices);
    }
}
