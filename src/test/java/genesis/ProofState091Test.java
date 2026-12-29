package genesis;

import java.util.List;

import org.junit.jupiter.api.Test;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.ProofProgram09.Token.*;
import static org.junit.jupiter.api.Assertions.*;

final class ProofState091Test {
    @Test void pendingBranchesSurviveWhileTheirSiblingIsOpen() {
        var one = atom(zero(), zero());
        var two = atom(succ(zero()), succ(zero()));
        var goal = new Both(one, two);
        var first = inspect(empty(), goal, List.of(PAIR), false, false);
        assertEquals(one, first.focused().goal());
        assertEquals(List.of(two), first.pending().stream().map(Obligation::goal).toList());
        assertNull(first.proof());
        var second = inspect(empty(), goal, List.of(PAIR, REFL), false, false);
        assertEquals(two, second.focused().goal());
        assertTrue(second.pending().isEmpty());
        assertNull(second.proof());
        var closed = inspect(empty(), goal, List.of(PAIR, REFL, REFL), false, true);
        assertNotNull(closed.proof());
        assertEquals(3, closed.scopedProofs().size());
    }

    @Test void typedFailuresIdentifyOperandsAndScopes() {
        var root = new All(Typed.U, atom(new Typed.Variable(0), zero()));
        var invalid = inspect(empty(), root, List.of(ALL, CONGR, I1), false, false);
        assertEquals("INCORRECT_VARIABLE_SELECTION", invalid.failure().kind());
        assertEquals(2, invalid.failure().offset());
        assertEquals(1, invalid.focused().variables());
        var degenerate = inspect(empty(), root, List.of(ALL, TRANS, ZERO), false, false);
        assertEquals("DEGENERATE_TRANSITIVITY", degenerate.failure().kind());
    }

    @Test void structuralKeyScreensSwappedUniversalNames() {
        var x = new Typed.Variable(0);
        var y = new Typed.Variable(1);
        var one = Constructive.close(List.of(Typed.U, Typed.U), new Implies(atom(x, y), atom(succ(x), succ(y))));
        var two = Constructive.close(List.of(Typed.U, Typed.U), new Implies(atom(y, x), atom(succ(y), succ(x))));
        assertEquals(ProofCorpus091.canonical(one, empty()), ProofCorpus091.canonical(two, empty()));
    }
}
