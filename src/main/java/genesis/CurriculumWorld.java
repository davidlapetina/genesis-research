package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static genesis.Typed.*;

/** Bounded proof-state transitions. The reference path never participates in action enumeration. */
final class CurriculumWorld {
    record Task(String id, int group, List<Integer> sorts, List<Equality> premises, Equality goal, int budget) {
        Statement statement() { return new Statement(sorts, goal, premises, 0); }
    }
    record State(Term current, List<Term> visited, int remaining) {}
    record Action(Term next, List<Integer> path, int rule, boolean theorem, boolean reverse, List<Term> substitution,
                  Proof proof) {}
    record Completion(List<Action> actions, int expanded) {}
    record SearchNode(State state, List<Action> path) {}

    private final Context context;

    CurriculumWorld(Context context) { this.context = context; }

    State initial(Task task) { return new State(task.goal().left(), List.of(task.goal().left()), task.budget()); }

    State advance(State state, Action action) {
        var visited = new ArrayList<>(state.visited());
        visited.add(action.next());
        return new State(action.next(), List.copyOf(visited), state.remaining() - 1);
    }

    List<Action> offer(Task task, State state) {
        return offer(task, state, null);
    }

    // The historical feature adapter still calls the original overload.
    List<Action> offer(Task task, State state, BooleanSupplier spend) {
        if (state.remaining() == 0 || state.current().equals(task.goal().right())) return List.of();
        var result = new LinkedHashMap<Term,Action>();
        explore(task, state, state.current(), state.current(), List.of(), result, spend);
        return List.copyOf(result.values());
    }

    private void explore(Task task, State state, Term root, Term sub, List<Integer> path, Map<Term,Action> out,
                         BooleanSupplier spend) {
        if (spend != null && !spend.getAsBoolean()) return;
        for (int i = 0; i < task.premises().size(); i++) {
            if (spend != null && !spend.getAsBoolean()) return;
            var equation = task.premises().get(i);
            if (equation.left().equals(sub)) add(task, state, root, path, i, false, false, List.of(),
                equation.right(), new Hypothesis(i), out);
            if (equation.right().equals(sub)) add(task, state, root, path, i, false, true, List.of(),
                equation.left(), new Symmetry(new Hypothesis(i)), out);
        }
        if (spend != null) {
            Term unfolded = context.reduce(sub);
            if (!unfolded.equals(sub) && nodes(unfolded) <= 48) {
                add(task, state, root, path, -1, false, false, List.of(), unfolded,
                    new Convert(new Equality(sub, unfolded)), out);
            }
        }
        for (var entry : context.claims.entrySet()) {
            if (spend != null && !spend.getAsBoolean()) return;
            var statement = entry.getValue().statement();
            if (!statement.premises().isEmpty() || statement.relation() != 0) continue;
            for (boolean reverse : List.of(false, true)) {
                Term left = reverse ? statement.goal().right() : statement.goal().left();
                Term right = reverse ? statement.goal().left() : statement.goal().right();
                if (left instanceof Variable || (spend == null && nodes(right) >= nodes(left))) continue;
                var bindings = new HashMap<Integer,Term>();
                if (!bind(left, sub, bindings) || bindings.size() != statement.sorts().size()) continue;
                var terms = new ArrayList<Term>();
                for (int i = 0; i < statement.sorts().size(); i++) {
                    var value = bindings.get(i);
                    if (value == null || context.type(value, task.sorts()) != statement.sorts().get(i)) break;
                    terms.add(value);
                }
                if (terms.size() != statement.sorts().size()) continue;
                var replacement = substitute(right, bindings);
                if (spend != null && nodes(replacement) > 48) continue;
                var reference = new Use(entry.getKey(), List.copyOf(terms), List.of());
                add(task, state, root, path, entry.getKey(), true, reverse, terms, replacement,
                    reverse ? new Symmetry(reference) : reference, out);
            }
        }
        var children = children(sub);
        for (int i = 0; i < children.size(); i++) {
            var nested = new ArrayList<>(path);
            nested.add(i);
            explore(task, state, root, children.get(i), List.copyOf(nested), out, spend);
        }
    }

    private void add(Task task, State state, Term root, List<Integer> path, int rule,
                     boolean theorem, boolean reverse, List<Term> substitutions, Term replacement, Proof fragment,
                     Map<Term,Action> out) {
        Term next = replace(root, path, 0, replacement);
        if (state.visited().contains(next)) return;
        int hole = task.sorts().size();
        if (!path.isEmpty()) {
            int sort = context.type(replacement, task.sorts());
            fragment = new Congruence(sort, hole, replace(root, path, 0, new Variable(hole)), fragment);
        }
        out.putIfAbsent(next, new Action(next, path, rule, theorem, reverse, List.copyOf(substitutions), fragment));
    }

    private static Term replace(Term term, List<Integer> path, int i, Term replacement) {
        if (i == path.size()) return replacement;
        var children = new ArrayList<>(children(term));
        int index = path.get(i);
        children.set(index, replace(children.get(index), path, i + 1, replacement));
        return withChildren(term, children);
    }

    private static boolean bind(Term before, Term actual, Map<Integer,Term> bindings) {
        if (before instanceof Variable variable) {
            var previous = bindings.putIfAbsent(variable.index(), actual);
            return previous == null || previous.equals(actual);
        }
        if (before instanceof Constructor a && (!(actual instanceof Constructor b) || a.sort() != b.sort()
            || a.ordinal() != b.ordinal())) return false;
        if (before instanceof Apply a && (!(actual instanceof Apply b) || a.function() != b.function())) return false;
        var x = children(before);
        var y = children(actual);
        if (x.size() != y.size()) return false;
        for (int i = 0; i < x.size(); i++) if (!bind(x.get(i), y.get(i), bindings)) return false;
        return true;
    }

    Completion find(Task task, State start, int nodes) {
        var queue = new java.util.ArrayDeque<SearchNode>();
        queue.add(new SearchNode(start, List.of()));
        var visited = new HashSet<List<Term>>();
        int expanded = 0;
        while (!queue.isEmpty() && expanded < nodes) {
            var first = queue.removeFirst();
            if (first.state().current().equals(task.goal().right())) return new Completion(first.path(), expanded);
            if (!visited.add(first.state().visited())) continue;
            expanded++;
            for (var action : offer(task, first.state())) {
                var path = new ArrayList<>(first.path());
                path.add(action);
                queue.addLast(new SearchNode(advance(first.state(), action), List.copyOf(path)));
            }
        }
        return new Completion(null, expanded);
    }

    static Proof proof(List<Action> path) {
        Proof proof = path.getFirst().proof();
        for (var step : path.subList(1, path.size())) proof = new Chain(proof, step.proof());
        return proof;
    }
}
