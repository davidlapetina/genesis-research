package genesis;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class Interactive013Test {
    @Test void typedDecoderRejectsUnavailableHypothesisAndAcceptsOnlyAClosedProof() {
        var world = Mixed012.world(0);
        var basis = Factory013.basis("mixed", 0);
        var task = Mixed012.derive(world, new Random(11), 0);
        var prompt = Words012.context("mixed", world.offsets(), task.goal());
        var vocabulary = Words012.vocabulary();
        var absent = vocabulary.indexOf("M_H3");
        var expected = new java.util.ArrayList<>(task.program());
        expected.add("EOS");
        java.util.function.Function<int[], float[]> scorer = tokens -> {
            var logits = new float[vocabulary.size()];
            Arrays.fill(logits, -10);
            logits[vocabulary.indexOf(expected.get(tokens.length - prompt.size()))] = 10;
            if (tokens.length == prompt.size()) logits[absent] = 20;
            return logits;
        };
        var lexical = Interactive013.prove(basis, task.goal(), prompt, Interactive013.Mode.LEXICAL, scorer, 1, 2000);
        var typed = Interactive013.prove(basis, task.goal(), prompt, Interactive013.Mode.TYPED, scorer, 1, 2000);
        assertEquals("INVALID", lexical.status());
        assertNull(lexical.proof());
        assertEquals("CANDIDATE", typed.status());
        assertNotNull(typed.proof());
        assertFalse(typed.moves().getFirst().mask().contains(absent));
        assertEquals(List.of(vocabulary.indexOf("EOS")), typed.moves().getLast().mask());
        assertTrue(typed.finalState().pending().isEmpty());
    }

    @Test void twoDifferentAssociationsCompileForTheSameGoal() {
        var world = Factory013.basis("mixed", 1);
        var draft = Factory013.draw(world, null, new Random(13013), 4, 0, true);
        assertNotNull(draft);
        assertNotNull(draft.alternative());
        assertNotEquals(draft.proof(), draft.alternative());
        var symbolic = Symbolic013.compare(world, draft.candidate().goal(), 256, 2000, true);
        assertTrue(symbolic.work() > 0);
        assertTrue(symbolic.work() <= 256);
    }
}
