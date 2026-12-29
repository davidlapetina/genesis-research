package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class TypedStudyTest {
    @TempDir Path temp;

    @Test
    void parameterizedProofHasNoGeneratedConstructorOrAxiomAndCannotUseAnArbitraryPremise() throws Exception {
        var verifier = new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean/StructuralAuditV2.lean")),
            Files.readString(Path.of("lean/Foundation.lean")), Config.defaults(0));
        var schema = new Concept.Proposal(1, new Parametric.Schema(2, List.of(17, 18)), List.of());
        var result = new Corpus(verifier).submit(schema, temp.resolve("schema"), 5000);
        assertEquals(LeanVerifier.Status.VERIFIED, result.decision().status());
        assertTrue(result.decision().axioms().isEmpty());
        assertTrue(result.decision().dependencies().contains("congrArg"));
        assertTrue(result.decision().dependencies().stream().noneMatch(n -> n.startsWith("Genesis.")));
        assertThrows(IllegalArgumentException.class, () -> new Parametric.Schema(1, List.of(17, 18)));
        assertThrows(IllegalArgumentException.class, () -> new Parametric.Schema(2, List.of(17, 17)));
        var falsePremise = Concept.lean(schema).replace("(p : ∀ x : A, h (f x) = g (h x))", "(p : ∀ x : A, h x = h x)");
        var bad = verifier.verify(temp.resolve("bad"), List.of(), List.of(), "Genesis.c1", "theorem", falsePremise, 5000);
        assertNotEquals(LeanVerifier.Status.VERIFIED, bad.decision().status());
    }

    @Test
    void replayChecksTheMaskAndLeavesUnknownAlternativesUnlabelled() throws Exception {
        var plan = (ObjectNode) JsonFiles.JSON.readTree(Path.of("profiles/v053-study.json").toFile());
        plan.put("stages", 1);
        var budget = (ObjectNode) plan.required("budgets");
        budget.put("executionPerState", 1);
        budget.put("objects", 0);
        budget.put("continuation", 0);
        Path profile = temp.resolve("plan.json");
        JsonFiles.write(profile, plan);
        assertThrows(java.io.IOException.class, () -> TypedStudy.run(temp.resolve("held-out"), profile, 54, "G"));
        Path source = temp.resolve("collected");
        var study = TypedStudy.run(source, profile, 12, "G");
        assertEquals(9, study.states().size());
        assertTrue(study.states().stream().anyMatch(s -> s.offers().isEmpty()));
        assertEquals(2, study.states().getFirst().offers().size());
        assertEquals(1, study.states().getFirst().attempts().size());
        Path validated = temp.resolve("validated");
        assertEquals(true, TypedStudyEvidence.validate(source, profile, validated).get("verified"));
        var data = JsonFiles.JSON.readTree(validated.resolve("encoded.json").toFile());
        assertFalse(data.required("productionTrainingEligible").asBoolean());
        var unsampled = data.required("rows").get(1);
        assertEquals("UNEXPLORED", unsampled.required("observationStatus").asText());
        assertTrue(unsampled.required("outcome").isNull());

        Path stateFile = source.resolve("state-000.json");
        var changed = JsonFiles.JSON.readTree(stateFile.toFile());
        ((ObjectNode) changed.required("offers").get(1)).put("admissible", false);
        JsonFiles.write(stateFile, changed);
        var error = assertThrows(java.io.IOException.class,
            () -> TypedStudyEvidence.validate(source, profile, temp.resolve("tampered")));
        assertTrue(error.getMessage().contains("State publication disagrees"));
    }
}
