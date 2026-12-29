package genesis;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

final class GenerativeGrammarTest {
    @Test
    void recognizesSymmetryWrappedCertifiedReuse() {
        var lemma = new Use(800, List.of(new Variable(0)), List.of());
        var variable = new Variable(0);
        assertTrue(GenerativeStudy.symmetricUse(new Symmetry(lemma)));
        assertTrue(GenerativeStudy.symmetricUse(new Symmetry(new Symmetry(lemma))));
        assertFalse(GenerativeStudy.symmetricUse(lemma));
        assertFalse(GenerativeStudy.symmetricUse(new Symmetry(new Convert(new Equality(variable, variable)))));
    }

    private static Context context() {
        var prefix = new ArrayList<Concept.Proposal>();
        prefix.add(new Concept.Proposal(100, ObservationLineage.carrier(List.of("", "", "SS", "U"), U), List.of()));
        prefix.add(new Concept.Proposal(101, ObservationLineage.carrier(List.of("", "", "PS", "S"), 100), List.of()));
        for (int i = 0; i < 6; i++) {
            prefix.add(new Concept.Proposal(110 + i, ObservationLineage.base(new Context(prefix), i, 6510), List.of()));
        }
        return new Context(prefix);
    }

    private static ObservationPlan.Generation limits() throws Exception {
        return JsonFiles.JSON.readValue(Path.of("profiles/v063-observation.json").toFile(), ObservationPlan.class).generation();
    }

    @Test
    void everySampleClosesUnderTypedBoundsAndReplays() throws Exception {
        var context = context();
        var limits = limits();
        var random = new Random(651);
        for (int i = 0; i < 256; i++) {
            var grammar = new GenerativeGrammar(context, limits);
            assertThrows(IllegalArgumentException.class, () -> grammar.advance(63));
            while (!grammar.complete()) {
                var legal = grammar.input().legal();
                grammar.advance(legal[random.nextInt(legal.length)]);
            }
            var st = grammar.statement();
            assertTrue(st.sorts().size() == 1 || st.sorts().size() == 2);
            assertEquals(context.type(st.goal().left(), st.sorts()), context.type(st.goal().right(), st.sorts()));
            assertTrue(nodes(st.goal().left()) <= limits.nodes() && nodes(st.goal().right()) <= limits.nodes());
            var reproduction = new GenerativeGrammar(context, limits);
            grammar.trace().forEach(reproduction::advance);
            assertEquals(st, reproduction.statement());
            var replay = new GenerativeGrammar(context, limits);
            assertFalse(replay.demonstration(st, 1).isEmpty());
            assertEquals(grammar.trace(), replay.trace());
        }
    }

    @Test
    void mutationPreservesScopeAndDoesNotCertifyItsProposals() {
        var context = context();
        var variable = new Variable(0);
        var apply = new Apply(110, List.of(variable));
        var st = new Statement(List.of(100), new Equality(apply, apply), List.of(), 0);
        context.claims.put(800, new Claim(st, new Convert(st.goal())));
        var random = new Random(651);
        int changed = 0;
        for (int i = 0; i < 64; i++) {
            var proposal = ConjectureMutation.propose(context, random);
            assertEquals(800, proposal.parent());
            if (proposal.statement() == null) continue;
            changed++;
            assertEquals(st.sorts(), proposal.statement().sorts());
            assertNotEquals(st, proposal.statement());
            context.validate(new Claim(proposal.statement(), null));
        }
        assertTrue(changed > 30);
        assertEquals(1, context.claims.size());
    }
}
