package genesis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static genesis.Syntax.*;

final class KnowledgeGraph {
    enum Kind { FOUNDATION, EVENT, DEFINITION_PROPOSAL, CONJECTURE, DEFINITION, THEOREM, PROOF, COUNTEREXAMPLE,
                ATTEMPT, GENERALIZATION, ABSTRACTION, USEFUL_ABSTRACTION }
    enum Relation { PROPOSED, ADMITTED, PROVES, ATTEMPTED, REFUTES, DEPENDS_ON, AUDITED_TRANSITIVE, REUSES,
                    STRUCTURAL_GENERALIZATION, CERTIFIED_INSTANCE, SHARED_STRUCTURE }
    record Node(String id, Kind kind, String label, long event, int epoch, String status, String artifact) {}
    record Edge(String from, Relation relation, String to) {}
    record Influence(String id, String label, int directUses) {}
    record Graph(int schema, String universe, String snapshot, List<Node> nodes, List<Edge> edges,
                 Map<String, Integer> dependencyDepth, List<Influence> influential) {}
    record Lineage(Node node, int depth, List<Node> ancestors, List<Node> dependents) {}
    private record Statement(String id, Equation equation) {}

    static Graph build(UniverseLedger.Checkpoint state, List<UniverseLedger.Entry> entries) {
        var nodes = new ArrayList<Node>();
        var edges = new ArrayList<Edge>();
        var depth = new TreeMap<String, Integer>();
        var names = new HashMap<String, String>();
        var influences = new HashMap<String, Integer>();
        var statements = new ArrayList<Statement>();
        var nodesForCandidate = new HashSet<String>();
        for (String constant : List.of("Genesis.U", "Genesis.U.z", "Genesis.U.s", "Genesis.U.rec", "Eq",
                "Eq.refl", "Eq.rec", "Eq.ndrec", "Eq.symm", "Eq.trans", "congrArg", "rfl", "letFun")) {
            String id = "foundation:" + constant;
            names.put(constant, id);
            nodes.add(new Node(id, Kind.FOUNDATION, constant, 0, 0, "ALLOWLISTED", null));
            depth.put(id, 0);
        }
        for (var entry : entries) {
            var decision = entry.decision();
            String eventId = "event:" + entry.sequence();
            if (decision == null) {
                nodes.add(node(entry, eventId, Kind.EVENT, "epoch-complete", "COMPLETE", null));
                continue;
            }
            var action = decision.action();
            String status = action.status().name();
            String candidate = "candidate:" + decision.candidateId();
            nodes.add(node(entry, eventId, Kind.EVENT, action.method(), status, null));
            if (nodesForCandidate.add(candidate)) {
                nodes.add(node(entry, candidate, action.definition() != null || (action.concept() != null && !action.concept().theorem())
                    ? Kind.DEFINITION_PROPOSAL : Kind.CONJECTURE,
                    action.canonical(), "PROPOSED", null));
            }
            edges.add(new Edge(eventId, Relation.PROPOSED, candidate));
            if (action.finite() != null && action.finite().counterexample() != null) {
                String counterexample = "counterexample:" + entry.sequence();
                nodes.add(node(entry, counterexample, Kind.COUNTEREXAMPLE, null, status, null));
                edges.add(new Edge(counterexample, Relation.REFUTES, candidate));
            }
            if (action.method() != null) {
                String attempt = "attempt:" + entry.sequence();
                nodes.add(node(entry, attempt, Kind.ATTEMPT, action.method(), status,
                    decision.artifacts() == null ? null : decision.artifacts().input()));
                edges.add(new Edge(attempt, Relation.ATTEMPTED, candidate));
                edges.add(new Edge(eventId, Relation.ATTEMPTED, attempt));
            }
            if (!decision.outcomes().verified()) continue;
            String id = "knowledge:" + decision.candidateId();
            String leanName = "Genesis." + action.id();
            boolean theorem = action.theorem() != null || (action.concept() != null && action.concept().theorem());
            nodes.add(node(entry, id, decision.category() == Experience.Category.GENERALIZATION ? Kind.GENERALIZATION
                : theorem ? Kind.THEOREM : Kind.DEFINITION,
                leanName, status, decision.artifacts().declaration()));
            edges.add(new Edge(eventId, Relation.ADMITTED, id));
            if (theorem) {
                String proof = "proof:" + entry.sequence();
                nodes.add(node(entry, proof, Kind.PROOF, action.method(), status, decision.artifacts().input()));
                edges.add(new Edge(proof, Relation.PROVES, id));
                edges.add(new Edge(eventId, Relation.ADMITTED, proof));
            }
            var direct = new HashSet<String>();
            if (action.concept() != null) {
                direct.addAll(action.concept().references());
                if (action.concept().shape() instanceof Concept.ProvenFamily f) {
                    for (var instance : f.instances()) {
                        edges.add(new Edge(id, Relation.CERTIFIED_INSTANCE, names.get("Genesis.t" + instance.source())));
                    }
                }
            } else if (action.definition() != null) {
                Interest.calls(action.definition().base()).forEach(f -> direct.add("Genesis.f" + f));
                Interest.calls(action.definition().step()).forEach(f -> direct.add("Genesis.f" + f));
            } else {
                Interest.concepts(action.theorem().equation()).forEach(f -> direct.add("Genesis.f" + f));
                proofSymbols(action.theorem().proof(), direct);
            }
            int deepest = 0;
            for (String dependency : action.verification().dependencies()) {
                String target = names.get(dependency);
                if (target == null) continue;
                edges.add(new Edge(id, Relation.AUDITED_TRANSITIVE, target));
                if (direct.contains(dependency) || target.startsWith("foundation:")) {
                    edges.add(new Edge(id, Relation.DEPENDS_ON, target));
                    deepest = Math.max(deepest, depth.get(target) + 1);
                }
            }
            depth.put(id, deepest);
            names.put(leanName, id);
            for (var lemma : decision.outcomes().usedLemmas()) {
                String used = "knowledge:" + lemma.canonicalId();
                edges.add(new Edge(id, Relation.REUSES, used));
                influences.merge(used, 1, Integer::sum);
            }
            if (action.theorem() != null) {
                Equation eq = action.theorem().equation();
                for (int i = Math.max(0, statements.size() - 128); i < statements.size(); i++) {
                    var prior = statements.get(i);
                    if (Interest.instance(prior.equation(), eq)) edges.add(new Edge(prior.id(), Relation.STRUCTURAL_GENERALIZATION, id));
                    if (Interest.instance(eq, prior.equation())) edges.add(new Edge(id, Relation.STRUCTURAL_GENERALIZATION, prior.id()));
                }
                statements.add(new Statement(id, eq));
            }
        }
        for (var abstraction : nodes.stream().filter(n -> n.kind() == Kind.DEFINITION && n.label().startsWith("Genesis.c")).toList()) {
            long cites = edges.stream().filter(edge -> edge.relation() == Relation.REUSES && edge.to().equals(abstraction.id())).count();
            if (cites < 2) continue;
            var origin = entries.get(Math.toIntExact(abstraction.event() - 1)).decision().action().concept();
            var sourceFamilies = new HashSet<Integer>();
            for (var edge : edges) {
                if (edge.relation() != Relation.REUSES || !edge.to().equals(abstraction.id())) continue;
                var consumer = nodes.stream().filter(node -> node.id().equals(edge.from())).findFirst().orElseThrow();
                var candidate = entries.get(Math.toIntExact(consumer.event() - 1)).decision().action().concept();
                if (candidate != null) sourceFamilies.addAll(candidate.origins());
            }
            if (origin.origins().size() < 2 || sourceFamilies.size() < 2) continue;
            String id = "abstraction:" + abstraction.id();
            nodes.add(new Node(id, Kind.ABSTRACTION, abstraction.label(), abstraction.event(), abstraction.epoch(),
                "SHARED_STRUCTURE_WITH_INDEPENDENT_REUSE", abstraction.artifact()));
            edges.add(new Edge(id, Relation.SHARED_STRUCTURE, abstraction.id()));
        }
        var influential = nodes.stream().filter(n -> n.kind() == Kind.THEOREM || n.kind() == Kind.GENERALIZATION)
            .map(n -> new Influence(n.id(), n.label(), influences.getOrDefault(n.id(), 0)))
            .sorted(java.util.Comparator.comparingInt(Influence::directUses).reversed().thenComparing(Influence::id))
            .toList();
        return new Graph(1, state.universe(), state.snapshot(), List.copyOf(nodes), List.copyOf(edges), depth, influential);
    }

    static Lineage lineage(Graph graph, String label) {
        Node node = graph.nodes().stream().filter(n -> n.id().equals(label) || label.equals(n.label()))
            .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown graph node " + label));
        var index = new LinkedHashMap<String, Node>();
        graph.nodes().forEach(n -> index.put(n.id(), n));
        return new Lineage(node, graph.dependencyDepth().getOrDefault(node.id(), 0),
            traverse(graph, node.id(), index, false), traverse(graph, node.id(), index, true));
    }

    private static List<Node> traverse(Graph graph, String start, Map<String, Node> index, boolean reverse) {
        var byNode = new HashMap<String, List<String>>();
        for (var edge : graph.edges()) {
            if (edge.relation() != Relation.DEPENDS_ON) continue;
            byNode.computeIfAbsent(reverse ? edge.to() : edge.from(), unused -> new ArrayList<>())
                .add(reverse ? edge.from() : edge.to());
        }
        var queue = new ArrayDeque<String>();
        var visited = new HashSet<String>();
        var result = new ArrayList<Node>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            for (String next : byNode.getOrDefault(queue.removeFirst(), List.of())) {
                if (visited.add(next)) {
                    queue.addLast(next);
                    result.add(index.get(next));
                }
            }
        }
        return result;
    }

    private static void proofSymbols(Proof proof, Set<String> direct) {
        switch (proof) {
            case Refl(var term) -> termSymbols(term, direct);
            case Compute(var equation) -> Interest.concepts(equation).forEach(id -> direct.add("Genesis.f" + id));
            case Trans(var first, var second) -> { proofSymbols(first, direct); proofSymbols(second, direct); }
            case Symm(var inner) -> proofSymbols(inner, direct);
            case Congr(var context, var inner) -> { termSymbols(context, direct); proofSymbols(inner, direct); }
            case ConceptLemma(var id, var arguments) -> {
                direct.add("Genesis.c" + id);
                arguments.forEach(t -> termSymbols(t, direct));
            }
            case Lemma(var id, var arguments) -> {
                direct.add("Genesis.t" + id);
                arguments.forEach(arg -> termSymbols(arg, direct));
            }
            case Induction(var equation, var variable, var base, var step) -> {
                Interest.concepts(equation).forEach(id -> direct.add("Genesis.f" + id));
                proofSymbols(base, direct);
                proofSymbols(step, direct);
            }
            case Hypothesis ignored -> { }
        }
    }

    private static void termSymbols(Term term, Set<String> direct) {
        Interest.calls(term).forEach(id -> direct.add("Genesis.f" + id));
    }

    private static Node node(UniverseLedger.Entry entry, String id, Kind kind, String label, String status, String artifact) {
        return new Node(id, kind, label, entry.sequence(), entry.epoch(), status, artifact);
    }

    private KnowledgeGraph() {}
}
