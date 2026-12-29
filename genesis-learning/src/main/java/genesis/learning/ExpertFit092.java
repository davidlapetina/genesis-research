package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/** One equal-token update cycle. Checkpoints include the frozen optimizer state. */
public final class ExpertFit092 {
    private static final String FROZEN = "1c588b450126802b098d6e58e1025b42cda47b4e07df8774f8146f6a1b262ccd";
    private static final int WIDTH = 512;
    private static final int TOKENS = 27;
    private static final int SEED = 92453;
    private static final double RATE = 0.00035;
    private static final int BATCH = 64;
    private static final List<Integer> STEPS = List.of(12, 24);

    record Checkpoint(String arm, int step, int trainTokens, int uniqueReplayLessons, int uniqueNewLessons,
                      int uniqueHindsightLessons, double trainingLoss, int validationProved, long trainNanos,
                      String weights, String sha256) {}
    record Draw(String lesson, int position, String source) {}
    record Item(String key, int position, ProofModel09.Example example) {}
    record Batch(List<ProofModel09.Example> values, List<Draw> recipe) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !List.of("prepare", "acquire", "fit", "evaluate").contains(args[0])) {
            throw new IllegalArgumentException("Usage: genesis.learning.ExpertFit092 prepare|acquire|fit|evaluate RUN V091_ARCHIVE");
        }
        var run = Path.of(args[1]).toAbsolutePath().normalize();
        var archive = Path.of(args[2]).toRealPath();
        var core = Class.forName("genesis.ExpertCycle092");
        if (args[0].equals("prepare")) {
            var selected = load(archive.resolve("fit/selected.json"));
            try (var frozen = model(archive.resolve("fit").resolve(selected.required("weights").asText()), FROZEN)) {
                Function<int[],float[]> score = frozen::predict;
                invoke(core, "prepare", new Class<?>[] {Path.class, Path.class, Function.class}, run, archive, score);
            }
            return;
        }
        if (args[0].equals("acquire")) {
            try (var frozen = model(run.resolve("frozen.weights"), FROZEN)) {
                Function<int[],float[]> score = frozen::predict;
                invoke(core, "acquire", new Class<?>[] {Path.class, Function.class}, run, score);
            }
            return;
        }
        if (args[0].equals("fit")) fit(core, run, archive);
        else evaluate(core, run);
    }

    private static void fit(Class<?> core, Path run, Path archive) throws Exception {
        var gate = load(run.resolve("acquisition-gate.json"));
        if (!gate.required("qualified").asBoolean()) return;
        var selections = load(archive.resolve("fit/selected.json"));
        var archivedTrain = load(archive.resolve("train.json"));
        var archivedCollection = load(archive.resolve("collection.json"));
        Data.require(archivedCollection.required("trainSeal").asText().equals(Data.sha(archive.resolve("train.json"))),
            "Archived lessons changed");
        var all = new ArrayList<JsonNode>();
        for (int i = 0; i < selections.required("size").asInt(); i++) all.add(archivedTrain.get(i));
        Collections.shuffle(all, new Random(SEED));
        var replay = items(all.subList(0, 64));
        var replayControl = items(all.subList(64, 128));
        var seals = load(run.resolve("cohort-seals.json"));
        var synthetic = items(bound(run.resolve("synthetic-training.json"), seals.required("synthetic-training").asText()));
        var acquired = items(bound(run.resolve("acquired-training.json"), gate.required("acquiredSeal").asText()));
        var hindsight = items(bound(run.resolve("hindsight-training.json"), gate.required("hindsightSeal").asText()));
        var folder = Files.createDirectory(run.resolve("update"));
        var checkpoints = new ArrayList<Checkpoint>();
        var treatment = new LinkedHashMap<String,List<Item>>();
        treatment.put("replay", replayControl);
        treatment.put("synthetic", synthetic);
        treatment.put("expert", acquired);
        if (!hindsight.isEmpty()) treatment.put("hindsight", acquired);
        for (var arm : treatment.entrySet()) {
            try (var model = model(run.resolve("frozen.weights"), FROZEN)) {
                var recipe = new ArrayList<List<Draw>>();
                long trainingNanos = 0;
                double lossSum = 0;
                for (int step = 1; step <= STEPS.getLast(); step++) {
                    var batch = recipe(replay, arm.getValue(), arm.getKey().equals("hindsight") ? hindsight : List.of(), step);
                    recipe.add(batch.recipe());
                    long start = System.nanoTime();
                    double loss = model.loss(batch.values(), true);
                    trainingNanos += System.nanoTime() - start;
                    Data.require(Double.isFinite(loss), "Training produced nonfinite loss");
                    lossSum += loss;
                    if (!STEPS.contains(step)) continue;
                    String label = arm.getKey() + "-s" + step;
                    var weights = folder.resolve(label + ".weights");
                    model.save(weights);
                    Function<int[],float[]> score = model::predict;
                    int valid = (int)invoke(core, "validate", new Class<?>[] {Path.class, String.class, Function.class},
                        run, label, score);
                    var checkpoint = new Checkpoint(arm.getKey(), step, step * BATCH, count(recipe, "REPLAY"),
                        count(recipe, "TREATMENT"), count(recipe, "HINDSIGHT"), lossSum / step, valid, trainingNanos,
                        weights.getFileName().toString(), Data.sha(weights));
                    Data.JSON.writeValue(folder.resolve(label + ".json").toFile(), checkpoint);
                    checkpoints.add(checkpoint);
                    System.out.printf("%s verified %d validation goals%n", label, valid);
                }
                Data.JSON.writeValue(folder.resolve(arm.getKey() + "-draws.json").toFile(), recipe);
            }
        }
        int chosen = STEPS.getFirst();
        if (score(checkpoints, STEPS.getLast()) > score(checkpoints, chosen)) chosen = STEPS.getLast();
        final int stop = chosen;
        var frozen = checkpoints.stream().filter(c -> c.step() == stop).toList();
        Data.JSON.writeValue(folder.resolve("checkpoints.json").toFile(), checkpoints);
        Data.JSON.writeValue(folder.resolve("selected.json").toFile(), Map.of("step", chosen, "original", FROZEN,
            "checkpoints", frozen, "tokenBudget", chosen * BATCH, "replayPool", replay.stream().map(Item::key).distinct().toList()));
    }

    private static void evaluate(Class<?> core, Path run) throws Exception {
        var models = new LinkedHashMap<String,ProofModel09>();
        try {
            models.put("frozen", model(run.resolve("frozen.weights"), FROZEN));
            var selected = run.resolve("update/selected.json");
            if (Files.isRegularFile(selected)) {
                for (var entry : load(selected).required("checkpoints")) {
                    var checkpoint = Data.JSON.treeToValue(entry, Checkpoint.class);
                    models.put(checkpoint.arm(), model(run.resolve("update").resolve(checkpoint.weights()), checkpoint.sha256()));
                }
            }
            var callbacks = new LinkedHashMap<String,Function<int[],float[]>>();
            models.forEach((name, model) -> callbacks.put(name, model::predict));
            invoke(core, "evaluate", new Class<?>[] {Path.class, Map.class}, run, callbacks);
        } finally {
            models.values().forEach(ProofModel09::close);
        }
    }

    private static ProofModel09 model(Path weights, String expected) throws IOException {
        Data.require(Data.sha(weights).equals(expected), "Checkpoint identity changed");
        var model = new ProofModel09(WIDTH, TOKENS, SEED, 0, RATE);
        try {
            model.load(weights);
            return model;
        } catch (IOException | RuntimeException e) {
            model.close();
            throw e;
        }
    }

    private static Batch recipe(List<Item> replay, List<Item> treatment, List<Item> hindsight, int step) {
        var values = new ArrayList<ProofModel09.Example>();
        var draws = new ArrayList<Draw>();
        var rngReplay = new Random(SEED + step);
        var rngNew = new Random(SEED * 2L + step);
        var rngHindsight = new Random(SEED * 3L + step);
        int cuts = hindsight.isEmpty() ? 0 : 8;
        draw(replay, BATCH / 2, "REPLAY", rngReplay, values, draws);
        draw(treatment, BATCH / 2 - cuts, "TREATMENT", rngNew, values, draws);
        if (cuts > 0) draw(hindsight, cuts, "HINDSIGHT", rngHindsight, values, draws);
        return new Batch(List.copyOf(values), List.copyOf(draws));
    }

    private static void draw(List<Item> pool, int n, String source, Random random, List<ProofModel09.Example> values,
                             List<Draw> recipe) {
        if (pool.isEmpty()) throw new IllegalArgumentException("Empty eligible example pool " + source);
        for (int i = 0; i < n; i++) {
            var item = pool.get(random.nextInt(pool.size()));
            values.add(item.example());
            recipe.add(new Draw(item.key(), item.position(), source));
        }
    }

    private static int score(List<Checkpoint> points, int step) {
        return points.stream().filter(c -> c.step() == step).mapToInt(Checkpoint::validationProved).sum();
    }

    private static int count(List<List<Draw>> recipes, String source) {
        return (int)recipes.stream().flatMap(List::stream).filter(d -> d.source().equals(source)).map(Draw::lesson).distinct().count();
    }

    private static List<Item> items(Iterable<JsonNode> rows) throws IOException {
        var output = new ArrayList<Item>();
        for (var node : rows) {
            var lesson = node.has("lesson") ? node.required("lesson") : node;
            for (var p : lesson.required("positions")) {
                var item = Data.JSON.treeToValue(p.required("structured"), ProofModel09.Example.class);
                for (int value : item.features()) Data.require(value >= 0 && value < WIDTH, "Invalid model input");
                for (int token : item.legal()) Data.require(token >= 0 && token < TOKENS, "Invalid decoder token");
                Data.require(java.util.Arrays.stream(item.legal()).anyMatch(t -> t == item.target()), "Invalid demonstration");
                output.add(new Item(lesson.required("key").asText(), p.required("offset").asInt(), item));
            }
        }
        return List.copyOf(output);
    }

    private static JsonNode bound(Path path, String hash) throws IOException {
        Data.require(Data.sha(path).equals(hash), "Training seal changed: " + path);
        return load(path);
    }

    private static JsonNode load(Path path) throws IOException { return Data.JSON.readTree(path.toFile()); }

    private static Object invoke(Class<?> core, String method, Class<?>[] signature, Object... args) throws Exception {
        try {
            return core.getMethod(method, signature).invoke(null, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            throw e;
        }
    }

    private ExpertFit092() {}
}
