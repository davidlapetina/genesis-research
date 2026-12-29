package genesis;

import java.util.List;
import org.junit.jupiter.api.Test;

import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

class BehaviorOperationTest {
    @Test
    void fingerprintsRespectTypedPanelsAndScopeArgumentSensitivity() {
        var first = new Operation(List.of(U, U), U, List.of(), List.of(), new Variable(0));
        var second = new Operation(List.of(U, U), U, List.of(), List.of(), new Variable(1));
        var one = new Concept.Proposal(110, first, List.of());
        var two = new Concept.Proposal(111, second, List.of());
        var context = new Context(List.of(one, two));
        var z = new Constructor(U, 0, List.of());
        var s = new Constructor(U, 1, List.of(z));
        var panel = new ObservationFrontier.Panel(List.of(List.of(z, z), List.of(z, s), List.of(s, z)), List.of(List.of(s, s)));
        var a = BehaviorOperation.measure(context, 110, first, panel, 1000);
        var b = BehaviorOperation.measure(context, 111, second, panel, 1000);
        assertEquals(List.of(1, 0), a.descriptor().argumentChanges().stream().map(n -> Math.min(1, n)).toList());
        assertEquals(List.of(0, 1), b.descriptor().argumentChanges().stream().map(n -> Math.min(1, n)).toList());
        assertEquals(2, BehaviorOperation.novelty(b, List.of(a)));
        assertEquals(0, BehaviorOperation.novelty(a, List.of(a)));
        var partial = BehaviorOperation.measure(context, 110, first, panel, 1);
        assertEquals(4, partial.descriptor().unknown());
        assertEquals(-1, BehaviorOperation.novelty(partial, List.of(a)));
    }

    @Test
    void crossClassMenuSpendsEarlySlotsOnDistinctClasses() {
        var statement = new Statement(List.of(U), new Equality(new Variable(0), new Variable(0)), List.of(), 0);
        var stress = new BehaviorStudy.Stress(List.of(), List.of(), "AGREES", 0);
        var a = new BehaviorStudy.Surface(0, "x", new ObservationFrontier.Candidate(statement, "a", "", List.of("f"), "PLAUSIBLE", 3, 1, List.of()), stress);
        var b = new BehaviorStudy.Surface(0, "x", new ObservationFrontier.Candidate(statement, "b", "", List.of("f"), "PLAUSIBLE", 4, 1, List.of()), stress);
        var c = new BehaviorStudy.Surface(1, "y", new ObservationFrontier.Candidate(statement, "c", "", List.of("g"), "PLAUSIBLE", 5, 2, List.of()), stress);
        assertEquals(List.of(a, c), BehaviorStudy.balanced(List.of(a, b, c), 2));
    }
}
