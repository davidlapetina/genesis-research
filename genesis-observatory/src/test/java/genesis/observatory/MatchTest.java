package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class MatchTest {
    private static JsonNode equation(String first, String second, String third, String fourth, int symbol) throws Exception {
        return Main.JSON.readTree("""
            {"left":{"node":"call","id":%d,"left":{"node":"variable","variable":"%s"},
              "right":{"node":"variable","variable":"%s"}},
             "right":{"node":"call","id":%d,"left":{"node":"variable","variable":"%s"},
              "right":{"node":"variable","variable":"%s"}}}
            """.formatted(symbol, first, second, symbol, third, fourth));
    }

    @Test void matchingPreservesSharedVariables() throws Exception {
        var original = equation("X", "Y", "Y", "X", 9);
        var renamed = equation("I", "J", "J", "I", 17);
        var changed = equation("I", "J", "J", "J", 17);
        assertTrue(External.matches(original, renamed));
        assertFalse(External.matches(original, changed));
        assertTrue(Notation.commuted(original.get("left"), original.get("right")));
        assertFalse(Notation.commuted(changed.get("left"), changed.get("right")));
    }
}
