package genesis;

import java.util.List;

import org.junit.jupiter.api.Test;

import static genesis.ProofProgram09.Token;
import static org.junit.jupiter.api.Assertions.*;

final class Distillation093Test {
    @Test void categoryCRequiresObservedOrdinaryStateExhaustionAndExtendedWork() {
        var minimum = result("RESOURCE_CENSORED", 384);
        var ordinary = result("RESOURCE_CENSORED", 768);
        var extended = result("VERIFIED", 1100);
        assertEquals("C", Distillation093.classify(List.of(minimum, ordinary, extended, extended)));
        assertEquals("BUDGET_AMBIGUOUS", Distillation093.classify(List.of(minimum,
            result("RESOURCE_CENSORED", 600), extended, extended)));
        assertEquals("NONMONOTONE", Distillation093.classify(List.of(minimum, ordinary,
            extended, result("RESOURCE_CENSORED", 3200))));
    }

    @Test void conditionalProbabilitiesNormalizeOverTheActualLegalTokens() {
        float[] logits = new float[Token.values().length];
        logits[Token.REFL.ordinal()] = 950;
        logits[Token.CONGR.ordinal()] = 949;
        var probabilities = Distillation093.probabilities(List.of(Token.REFL, Token.CONGR), logits);
        assertEquals(2, probabilities.size());
        assertEquals(1.0, probabilities.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-12);
        assertTrue(probabilities.get(Token.REFL) > probabilities.get(Token.CONGR));
    }

    private static ProofSearch091.Result result(String status, int states) {
        return new ProofSearch091.Result(status, 1, new ProofSearch091.Counter(states, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0), List.of(), List.of());
    }
}
