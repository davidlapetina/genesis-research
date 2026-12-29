package genesis.learning;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class Transformer012Test {
    @Test void perStepPolicyMaskEnforcesTheChosenActionAndUpdatesOptimizer() throws Exception {
        try (var model = new Transformer012(12, 16, 1, 130907)) {
            var row = new Transformer012.Example(new int[]{1, 3, 5, 6, 8}, 3, "fold", "policy", 1, "mask");
            try (var prediction = model.prediction()) {
                assertArrayEquals(model.next(new int[]{1, 3, 5}), prediction.next(new int[]{1, 3, 5}), 1e-6f);
            }
            var valid = new Transformer012.MaskedEpisode(row, List.of(new int[]{5, 6}, new int[]{8}), 1f);
            assertTrue(Float.isFinite(model.maskedPolicyGradient(List.of(valid), .55)));
            assertEquals(1, model.updates());
            var invalid = new Transformer012.MaskedEpisode(row, List.of(new int[]{5}, new int[]{8}), 1f);
            assertThrows(IllegalArgumentException.class, () -> model.maskedPolicyGradient(List.of(invalid), .55));
            assertEquals(1, model.updates());
        }
    }

    @Test void tinyModelFitsAndResumesWithIdenticalPredictions(@TempDir Path temp) throws Exception {
        try (var first = new Transformer012(12, 16, 1, 120679);
             var restored = new Transformer012(12, 16, 1, 2)) {
            var row = new Transformer012.Example(new int[]{1, 3, 5, 6, 8}, 3, "fold", "test", 0, "test");
            assertTrue(Float.isFinite(first.train(List.of(row))));
            var checkpoint = temp.resolve("state.weights");
            first.save(checkpoint);
            restored.load(checkpoint);
            assertEquals(1, restored.updates());
            assertArrayEquals(first.next(new int[]{1, 3, 5}), restored.next(new int[]{1, 3, 5}), 1e-6f);
            var outcome = new Transformer012.Episode(row, new int[]{6, 7, 8}, 1f);
            assertTrue(Float.isFinite(restored.policyGradient(List.of(outcome), .75)));
            assertEquals(2, restored.updates());
        }
    }
}
