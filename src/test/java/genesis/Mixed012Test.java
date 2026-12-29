package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class Mixed012Test {
    @Test void typedProgramReconstructsTheExactScopedGoal() {
        var world = Mixed012.world(11);
        for (int draw = 0; draw < 12; draw++) {
            var task = Mixed012.derive(world, new Random(draw + 120), draw);
            assertNotNull(Mixed012.compile(world.declarations(), task.goal(), task.program()));
            var context = Words012.context("mixed", world.offsets(), task.goal());
            assertEquals(task.goal(), Words012.parse(context.subList(context.indexOf("CTX") + 1, context.size() - 1)));
        }
    }

    @Test void noProofWithAnUnknownHypothesisOrUnmaterializedWitness() {
        var world = Mixed012.world(0);
        var task = Mixed012.derive(world, new Random(11), 0);
        var wrong = new ArrayList<>(task.program());
        int end = wrong.size() - 1;
        assertEquals("M_WITNESS", wrong.get(end));
        assertNull(Mixed012.compile(world.declarations(), task.goal(), wrong.subList(0, end)));
        assertTrue(Mixed012.inspect(world.declarations(), task.goal(), List.of("M_H3")).invalid());
        assertNull(Words012.parse(List.of("EQ", "V0")));
    }
}
