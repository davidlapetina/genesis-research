package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

final class LemmaFeasibilityTest {
    @Test
    void scopedConstructorObligationsPreserveInductionHypotheses() {
        var c = new Context(List.of());
        var x = new Variable(0);
        var target = new Statement(List.of(U), new Equality(new Constructor(U, 1, List.of(x)), x), List.of(), 0);
        var induction = ScopedCases.at(c, target, 0, 1, true);
        var events = List.of(
            new TypedProofSearch.TraceEvent("constructor-open", 0, 1, induction.statement(), null, null, 0),
            new TypedProofSearch.TraceEvent("normal-forms", -1, null, null, null, induction.statement().goal(), 6),
            new TypedProofSearch.TraceEvent("constructor-unresolved", 0, 1, induction.statement(), null, null, 6));
        var result = new TypedProofSearch.Result(null, "typed-unproved", 6, List.of(), 0);
        var obstacle = ProofObstacle.from(c, target, result, events, 20);
        assertEquals(14, obstacle.remaining());
        assertEquals("POTENTIALLY_RECOVERABLE", obstacle.status());
        assertEquals(induction.inductionHypotheses(), obstacle.frames().getFirst().inductionHypotheses());
        assertEquals(induction.statement().premises(), obstacle.frames().getFirst().goal().premises());
    }

    @Test
    void compactionAndInstanceCheckPreserveBindingAndOrientation() {
        var c = new Context(List.of());
        var v = new Variable(2);
        var zero = new Constructor(U, 0, List.of());
        var general = ObstacleLemma.compact(new Equality(new Constructor(U, 1, List.of(v)), v), List.of(U, U, U));
        assertEquals(List.of(U), general.sorts());
        var instance = new Statement(List.of(), new Equality(zero, new Constructor(U, 1, List.of(zero))), List.of(), 0);
        assertTrue(ObstacleLemma.instance(general, instance, c));
        assertFalse(ObstacleLemma.instance(instance, general, c));
    }

    @Test
    void withholdingRemovesTransitiveDependentsAndKeepsIndependentKnowledge() {
        var eq = new Equality(new Variable(0), new Variable(0));
        var statement = new Statement(List.of(U), eq, List.of(), 0);
        var declarations = new ArrayList<TypedStudy.Admission>();
        declarations.add(admission(11, statement, List.of()));
        declarations.add(admission(12, statement, List.of("Genesis.c11")));
        declarations.add(admission(13, statement, List.of("Genesis.c12")));
        declarations.add(admission(14, statement, List.of()));
        assertEquals(Set.of("Genesis.c11","Genesis.c12","Genesis.c13"), LemmaFeasibility.reverseClosure(declarations, "Genesis.c11"));
    }

    private static TypedStudy.Admission admission(int id, Statement statement, List<String> depends) {
        var claim = new Concept.Proposal(id, new Claim(statement, new Convert(statement.goal())), List.of());
        return new TypedStudy.Admission(claim, new LeanVerifier.Decision(LeanVerifier.Status.VERIFIED, "", depends, List.of(), List.of()));
    }
}
