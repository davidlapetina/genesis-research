package genesis;

import org.junit.jupiter.api.Test;

import static genesis.Deduction016.*;
import static org.junit.jupiter.api.Assertions.*;

final class Deduction016Test {
    private static Term v(String name) { return Term.variable(name); }

    @Test void refusesIllTypedPremiseAndMismatchedWitness() {
        var p = Node.given(new Atom("p", v("x")), "hp");
        var q = Node.given(new Atom("q", v("y").under("f")), "hq");
        assertNull(Node.from(Rule.INTRO, "f", p, q));
        assertNull(Node.from(Rule.TRANS, "", p, q));
        var correct = Node.given(new Atom("q", v("x").under("f")), "hq");
        assertEquals(new Witness("p", "q", "f"), Node.from(Rule.INTRO, "f", p, correct).conclusion());
    }

    @Test void distinctSymbolKindsAndRepeatedVariablesStayScoped() {
        var match = new Bindings();
        assertTrue(match.matches(new Witness("p", "q", "f"), new Witness("second", "first", "map")));
        assertTrue(match.matches(new Atom("q", v("x").under("f")), new Atom("first", v("t").under("map"))));
        assertFalse(new Bindings(match).matches(new Equality(v("x"), v("x")), new Equality(v("t"), v("different"))));
        assertFalse(new Bindings(match).matches(new Atom("p", v("x")), new Atom("first", v("t"))));
    }

    @Test void alphaNormalizationMergesSharedTypedPremises() {
        var h0 = Node.given(new Equality(v("a"), v("b")), "old");
        var h1 = Node.given(new Equality(v("b"), v("c")), "another");
        var chain = Node.from(Rule.TRANS, "", h0, h1);
        var mapper = Node.from(Rule.CONGR, "localFunction", chain);
        var normalized = new Normalizer();
        var recipe = normalized.node(mapper);
        assertEquals(2, normalized.premises().size());
        assertEquals(2, recipe.primitive());
        assertEquals("(congrArg f0 (Eq.trans h0 h1))", recipe.lean("α"));
    }
}
