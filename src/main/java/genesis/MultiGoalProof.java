package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

/** Research-only equality obligations. An action can be executed only through its issued menu. */
final class MultiGoalProof {
    static final int SCHEMA = 1;
    enum Kind { REFLEXIVITY, UNFOLD, PREMISE, HYPOTHESIS, LEMMA, APPLY_LEMMA, INDUCTION, CASES, CONGRUENCE }

    record Binding(int scope, int index, int field, Equality equality) {}
    record Goal(int id, Integer parent, List<Integer> casePath, Statement statement, List<Binding> hypotheses,
                List<Integer> variableOwners, List<Integer> eliminated, List<Equality> visited) {}
    record Snapshot(int version, Statement original, List<Goal> open, List<Applied> partial, int remaining, int nextId) {}
    static final class State {
        private final MultiGoalProof owner;
        private final Snapshot snapshot;

        private State(MultiGoalProof owner, Snapshot snapshot) {
            this.owner = owner;
            this.snapshot = snapshot;
        }

        Snapshot snapshot() { return snapshot; }
        List<Goal> open() { return snapshot.open(); }
        int remaining() { return snapshot.remaining(); }
        List<Applied> partial() { return snapshot.partial(); }
    }

    record Applied(Goal goal, Action action, List<Integer> children) {}
    record Citation(int rule, boolean reverse, List<Term> arguments) {}
    record Action(Kind kind, int variable, Equality motive, ProofEnvironment.Move move,
                  List<ScopedCases.Case> cases, List<Integer> positions, List<Equality> obligations, Citation citation) {}

    static final class Menu {
        private final MultiGoalProof owner;
        private final State state;
        private final List<Action> actions;

        private Menu(MultiGoalProof owner, State state, List<Action> actions) {
            this.owner = owner;
            this.state = state;
            this.actions = List.copyOf(actions);
        }

        List<Action> actions() { return actions; }
    }

    private final Context context;
    private final Statement original;
    private final int limit;

    MultiGoalProof(Context context, Statement original, int limit) {
        if (original.relation() != 0 || limit < 1) throw new IllegalArgumentException("Expected a bounded ordinary equality");
        context.validate(new Claim(original, null));
        this.context = context;
        this.original = original;
        this.limit = limit;
    }

    State initial() {
        var goal = new Goal(0, null, List.of(), original, List.of(),
            java.util.Collections.nCopies(original.sorts().size(), 0), List.of(), List.of(original.goal()));
        return new State(this, new Snapshot(SCHEMA, original, List.of(goal), List.of(), limit, 1));
    }

    Menu offer(State state, ProofEnvironment.Work work) {
        requireOwner(state);
        var actions = new ArrayList<Action>();
        if (state.remaining() == 0 || state.open().isEmpty() || !work.spend()) return new Menu(this, state, actions);
        var goal = state.open().getFirst();
        var statement = goal.statement();
        var equality = statement.goal();
        if (equality.left().equals(equality.right())) {
            actions.add(new Action(Kind.REFLEXIVITY, -1, null, null, List.of(), List.of(), List.of(), null));
            return new Menu(this, state, actions);
        }

        // Distinct proofs of the same one-step residual are equivalent for this interface.
        var rewrites = new LinkedHashMap<Equality,Action>();
        var primitive = new ProofEnvironment(context, statement, 1);
        for (var move : primitive.offer(primitive.initial(), work)) {
            if (goal.visited().contains(move.residual())) continue;
            var kind = switch (move.kind()) {
                case UNFOLD -> Kind.UNFOLD;
                case LEMMA -> Kind.LEMMA;
                case ASSUMPTION -> goal.hypotheses().stream().anyMatch(h -> h.index() == move.step().rule())
                    ? Kind.HYPOTHESIS : Kind.PREMISE;
            };
            rewrites.putIfAbsent(move.residual(),
                new Action(kind, -1, null, move, List.of(), List.of(), List.of(move.residual()), null));
        }
        actions.addAll(rewrites.values());

        if (work.spend()) addCongruence(equality, statement.sorts(), actions);
        addConditionalApplications(goal, work, actions);
        for (int variable = 0; variable < original.sorts().size() && work.spend(); variable++) {
            if (goal.eliminated().contains(variable) || !contains(equality, variable)) continue;
            final int selected = variable;
            if (statement.premises().stream().anyMatch(eq -> contains(eq, selected))) continue;
            var constructors = context.data.get(statement.sorts().get(variable));
            boolean recursive = constructors.stream().anyMatch(fields -> fields.contains(statement.sorts().get(selected)));
            var branches = new ArrayList<ScopedCases.Case>();
            for (int ordinal = 0; ordinal < constructors.size() && work.spend(); ordinal++) {
                branches.add(ScopedCases.at(context, statement, variable, ordinal, recursive));
            }
            if (branches.size() == constructors.size()) {
                actions.add(new Action(recursive ? Kind.INDUCTION : Kind.CASES, variable, equality, null,
                    List.copyOf(branches), List.of(), branches.stream().map(b -> b.statement().goal()).toList(), null));
            }
        }
        return new Menu(this, state, actions);
    }

    private void addCongruence(Equality goal, List<Integer> sorts, List<Action> actions) {
        var left = children(goal.left());
        var right = children(goal.right());
        if (left.isEmpty() || left.size() != right.size() || !withChildren(goal.left(), right).equals(goal.right())) return;
        var positions = new ArrayList<Integer>();
        var equalities = new ArrayList<Equality>();
        for (int i = 0; i < left.size(); i++) {
            if (left.get(i).equals(right.get(i))) continue;
            if (context.type(left.get(i), sorts) != context.type(right.get(i), sorts)) return;
            positions.add(i);
            equalities.add(new Equality(left.get(i), right.get(i)));
        }
        if (!positions.isEmpty()) {
            actions.add(new Action(Kind.CONGRUENCE, -1, null, null, List.of(), List.copyOf(positions),
                List.copyOf(equalities), null));
        }
    }

    private void addConditionalApplications(Goal goal, ProofEnvironment.Work work, List<Action> actions) {
        for (var entry : context.claims.entrySet()) {
            if (!work.spend()) return;
            var lemma = entry.getValue().statement();
            if (lemma.relation() != 0 || lemma.premises().isEmpty()) continue;
            for (boolean reverse : List.of(false, true)) {
                var match = new HashMap<Integer,Term>();
                var target = goal.statement().goal();
                if (!TypedProofSearch.bind(lemma.goal().left(), reverse ? target.right() : target.left(), match)
                    || !TypedProofSearch.bind(lemma.goal().right(), reverse ? target.left() : target.right(), match)
                    || match.size() != lemma.sorts().size()) continue;
                var arguments = new ArrayList<Term>();
                for (int i = 0; i < lemma.sorts().size(); i++) {
                    var argument = match.get(i);
                    if (argument == null || context.type(argument, goal.statement().sorts()) != lemma.sorts().get(i)) break;
                    arguments.add(argument);
                }
                if (arguments.size() != lemma.sorts().size()) continue;
                var obligations = lemma.premises().stream().map(eq -> substitute(eq, match)).toList();
                if (obligations.stream().anyMatch(goal.visited()::contains)) continue;
                actions.add(new Action(Kind.APPLY_LEMMA, -1, null, null, List.of(), List.of(), obligations,
                    new Citation(entry.getKey(), reverse, List.copyOf(arguments))));
            }
        }
    }

    State advance(State state, Menu menu, int selection) {
        if (menu.owner != this || menu.state != state) throw new IllegalArgumentException("Action menu is stale or foreign");
        var action = menu.actions.get(selection);
        var goal = state.open().getFirst();
        var added = new ArrayList<Goal>();
        for (int i = 0; i < action.obligations().size(); i++) {
            int id = state.snapshot().nextId() + i;
            var eq = action.obligations().get(i);
            var old = goal.statement();
            if (!action.cases().isEmpty()) {
                var branch = action.cases().get(i);
                var hypotheses = new ArrayList<>(goal.hypotheses());
                for (var hyp : branch.inductionHypotheses()) {
                    hypotheses.add(new Binding(id, hyp.index(), hyp.field(), hyp.equality()));
                }
                var owners = new ArrayList<>(goal.variableOwners());
                owners.addAll(java.util.Collections.nCopies(branch.fields().size(), id));
                added.add(new Goal(id, goal.id(), append(goal.casePath(), branch.ordinal()), branch.statement(),
                    List.copyOf(hypotheses), List.copyOf(owners), append(goal.eliminated(), action.variable()), List.of(eq)));
            } else {
                var visited = append(goal.visited(), eq);
                added.add(new Goal(id, goal.id(), goal.casePath(), new Statement(old.sorts(), eq, old.premises(), 0),
                    goal.hypotheses(), goal.variableOwners(), goal.eliminated(), visited));
            }
        }
        var entry = new Applied(goal, action, added.stream().map(Goal::id).toList());
        added.addAll(state.open().subList(1, state.open().size()));
        return new State(this, new Snapshot(SCHEMA, original, List.copyOf(added), append(state.partial(), entry),
            state.remaining() - 1, state.snapshot().nextId() + action.obligations().size()));
    }

    /** Returns a candidate proof. The caller still submits it to the independent verifier. */
    Proof certificate(State state) {
        requireOwner(state);
        if (!state.open().isEmpty()) throw new IllegalArgumentException("Unresolved proof obligations");
        var proofs = new HashMap<Integer,Proof>();
        for (var entry : state.partial().reversed()) {
            var children = entry.children().stream().map(proofs::get).toList();
            if (children.stream().anyMatch(java.util.Objects::isNull)) throw new IllegalArgumentException("Missing child certificate");
            Proof proof = assemble(entry, children);
            proofs.put(entry.goal().id(), proof);
        }
        var proof = proofs.get(0);
        if (proof == null) throw new IllegalArgumentException("Missing root certificate");
        return proof;
    }

    private Proof assemble(Applied entry, List<Proof> children) {
        var action = entry.action();
        return switch (action.kind()) {
            case REFLEXIVITY -> new Convert(entry.goal().statement().goal());
            case UNFOLD, PREMISE, HYPOTHESIS, LEMMA -> action.move().complete(children.getFirst());
            case APPLY_LEMMA -> {
                var citation = action.citation();
                var proof = new Use(citation.rule(), citation.arguments(), children);
                yield citation.reverse() ? new Symmetry(proof) : proof;
            }
            case CASES, INDUCTION -> {
                var branches = new ArrayList<Branch>();
                for (int i = 0; i < children.size(); i++) branches.add(action.cases().get(i).close(children.get(i)));
                yield new Eliminate(entry.goal().statement().sorts().get(action.variable()), action.variable(),
                    action.motive(), List.copyOf(branches));
            }
            case CONGRUENCE -> congruence(entry, children);
        };
    }

    private Proof congruence(Applied entry, List<Proof> children) {
        var statement = entry.goal().statement();
        var originalTerm = statement.goal().left();
        var terms = new ArrayList<>(children(originalTerm));
        int hole = statement.sorts().size();
        Proof proof = null;
        for (int i = 0; i < children.size(); i++) {
            int position = entry.action().positions().get(i);
            int sort = context.type(terms.set(position, new Variable(hole)), statement.sorts());
            var step = new Congruence(sort, hole, withChildren(originalTerm, terms), children.get(i));
            proof = proof == null ? step : new Chain(proof, step);
            terms.set(position, children(statement.goal().right()).get(position));
        }
        return proof;
    }

    Context context() { return context; }

    private void requireOwner(State state) {
        if (state.owner != this) throw new IllegalArgumentException("Foreign proof state");
    }

    private static boolean contains(Equality eq, int variable) {
        return contains(eq.left(), variable) || contains(eq.right(), variable);
    }

    private static boolean contains(Term term, int variable) {
        return term.equals(new Variable(variable)) || children(term).stream().anyMatch(child -> contains(child, variable));
    }

    private static <T> List<T> append(List<T> old, T item) {
        var result = new ArrayList<>(old);
        result.add(item);
        return List.copyOf(result);
    }
}
