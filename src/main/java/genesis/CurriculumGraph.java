package genesis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

final class CurriculumGraph {
    record Edge(int source, int target, int role) {}
    record Graph(List<Integer> nodes, List<Edge> edges, int root, int current, int goal, int remaining,
                 List<Integer> actionRoots, List<List<Double>> actionFeatures, List<Boolean> mask) {}
    private final List<Integer> nodes = new ArrayList<>();
    private final List<Edge> edges = new ArrayList<>();
    private final Map<Term,Integer> terms = new HashMap<>();
    private final Map<Integer,Integer> symbols = new HashMap<>();
    private final Map<Integer,Integer> carriers = new HashMap<>();
    private final List<Integer> premises = new ArrayList<>();
    private final CurriculumWorld.Task task;
    private final Typed.Context context;

    private CurriculumGraph(CurriculumWorld.Task task, Typed.Context context) {
        this.task = task;
        this.context = context;
    }

    static Graph make(CurriculumWorld.Task task, Typed.Context context, CurriculumWorld.State state, List<CurriculumWorld.Action> actions) {
        var g = new CurriculumGraph(task, context);
        int root = g.node(0);
        int current = g.term(state.current());
        int goal = g.term(task.goal().right());
        g.link(root, current, 1);
        g.link(root, goal, 2);
        // Keep visited vertices in the input. Fingerprinting supplies an empty visited list.
        for (var term : state.visited()) g.link(root, g.term(term), 0);
        for (var eq : task.premises()) {
            int premise = g.node(6);
            g.premises.add(premise);
            g.link(root, premise, 3);
            // Equalities are undirected in the state graph. Rewrite orientation is on each action.
            g.link(premise, g.term(eq.left()), 4);
            g.link(premise, g.term(eq.right()), 4);
        }
        for (var entry : context.claims.entrySet()) {
            int lemma = g.symbol(entry.getKey(), 8);
            int signature = g.node(12);
            g.link(root, lemma, 5);
            g.link(lemma, signature, 6);
            for (int sort : entry.getValue().statement().sorts()) g.link(signature, g.carrier(sort), 7);
            // The transformation's symbol and carrier are linked without introducing bound-variable capture.
            if (entry.getValue().statement().goal().left() instanceof Apply f) {
                g.link(signature, g.symbol(f.function(), 5), 10);
            }
        }
        var roots = new ArrayList<Integer>();
        var features = new ArrayList<List<Double>>();
        for (var action : actions) {
            int index = g.node(action.theorem() ? 10 : 9);
            roots.add(index);
            g.link(index, g.term(action.next()), 8);
            g.link(index, action.theorem() ? g.symbol(action.rule(), 8) : g.premises.get(action.rule()), 9);
            for (var substitution : action.substitution()) g.link(index, g.term(substitution), 11);
            double distance = distance(action.next(), task.goal().right());
            features.add(List.of(distance / 16.0, nodes(action.next()) / 16.0, action.path().size() / 4.0,
                action.theorem() ? 1.0 : 0.0, action.reverse() ? 1.0 : 0.0, state.remaining() / 8.0,
                action.next().equals(task.goal().right()) ? 1.0 : 0.0, 1.0));
        }
        return new Graph(g.nodes, g.edges, root, current, goal, state.remaining(), roots, features,
            java.util.Collections.nCopies(actions.size(), true));
    }

    private static int distance(Term a, Term b) {
        if (a.equals(b)) return 0;
        if (a.getClass() != b.getClass() || children(a).size() != children(b).size()) return nodes(a) + nodes(b);
        int distance = 1;
        var ac = children(a);
        var bc = children(b);
        for (int i = 0; i < ac.size(); i++) distance += distance(ac.get(i), bc.get(i));
        return distance;
    }

    private int term(Term term) {
        Integer present = terms.get(term);
        if (present != null) return present;
        int n = node(term instanceof Variable ? 1 : term instanceof Constructor ? 2 : 3);
        terms.put(term, n);
        link(n, carrier(context.type(term, task.sorts())), 7);
        if (term instanceof Variable) {
            link(n, node(11), 12);
        } else if (term instanceof Constructor ctor) {
            link(n, symbol(-1 - ctor.ordinal(), 4), 10);
        } else if (term instanceof Apply operation) {
            link(n, symbol(operation.function(), 5), 10);
        }
        var args = children(term);
        for (int i = 0; i < args.size(); i++) link(n, term(args.get(i)), 13 + i);
        return n;
    }

    private int carrier(int sort) {
        Integer previous = carriers.get(sort);
        if (previous != null) return previous;
        int n = node(7);
        carriers.put(sort, n);
        for (var fields : context.data.get(sort)) {
            int signature = node(13 + fields.size());
            link(n, signature, 10);
            for (int i = 0; i < fields.size(); i++) link(signature, carrier(fields.get(i)), 13 + i);
        }
        return n;
    }

    private int symbol(int key, int kind) { return symbols.computeIfAbsent(key, unused -> node(kind)); }
    private int node(int kind) { nodes.add(kind); return nodes.size() - 1; }
    private void link(int a, int b, int role) { edges.add(new Edge(a,b,role)); }

    static String riskFingerprint(CurriculumWorld.Task task, Context context) {
        var state = new CurriculumWorld.State(task.goal().left(), List.of(), task.budget());
        var graph = make(task, context, state, List.of());
        // Remove contextual lemma and carrier decorations for a more conservative second key.
        int n = graph.nodes().size();
        int[] remap = new int[n];
        Arrays.fill(remap, -1);
        var colors = new ArrayList<String>();
        for (int i = 0; i < n; i++) {
            int kind = graph.nodes().get(i);
            if (!List.of(0,1,2,3,6,11).contains(kind)) continue;
            remap[i] = colors.size();
            colors.add(String.valueOf(kind));
        }
        var usable = graph.edges().stream().filter(e -> remap[e.source()] >= 0 && remap[e.target()] >= 0).toList();
        for (int iteration = 0; iteration < Math.min(colors.size(), 12); iteration++) {
            final var old = colors;
            var neighborhoods = new ArrayList<ArrayList<String>>();
            for (int i = 0; i < old.size(); i++) neighborhoods.add(new ArrayList<>());
            for (Edge e : usable) {
                int a = remap[e.source()];
                int b = remap[e.target()];
                neighborhoods.get(a).add("o" + e.role() + ":" + old.get(b));
                neighborhoods.get(b).add("i" + e.role() + ":" + old.get(a));
            }
            colors = new ArrayList<>();
            for (int i = 0; i < old.size(); i++) {
                neighborhoods.get(i).sort(String::compareTo);
                colors.add(Experiment.digest(old.get(i) + neighborhoods.get(i)));
            }
        }
        colors.sort(String::compareTo);
        return Experiment.digest(colors.toString());
    }

}
