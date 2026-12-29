package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ResearchControllerTest {
    @TempDir Path temp;

    @Test
    void maskedInferenceAndSyntheticOptimizerRestartUseResearchCheckpointFormat() throws Exception {
        var a = input(true, 4);
        var b = input(true, 7);
        var masked = input(false, 12);
        var batch = ResearchController.encode(ResearchController.Objective.CONJECTURE, List.of(a, b, masked));
        var reordered = ResearchController.encode(ResearchController.Objective.CONJECTURE, List.of(b, a, masked));
        var strategies = ResearchController.encode(ResearchController.Objective.STRATEGY, List.of(a));
        var evidence = List.of(new ResearchController.Observation(0, true, true, 4),
            new ResearchController.Observation(1, false, false, 20));
        Path first = temp.resolve("first.weights");
        try (var model = new ResearchController(Device.cpu(), 71, false);
             var resumed = new ResearchController(Device.cpu(), 90, false);
             var linear = new ResearchController(Device.cpu(), 71, true)) {
            assertEquals(10_596, model.parameterCount());
            assertEquals(1028, linear.parameterCount());
            assertEquals(2, model.predict(batch).size());
            assertEquals(model.predict(batch).getFirst().completion(), model.predict(reordered).getLast().completion(), 1e-6);
            assertEquals(2, model.predict(strategies).size());
            assertTrue(Float.isFinite(model.loss(batch, evidence, true)));
            model.save(first);
            resumed.load(first);
            assertEquals(model.predict(batch), resumed.predict(batch));
            assertEquals(1, resumed.updates());
            assertThrows(java.io.IOException.class, () -> linear.load(first));
            var strategyEvidence = List.of(new ResearchController.Observation(0, false, false, 19),
                new ResearchController.Observation(1, true, true, 10));
            assertEquals(model.loss(strategies, strategyEvidence, true), resumed.loss(strategies, strategyEvidence, true));
            var after = temp.resolve("after.weights");
            var resumedAfter = temp.resolve("resumed.weights");
            model.save(after);
            resumed.save(resumedAfter);
            assertEquals(-1, Files.mismatch(after, resumedAfter));
        }
    }

    private static JsonNode input(boolean eligible, int nodes) throws Exception {
        return Data.JSON.readTree("""
            {"eligible":%s,"nodes":%d,"variables":2,"premises":0,"operations":1,"interest":3,
             "workBudget":384,"strategyWork":4096,"strategyStates":32,
             "mathematics":{"version":1,"nodes":[{"kind":"open"},{"kind":"INDUCTION"},{"kind":"UNFOLD"}],
               "edges":[{"source":0,"target":1,"role":"admissible","ordinal":0},
                        {"source":0,"target":2,"role":"admissible","ordinal":0}],
               "actionRoots":[1,2],"mask":[true,true]},
             "strategies":[{"slot":0,"kind":"INDUCTION","variable":0,"obligations":2,"nodes":7},
                           {"slot":1,"kind":"UNFOLD","variable":-1,"obligations":1,"nodes":4}]}
            """.formatted(eligible, nodes));
    }
}
