package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

/** Versioned inference input. The source certificate and all outcome labels are outside this graph. */
final class InductionGraph {
    record Node(String kind, int ordinal) {}
    record Edge(int source, int target, String role, int ordinal) {}
    record Graph(int version, List<Node> nodes, List<Edge> edges, List<Integer> goalRoots, List<Integer> actionRoots,
                 List<Boolean> mask, int remainingActions, int workEnvelope) {}
    private record Binder(int scope, int slot) {}
    private record Tag(int sort, int ordinal) {}

    private final List<Node> nodes = new ArrayList<>();
    private final List<Edge> edges = new ArrayList<>();
    private final Map<Binder,Integer> binders = new HashMap<>();
    private final Map<Binder,Integer> hypotheses = new HashMap<>();
    private final Map<Integer,Integer> sorts = new HashMap<>();
    private final Map<Tag,Integer> tags = new HashMap<>();
    private final Map<Integer,Integer> declarations = new HashMap<>();
    private final Map<Integer,Integer> obligations = new HashMap<>();
    private final Context context;

    private InductionGraph(Context context) { this.context = context; }

    static Graph make(MultiGoalProof proof, MultiGoalProof.State state, MultiGoalProof.Menu menu, int workEnvelope) {
        var graph = new InductionGraph(proof.context());
        int root = graph.node("state", 0);
        graph.context.data.keySet().forEach(graph::carrier);
        for (var entry : graph.context.operations.entrySet()) {
            int symbol = graph.declaration(entry.getKey(), "operation");
            var op = entry.getValue();
            graph.edge(symbol, graph.carrier(op.output()), "returns", 0);
            for (int i = 0; i < op.inputs().size(); i++) graph.edge(symbol, graph.carrier(op.inputs().get(i)), "input", i);
        }
        for (var entry : graph.context.claims.entrySet()) {
            int lemma = graph.declaration(entry.getKey(), "verified-lemma");
            var statement = entry.getValue().statement();
            // A declaration's quantified bindings are separate from every proof-goal scope.
            int scope = -lemma - 1;
            var binderScopes = java.util.Collections.nCopies(statement.sorts().size(), scope);
            graph.equality(lemma, statement.goal(), statement.sorts(), binderScopes, "conclusion", 0);
            for (int i = 0; i < statement.premises().size(); i++) {
                graph.equality(lemma, statement.premises().get(i), statement.sorts(), binderScopes, "premise", i);
            }
        }
        var pending = new java.util.HashSet<Integer>();
        state.open().forEach(goal -> pending.add(goal.id()));
        for (var entry : state.partial().reversed()) {
            if (entry.children().stream().anyMatch(pending::contains)) pending.add(entry.goal().id());
        }
        for (var entry : state.partial()) {
            if (!pending.contains(entry.goal().id())) continue;
            int parent = graph.goal(entry.goal(), "pending", root);
            if (entry.action().motive() != null) {
                graph.equality(parent, entry.action().motive(), entry.goal().statement().sorts(),
                    entry.goal().variableOwners(), "motive", 0);
                graph.edge(parent, graph.binder(entry.goal().variableOwners(), entry.goal().statement().sorts(),
                    entry.action().variable()), "eliminates", 0);
            }
        }
        var roots = state.open().stream().map(goal -> graph.goal(goal, "open", root)).toList();
        var actions = new ArrayList<Integer>();
        if (!roots.isEmpty()) {
            var focused = state.open().getFirst();
            for (var action : menu.actions()) actions.add(graph.action(roots.getFirst(), focused, action));
        }
        return new Graph(1, List.copyOf(graph.nodes), List.copyOf(graph.edges), roots, List.copyOf(actions),
            java.util.Collections.nCopies(actions.size(), true), state.remaining(), workEnvelope);
    }

    private int goal(MultiGoalProof.Goal goal, String kind, int root) {
        int id = node(kind, goal.casePath().isEmpty() ? -1 : goal.casePath().getLast());
        obligations.put(goal.id(), id);
        edge(root, id, "obligation", 0);
        if (goal.parent() != null) edge(obligations.get(goal.parent()), id, "requires", 0);
        var statement = goal.statement();
        equality(id, statement.goal(), statement.sorts(), goal.variableOwners(), "conclusion", 0);
        for (int i = 0; i < statement.premises().size(); i++) {
            final int index = i;
            var origin = goal.hypotheses().stream().filter(h -> h.index() == index).findFirst();
            int binder;
            if (origin.isPresent()) {
                var scope = origin.get();
                binder = hypotheses.computeIfAbsent(new Binder(scope.scope(), i), unused -> node("induction-hypothesis", 0));
                edge(binder, binder(goal.variableOwners(), statement.sorts(), scope.field()), "recursive-field", 0);
            } else {
                binder = hypotheses.computeIfAbsent(new Binder(0, i), unused -> node("assumption", 0));
            }
            edge(id, binder, "local-premise", i);
            equality(binder, statement.premises().get(i), statement.sorts(), goal.variableOwners(), "proposition", 0);
        }
        return id;
    }

    private int action(int focus, MultiGoalProof.Goal goal, MultiGoalProof.Action action) {
        int node = node(action.kind().name(), 0);
        edge(focus, node, "admissible", 0);
        var sorts = goal.statement().sorts();
        var scopes = goal.variableOwners();
        if (action.variable() >= 0) edge(node, binder(scopes, sorts, action.variable()), "variable", 0);
        if (action.move() != null) {
            var move = action.move();
            edge(node, node(move.side().name(), move.step().reverse() ? 1 : 0), "orientation", 0);
            for (int i = 0; i < move.step().path().size(); i++) {
                edge(node, node("position", move.step().path().get(i)), "rewrite-path", i);
            }
            if (move.step().theorem()) edge(node, declarations.get(move.step().rule()), "uses-lemma", 0);
            else if (move.step().rule() >= 0) {
                int rule = move.step().rule();
                int owner = goal.hypotheses().stream().filter(h -> h.index() == rule).mapToInt(MultiGoalProof.Binding::scope)
                    .findFirst().orElse(0);
                edge(node, hypotheses.get(new Binder(owner, rule)), "uses-local", 0);
            }
            arguments(node, move.step().substitution(), sorts, scopes);
        }
        if (action.citation() != null) {
            edge(node, declarations.get(action.citation().rule()), "uses-lemma", action.citation().reverse() ? 1 : 0);
            arguments(node, action.citation().arguments(), sorts, scopes);
        }
        if (action.motive() != null) equality(node, action.motive(), sorts, scopes, "motive", 0);
        for (int i = 0; i < action.obligations().size(); i++) {
            if (action.cases().isEmpty()) equality(node, action.obligations().get(i), sorts, scopes, "would-open", i);
            else edge(node, tags.get(new Tag(sorts.get(action.variable()), i)), "would-open-case", i);
        }
        return node;
    }

    private void arguments(int source, List<Term> terms, List<Integer> sorts, List<Integer> scopes) {
        for (int i = 0; i < terms.size(); i++) edge(source, term(terms.get(i), sorts, scopes), "substitution", i);
    }

    private void equality(int parent, Equality eq, List<Integer> sorts, List<Integer> scopes, String role, int ordinal) {
        int id = node("equality", 0);
        edge(parent, id, role, ordinal);
        edge(id, term(eq.left(), sorts, scopes), "left", 0);
        edge(id, term(eq.right(), sorts, scopes), "right", 0);
    }

    private int term(Term term, List<Integer> sorts, List<Integer> scopes) {
        if (term instanceof Variable variable) return binder(scopes, sorts, variable.index());
        int id = node(term instanceof Apply ? "application" : "constructor-term", 0);
        int symbol = term instanceof Apply f ? declarations.get(f.function())
            : tags.get(new Tag(((Constructor) term).sort(), ((Constructor) term).ordinal()));
        edge(id, symbol, "symbol", 0);
        arguments(id, children(term), sorts, scopes);
        return id;
    }

    private int binder(List<Integer> scopes, List<Integer> types, int index) {
        return binders.computeIfAbsent(new Binder(scopes.get(index), index), unused -> {
            int node = node("binding", 0);
            edge(node, carrier(types.get(index)), "sort", 0);
            return node;
        });
    }

    private int carrier(int sort) {
        Integer prior = sorts.get(sort);
        if (prior != null) return prior;
        int id = node("carrier", 0);
        sorts.put(sort, id);
        var signature = context.data.get(sort);
        for (int i = 0; i < signature.size(); i++) {
            int tag = node("constructor", i);
            tags.put(new Tag(sort, i), tag);
            edge(id, tag, "case", i);
            var fields = signature.get(i);
            for (int j = 0; j < fields.size(); j++) {
                edge(tag, carrier(fields.get(j)), fields.get(j) == sort ? "recursive-field" : "field", j);
            }
        }
        return id;
    }

    private int declaration(int id, String kind) {
        return declarations.computeIfAbsent(id, unused -> node(kind, 0));
    }

    private int node(String kind, int ordinal) {
        nodes.add(new Node(kind, ordinal));
        return nodes.size() - 1;
    }

    private void edge(int source, int target, String role, int ordinal) {
        edges.add(new Edge(source, target, role, ordinal));
    }
}
