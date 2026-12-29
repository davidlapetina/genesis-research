package genesis;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Scope and AST fields for a fixed-size ablation of the v0.9 neural architecture.
 * Yang et al. (2023), §3, motivates recording precisely which premises are accessible. */
final class ProofState091 {
    private static final List<String> PHASES = List.of("rule", "hypothesis", "apply", "split", "theorem",
        "witness", "instantiate", "middle", "congruence-context", "conversion-left", "conversion-right");
    private static final int TERM_HEADS = 10;
    private static final int TERM_NODES = 6;
    private static final int FACT_WIDTH = 16;

    static int[] encode(Context context, Inspection state, List<Token> prefix) {
        var values = new BitSet(WIDTH);
        var focus = state.focused();
        var phases = state.phase().split("/");
        values.set(Math.max(0, PHASES.indexOf(phases[0])));
        if (phases.length == 2) {
            int depth = Integer.parseInt(phases[1].substring("term-depth-".length()));
            values.set(12 + Math.min(depth, 19));
        }
        values.set(32 + focus.variables());
        values.set(38 + shape(focus.goal()));
        values.set(44 + Math.min(7, state.pending().size()));
        for (int i = 0; i < Math.min(4, state.pending().size()); i++) {
            values.set(52 + 6 * i + shape(state.pending().get(i).goal()));
        }
        if (focus.goal() instanceof Atom atom) {
            var left = atom.equality().left();
            var right = atom.equality().right();
            term(values, 80, left, context);
            term(values, 140, right, context);
            values.set(200 + Math.min(15, spine(left)));
            values.set(216 + Math.min(15, spine(right)));
            if (left.equals(right)) values.set(232);
        }
        for (int i = 0; i < focus.facts().size(); i++) {
            var fact = focus.facts().get(i);
            int start = 234 + i * FACT_WIDTH;
            values.set(start + shape(fact));
            if (fact.equals(focus.goal())) values.set(start + 6);
            if (fact instanceof Atom f && focus.goal() instanceof Atom g) {
                var a = f.equality();
                var b = g.equality();
                if (a.left().equals(b.left())) values.set(start + 7);
                if (a.left().equals(b.right())) values.set(start + 8);
                if (a.right().equals(b.left())) values.set(start + 9);
                if (a.right().equals(b.right())) values.set(start + 10);
                if (tail(a.left()).equals(tail(b.left()))) values.set(start + 11);
                if (tail(a.right()).equals(tail(b.right()))) values.set(start + 12);
                if (tail(a.left()).equals(tail(b.right()))) values.set(start + 13);
                if (tail(a.right()).equals(tail(b.left()))) values.set(start + 14);
            }
        }
        for (int i = 0; i < Math.min(2, context.operations().size()); i++) {
            var operation = context.typed().operations.get(context.operations().get(i));
            int start = 362 + 16 * i;
            values.set(start + operation.inputs().size());
            if (operation.branches().size() == 2) {
                values.set(start + 4 + Math.min(7, spine(operation.branches().getFirst())));
                values.set(start + 12 + Math.min(3, spine(operation.branches().getLast())));
            }
        }
        for (int fromEnd = 1; fromEnd <= Math.min(3, prefix.size()); fromEnd++) {
            values.set(394 + 27 * (fromEnd - 1) + prefix.get(prefix.size() - fromEnd).ordinal());
        }
        for (var token : prefix) values.set(475 + token.ordinal());
        values.set(502 + Math.min(9, prefix.size() / 10));
        return values.stream().toArray();
    }

    private static int shape(Proposition goal) {
        return switch (goal) {
            case Atom ignored -> 0;
            case All ignored -> 1;
            case Implies ignored -> 2;
            case Both ignored -> 3;
            case Some ignored -> 4;
            case Constructive.Relation ignored -> 5;
        };
    }

    private static void term(BitSet values, int start, Typed.Term root, Context context) {
        var slots = new ArrayList<Typed.Term>();
        slots.add(root);
        for (int i = 0; i < Math.min(slots.size(), TERM_NODES); i++) {
            var part = slots.get(i);
            int node = switch (part) {
                case Typed.Variable v -> Math.min(4, v.index());
                case Typed.Constructor constructor -> 5 + constructor.ordinal();
                case Typed.Apply call -> 7 + Math.max(0, context.operations().indexOf(call.function()));
            };
            values.set(start + i * TERM_HEADS + node);
            slots.addAll(Typed.children(part));
        }
    }

    private static Typed.Term tail(Typed.Term term) {
        while (term instanceof Typed.Constructor c && c.ordinal() == 1) term = c.args().getFirst();
        return term;
    }

    private static int spine(Typed.Term term) {
        int depth = 0;
        while (term instanceof Typed.Constructor c && c.ordinal() == 1) {
            depth++;
            term = c.args().getFirst();
        }
        return depth;
    }

    private ProofState091() {}
}
