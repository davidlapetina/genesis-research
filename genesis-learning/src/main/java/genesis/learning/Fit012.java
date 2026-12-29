package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class Fit012 {
    static final int WIDTH = 144, LAYERS = 4;
    static final long SEED = 120679;
    private static final String REGISTRATION = "5181d624cfedfe2cbe98ed2060ffc31fad0dd633e9c170b2ad4828ee118fc8e9";
    private static final List<Integer> MILESTONES = List.of(0, 256, 1024, 3072);
    record Saved(String arm, int step, int parameters, int volume, double meanTrainingLoss, double window,
                 long fitNanos, long sequences, String checkpoint, String hash, Transformer012.Validation validation) {}
    record Dataset(List<String> vocabulary, List<Transformer012.Example> train, List<Transformer012.Example> validation,
                   int lineages, List<String> mechanisms, String factoryDigest) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || args.length == 2 && !List.of("smoke", "small", "full").contains(args[1]))
            throw new IllegalArgumentException("Usage: Fit012 RUN [smoke|small|full]");
        Path root = Path.of(args[0]).toRealPath();
        Dataset dataset = dataset(root);
        if (args.length == 2 && args[1].equals("smoke")) {
            try (var model = new Transformer012(dataset.vocabulary().size(), WIDTH, LAYERS, SEED)) {
                for (int step = 0; step < 3; step++)
                    System.out.println("Smoke loss " + model.train(dataset.validation().subList(4 * step, 4 * (step + 1))));
                System.out.println(model.validation(dataset.validation().subList(0, 8)));
            }
            return;
        }
        Data.require(dataset.train().size() >= 2_000 && dataset.lineages() >= 16 && dataset.validation().size() >= 192 &&
            dataset.mechanisms().size() >= 3, "Proof corpus gate closed");
        var protocol = Path.of("V012_TRAINING_REGISTRATION.md");
        Data.require(Data.sha(protocol).equals(REGISTRATION), "Fit registration changed");
        Path out = Files.createDirectories(root.resolve("fit"));
        var registered = out.resolve("manifest.json");
        var expected = new LinkedHashMap<String,Object>();
        expected.put("registration", REGISTRATION);
        expected.put("factory", dataset.factoryDigest());
        expected.put("vocabulary", dataset.vocabulary().size());
        expected.put("train", dataset.train().size());
        expected.put("validation", dataset.validation().size());
        expected.put("layers", LAYERS);
        expected.put("width", WIDTH);
        expected.put("batch", 4);
        expected.put("seed", SEED);
        expected.put("milestones", MILESTONES);
        if (!Files.exists(registered)) {
            Files.copy(protocol, out.resolve("protocol.md"));
            Data.JSON.writeValue(registered.toFile(), expected);
        } else Data.require(Data.read(registered).equals(Data.JSON.readTree(Data.JSON.writeValueAsBytes(expected))),
            "Training manifest changed");
        var train = new ArrayList<>(dataset.train());
        java.util.Collections.shuffle(train, new Random(SEED));
        var validation = validation(dataset.validation(), 128);
        final long deadline = System.nanoTime() + 20 * 60_000_000_000L;
        var arms = args.length == 2 ? List.of(args[1]) : List.of("small", "full");
        for (String arm : arms) {
            var selected = new ArrayList<>(arm.equals("small") ? train.subList(0, 2_000) : train);
            selected.sort(Comparator.comparingInt(Transformer012.Example::level));
            fit(out, arm, selected, validation, dataset.vocabulary().size(), deadline);
        }
    }

    private static void fit(Path output, String arm, List<Transformer012.Example> pool,
                            List<Transformer012.Example> validation, int vocabulary, long deadline) throws Exception {
        var folder = Files.createDirectories(output.resolve(arm));
        var progress = folder.resolve("progress.json");
        var records = new ArrayList<Saved>();
        try (var model = new Transformer012(vocabulary, WIDTH, LAYERS, SEED)) {
            double proportion = .55;
            double loss = 0;
            long previousNanos = 0;
            if (Files.exists(progress)) {
                var old = Data.JSON.readValue(progress.toFile(), Saved[].class);
                records.addAll(List.of(old));
                var last = records.getLast();
                var checkpoint = folder.resolve(last.checkpoint());
                Data.require(Data.sha(checkpoint).equals(last.hash()), "Checkpoint digest drift");
                model.load(checkpoint);
                Data.require(model.updates() == last.step(), "Checkpoint update counter drift");
                proportion = last.window();
                loss = last.meanTrainingLoss() * last.step();
                previousNanos = last.fitNanos();
            } else {
                save(folder, progress, model, records, arm, pool.size(), 0, 0, proportion, validation);
            }
            long start = System.nanoTime();
            for (int step = Math.toIntExact(model.updates()) + 1; step <= MILESTONES.getLast() && System.nanoTime() < deadline; step++) {
                var random = new Random(SEED ^ (step * 1_000_003L));
                var batch = new ArrayList<Transformer012.Example>(4);
                for (int row = 0; row < 4; row++) {
                    int window = row == 3 ? pool.size() : Math.max(1, (int)(pool.size() * proportion));
                    batch.add(pool.get(random.nextInt(window)));
                }
                loss += model.train(batch);
                if (step % 256 == 0) {
                    var metrics = MILESTONES.contains(step) ? model.validation(validation) : null;
                    if (metrics != null && metrics.proofCorrect() >= .55 * metrics.proofTokens())
                        proportion = Math.min(1, proportion + .25);
                    save(folder, progress, model, records, arm, pool.size(), loss / step,
                        previousNanos + System.nanoTime() - start, proportion, metrics);
                }
            }
        }
    }

    private static void save(Path folder, Path progress, Transformer012 model, List<Saved> records, String arm,
                             int volume, double loss, long elapsed, double window, List<Transformer012.Example> validation) throws Exception {
        save(folder, progress, model, records, arm, volume, loss, elapsed, window, model.validation(validation));
    }

    private static void save(Path folder, Path progress, Transformer012 model, List<Saved> records, String arm,
                             int volume, double loss, long elapsed, double window, Transformer012.Validation validation) throws Exception {
        var weights = folder.resolve("step-" + model.updates() + ".weights");
        if (Files.exists(weights)) {
            // Confirm an atomically written checkpoint left behind before the progress update.
            var replay = Files.createTempDirectory(folder, "recovery-").resolve("recomputed.weights");
            model.save(replay);
            Data.require(Data.sha(replay).equals(Data.sha(weights)), "Orphan checkpoint differs from deterministic replay");
        } else model.save(weights);
        var row = new Saved(arm, Math.toIntExact(model.updates()), model.count(), volume, loss, window, elapsed,
            model.updates() * 4, weights.getFileName().toString(), Data.sha(weights), validation);
        records.add(row);
        var temp = Files.createTempFile(folder, "progress-", ".tmp");
        Data.JSON.writeValue(temp.toFile(), records);
        Files.move(temp, progress, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        if (validation != null) System.out.println(row);
    }

    static List<Transformer012.Example> validation(List<Transformer012.Example> samples, int limit) {
        var result = new ArrayList<Transformer012.Example>();
        for (String env : List.of("fold", "mixed")) {
            var rows = new ArrayList<>(samples.stream().filter(r -> r.environment().equals(env)).toList());
            java.util.Collections.shuffle(rows, new Random(SEED));
            result.addAll(rows.subList(0, Math.min(limit / 2, rows.size())));
        }
        return result;
    }

    static Dataset dataset(Path root) throws Exception {
        var vocabulary = new ArrayList<String>();
        Data.read(root.resolve("vocabulary.json")).forEach(n -> vocabulary.add(n.asText()));
        var ids = new HashMap<String,Integer>();
        for (int i = 0; i < vocabulary.size(); i++) ids.put(vocabulary.get(i), i);
        var train = new ArrayList<Transformer012.Example>();
        var validation = new ArrayList<Transformer012.Example>();
        var mechanism = new java.util.TreeSet<String>();
        var seen = new HashSet<String>();
        Path summary = root.resolve("factory-summary.json");
        var source = Data.read(summary);
        int lineage = 0;
        // The validation keys are reserved first. Duplicate keys cannot cross into training.
        for (String role : List.of("validation", "train")) {
            for (var shard : source.required("shards")) {
                var spec = shard.required("schedule");
                if (!spec.required("role").asText().equals(role)) continue;
                if (role.equals("train")) lineage++;
                var file = root.resolve(shard.required("rows").asText());
                Data.require(Data.sha(file).equals(shard.required("digest").asText()), "Unsealed training shard");
                for (var row : Data.read(file)) {
                    var audit = row.required("audit");
                    Data.require(audit.required("status").asText().equals("VERIFIED") && audit.required("axioms").isEmpty() &&
                        audit.required("forbidden").isEmpty(), "Training source was not audited");
                    if (!seen.add(row.required("key").asText())) continue;
                    var ctx = row.required("context");
                    var program = row.required("program");
                    int[] sequence = new int[ctx.size() + program.size() + 1];
                    int cursor = 0;
                    for (var node : ctx) sequence[cursor++] = ids.get(node.asText());
                    for (var token : program) sequence[cursor++] = ids.get(token.asText());
                    sequence[cursor] = ids.get("EOS");
                    String family = row.required("mechanism").asText();
                    int level = row.required("primitiveSteps").asInt() + 2 * row.required("binderDepth").asInt() +
                        program.size() / 8 + Math.min(5, audit.required("dependencies").size());
                    var datum = new Transformer012.Example(sequence, ctx.size(), spec.required("environment").asText(), family,
                        level, row.required("id").asText());
                    if (role.equals("train")) { train.add(datum); mechanism.add(family); }
                    else validation.add(datum);
                }
            }
        }
        return new Dataset(List.copyOf(vocabulary), List.copyOf(train), List.copyOf(validation), lineage,
            List.copyOf(mechanism), Data.sha(summary));
    }

    private Fit012() {}
}
