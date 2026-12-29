package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/** One equal-token search-distillation schedule with an optional local pair loss. */
public final class DistillationFit093 {
    private static final String FROZEN = "1c588b450126802b098d6e58e1025b42cda47b4e07df8774f8146f6a1b262ccd";
    private static final int WIDTH = 512;
    private static final int TOKENS = 27;
    private static final int SEED = 93319;
    private static final double RATE = 0.00035;
    private static final List<Integer> STEPS = List.of(8, 24, 48);

    record Key(String statement, int offset) {}
    record Item(Key key, ProofModel09.Example example) {}
    record Draw(Key key, String lane, int negative) {}
    record Score(String arm, int step, int draws, int distinctPositions, int distinctTreatmentProofs, int pairUses,
                 int distinctPairs, int validationProved, double objective, long trainNanos, String weights, String sha256) {}

    public static void main(String[] args) throws Exception {
        if ((args.length != 4 && args.length != 5) || !List.of("collect", "fit", "evaluate").contains(args[0])) {
            throw new IllegalArgumentException("Usage: genesis.learning.DistillationFit093 collect|fit|evaluate RUN V091 V092 [V093]");
        }
        boolean scaled = args.length == 5;
        var run = Path.of(args[1]).toAbsolutePath().normalize();
        var v091 = Path.of(args[2]).toRealPath();
        var v092 = Path.of(args[3]).toRealPath();
        var core = Class.forName("genesis.Distillation093");
        switch (args[0]) {
            case "collect" -> {
                var selection = read(v091.resolve("fit/selected.json"));
                Path original = v091.resolve("fit").resolve(selection.required("weights").asText());
                try (var model = open(original, FROZEN)) {
                    Function<int[],float[]> score = model::predict;
                    if (scaled) {
                        var collector = Class.forName("genesis.ScaledFrontier094");
                        invoke(collector, "collect", new Class<?>[] {Path.class, Path.class, Path.class, Path.class, Function.class},
                            run, v091, v092, Path.of(args[4]).toRealPath(), score);
                    } else invoke(core, "collect", new Class<?>[] {Path.class, Path.class, Path.class, Function.class}, run, v091, v092, score);
                }
            }
            case "fit" -> fit(run, v091, core, scaled);
            case "evaluate" -> evaluate(run, scaled ? Class.forName("genesis.ScaledFrontier094") : core);
        }
    }

    private static void fit(Path run, Path archive, Class<?> core, boolean scaled) throws Exception {
        var gate = read(run.resolve("acquisition-gate.json"));
        if (!gate.required("qualified").asBoolean()) return;
        var old = bound(archive.resolve("train.json"), read(archive.resolve("collection.json")).required("trainSeal").asText());
        var selected = read(archive.resolve("fit/selected.json")).required("size").asInt();
        List<JsonNode> oldRows = new ArrayList<>();
        for (int i = 0; i < selected; i++) oldRows.add(old.get(i));
        Collections.shuffle(oldRows, new Random(SEED));
        var replay = items(oldRows.subList(0, 64));
        var training = bound(run.resolve("acquired.json"), gate.required("acquiredSeal").asText());
        var frontier = new ArrayList<JsonNode>();
        training.forEach(row -> { if (row.required("category").asText().equals("C")) frontier.add(row); });
        var teacher = bound(run.resolve("teacher-control.json"), gate.required("teacherSeal").asText());
        var pairs = gate.required("contrastQualified").asBoolean()
            ? pairs(bound(run.resolve("contrast.json"), gate.required("contrastSeal").asText())) : Map.<Key,Integer>of();
        var general = scaled && gate.required("generalQualified").asBoolean()
            ? pairs(bound(run.resolve("general-contrast.json"), gate.required("generalSeal").asText())) : Map.<Key,Integer>of();
        boolean frontierQualified = !scaled || gate.required("frontierQualified").asBoolean();
        var arms = new LinkedHashMap<String,List<Item>>();
        arms.put("replay", items(oldRows.subList(64, 128)));
        arms.put("ordinary", items(training));
        if (frontierQualified) {
            arms.put("frontier", items(frontier));
            if (!pairs.isEmpty()) arms.put("contrast", arms.get("frontier"));
            arms.put("teacher", items(teacher));
        }
        if (!general.isEmpty()) arms.put("general", arms.get("ordinary"));
        double rate = RATE;
        if (scaled) {
            var calibration = Files.createDirectory(run.resolve("rate-calibration"));
            var data = arms.get(frontierQualified ? "frontier" : "ordinary");
            var low = train(run, calibration, core, "calibrate-low", RATE, replay, data, Map.of(), List.of(8)).getFirst();
            var high = train(run, calibration, core, "calibrate-high", 0.00070, replay, data, Map.of(), List.of(8)).getFirst();
            rate = high.validationProved() > low.validationProved() ? 0.00070 : RATE;
            Data.JSON.writeValue(calibration.resolve("selection.json").toFile(), Map.of("chosenRate", rate, "low", low, "high", high));
        }
        var out = Files.createDirectory(run.resolve("update"));
        var checkpoints = new ArrayList<Score>();
        for (var arm : arms.entrySet()) {
            String name = arm.getKey();
            var contrast = name.equals("contrast") ? pairs : name.equals("general") ? general : Map.<Key,Integer>of();
            checkpoints.addAll(train(run, out, core, name, rate, replay, arm.getValue(), contrast, STEPS));
        }
        int chosen = STEPS.getFirst();
        for (int step : STEPS) if (total(checkpoints, step) > total(checkpoints, chosen)) chosen = step;
        final int stop = chosen;
        Data.JSON.writeValue(out.resolve("checkpoints.json").toFile(), checkpoints);
        Data.JSON.writeValue(out.resolve("selected.json").toFile(), Map.of("step", chosen, "original", FROZEN, "rate", rate,
            "checkpoints", checkpoints.stream().filter(c -> c.step() == stop).toList()));
    }

    private static Map<Key,Integer> pairs(JsonNode contrast) throws Exception {
        var pairs = new HashMap<Key,Integer>();
        for (var pair : contrast) {
            int wrong = tokenOrder(pair.required("negative").asText());
            var key = new Key(pair.required("key").asText(), pair.required("offset").asInt());
            Data.require(pairs.putIfAbsent(key, wrong) == null, "More than one contrast pair at a position");
        }
        return Map.copyOf(pairs);
    }

    private static List<Score> train(Path run, Path out, Class<?> core, String arm, double rate, List<Item> replay,
                                     List<Item> treatment, Map<Key,Integer> pairs, List<Integer> steps) throws Exception {
        var checkpoints = new ArrayList<Score>();
        var recipe = new ArrayList<Draw>();
        long elapsed = 0;
        double sum = 0;
        try (var model = open(run.resolve("frozen.weights"), FROZEN, rate)) {
            for (int step = 1; step <= steps.getLast(); step++) {
                var examples = new ArrayList<ProofModel09.Example>(64);
                var negatives = new int[64];
                Arrays.fill(negatives, -1);
                draw(replay, "replay", new Random(SEED + step), Map.of(), examples, negatives, recipe);
                draw(treatment, "treatment", new Random(2L * SEED + step), pairs, examples, negatives, recipe);
                long begin = System.nanoTime();
                double loss = pairs.isEmpty() ? model.loss(examples, true) : model.contrastiveBatch(examples, negatives, 0.20);
                elapsed += System.nanoTime() - begin;
                Data.require(Double.isFinite(loss), "Training produced nonfinite loss");
                sum += loss;
                if (!steps.contains(step)) continue;
                String label = arm + "-s" + step;
                var weights = out.resolve(label + ".weights");
                model.save(weights);
                Function<int[],float[]> score = model::predict;
                int solved = (int)invoke(core, "validate", new Class<?>[] {Path.class, String.class, Function.class}, run, label, score);
                var checkpoint = new Score(arm, step, recipe.size(), (int)recipe.stream().map(Draw::key).distinct().count(),
                    (int)recipe.stream().filter(d -> d.lane().equals("treatment")).map(d -> d.key().statement()).distinct().count(),
                    (int)recipe.stream().filter(d -> d.negative() >= 0).count(),
                    (int)recipe.stream().filter(d -> d.negative() >= 0).map(Draw::key).distinct().count(),
                    solved, sum / step, elapsed, weights.getFileName().toString(), Data.sha(weights));
                checkpoints.add(checkpoint);
                Data.JSON.writeValue(out.resolve(label + ".json").toFile(), checkpoint);
                System.out.printf("%s verified %d %s goals%n", label, solved, arm.startsWith("calibrate-") ? "calibration" : "validation");
            }
        }
        Data.JSON.writeValue(out.resolve(arm + "-draws.json").toFile(), recipe);
        return List.copyOf(checkpoints);
    }

    private static void draw(List<Item> pool, String lane, Random rng, Map<Key,Integer> pairs,
                             List<ProofModel09.Example> values, int[] negative, List<Draw> recipe) {
        if (pool.isEmpty()) throw new IllegalArgumentException("Empty supervision pool");
        for (int i = 0; i < 32; i++) {
            var item = pool.get(rng.nextInt(pool.size()));
            int wrong = pairs.getOrDefault(item.key(), -1);
            negative[values.size()] = wrong;
            values.add(item.example());
            recipe.add(new Draw(item.key(), lane, wrong));
        }
    }

    private static int total(List<Score> scores, int step) {
        return scores.stream().filter(c -> c.step() == step).mapToInt(Score::validationProved).sum();
    }

    private static List<Item> items(Iterable<JsonNode> rows) throws IOException {
        var items = new ArrayList<Item>();
        for (var row : rows) {
            var lesson = row.has("lesson") ? row.required("lesson") : row;
            for (var p : lesson.required("positions")) {
                var example = Data.JSON.treeToValue(p.required("structured"), ProofModel09.Example.class);
                Data.require(Arrays.stream(example.features()).allMatch(f -> f >= 0 && f < WIDTH), "Feature out of range");
                Data.require(Arrays.stream(example.legal()).allMatch(t -> t >= 0 && t < TOKENS), "Illegal grammar mask");
                Data.require(Arrays.stream(example.legal()).anyMatch(t -> t == example.target()), "Teacher outside grammar");
                items.add(new Item(new Key(lesson.required("key").asText(), p.required("offset").asInt()), example));
            }
        }
        return List.copyOf(items);
    }

    private static int tokenOrder(String name) throws ReflectiveOperationException {
        var grammar = Class.forName("genesis.ProofProgram09$Token");
        for (Object token : grammar.getEnumConstants()) {
            var entry = (Enum<?>)token;
            if (entry.name().equals(name)) return entry.ordinal();
        }
        throw new IllegalArgumentException("Unknown token " + name);
    }

    private static void evaluate(Path run, Class<?> core) throws Exception {
        var models = new LinkedHashMap<String,ProofModel09>();
        try {
            models.put("frozen", open(run.resolve("frozen.weights"), FROZEN));
            var selected = run.resolve("update/selected.json");
            if (Files.exists(selected)) {
                for (var item : read(selected).required("checkpoints")) {
                    var entry = Data.JSON.treeToValue(item, Score.class);
                    models.put(entry.arm(), open(run.resolve("update").resolve(entry.weights()), entry.sha256()));
                }
            }
            var predictions = new LinkedHashMap<String,Function<int[],float[]>>();
            models.forEach((name, model) -> predictions.put(name, model::predict));
            invoke(core, "evaluate", new Class<?>[] {Path.class, Map.class}, run, predictions);
        } finally {
            models.values().forEach(ProofModel09::close);
        }
    }

    private static ProofModel09 open(Path weights, String expected) throws IOException {
        return open(weights, expected, RATE);
    }

    private static ProofModel09 open(Path weights, String expected, double rate) throws IOException {
        Data.require(Data.sha(weights).equals(expected), "Checkpoint identity changed");
        var model = new ProofModel09(WIDTH, TOKENS, SEED, 0, rate);
        try {
            model.load(weights);
            return model;
        } catch (IOException | RuntimeException e) {
            model.close();
            throw e;
        }
    }

    private static JsonNode bound(Path path, String hash) throws IOException {
        Data.require(Data.sha(path).equals(hash), "Training data changed: " + path);
        return read(path);
    }

    private static JsonNode read(Path path) throws IOException { return Data.JSON.readTree(path.toFile()); }

    private static Object invoke(Class<?> core, String method, Class<?>[] signature, Object... args) throws Exception {
        try {
            return core.getMethod(method, signature).invoke(null, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            throw e;
        }
    }

    private DistillationFit093() {}
}
