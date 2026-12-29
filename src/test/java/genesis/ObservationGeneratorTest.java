package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

class ObservationGeneratorTest {
    @TempDir Path temp;

    @Test
    void constructionAndEnumerationAreTypedInternedAndMetered() {
        var type = new Concept.Proposal(100, new Data(List.of(List.of(), List.of(), List.of(SELF, SELF))), List.of());
        var fold = new Concept.Proposal(110, StructuralGrammar.fold(new Context(List.of(type)), 100, 100, 1), List.of());
        var context = new Context(List.of(type, fold));
        var limits = new ObservationalTerms.Limits(7, 4, 3, 300, 18);
        var result = ObservationalTerms.enumerate(context, List.of(100, 100), limits,
            new ObservationalTerms.Budget(9000, () -> false), true);
        var unique = new HashSet<Term>();
        assertTrue(result.terms().stream().anyMatch(t -> t.calls() >= 2 && t.variables() == 3));
        for (var entry : result.terms()) {
            assertTrue(unique.add(entry.term()));
            assertEquals(entry.sort(), context.type(entry.term(), List.of(100, 100)));
            assertTrue(entry.size() <= 7 && entry.depth() <= 4 && entry.calls() <= 3);
        }
        assertTrue(result.work() <= 9000 && unique.size() <= 300);
    }

    @Test
    void interpreterMatchesTheLeanRecursorWhenBranchesCaptureOriginalArguments() throws Exception {
        var operation = new Operation(List.of(U), U, List.of(List.of(), List.of(U)),
            List.of(new Variable(0), new Variable(2)), null);
        var definition = new Concept.Proposal(110, operation, List.of());
        var context = new Context(List.of(definition));
        var zero = new Constructor(U, 0, List.of());
        var successor = new Constructor(U, 1, List.of(zero));
        var term = new Apply(110, List.of(successor));
        var evaluator = new ObservationalEvaluator(context, 20, 32, 16, new ObservationalTerms.Budget(100, () -> false));
        assertEquals(successor, evaluator.evaluate(term, List.of()).term());
        var censored = new ObservationalEvaluator(context, 20, 32, 16, new ObservationalTerms.Budget(1, () -> false));
        assertNull(censored.evaluate(term, List.of()));
        var verifier = new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean/StructuralAuditV2.lean")),
            Files.readString(Path.of("lean/Foundation.lean")), Config.defaults(0));
        var prefix = List.of(new LeanVerifier.Declaration("Genesis.c110", "definition", Concept.lean(definition), null));
        var equation = new Equality(term, successor);
        var proofs = new ArrayList<LeanVerifier.Declaration>();
        var result = InductionStudy.candidate(new Statement(List.of(), equation, List.of(), 0), new Convert(equation), proofs);
        assertEquals(LeanVerifier.Status.VERIFIED, verifier.checkExercises(temp.resolve("recursor"), prefix, proofs, 8000)
            .roots().get(result.root()).status());
    }

    @Test
    void sampledValuesCannotStarveExpressionEnumerationAndPanelsAreDisjoint() throws Exception {
        var profile = JsonFiles.JSON.readValue(Path.of("profiles/v063-observation.json").toFile(), ObservationPlan.class);
        var family = profile.families().getFirst();
        var entries = new ArrayList<Concept.Proposal>();
        entries.add(new Concept.Proposal(100, ObservationLineage.carrier(family.lower(), U), List.of()));
        entries.add(new Concept.Proposal(101, ObservationLineage.carrier(family.upper(), 100), List.of()));
        for (int i = 0; i < ObservationLineage.BASE_OPERATIONS; i++) {
            entries.add(new Concept.Proposal(110 + i, ObservationLineage.base(new Context(entries), i, family.seed()), List.of()));
        }
        var context = new Context(entries);
        var frontier = ObservationFrontier.generate("B", context, List.of(100), family.seed(), profile.generation());
        assertTrue(frontier.terms() > 100 && frontier.classes() > 1);
        assertTrue(frontier.candidates().stream().anyMatch(c -> c.status().equals("PLAUSIBLE")));
        assertTrue(java.util.Collections.disjoint(frontier.inputs().discovery(), frontier.inputs().challenge()));
        assertTrue(frontier.generationWork() <= profile.generation().generationWork());
        assertTrue(frontier.evaluationWork() <= profile.generation().evaluationWork());
    }
}
