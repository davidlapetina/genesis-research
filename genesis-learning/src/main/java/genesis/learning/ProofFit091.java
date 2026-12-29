package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

/** Controlled ablation with the v0.9 architecture and formal-proof checkpoint selection. */
public final class ProofFit091 {
    private static final int WIDTH = 512;
    private static final int VOCABULARY = 27;
    private static final List<Integer> SIZES = List.of(48, 96, 144);
    private static final List<Integer> SEEDS = List.of(91301, 91303);
    private static final int LAST_EPOCH = 8;
    private static final double DECAY = 0.01;

    record Checkpoint(String representation, int size, int scoped, int choices, int seed, int epoch, double decay,
                      double trainLoss, double validationLoss, int validationProved, String weights, String sha256) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !List.of("diagnostics", "fit", "benchmark", "scientific-a").contains(args[0])) {
            throw new IllegalArgumentException("Usage: genesis.learning.ProofFit091 diagnostics|fit|benchmark|scientific-a RUN V09_ARCHIVE");
        }
        Path run = Path.of(args[1]).toRealPath();
        Path archive = Path.of(args[2]).toRealPath();
        var core = Class.forName("genesis.ProofCampaign091");
        if (args[0].equals("fit")) {
            fit(run, core);
            return;
        }

        try (var old = frozen(archive)) {
            Function<int[],float[]> oldScore = old::predict;
            if (args[0].equals("diagnostics")) {
                invoke(core, "diagnostics", new Class<?>[] {Path.class, Path.class, Function.class}, run, archive, oldScore);
                return;
            }
            Path folder = run.resolve("fit");
            var selected = Data.JSON.readValue(folder.resolve("selected.json").toFile(), Checkpoint.class);
            var weight = folder.resolve(selected.weights());
            Data.require(Data.sha(weight).equals(selected.sha256()), "Selected proof checkpoint changed");
            try (var model = new ProofModel09(WIDTH, VOCABULARY, selected.seed(), selected.decay())) {
                model.load(weight);
                Function<int[],float[]> newScore = model::predict;
                String method = args[0].equals("scientific-a") ? "scientificA" : "benchmark";
                invoke(core, method, new Class<?>[] {Path.class, Path.class, Function.class, Function.class, boolean.class},
                    run, archive, oldScore, newScore, selected.representation().equals("legacy"));
            }
        }
    }

    private static ProofModel09 frozen(Path archive) throws IOException {
        var path = archive.resolve("model/epoch-16.weights");
        var seal = Data.JSON.readTree(archive.resolve("model/fit.json").toFile());
        Data.require(Data.sha(path).equals(seal.required("trained").asText()), "Historical checkpoint changed");
        var model = new ProofModel09(WIDTH, VOCABULARY, 90523, 0);
        try {
            model.load(path);
            return model;
        } catch (IOException | RuntimeException e) {
            model.close();
            throw e;
        }
    }

    private static void fit(Path run, Class<?> core) throws Exception {
        var seal = Data.JSON.readTree(run.resolve("collection.json").toFile());
        var train = data(run, seal, "train");
        var validation = data(run, seal, "validation");
        var scoped = data(run, seal, "scoped-training");
        data(run, seal, "validation-panel");
        Data.require(train.size() >= SIZES.getFirst() && !validation.isEmpty(), "Insufficient qualified development data");
        Path folder = Files.createDirectory(run.resolve("fit"));
        var all = new ArrayList<Checkpoint>();
        int largest = 0;
        for (String representation : List.of("legacy", "structured")) {
            for (int size : SIZES) {
                if (size > train.size()) continue;
                largest = size;
                for (int seed : SEEDS) {
                    var records = train.subList(0, size);
                    var scope = size == SIZES.getLast() ? scoped : List.<JsonNode>of();
                    all.addAll(train(run, folder, core, records, scope, validation, representation, seed, 0, true));
                }
            }
        }
        all.addAll(train(run, folder, core, train.subList(0, largest), List.of(), validation, "structured", SEEDS.getFirst(),
            DECAY, false));
        int finalSize = largest;
        var chosen = all.stream().filter(c -> c.size() == finalSize && c.validationProved() >= 0)
            .min(Comparator.comparingInt(Checkpoint::validationProved).reversed().thenComparingDouble(Checkpoint::validationLoss)
                .thenComparingInt(Checkpoint::epoch).thenComparingInt(Checkpoint::seed)).orElseThrow();
        Data.JSON.writeValue(folder.resolve("checkpoints.json").toFile(), all);
        Data.JSON.writeValue(folder.resolve("selected.json").toFile(), chosen);
        System.out.println("Frozen validation-selected checkpoint: " + chosen);
    }

    private static List<JsonNode> data(Path run, JsonNode seal, String name) throws IOException {
        var file = run.resolve(name + ".json");
        Data.require(Data.sha(file).equals(seal.required(name + "Seal").asText()), "Dataset seal changed: " + name);
        var records = new ArrayList<JsonNode>();
        for (var item : Data.JSON.readTree(file.toFile())) records.add(item);
        return List.copyOf(records);
    }

    private static List<Checkpoint> train(Path run, Path folder, Class<?> core, List<JsonNode> trainJson,
                                          List<JsonNode> scoped, List<JsonNode> validationJson, String representation,
                                          int seed, double decay, boolean proofValidation) throws Exception {
        var examples = new ArrayList<>(examples(trainJson, representation));
        examples.addAll(examples(scoped, representation));
        var validation = examples(validationJson, representation);
        var output = new ArrayList<Checkpoint>();
        String name = representation + "-" + trainJson.size() + "-" + seed + (decay > 0 ? "-decay" : "");
        try (var model = new ProofModel09(WIDTH, VOCABULARY, seed, decay)) {
            for (int epoch = 1; epoch <= LAST_EPOCH; epoch++) {
                Collections.shuffle(examples, new Random(seed + epoch));
                double trainLoss = model.loss(examples, true);
                if (epoch % 4 != 0) continue;
                double valid = model.loss(validation, false);
                Data.require(Double.isFinite(trainLoss) && Double.isFinite(valid), "Nonfinite proof loss");
                String label = name + "-e" + epoch;
                var weights = folder.resolve(label + ".weights");
                model.save(weights);
                int proofs = -1;
                if (proofValidation) {
                    Function<int[],float[]> score = model::predict;
                    proofs = (int)invoke(core, "validate", new Class<?>[] {Path.class, String.class, Function.class,
                        boolean.class}, run, label, score, representation.equals("legacy"));
                }
                var checkpoint = new Checkpoint(representation, trainJson.size(), scoped.size(), examples.size(), seed,
                    epoch, decay, trainLoss, valid, proofs, weights.getFileName().toString(), Data.sha(weights));
                output.add(checkpoint);
                Data.JSON.writeValue(folder.resolve(label + ".json").toFile(), checkpoint);
                System.out.printf("%s validation proofs %d, token loss %.4f%n", label, proofs, valid);
            }
        }
        return output;
    }

    private static List<ProofModel09.Example> examples(List<JsonNode> lessons, String representation) throws IOException {
        var output = new ArrayList<ProofModel09.Example>();
        for (var lesson : lessons) {
            for (var position : lesson.required("positions")) {
                var example = Data.JSON.treeToValue(position.required(representation), ProofModel09.Example.class);
                for (int feature : example.features()) Data.require(feature >= 0 && feature < WIDTH, "Invalid feature");
                for (int token : example.legal()) Data.require(token >= 0 && token < VOCABULARY, "Invalid vocabulary");
                Data.require(java.util.Arrays.stream(example.legal()).anyMatch(t -> t == example.target()), "Invalid teacher mask");
                output.add(example);
            }
        }
        return output;
    }

    private static Object invoke(Class<?> core, String method, Class<?>[] signature, Object... args) throws Exception {
        try {
            return core.getMethod(method, signature).invoke(null, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            throw e;
        }
    }

    private ProofFit091() {}
}
