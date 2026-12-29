package genesis;

import java.util.List;
import org.junit.jupiter.api.Test;
import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

class ResearchFrontierTest {
    @Test
    void targetIdentityNormalizesDeclarationAndBinderNamesButRetainsOperationBodies() {
        var a = world(10, 11, 1);
        var b = world(20, 21, 1);
        var different = world(20, 21, 0);
        var x = new Variable(0);
        var y = new Variable(1);
        var first = new Statement(List.of(10, 10), new Equality(Parametric.call(11, x), y), List.of(new Equality(x, y)), 0);
        var second = new Statement(List.of(20, 20), new Equality(x, Parametric.call(21, y)), List.of(new Equality(y, x)), 0);
        var key = new ResearchIdentity(a).target(first);
        assertEquals(key, new ResearchIdentity(b).target(second));
        assertNotEquals(key, new ResearchIdentity(different).target(second));
    }

    @Test
    void randomizedObservationsKeepEveryLegalSlotAtPositiveKnownProbability() {
        var mask = List.of(true, true, true, false, true, true, true);
        var sample = ResearchFrontier.sample(mask, 5, 4, 6204821, 21);
        assertEquals(4, sample.stream().filter(ResearchFrontier.Chance::observed).count());
        assertEquals(new ResearchFrontier.Chance(0, 1, false), sample.get(3));
        for (int i = 0; i < mask.size(); i++) {
            if (mask.get(i)) {
                assertEquals(4, sample.get(i).numerator());
                assertEquals(6, sample.get(i).denominator());
            }
        }
        assertEquals(sample, ResearchFrontier.sample(mask, 5, 4, 6204821, 21));
        assertTrue(ResearchFrontier.sample(List.of(true, true), 5, 4, 6204821, 21).stream()
            .allMatch(p -> p.observed() && p.denominator() == p.numerator()));
    }

    private static Context world(int sort, int id, int shift) {
        var type = new Concept.Proposal(sort, new Data(List.of(List.of(), List.of(), List.of(SELF))), List.of());
        var body = StructuralGrammar.fold(new Context(List.of(type)), sort, sort, shift);
        return new Context(List.of(type, new Concept.Proposal(id, body, List.of())));
    }
}
