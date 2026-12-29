package genesis.learning;

import ai.djl.Device;
import ai.djl.engine.Engine;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class Training {
    record Example(Data.Row row, Encoding.Input input, Objectives.Target target) {}
    record Metrics(int states, int supervised, int verified, int unknown, double meanLoss, double meanUtility) {}
    record Epoch(int epoch, Metrics train, Metrics validation) {}
    record Snapshot(String universe, String snapshot) {}
    record Checkpoint(int version, Policy.Architecture architecture, int parameters, List<List<Long>> dimensions,
                      String weights, String dataset, List<Snapshot> snapshots, int seed, String device,
                      String engine, String java, String threads, int epoch, double learningRate,
                      String parent, List<Epoch> history, boolean promoted) {}

    static Policy restore(Path directory, Device device) throws IOException {
        Checkpoint manifest = inspect(directory);
        var policy = new Policy(manifest.architecture(), manifest.seed(), device);
        try {
            Data.require(manifest.dimensions().equals(policy.dimensions())
                && manifest.parameters() == policy.parameterCount(), "Parameter shape mismatch");
            policy.load(directory.resolve("weights.bin"), false);
            return policy;
        } catch (IOException | RuntimeException e) {
            policy.close();
            throw e;
        }
    }

    static Checkpoint inspect(Path directory) throws IOException {
        Path weights = directory.resolve("weights.bin");
        Checkpoint manifest = Data.JSON.readValue(directory.resolve("checkpoint.json").toFile(), Checkpoint.class);
        Data.require(manifest.version() == 1 && manifest.weights().equals(Data.sha(weights)), "Checkpoint checksum mismatch");
        Path initialization = directory.resolve("initialization.json");
        if (Files.isRegularFile(initialization) && Data.read(initialization).has("campaign")) {
            Evidence.requireReceipt(directory, "checkpoint-receipt.json");
        }
        return manifest;
    }

    static List<Example> encode(List<Data.Row> rows, Encoding encoding) {
        return rows.stream().map(row -> new Example(row, encoding.encode(row.request()), Objectives.target(row))).toList();
    }

    static void train(Path dataset, Path output, Policy.Architecture architecture, int epochs, int seed,
                      Device device, Path parent) throws IOException {
        Evidence.approvedBootstrap(dataset);
        if (parent != null) {
            var label = Data.read(parent.resolve("initialization.json"));
            Data.require(label.path("campaign").asText().equals("controlled-historical-retraining"),
                "Controlled optimizer-resume requires a controlled parent");
        }
        train(dataset, output, architecture, epochs, seed, device, parent, false, "controlled-historical-retraining");
    }

    static void autonomous(Evidence.TrainingSet dataset, Path output, Policy.Architecture architecture, int epochs, int seed,
                           Device device, Path parent) throws IOException {
        Data.require(dataset.manifest().equals(Data.sha(dataset.directory().resolve("dataset.json"))), "Authorized dataset changed");
        train(dataset.directory(), output, architecture, epochs, seed, device, parent, parent != null,
            "autonomous-eligible-experience");
    }

    private static void train(Path dataset, Path output, Policy.Architecture architecture, int epochs, int seed,
                              Device device, Path parent, boolean warm, String campaign) throws IOException {
        Data.require(epochs > 0, "Epoch count must be positive");
        String datasetHash = Data.sha(dataset.resolve("dataset.json"));
        var encoding = new Encoding();
        var train = encode(Data.split(dataset, "train"), encoding);
        var validation = encode(Data.split(dataset, "validation"), encoding);
        Data.require(hasSupervision(train) && hasSupervision(validation), "Training and validation require measured states");
        Data.require(Files.notExists(output), "Checkpoint path already exists");
        Checkpoint prior = parent == null ? null : inspect(parent);
        String engine = Engine.getEngine("PyTorch").getVersion();
        String threads = System.getProperty("ai.djl.pytorch.num_threads", "1");
        if (prior != null) {
            Data.require((warm || prior.dataset().equals(datasetHash) && prior.seed() == seed) && prior.architecture() == architecture
                && prior.device().equals(device.toString()) && prior.engine().equals(engine) && prior.threads().equals(threads),
                "Resume requires identical dataset, architecture, seed, device, backend and thread configuration");
        }
        try (Policy policy = prior == null ? new Policy(architecture, seed, device) : restore(parent, device)) {
            if (warm) policy.resetOptimizer();
            var history = prior == null || warm ? new ArrayList<Epoch>() : new ArrayList<>(prior.history());
            int start = prior == null || warm ? 0 : prior.epoch();
            for (int epoch = start + 1; epoch <= start + epochs; epoch++) {
                var ordered = new ArrayList<>(train);
                Collections.shuffle(ordered, new Random(seed * 1_000_003L + epoch));
                for (Example example : ordered) {
                    if (example.target().observed().length > 0) policy.learn(example.input(), example.target(), true);
                }
                history.add(new Epoch(epoch, metrics(policy, train), metrics(policy, validation)));
            }
            var snapshots = java.util.stream.Stream.concat(train.stream(), validation.stream())
                .map(e -> new Snapshot(e.row().universe(), e.row().snapshot())).distinct()
                .sorted(Comparator.comparing(Snapshot::universe).thenComparing(Snapshot::snapshot)).toList();
            Path staging = Files.createTempDirectory(output.toAbsolutePath().getParent(), ".checkpoint-");
            Path weights = staging.resolve("weights.bin");
            Path metadata = staging.resolve("checkpoint.json");
            Path initialization = staging.resolve("initialization.json");
            Path receipt = staging.resolve("checkpoint-receipt.json");
            try {
                policy.save(weights);
                var manifest = new Checkpoint(1, architecture, policy.parameterCount(), policy.dimensions(), Data.sha(weights),
                    datasetHash, snapshots, seed, device.toString(), engine, System.getProperty("java.version"), threads,
                    start + epochs, Policy.LEARNING_RATE, prior == null ? null : prior.weights(), history, false);
                Data.write(metadata, manifest);
                Data.write(initialization, Map.of("mode", warm ? "warm-start-with-fresh-optimizer"
                    : parent != null ? "optimizer-resume" : "random", "seed", seed, "campaign", campaign));
                Data.write(receipt, Evidence.tree(staging, receipt.getFileName().toString()));
                for (Path file : List.of(weights, metadata, initialization, receipt)) {
                    try (var channel = java.nio.channels.FileChannel.open(file, java.nio.file.StandardOpenOption.WRITE)) {
                        channel.force(true);
                    }
                }
                Data.require(Files.notExists(output), "Checkpoint path already exists");
                Files.move(staging, output, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(metadata);
                Files.deleteIfExists(weights);
                Files.deleteIfExists(initialization);
                Files.deleteIfExists(receipt);
                Files.deleteIfExists(staging);
            }
        }
    }

    private static boolean hasSupervision(List<Example> examples) {
        return examples.stream().anyMatch(example -> example.target().observed().length > 0);
    }

    static Metrics metrics(Policy model, List<Example> examples) {
        int supervised = 0, verified = 0, unknown = 0;
        double loss = 0, utility = 0;
        for (Example example : examples) {
            if (example.target().observed().length > 0) {
                loss += model.learn(example.input(), example.target(), false);
                supervised++;
            }
            var choice = model.predict(example.input());
            JsonNode outcome = example.row().outcomes().get(choice.selected());
            if (outcome.required("utility").isNumber()) {
                utility += outcome.required("utility").asDouble();
                if (Data.verified(outcome.required("primary"))) verified++;
            } else unknown++;
        }
        return new Metrics(examples.size(), supervised, verified, unknown, loss / Math.max(1, supervised),
            utility / Math.max(1, examples.size() - unknown));
    }

    static void select(Path dataset, Path file, List<Path> candidates) throws IOException {
        String hash = Data.sha(dataset.resolve("dataset.json"));
        var ranked = new ArrayList<Map<String, Object>>();
        Training.Checkpoint best = null;
        for (Path candidate : candidates) {
            var checkpoint = inspect(candidate);
            Data.require(checkpoint.dataset().equals(hash), "Cannot select checkpoints from different training data");
            var metric = checkpoint.history().getLast().validation();
            ranked.add(Map.of("checkpoint", candidate.toString(), "weights", checkpoint.weights(), "validation", metric));
            if (best == null || compare(metric, best.history().getLast().validation()) > 0) best = checkpoint;
        }
        Data.require(best != null, "Provide at least one candidate");
        var selection = new LinkedHashMap<String, Object>();
        selection.put("version", 1);
        selection.put("dataset", hash);
        selection.put("candidates", ranked);
        selection.put("selectionRule", "Higher validation utility, then lower validation loss");
        selection.put("selectedWeights", best.weights());
        selection.put("testAccessed", false);
        selection.put("promoted", false);
        Data.write(file, selection);
    }

    private static int compare(Metrics a, Metrics b) {
        int utility = Double.compare(a.meanUtility(), b.meanUtility());
        return utility != 0 ? utility : Double.compare(b.meanLoss(), a.meanLoss());
    }
}
