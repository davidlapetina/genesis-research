package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

final class PolicyTest {
    @BeforeAll static void configure() {
        System.setProperty("ai.djl.offline", "true");
        System.setProperty("ai.djl.pytorch.num_threads", "1");
        System.setProperty("ai.djl.pytorch.num_interop_threads", "1");
    }

    private static Data.Row state() throws Exception {
        return new Data.Row(Data.JSON.readTree("""
            {
              "request": {
                "version":1,"id":"fixture","snapshot":"prefix","universe":"u","family":"f",
                "context":["Eq U"],"dependencies":[],"dependencyDepth":0,"width":4,"limits":{"proofWork":384},"followup":null,
                "actions":[
                  {"id":"a","valid":true,"encoding":"0=v0","nodes":2,"binders":1,"concepts":0,
                    "legacyRank":0,"heuristic":2,"equation":{"left":{"node":"zero"},"right":{"node":"variable"}}},
                  {"id":"b","valid":true,"encoding":"s(0)=v0","nodes":3,"binders":1,"concepts":0,
                    "legacyRank":1,"heuristic":1,"equation":{"left":{"node":"successor","child":{"node":"zero"}},"right":{"node":"variable"}}},
                  {"id":"padding","valid":false}
                ]
              },
              "outcomes":[
                {"action":"a","explored":true,"primary":{"status":"UNPROVED","proofConstructed":false,"steps":2,"millis":0},
                  "downstream":null,"utility":-0.0005208333333333333,"reused":0},
                {"action":"b","explored":true,"primary":{"status":"UNKNOWN","proofConstructed":false,"steps":40,"millis":0},
                  "downstream":null,"utility":null,"reused":0},
                {"action":"padding","explored":false,"primary":null,"downstream":null,"utility":null,"reused":0}
              ]
            }
            """));
    }

    @Test void maskingAndDimensions() throws Exception {
        var row = state();
        row.validate();
        var input = new Encoding().encode(row.request());
        assertArrayEquals(new int[]{0, 1}, input.legal());
        try (var policy = new Policy(Policy.Architecture.REFERENCE, 97, Device.cpu())) {
            assertEquals(133991, policy.parameterCount());
            var prediction = policy.predict(input);
            assertEquals(Float.NEGATIVE_INFINITY, prediction.scores()[2]);
            assertTrue(prediction.selected() < 2);
            assertTrue(Float.isFinite(prediction.value()));
        }
    }

    @Test void unknownAndMaskedAreExcludedFromSupervision() throws Exception {
        var row = state();
        assertArrayEquals(new int[]{0}, Objectives.target(row).observed());
        assertEquals(row.utility(0), Objectives.reward(row, 0), 1e-12);
        ((ObjectNode) row.outcomes().get(1).get("primary")).put("status", "TIMEOUT");
        assertArrayEquals(new int[]{0}, Objectives.target(row).observed());
        ((ObjectNode) row.outcomes().get(1)).put("utility", -1.0);
        assertThrows(IOException.class, row::validate);
        ((ObjectNode) row.outcomes().get(1)).putNull("utility").put("action", "a");
        assertThrows(IOException.class, row::validate);
    }

    @Test void restorationIncludesTheOptimizer(@TempDir Path temp) throws Exception {
        var row = state();
        var input = new Encoding().encode(row.request());
        var target = Objectives.target(row);
        Path saved = temp.resolve("saved.bin");
        try (var original = new Policy(Policy.Architecture.MLP, 103, Device.cpu());
             var restored = new Policy(Policy.Architecture.MLP, 0, Device.cpu())) {
            original.learn(input, target, true);
            original.save(saved);
            restored.load(saved, false);
            assertArrayEquals(original.predict(input).scores(), restored.predict(input).scores());
            assertEquals(original.learn(input, target, true), restored.learn(input, target, true));
            assertArrayEquals(original.predict(input).scores(), restored.predict(input).scores());
        }
    }
}
