package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static org.junit.jupiter.api.Assertions.*;

final class Curriculum092Test {
    @Test void newFrontierRecipesCompileWithoutAddingInferenceRules() {
        var world = ProofFirst09.world(92101);
        var library = new ArrayList<>(world.definitions());
        var proof = inspect(new Context(library), world.lemma().goal(), world.lemma().program()).proof();
        assertNotNull(proof);
        library.add(new Concept.Proposal(901002, new Theorem(world.lemma().goal(), proof), List.of()));
        var context = new Context(library);
        var random = new Random(93223);
        for (var family : Curriculum092.Family.values()) {
            for (int i = 0; i < 10; i++) {
                var candidate = Curriculum092.generate(random, world, family).derivation();
                var result = inspect(context, candidate.goal(), candidate.program(), false, true);
                assertNotNull(result.proof(), candidate::toString);
                assertFalse(result.scopedProofs().isEmpty());
            }
        }
        var open = Curriculum092.unplanted(random, context, 1);
        assertInstanceOf(All.class, open);
        assertNotEquals(world.lemma().goal(), open);
    }

    @Test void hindsightScreenDetectsAnUnusedClosedVariable() {
        var equation = atom(new Typed.Variable(0), zero());
        var useful = new Implies(equation, atom(succ(new Typed.Variable(0)), succ(zero())));
        assertEquals(1, Hindsight092.vacuousBinders(Constructive.close(List.of(Typed.U, Typed.U), useful)));
        assertEquals(0, Hindsight092.vacuousBinders(Constructive.close(List.of(Typed.U), useful)));
    }
}
