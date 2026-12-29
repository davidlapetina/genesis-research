package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.ReadinessTracks.*;
import static org.junit.jupiter.api.Assertions.*;

class ReadinessPilotTest {
    @TempDir Path temp;
    private static final Path PLAN = Path.of("profiles/v054-readiness.json");

    @Test
    void exhaustiveAndRandomizedCoverageHaveExactRecordedProbabilities() {
        var policy = new ReadinessPilot.Coverage(3, 2, 20544L, 2);
        var small = ReadinessPilot.sample(List.of(true, false, true), policy, 9, 0);
        assertEquals(List.of(new ReadinessPilot.Probability(2, 2, true), new ReadinessPilot.Probability(0, 1, false),
            new ReadinessPilot.Probability(2, 2, true)), small);
        var set = List.of(true, true, true, true, true, false);
        var covered = new java.util.HashSet<Integer>();
        for (long seed = 0; seed < 80; seed++) {
            var sampled = ReadinessPilot.sample(set, policy, 9, seed);
            assertEquals(sampled, ReadinessPilot.sample(set, policy, 9, seed));
            assertEquals(2, sampled.stream().filter(ReadinessPilot.Probability::sampled).count());
            for (int i = 0; i < 5; i++) {
                assertEquals(2, sampled.get(i).numerator());
                assertEquals(5, sampled.get(i).denominator());
                if (sampled.get(i).sampled()) covered.add(i);
            }
        }
        assertEquals(Set.of(0, 1, 2, 3, 4), covered);
        assertEquals(0, ReadinessPilot.sample(set, policy, 0, 0).stream().filter(ReadinessPilot.Probability::sampled).count());
        assertNull(ReadinessLabels.labels("property", null).get("actionSelection"));
    }

    @Test
    void researchTracksSeparateGenericSchemaFromTargetAndGenerationExposure() {
        var roles = Map.of(1, "train", 2, "evaluation");
        var common = new Pair(1, 2, Set.of(Edge.COMMON_FOUNDATION, Edge.GENERIC_PROOF_SCHEMA, Edge.GENERATION_MECHANISM));
        assertFalse(adjudicate(Track.A, List.of(common), roles, true, true, true).runnableResearchEvaluation());
        var transfer = adjudicate(Track.B, List.of(common), roles, true, true, true);
        assertTrue(transfer.runnableResearchEvaluation());
        assertFalse(transfer.productionPromotionAuthority());
        assertFalse(adjudicate(Track.C, List.of(common), roles, true, true, true).runnableResearchEvaluation());
        for (Edge leak : List.of(Edge.EXACT_ARTIFACT, Edge.CANONICAL_TARGET, Edge.CERTIFIED_EQUIVALENCE, Edge.GENERATED_LINEAGE,
            Edge.EXPOSED_OUTCOME, Edge.EXPOSURE_ANCESTRY)) {
            for (Track track : List.of(Track.B, Track.C)) {
                assertFalse(adjudicate(track, List.of(new Pair(1, 2, Set.of(leak))), roles, true, true, true)
                    .runnableResearchEvaluation());
            }
        }
        assertFalse(adjudicate(Track.B, List.of(), roles, false, true, true).runnableResearchEvaluation());
    }

    @Test
    void reservationsRejectChangedMetadataAndAllHeldOutOutcomeRuns() throws Exception {
        JsonFiles.write(temp.resolve("reservations.json"), ReadinessPilot.reservations(PLAN));
        verifyReservation(temp, PLAN);
        assertThrows(java.io.IOException.class, () -> ReadinessPilot.run(temp.resolve("locked"), PLAN, 114, "I", "coverage"));
        assertFalse(Files.exists(temp.resolve("locked")));
        JsonFiles.write(temp.resolve("reservations.json"), Map.of("format", "genesis-family-reservation-1"));
        assertThrows(java.io.IOException.class, () -> verifyReservation(temp, PLAN));
    }

    @Test
    void prospectiveMechanismsGenerateWellTypedDifferentConstructorAndOperationShapes() {
        var recipes = List.of(ReadinessPilot.Recipe.FINITE, ReadinessPilot.Recipe.BRANCH, ReadinessPilot.Recipe.PAYLOAD,
            ReadinessPilot.Recipe.BINARY, ReadinessPilot.Recipe.CONDITIONAL, ReadinessPilot.Recipe.CROSS_PAIR);
        var signatures = new java.util.HashSet<List<List<Integer>>>();
        for (var recipe : recipes) {
            var data = new Typed.Data(ReadinessPilot.signature(recipe, 17, 0, false, 0));
            signatures.add(data.constructors());
            var prefix = new java.util.ArrayList<Concept.Proposal>();
            prefix.add(new Concept.Proposal(1, data, List.of()));
            var nextType = new Typed.Data(ReadinessPilot.signature(recipe, 17, 1, false, 1));
            new Typed.Context(prefix).validate(nextType);
            prefix.add(new Concept.Proposal(2, nextType, List.of()));
            var unary = ReadinessGrammar.operations(new Typed.Context(prefix), 2, 1, recipe, false).getFirst();
            prefix.add(new Concept.Proposal(3, unary, List.of()));
            var ctx = new Typed.Context(prefix);
            var alternatives = ReadinessGrammar.operations(ctx, 2, 1, recipe, true);
            alternatives.forEach(ctx::validate);
            if (recipe == ReadinessPilot.Recipe.BINARY || recipe == ReadinessPilot.Recipe.CROSS_PAIR) {
                var operation = (Typed.Operation) alternatives.getFirst();
                assertEquals(2, operation.inputs().size());
                assertFalse(operation.branches().isEmpty());
            }
        }
        assertEquals(signatures.size(), recipes.size());
    }
}
