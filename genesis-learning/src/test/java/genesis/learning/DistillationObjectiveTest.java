package genesis.learning;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class DistillationObjectiveTest {
    @Test void maskedLocalPairAddsPositiveLossWithoutExtraParameters() {
        var row = new ProofModel09.Example(new int[]{1, 3}, new int[]{0, 1, 2}, 0);
        var sample = List.of(row);
        try (var plain = new ProofModel09(512, 27, 21, 0);
             var paired = new ProofModel09(512, 27, 21, 0)) {
            double baseline = plain.loss(sample, true);
            double withNegative = paired.contrastiveBatch(sample, new int[]{1}, 0.2);
            assertTrue(withNegative > baseline);
            assertThrows(IllegalArgumentException.class, () -> paired.contrastiveBatch(sample, new int[]{3}, 0.2));
        }
    }
}
