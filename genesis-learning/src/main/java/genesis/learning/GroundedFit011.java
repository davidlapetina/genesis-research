package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Bounded, seed-matched developmental fitting with separate sample-volume and capacity comparisons. */
public final class GroundedFit011 {
    private static final int SEED = 110679;
    private static final List<Integer> STEPS = List.of(128, 512, 1024);
    record Arm(String name, int edge, int hidden, int volume, boolean relationAblation) {}
    record Record(String name, int parameters, int volume, int updates, double trainLoss, long elapsedNanos,
                  GroundedModel011.Validation validation, String checkpoint, String hash) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || args.length == 2 && !args[1].equals("extend"))
            throw new IllegalArgumentException("Usage: genesis.learning.GroundedFit011 RUN [extend]");
        boolean extension = args.length == 2;
        var run = Path.of(args[0]);
        var gate = Data.read(run.resolve("dataset-gate.json"));
        Data.require(gate.required("developmental").asBoolean(), "Developmental fit gate closed");
        var out = Files.createDirectory(run.resolve(extension ? "training-extension" : "training"));
        if (extension) {
            var registration = Path.of("V011_CAPACITY_EXTENSION.md");
            Data.require(Data.sha(registration).equals("38d1e7ff8ce7f47968f6b7847fcfbe9fdfd563368a776a4461768dd41d6013d9"),
                "Capacity extension registration changed");
            Files.copy(registration, out.resolve("registration.md"));
        }
        var library = new HashMap<Integer,JsonNode>();
        for (var root : Data.read(run.resolve("library.json"))) library.put(root.required("id").asInt(),
            root.required("target").required("statement"));
        var training = encode(run, "training", library);
        var validation = encode(run, "validation", library);
        java.util.Collections.shuffle(training, new Random(SEED));
        var arms = extension ? List.of(new Arm("edge-blind-full", 24, 224, training.size(), true),
            new Arm("large-full", 128, 2200, training.size(), false))
            : List.of(new Arm("small-1k", 24, 224, 1000, false), new Arm("small-2k", 24, 224, 2000, false),
                new Arm("small-full", 24, 224, training.size(), false), new Arm("medium-full", 64, 880, training.size(), false));
        var manifest = new LinkedHashMap<String,Object>();
        for (String file : List.of("training-positions.json", "validation-positions.json", "training-values.json", "validation-values.json",
                                   "value-registration.json", "dataset-gate.json"))
            manifest.put(file, Data.sha(run.resolve(file)));
        manifest.put("seed", SEED);
        manifest.put("batch", 32);
        manifest.put("learningRate", .0007);
        manifest.put("steps", STEPS);
        manifest.put("arms", arms);
        manifest.put("largeProfileParameters", GroundedModel011.parameterCount(128, 2200));
        manifest.put("fitIncludesLargeArm", extension);
        Data.JSON.writeValue(out.resolve("manifest.json").toFile(), manifest);
        var records = new ArrayList<Record>();
        long deadline = System.nanoTime() + (extension ? 10 : 20) * 60_000_000_000L;
        for (var arm : arms) {
            var samples = training.subList(0, arm.volume());
            var fit = arm.relationAblation() ? blind(samples) : samples;
            var check = arm.relationAblation() ? blind(validation) : validation;
            try (var model = new GroundedModel011(arm.edge(), arm.hidden(), SEED)) {
                var random = new Random(SEED);
                double running = 0;
                long began = System.nanoTime();
                save(out, model, records, arm, 0, 0, 0, check);
                for (int step = 1; step <= STEPS.getLast() && System.nanoTime() < deadline; step++) {
                    var batch = new ArrayList<GroundedModel011.Example>();
                    for (int i = 0; i < 32; i++) batch.add(fit.get(random.nextInt(fit.size())));
                    running += model.train(batch);
                    if (STEPS.contains(step)) save(out, model, records, arm, step, running / step, System.nanoTime() - began, check);
                }
            }
        }
        Data.JSON.writeValue(out.resolve("completed.json").toFile(), Map.of("plannedCheckpoints", arms.size() * 4,
            "savedCheckpoints", records.size(), "scientificOpened", false));
    }

    private static List<GroundedModel011.Example> blind(List<GroundedModel011.Example> examples) {
        return examples.stream().map(e -> new GroundedModel011.Example(new float[][] {e.graph()[0],
            new float[e.graph()[1].length], new float[e.graph()[2].length]}, e.labels())).toList();
    }

    private static List<GroundedModel011.Example> encode(Path run, String role, Map<Integer,JsonNode> library) throws Exception {
        var labels = Data.read(run.resolve(role + "-values.json"));
        var result = new ArrayList<GroundedModel011.Example>();
        for (var position : Data.read(run.resolve(role + "-positions.json"))) {
            var value = labels.path(position.required("key").asText());
            var state = (com.fasterxml.jackson.databind.node.ObjectNode) position.required("state").deepCopy();
            if (value.isBoolean()) state.set("solved", value);
            result.add(GroundedModel011.encode(state, library, value.isBoolean()));
        }
        return result;
    }

    private static void save(Path out, GroundedModel011 model, List<Record> records, Arm arm, int step,
                             double running, long nanos, List<GroundedModel011.Example> validation) throws Exception {
        var path = out.resolve(arm.name() + "-" + step + ".weights");
        model.save(path);
        var report = new Record(arm.name(), GroundedModel011.parameterCount(arm.edge(), arm.hidden()), arm.volume(), step, running,
            nanos, model.validate(validation), path.getFileName().toString(), Data.sha(path));
        records.add(report);
        Data.JSON.writeValue(out.resolve("curves.json").toFile(), records);
        System.out.println(report);
    }

    private GroundedFit011() {}
}
