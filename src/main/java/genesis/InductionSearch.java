package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

import static genesis.Typed.*;

/** Bounded symbolic search and strategy sampling. Neither consumes reference traces. */
final class InductionSearch {
    record Sample(MultiGoalProof.State state, MultiGoalProof.Menu menu, List<Integer> distinct) {}
    record Result(Proof proof, List<MultiGoalProof.Applied> trajectory, int reached, int expanded, int actions,
                  int work, boolean cutoff, long nanos, Map<String,Integer> classifications, List<Sample> samples) {}
    private record Ranked(MultiGoalProof.State state, int score, int order) {}
    private record GoalKey(Statement statement, List<Integer> eliminated, List<Integer> casePath) {}

    static Result search(MultiGoalProof world, MultiGoalProof.State initial, int states, int budget, int sampleCount) {
        long start = System.nanoTime();
        var work = new ProofEnvironment.Work(budget);
        var queue = new PriorityQueue<>(Comparator.comparingInt(Ranked::score).thenComparingInt(Ranked::order));
        var keys = new HashSet<List<GoalKey>>();
        queue.add(new Ranked(initial, weight(initial), 0));
        keys.add(key(initial));
        var classifications = new java.util.TreeMap<String,Integer>();
        var samples = new ArrayList<Sample>();
        MultiGoalProof.State complete = null;
        boolean depthBound = false;
        int expanded = 0, order = 0, actions = 0;
        while (!queue.isEmpty() && expanded < states && !work.cutoff()) {
            var state = queue.remove().state();
            if (state.open().isEmpty()) {
                if (complete == null) complete = state;
                if (sampleCount == 0) break;
                continue;
            }
            if (state.remaining() == 0) {
                depthBound = true;
                continue;
            }
            if (!work.spend()) continue;
            expanded++;
            var menu = world.offer(state, work);
            actions += menu.actions().size();
            var reps = representatives(state, menu);
            String category = classification(state, menu, reps.size());
            classifications.merge(category, 1, Integer::sum);
            if (category.equals("D") && samples.size() < sampleCount) samples.add(new Sample(state, menu, reps));
            for (int i = 0; i < menu.actions().size() && work.spend(); i++) {
                var next = world.advance(state, menu, i);
                if (!keys.add(key(next))) continue;
                if (next.open().isEmpty() && complete == null) complete = next;
                queue.add(new Ranked(next, weight(next), ++order));
            }
        }
        return new Result(complete == null ? null : world.certificate(complete), complete == null ? List.of() : complete.partial(),
            keys.size(), expanded, actions, work.used(), depthBound || work.cutoff() || (!queue.isEmpty() && expanded >= states),
            System.nanoTime() - start, Map.copyOf(classifications), List.copyOf(samples));
    }

    static String classification(MultiGoalProof.State state, MultiGoalProof.Menu menu, int distinct) {
        if (menu.actions().isEmpty()) return "NONE";
        if (menu.actions().stream().allMatch(a -> strategy(state, a).equals("normalization"))) return "A";
        if (menu.actions().size() == 1) return "B";
        return distinct == 1 ? "C" : "D";
    }

    static List<Integer> representatives(MultiGoalProof.State state, MultiGoalProof.Menu menu) {
        var classes = new LinkedHashMap<String,Integer>();
        Set<List<?>> outcomes = new HashSet<>();
        for (int i = 0; i < menu.actions().size(); i++) {
            var action = menu.actions().get(i);
            // A rewrite reaching the same residual as another strategy adds no new logical obligation.
            var effects = action.cases().isEmpty() ? action.obligations() : action.cases().stream().map(ScopedCases.Case::statement).toList();
            if (outcomes.add(effects)) classes.putIfAbsent(strategy(state, action), i);
        }
        return List.copyOf(classes.values());
    }

    private static String strategy(MultiGoalProof.State state, MultiGoalProof.Action action) {
        return switch (action.kind()) {
            case UNFOLD, REFLEXIVITY -> "normalization";
            case INDUCTION, CASES -> action.kind() + "/" + action.variable();
            case LEMMA -> "lemma/" + action.move().step().rule();
            case APPLY_LEMMA -> "lemma/" + action.citation().rule();
            case CONGRUENCE -> state.open().getFirst().statement().goal().left() instanceof Constructor
                ? "normalization" : "congruence";
            case PREMISE, HYPOTHESIS -> "local equality";
        };
    }

    private static int weight(MultiGoalProof.State state) {
        return state.partial().size() + state.open().stream().mapToInt(g -> 1 + nodes(g.statement().goal())).sum();
    }

    private static List<GoalKey> key(MultiGoalProof.State state) {
        return state.open().stream().map(g -> new GoalKey(g.statement(), g.eliminated(), g.casePath())).toList();
    }

    private InductionSearch() {}
}
