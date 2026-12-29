package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

class CurriculumTest {
    @TempDir Path temp;

    @Test
    void generatedCertificatesAndAlternativesSubmitToLeanWithoutDisclosingReference() throws Exception {
        var world = CurriculumGeneration.world(21);
        var exercise = CurriculumGeneration.exercise(550271, 21, 2, world, false);
        var environment = new CurriculumWorld(world.context());
        var result = CurriculumGeneration.reference(exercise, environment);
        assertTrue(result.size() > 2);
        var math = new ArrayList<LeanVerifier.Declaration>();
        int[] number = {7_500_000};
        String witness = Curriculum.add(math, number, exercise.task(), result);
        var shared = new ProofEnvironment(world.context(), exercise.task().statement(), exercise.task().budget());
        var replay = shared.breadthFirst(20_000);
        assertNotNull(replay.proof());
        var alternative = new Concept.Proposal(number[0], new Claim(exercise.task().statement(), replay.proof()), List.of());
        String alternativeRoot = "Genesis." + alternative.name();
        math.add(new LeanVerifier.Declaration(alternativeRoot, "theorem", Concept.lean(alternative), null));
        var graph = CurriculumGraph.make(exercise.task(), world.context(), environment.initial(exercise.task()),
            environment.offer(exercise.task(), environment.initial(exercise.task())));
        var featureJson = JsonFiles.JSON.writeValueAsString(graph);
        assertFalse(featureJson.contains("reference"));
        assertFalse(featureJson.contains("proof"));
        var verifier = new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean/StructuralAuditV2.lean")),
            Files.readString(Path.of("lean/Foundation.lean")), Config.defaults(0));
        var declarations = world.declarations().stream().map(c -> new LeanVerifier.Declaration("Genesis." + c.name(), c.kind(),
            Concept.lean(c), null)).toList();
        var checked = verifier.checkExercises(temp.resolve("safe"), declarations, math, 5000);
        assertEquals(LeanVerifier.Status.VERIFIED, checked.roots().get(witness).status());
        assertEquals(LeanVerifier.Status.VERIFIED, checked.roots().get(alternativeRoot).status());
        var copy = new LeanVerifier.Declaration("Genesis.copy", "theorem",
            "theorem copy : True := True.intro\n", null);
        // An exercise consuming an earlier exercise is rejected even though Lean can see the earlier constant.
        var useEarlier = new LeanVerifier.Declaration("Genesis.second", "theorem",
            "theorem second (x : U) : x = x := first x\n", null);
        var first = new LeanVerifier.Declaration("Genesis.first", "theorem",
            "theorem first (x : U) : x = x := rfl\n", null);
        assertThrows(java.io.IOException.class,
            () -> verifier.checkExercises(temp.resolve("dependency"), List.of(), List.of(first,useEarlier), 5000));
        assertThrows(java.io.IOException.class,
            () -> verifier.checkExercises(temp.resolve("external"), List.of(), List.of(copy), 5000));
        assertThrows(java.io.IOException.class, () -> verifier.recheck(temp.resolve("saved"), List.of(first), 5000));
    }

    @Test
    void structuralOverlapFingerprintSurvivesPremiseOrderAndAlphaRenaming() {
        var w = CurriculumGeneration.world(22);
        var ex = CurriculumGeneration.exercise(550271, 22, 3, w, false).task();
        var rename = new java.util.HashMap<Integer,Term>();
        for (int i = 0; i < ex.sorts().size(); i++) rename.put(i, new Variable(ex.sorts().size() - i - 1));
        var permuted = ex.premises().reversed().stream().map(e ->
            new Equality(substitute(e.right(),rename),substitute(e.left(),rename))).toList();
        var alpha = new CurriculumWorld.Task("other", 22, ex.sorts(),permuted,substitute(ex.goal(),rename),ex.budget());
        assertEquals(CurriculumGraph.riskFingerprint(ex,w.context()),CurriculumGraph.riskFingerprint(alpha,w.context()));
    }
}
