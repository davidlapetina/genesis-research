package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import static genesis.Typed.*;

/** Interprets an archived certificate only to select from independently issued menus. */
final class InductionReplay {
    record Decision(int obligation, int selected, List<MultiGoalProof.Kind> legal, MultiGoalProof.Kind executed,
                    String classification) {}
    record Replay(MultiGoalProof.State state, List<Decision> decisions, String blocker) {}

    static Replay replay(MultiGoalProof world, Proof reference, int menuWork) {
        var state = world.initial();
        var choices = new ArrayList<Decision>();
        Eliminate elimination = reference instanceof Eliminate proof ? proof : null;
        if (elimination != null) {
            var menu = world.offer(state, new ProofEnvironment.Work(menuWork));
            int selected = -1;
            for (int i = 0; i < menu.actions().size(); i++) {
                var action = menu.actions().get(i);
                if ((action.kind() == MultiGoalProof.Kind.INDUCTION || action.kind() == MultiGoalProof.Kind.CASES)
                    && action.variable() == elimination.variable() && action.motive().equals(elimination.motive())) {
                    selected = i;
                    break;
                }
            }
            if (selected < 0) return new Replay(state, List.of(), "induction motive or variable unavailable");
            state = choose(world, state, menu, selected, choices);
        }

        var references = elimination == null ? List.of(reference) : elimination.branches().stream().map(Branch::proof).toList();
        for (var branch : references) {
            var start = state.open().getFirst().statement();
            var terms = terms(world.context(), start, branch);
            int left = 0;
            int right = terms.size() - 1;
            while (true) {
                var menu = world.offer(state, new ProofEnvironment.Work(menuWork));
                if (menu.actions().isEmpty()) return new Replay(state, List.copyOf(choices), "no legal action at reference residual");
                if (terms.get(left).equals(terms.get(right))) {
                    if (menu.actions().getFirst().kind() != MultiGoalProof.Kind.REFLEXIVITY) {
                        return new Replay(state, List.copyOf(choices), "reflexivity unavailable");
                    }
                    state = choose(world, state, menu, 0, choices);
                    break;
                }
                var nextLeft = new Equality(terms.get(left + 1), terms.get(right));
                var nextRight = new Equality(terms.get(left), terms.get(right - 1));
                int first = rewrite(menu, nextLeft);
                if (first >= 0) {
                    state = choose(world, state, menu, first, choices);
                    left++;
                } else {
                    int last = rewrite(menu, nextRight);
                    if (last < 0) return new Replay(state, List.copyOf(choices), "missing reference rewrite");
                    state = choose(world, state, menu, last, choices);
                    right--;
                }
            }
        }
        return new Replay(state, List.copyOf(choices), state.open().isEmpty() ? null : "reference left open obligations");
    }

    private static int rewrite(MultiGoalProof.Menu menu, Equality residual) {
        for (int i = 0; i < menu.actions().size(); i++) {
            var action = menu.actions().get(i);
            if (action.move() != null && action.move().residual().equals(residual)) return i;
        }
        return -1;
    }

    private static MultiGoalProof.State choose(MultiGoalProof world, MultiGoalProof.State state,
                                              MultiGoalProof.Menu menu, int selected, List<Decision> choices) {
        var legal = menu.actions().stream().map(MultiGoalProof.Action::kind).toList();
        int distinct = InductionSearch.representatives(state, menu).size();
        choices.add(new Decision(state.open().getFirst().id(), selected, legal, legal.get(selected),
            InductionSearch.classification(state, menu, distinct)));
        return world.advance(state, menu, selected);
    }

    private static List<Term> terms(Context context, Statement statement, Proof proof) {
        var edges = new ArrayList<Equality>();
        flatten(context, statement, proof, false, UnaryOperator.identity(), edges);
        var path = new ArrayList<Term>();
        path.add(statement.goal().left());
        for (var edge : edges) {
            if (!edge.left().equals(path.getLast())) throw new IllegalArgumentException("Discontinuous reference proof");
            if (!edge.left().equals(edge.right())) path.add(edge.right());
        }
        if (!path.getLast().equals(statement.goal().right())) throw new IllegalArgumentException("Wrong reference conclusion");
        return path;
    }

    private static void flatten(Context context, Statement local, Proof proof, boolean backwards,
                                UnaryOperator<Term> lift, List<Equality> edges) {
        switch (proof) {
            case Chain p -> {
                flatten(context, local, backwards ? p.second() : p.first(), backwards, lift, edges);
                flatten(context, local, backwards ? p.first() : p.second(), backwards, lift, edges);
            }
            case Symmetry p -> flatten(context, local, p.inner(), !backwards, lift, edges);
            case Congruence p -> flatten(context, local, p.inner(), backwards,
                term -> lift.apply(substitute(p.context(), Map.of(p.hole(), term))), edges);
            case Convert p -> add(edges, p.equality(), backwards, lift);
            case Hypothesis p -> add(edges, local.premises().get(p.index()), backwards, lift);
            case Use p -> {
                var bindings = new HashMap<Integer,Term>();
                for (int i = 0; i < p.arguments().size(); i++) bindings.put(i, p.arguments().get(i));
                add(edges, substitute(context.claims.get(p.concept()).statement().goal(), bindings), backwards, lift);
            }
            case Eliminate ignored -> throw new IllegalArgumentException("Nested reference elimination requires a separate trace");
        }
    }

    private static void add(List<Equality> edges, Equality eq, boolean backwards, UnaryOperator<Term> lift) {
        edges.add(new Equality(lift.apply(backwards ? eq.right() : eq.left()), lift.apply(backwards ? eq.left() : eq.right())));
    }

    private InductionReplay() {}
}
