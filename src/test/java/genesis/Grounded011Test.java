package genesis;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.Typed.U;
import static org.junit.jupiter.api.Assertions.*;

final class Grounded011Test {
    @Test void boundedGraphReturnsAReplayableCertificateOrCensorsWithoutAdmission() {
        var draft = Discovery011.derive("test", 0, 0, Discovery011.Family.CONGRUENCE, new Random(11), false);
        var goal = draft.target().statement();
        var result = Grounded011.prove(goal, List.of(), 768, 1000, 1);
        assertNotNull(result.certificate());
        assertFalse(result.fragments().isEmpty());
        var censored = Grounded011.prove(goal, List.of(), 0, 1000, 1);
        assertTrue(censored.exhausted());
        assertNull(censored.certificate());
        assertTrue(censored.fragments().isEmpty());
    }

    @Test void generalityMatchingRequiresAConsistentScopedAssignment() {
        var variable = new Typed.Variable(0);
        var universalIdentity = new All(U, atom(variable, variable));
        assertTrue(Grounded011.specializes(universalIdentity, atom(succ(zero()), succ(zero()))));
        assertFalse(Grounded011.specializes(universalIdentity, atom(succ(zero()), zero())));
        assertFalse(Grounded011.specializes(universalIdentity, atom(variable, variable)));
    }

    @Test void unresolvedConjunctionRetainsOnlyTheClosedScopedChild() {
        var a = new Both(atom(zero(), zero()), atom(zero(), succ(zero())));
        var result = Grounded011.prove(a, List.of(), 40, 1000, 0);
        assertNull(result.certificate());
        assertEquals(1, result.fragments().size());
        assertEquals(a.left(), result.fragments().getFirst().focus().goal());
    }
}
