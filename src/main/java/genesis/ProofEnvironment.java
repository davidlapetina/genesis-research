package genesis;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static genesis.Typed.*;

/** Research-only equality state. A transition carries a certificate for the changed side. */
final class ProofEnvironment {
    enum Side { LEFT, RIGHT }
    enum Kind { ASSUMPTION, LEMMA, UNFOLD }

    record Move(Side side, Kind kind, CurriculumWorld.Action step, Equality residual) {
        Proof complete(Proof continuation) {
            return side == Side.LEFT ? new Chain(step.proof(), continuation)
                : new Chain(continuation, new Symmetry(step.proof()));
        }
    }

    record State(Equality goal, int remaining) {
        State advance(Move move) { return new State(move.residual(), remaining - 1); }
        boolean solved() { return goal.left().equals(goal.right()); }
    }

    static final class Work {
        private int remaining;
        private int used;
        private boolean cutoff;

        Work(int limit) { remaining = limit; }

        boolean spend() {
            if (remaining == 0) {
                cutoff = true;
                return false;
            }
            remaining--;
            used++;
            return true;
        }

        int used() { return used; }
        boolean cutoff() { return cutoff; }
    }

    record Search(Proof proof, int expansions, int work, boolean cutoff) {}
    private record Node(State state, Node parent, Move move) {}

    private final Statement statement;
    private final CurriculumWorld world;
    private final int depth;

    ProofEnvironment(Context verifiedContext, Statement statement, int depth) {
        if (statement.relation() != 0 || depth < 1) throw new IllegalArgumentException("Expected an ordinary equality");
        verifiedContext.validate(new Claim(statement, null));
        this.statement = statement;
        this.depth = depth;
        world = new CurriculumWorld(verifiedContext);
    }

    State initial() { return new State(statement.goal(), depth); }

    Statement residual(Equality goal) {
        return new Statement(statement.sorts(), goal, statement.premises(), 0);
    }

    List<Move> offer(State state, Work work) {
        if (state.remaining() == 0 || state.solved()) return List.of();
        var goal = state.goal();
        var moves = new ArrayList<Move>();
        addMoves(state, goal, Side.LEFT, work, moves);
        addMoves(state, new Equality(goal.right(), goal.left()), Side.RIGHT, work, moves);
        return List.copyOf(moves);
    }

    private void addMoves(State state, Equality oriented, Side side, Work work, List<Move> moves) {
        var task = new CurriculumWorld.Task("", 0, statement.sorts(), statement.premises(), oriented, state.remaining());
        for (var step : world.offer(task, world.initial(task), work::spend)) {
            if (nodes(step.next()) > 48) continue;
            var kind = step.theorem() ? Kind.LEMMA : step.rule() < 0 ? Kind.UNFOLD : Kind.ASSUMPTION;
            var next = side == Side.LEFT ? new Equality(step.next(), oriented.right()) : new Equality(oriented.right(), step.next());
            moves.add(new Move(side, kind, step, next));
        }
    }

    Search breadthFirst(int budget) {
        var work = new Work(budget);
        var queue = new ArrayDeque<Node>();
        var visited = new HashMap<Equality, Integer>();
        var start = initial();
        queue.add(new Node(start, null, null));
        visited.put(start.goal(), start.remaining());
        int expansions = 0;
        while (!queue.isEmpty() && !work.cutoff()) {
            var node = queue.removeFirst();
            if (node.state().solved()) return completed(node, expansions, work);
            if (node.state().remaining() == 0 || !work.spend()) continue;
            expansions++;
            for (var move : offer(node.state(), work)) {
                var next = node.state().advance(move);
                var child = new Node(next, node, move);
                if (next.solved()) return completed(child, expansions, work);
                if (visited.getOrDefault(next.goal(), -1) >= next.remaining()) continue;
                visited.put(next.goal(), next.remaining());
                queue.addLast(child);
            }
        }
        return new Search(null, expansions, work.used(), work.cutoff());
    }

    private static Search completed(Node node, int expansions, Work work) {
        Proof proof = new Convert(node.state().goal());
        for (var current = node; current.move() != null; current = current.parent()) {
            proof = current.move().complete(proof);
        }
        return new Search(proof, expansions, work.used(), work.cutoff());
    }
}
