package genesis.learning;

import ai.djl.engine.Engine;
import com.fasterxml.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

public final class Fit013 {
    private static final String PROTOCOL = "3452a2dab1ee7a2a608131b154daec1618ff7bdf125c53d666fa8fe26adbe3d9";
    static final int BATCH = 8, MATCHED = 1536, LAYERS = 4;
    static final long SEED = 130907;
    record Dataset(List<Transformer012.Example> train, List<Transformer012.Example> validation, List<String> vocab,
                   String manifest, int lineages) {}
    record Batch(List<Transformer012.Example> rows, int endSeen) {}
    record Saved(String arm, int parameters, int volume, int step, int uniqueConsumed, long sequenceDraws,
                 long proofTokens, long totalTokens, long fitNanos, double fitLoss, String checkpoint, String hash,
                 Transformer012.Validation validation) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length > 3 || !List.of("1m-10k", "5m-10k", "1m-100k", "5m-100k", "20m-stability",
            "1m-10k-current", "5m-10k-current", "1m-10k-current-seed2").contains(args[1]))
            throw new IllegalArgumentException("Usage: Fit013 RUN ARM [SECONDS_THIS_INVOCATION]");
        var root = Path.of(args[0]).toRealPath();
        var registration = Path.of("V013_FIT_REGISTRATION.md");
        Data.require(Data.sha(registration).equals(PROTOCOL), "Fit registration changed");
        String arm = args[1];
        int seconds = args.length == 3 ? Integer.parseInt(args[2]) : 1800;
        Data.require(seconds > 0 && seconds <= 3000, "Invalid compute allowance");
        boolean small = arm.endsWith("-10k");
        boolean currentSlice = arm.contains("-current");
        boolean stability = arm.equals("20m-stability");
        long seed = arm.endsWith("-seed2") ? 130909 : SEED;
        var supplement = Path.of("V013_VOLUME_CONTROL.md");
        if (currentSlice) Data.require(Data.sha(supplement).equals("698ebe7f4d52636d3c76a9165fb385477a26323265fc249a7dbacaaff381a77a"),
            "Supplemental volume registration changed");
        var dataset = dataset(root, !small, stability ? 4096 : currentSlice ? 10240 : Integer.MAX_VALUE);
        if (!small && !stability && !currentSlice)
            Data.require(dataset.train().size() >= 100_000, "Verified 100K corpus gate closed");
        var folder = Files.createDirectories(root.resolve("fit-" + arm));
        var metadata = folder.resolve("manifest.json");
        int width = arm.startsWith("1m") ? 144 : arm.startsWith("5m") ? 320 : 640;
        var bind = Map.of("arm", arm, "corpus", dataset.manifest(), "volume", dataset.train().size(),
            "width", width, "layers", LAYERS, "batch", BATCH, "seed", seed, "registration", PROTOCOL,
            "device", "PyTorch CPU", "djlVisibleGpus", Engine.getEngine("PyTorch").getGpuCount());
        if (!Files.exists(metadata)) {
            Files.copy(registration, folder.resolve("protocol.md"));
            if (currentSlice) Files.copy(supplement, folder.resolve("volume-control.md"));
            Data.JSON.writeValue(metadata.toFile(), bind);
        } else Data.require(Data.read(metadata).equals(Data.JSON.readTree(Data.JSON.writeValueAsBytes(bind))), "Fit identity changed");
        var epoch = batches(dataset.train(), 0, seed);
        int uniquePass = epoch.size();
        int limit = stability ? 128 : Math.max(uniquePass, MATCHED);
        var validation = Fit012.validation(dataset.validation(), 128);
        var records = new ArrayList<Saved>();
        var progress = folder.resolve("progress.json");
        long oldNanos = 0, draws = 0, proofTokens = 0, allTokens = 0;
        double loss = 0;
        long start = System.nanoTime();
        long deadline = start + seconds * 1_000_000_000L;
        try (var model = new Transformer012(dataset.vocab().size(), width, LAYERS, seed)) {
            if (Files.exists(progress)) {
                records.addAll(List.of(Data.JSON.readValue(progress.toFile(), Saved[].class)));
                var old = records.getLast();
                var stored = folder.resolve(old.checkpoint());
                Data.require(Data.sha(stored).equals(old.hash()), "Optimizer checkpoint changed");
                model.load(stored);
                Data.require(model.updates() == old.step(), "Step counter changed");
                draws = old.sequenceDraws();
                proofTokens = old.proofTokens();
                allTokens = old.totalTokens();
                oldNanos = old.fitNanos();
                loss = old.fitLoss() * old.step();
            } else if (!stability) {
                save(model, folder, progress, records, arm, dataset.train().size(), 0, 0, 0, 0, 0, 0,
                    model.validation(validation));
            }
            int epochIndex = 0;
            int unique = records.isEmpty() ? 0 : records.getLast().uniqueConsumed();
            for (int step = Math.toIntExact(model.updates()) + 1; step <= limit && System.nanoTime() < deadline; step++) {
                int required = (step - 1) / uniquePass;
                if (required != epochIndex) {
                    epoch = batches(dataset.train(), required, seed);
                    epochIndex = required;
                }
                var batch = epoch.get((step - 1) % uniquePass);
                try { loss += model.train(batch.rows()); }
                catch (IllegalStateException failure) {
                    Data.JSON.writeValue(folder.resolve("failure.json").toFile(), Map.of("attemptedUpdate", step, "message", failure.getMessage(),
                        "elapsedNanos", oldNanos + System.nanoTime() - start));
                    throw failure;
                }
                draws += batch.rows().size();
                unique = required > 0 ? dataset.train().size() : batch.endSeen();
                for (var row : batch.rows()) {
                    proofTokens += row.sequence().length - row.proofStart();
                    allTokens += row.sequence().length - 1;
                }
                boolean milestone = step == MATCHED || step == uniquePass || step == limit;
                if (step % 1024 == 0 || milestone) {
                    var metrics = milestone ? model.validation(validation) : null;
                    save(model, folder, progress, records, arm, dataset.train().size(),
                        unique, draws, proofTokens, allTokens,
                        oldNanos + System.nanoTime() - start, loss / step, metrics);
                }
            }
            if (model.updates() > 0 && (records.isEmpty() || model.updates() > records.getLast().step())) {
                save(model, folder, progress, records, arm, dataset.train().size(), unique, draws, proofTokens, allTokens,
                    oldNanos + System.nanoTime() - start, loss / model.updates(), null);
            }
            if (model.updates() == limit) {
                if (stability) {
                    try (var restored = new Transformer012(dataset.vocab().size(), width, LAYERS, seed)) {
                        restored.load(folder.resolve(records.getLast().checkpoint()));
                        Data.require(restored.updates() == limit, "Stability reload update mismatch");
                    }
                }
                Data.JSON.writeValue(folder.resolve("complete.json").toFile(), Map.of("updates", limit, "firstPass", uniquePass,
                    "stabilityOnly", stability, "scientificOpened", false));
            }
        }
    }

    private static List<Batch> batches(List<Transformer012.Example> examples, int epoch, long seed) {
        var order = new ArrayList<List<Transformer012.Example>>();
        var groups = new TreeMap<Integer,List<Transformer012.Example>>();
        for (var row : examples) groups.computeIfAbsent(row.sequence().length / 12, ignored -> new ArrayList<>()).add(row);
        var random = new Random(seed + 1009L * epoch);
        for (var group : groups.values()) {
            Collections.shuffle(group, random);
            for (int i = 0; i < group.size(); i += BATCH)
                order.add(List.copyOf(group.subList(i, Math.min(i + BATCH, group.size()))));
        }
        Collections.shuffle(order, random);
        var result = new ArrayList<Batch>();
        int seen = 0;
        for (var batch : order) { seen += batch.size(); result.add(new Batch(batch, seen)); }
        return result;
    }

    static Dataset dataset(Path root, boolean scale, boolean bounded) throws Exception {
        return dataset(root, scale, bounded ? 4096 : Integer.MAX_VALUE);
    }

    private static Dataset dataset(Path root, boolean scale, int limit) throws Exception {
        var earlier = Path.of("runs/v012-scale").toRealPath();
        var source = scale ? root : earlier;
        var vocab = new ArrayList<String>();
        Data.read(earlier.resolve("vocabulary.json")).forEach(node -> vocab.add(node.asText()));
        var ids = new HashMap<String,Integer>();
        for (int i = 0; i < vocab.size(); i++) ids.put(vocab.get(i), i);
        var train = new ArrayList<Transformer012.Example>();
        var validation = new ArrayList<Transformer012.Example>();
        var selected = new HashSet<String>();
        var current = source.resolve("factory-summary.json");
        var snapshot = Data.read(current);
        var validationSnapshot = Data.read(root.resolve("factory-summary.json"));
        var lineage = read(root, validationSnapshot, "validation", ids, selected, validation, 2_048);
        Data.require(lineage >= 4 && validation.size() >= 512, "Development validation not ready");
        lineage = read(source, snapshot, "train", ids, selected, train, limit);
        return new Dataset(List.copyOf(train), List.copyOf(validation), List.copyOf(vocab), Data.sha(current), lineage);
    }

    private static int read(Path root, JsonNode summary, String role, Map<String,Integer> ids, HashSet<String> seen,
                            List<Transformer012.Example> selected, int limit) throws Exception {
        int lineages = 0;
        var authenticated = new HashMap<String,String>();
        for (var shard : summary.required("shards")) {
            var spec = shard.has("site") ? shard.required("site") : shard.required("schedule");
            if (!spec.required("role").asText().equals(role)) continue;
            var payload = root.resolve(shard.required("rows").asText());
            Data.require(Data.sha(payload).equals(shard.required("digest").asText()), "Unsealed training rows");
            lineages++;
            for (var row : Data.read(payload)) {
                var audit = row.required("audit");
                Data.require(audit.required("status").asText().equals("VERIFIED") && audit.required("axioms").isEmpty() &&
                    audit.required("forbidden").isEmpty(), "Proof roots have an invalid receipt");
                String source = row.required("source").asText();
                String digest = authenticated.get(source);
                if (digest == null) { digest = Data.sha(root.resolve(source)); authenticated.put(source, digest); }
                Data.require(digest.equals(row.required("sourceHash").asText()), "Native source changed before fit");
                if (!seen.add(row.required("key").asText())) continue;
                var context = row.required("context");
                var program = row.required("program");
                int[] sequence = new int[context.size() + program.size() + 1];
                int cursor = 0;
                for (var node : context) sequence[cursor++] = ids.get(node.asText());
                for (var node : program) sequence[cursor++] = ids.get(node.asText());
                sequence[cursor] = ids.get("EOS");
                selected.add(new Transformer012.Example(sequence, context.size(), spec.required("environment").asText(),
                    row.required("mechanism").asText(), row.required("level").asInt(), row.required("id").asText()));
                if (selected.size() >= limit) return lineages;
            }
        }
        return lineages;
    }

    private static void save(Transformer012 model, Path folder, Path progress, List<Saved> records, String arm, int volume,
                             int unique, long draws, long proof, long tokens, long nanos, double loss,
                             Transformer012.Validation metrics) throws Exception {
        var file = folder.resolve("step-" + model.updates() + ".weights");
        if (!Files.exists(file)) model.save(file);
        else {
            var replay = Files.createTempDirectory(folder, "recovery-").resolve("weights.bin");
            model.save(replay);
            Data.require(Data.sha(replay).equals(Data.sha(file)), "Orphan checkpoint differs");
        }
        var state = new Saved(arm, model.count(), volume, Math.toIntExact(model.updates()), unique, draws, proof, tokens,
            nanos, loss, file.getFileName().toString(), Data.sha(file), metrics);
        records.add(state);
        var tmp = Files.createTempFile(folder, "fit-", ".tmp");
        Data.JSON.writeValue(tmp.toFile(), records);
        Files.move(tmp, progress, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        if (metrics != null) System.out.println(state);
    }

    private Fit013() {}
}
