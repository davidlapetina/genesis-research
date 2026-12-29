package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class GroundedGuide011 {
    private static final String FROZEN = "1c588b450126802b098d6e58e1025b42cda47b4e07df8774f8146f6a1b262ccd";

    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("Usage: GroundedGuide011 register|frozen|historical-symbolic|grounded|learned RUN V091");
        var arm = args[0];
        var run = Path.of(args[1]).toRealPath();
        var original = Path.of(args[2]).resolve("fit");
        if (arm.equals("register")) {
            Data.require(!Files.exists(run.resolve("guidance-registration.json")), "Guidance already registered");
            var curves = new ArrayList<JsonNode>();
            Data.read(run.resolve("training/curves.json")).forEach(curves::add);
            var selected = curves.stream().filter(c -> c.required("updates").asInt() > 0 &&
                c.required("name").asText().endsWith("-full"))
                .min(Comparator.comparingDouble(c -> c.required("validation").required("loss").asDouble())).orElseThrow();
            Data.JSON.writeValue(run.resolve("guidance-registration.json").toFile(), Map.of("panel", Data.sha(run.resolve("development-targets.json")),
                "cohortRole", "late development lineages only", "stateWork", 96, "millis", 4000, "selection", selected,
                "referenceCheckpoint", FROZEN, "sealedOutcomesOpened", false));
            return;
        }
        var gate = Data.read(run.resolve("guidance-registration.json"));
        if (arm.equals("frozen")) {
            var path = original.resolve(Data.read(original.resolve("selected.json")).required("weights").asText());
            Data.require(Data.sha(path).equals(FROZEN), "Historical checkpoint changed");
            try (var model = new ProofModel09(512, 27, 91301, 0, .00035)) {
                model.load(path);
                invoke(run, arm, model::predict, null);
            }
        } else if (arm.equals("learned")) {
            var selected = gate.required("selection");
            var path = run.resolve("training").resolve(selected.required("checkpoint").asText());
            Data.require(Data.sha(path).equals(selected.required("hash").asText()), "Grounded checkpoint changed");
            boolean medium = selected.required("parameters").asInt() == GroundedModel011.parameterCount(64, 880);
            try (var model = new GroundedModel011(medium ? 64 : 24, medium ? 880 : 224, 110679)) {
                model.load(path);
                invoke(run, arm, state -> new float[0], state -> model.predict(GroundedModel011.encode(state, Map.of(), false)));
            }
        } else {
            invoke(run, arm, null, null);
        }
    }

    private static void invoke(Path root, String arm, Function<int[],float[]> frozen,
                               Function<JsonNode,float[][]> learned) throws Exception {
        try {
            Class.forName("genesis.GroundedEvaluation011").getMethod("evaluate", Path.class, String.class, Function.class, Function.class)
                .invoke(null, root, arm, frozen, learned);
        } catch (InvocationTargetException error) {
            if (error.getCause() instanceof Exception cause) throw cause;
            throw error;
        }
    }

    private GroundedGuide011() {}
}
