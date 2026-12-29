package genesis;

import java.util.List;

import org.junit.jupiter.api.Test;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.ProofProgram09.Token.*;
import static genesis.Typed.U;
import static org.junit.jupiter.api.Assertions.*;

final class OperandConstraints010Test {
    @Test void theoremOperandIsSolvedOnlyWhenBothSidesAgree() {
        var variable = new Typed.Variable(0);
        var lemma = new All(U, atom(variable, succ(variable)));
        var context = new Context(new Typed.Context(List.of()), List.of(), List.of(1), List.of(lemma));
        var prefix = List.of(THEOREM, I0);
        var goal = atom(zero(), succ(zero()));
        var solved = new OperandConstraints010().resolve(context, prefix, inspect(context, goal, prefix, false, false));
        assertEquals(1, solved.size());
        assertEquals("deterministic-operand", solved.getFirst().origin());
        assertEquals(List.of(ZERO), solved.getFirst().tokens());
        var inconsistent = atom(zero(), succ(succ(zero())));
        assertTrue(new OperandConstraints010().resolve(context, prefix,
            inspect(context, inconsistent, prefix, false, false)).isEmpty());
    }

    @Test void congruenceKeepsNestedContextsAsExplicitAlternatives() {
        var context = empty();
        var goal = atom(succ(succ(zero())), succ(succ(succ(zero()))));
        var prefix = List.of(CONGR);
        var state = inspect(context, goal, prefix, false, false);
        var candidates = new OperandConstraints010().resolve(context, prefix, state);
        assertEquals(List.of(List.of(SUCC, HOLE), List.of(SUCC, SUCC, HOLE)),
            candidates.stream().map(PlanningDiagnostic010.Forced::tokens).toList());
        assertTrue(candidates.stream().allMatch(row -> row.origin().equals("symbolic-operand")));
    }

    @Test void existentialConstraintCannotReturnAnInnerBoundVariable() {
        var context = empty();
        var goal = new Some(U, new All(U, atom(new Typed.Variable(0), new Typed.Variable(1))));
        var prefix = List.of(EXISTS);
        var candidates = new OperandConstraints010().resolve(context, prefix, inspect(context, goal, prefix, false, false));
        assertFalse(candidates.isEmpty());
        assertTrue(candidates.stream().allMatch(row -> row.origin().equals("symbolic-operand")));
        assertTrue(candidates.stream().noneMatch(row -> row.tokens().contains(I1)));
    }
}
