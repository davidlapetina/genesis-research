package genesis.learning;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Prospective fixed-data scale comparison and separately labeled hardware profile. */
public final class Capacity012 {
    private static final String REGISTRATION = "9a58f6c3458a2adc0d80d164f337da86adcb820b01671cb44c5a9396db10ed90";
    record Result(String arm, long updates, int parameters, long nanos, double fitLoss, double window,
                  Transformer012.Validation validation, String checkpoint, String hash, long bytes) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !List.of("5m", "20m-profile").contains(args[1]))
            throw new IllegalArgumentException("Usage: Capacity012 RUN 5m|20m-profile");
        var root = Path.of(args[0]).toRealPath();
        var source = Path.of("V012_CAPACITY_REGISTRATION.md");
        Data.require(Data.sha(source).equals(REGISTRATION), "Capacity registration changed");
        var base = Fit012.dataset(root);
        var fit = Data.read(root.resolve("fit/manifest.json"));
        Data.require(base.factoryDigest().equals(fit.required("factory").asText()), "Capacity pool changed");
        boolean profile = args[1].equals("20m-profile");
        int width = profile ? 640 : 320;
        int target = profile ? 32 : 3072;
        var folder = Files.createDirectories(root.resolve("capacity-" + args[1]));
        if (!Files.exists(folder.resolve("registration.md"))) Files.copy(source, folder.resolve("registration.md"));
        var train = new ArrayList<>(base.train());
        java.util.Collections.shuffle(train, new Random(Fit012.SEED));
        train.sort(Comparator.comparingInt(Transformer012.Example::level));
        var validation = Fit012.validation(base.validation(), 128);
        var progress = folder.resolve("progress.json");
        var entries = new ArrayList<Result>();
        long began = System.nanoTime();
        long deadline = began + 10 * 60_000_000_000L;
        try (var model = new Transformer012(base.vocabulary().size(), width, Fit012.LAYERS, Fit012.SEED)) {
            long previousNanos = 0;
            double loss = 0, window = .55;
            if (Files.exists(progress)) {
                entries.addAll(List.of(Data.JSON.readValue(progress.toFile(), Result[].class)));
                var last = entries.getLast();
                var checkpoint = folder.resolve(last.checkpoint());
                Data.require(Data.sha(checkpoint).equals(last.hash()), "Capacity checkpoint changed");
                model.load(checkpoint);
                previousNanos = last.nanos();
                loss = last.fitLoss() * last.updates();
                window = last.window();
            }
            if (entries.isEmpty() && !profile) save(folder, progress, entries, model, args[1], 0, 0, window,
                model.validation(validation));
            if (profile && !Files.exists(folder.resolve("diagnostic-retry.json"))) {
                var forward = model.validation(validation.subList(0, 8));
                Data.JSON.writeValue(folder.resolve("diagnostic-retry.json").toFile(), Map.of("initialForward", forward,
                    "parameters", model.count(), "intent", "Diagnose the initial nonfinite training failure without changing the registered shape"));
            }
            for (int step = Math.toIntExact(model.updates()) + 1; step <= target && System.nanoTime() < deadline; step++) {
                var rng = new Random(Fit012.SEED ^ step * 1_000_003L);
                var batch = new ArrayList<Transformer012.Example>();
                for (int i = 0; i < 4; i++) {
                    int available = i == 3 ? train.size() : (int)(train.size() * window);
                    batch.add(train.get(rng.nextInt(available)));
                }
                try {
                    loss += model.train(batch);
                } catch (IllegalStateException error) {
                    Data.JSON.writeValue(folder.resolve("outcome.json").toFile(), Map.of("profileOnly", profile,
                        "targetUpdates", target, "actualUpdates", model.updates(), "status", "FIT_FAILED",
                        "failure", error.getMessage(), "evaluationOpened", false));
                    throw error;
                }
                if (step % 256 == 0 || step == target) {
                    var metrics = !profile && List.of(256, 1024, 3072).contains(step) ? model.validation(validation) : null;
                    if (metrics != null && metrics.proofCorrect() >= .55 * metrics.proofTokens()) window = Math.min(1, window + .25);
                    save(folder, progress, entries, model, args[1], previousNanos + System.nanoTime() - began, loss / step, window, metrics);
                }
            }
        }
        Data.JSON.writeValue(folder.resolve("outcome.json").toFile(), Map.of("profileOnly", profile, "targetUpdates", target,
            "actualUpdates", entries.isEmpty() ? 0 : entries.getLast().updates(), "evaluationOpened", false));
    }

    private static void save(Path folder, Path progress, List<Result> entries, Transformer012 model, String arm,
                             long nanos, double loss, double window, Transformer012.Validation validation) throws Exception {
        var weights = folder.resolve("step-" + model.updates() + ".weights");
        if (!Files.exists(weights)) model.save(weights);
        else {
            var replay = Files.createTempDirectory(folder, "recovery-").resolve("weights.bin");
            model.save(replay);
            Data.require(Data.sha(replay).equals(Data.sha(weights)), "Orphan capacity checkpoint differs");
        }
        var result = new Result(arm, model.updates(), model.count(), nanos, loss, window, validation, weights.getFileName().toString(),
            Data.sha(weights), Files.size(weights));
        entries.add(result);
        var temp = Files.createTempFile(folder, "progress-", ".tmp");
        Data.JSON.writeValue(temp.toFile(), entries);
        Files.move(temp, progress, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        if (validation != null || arm.endsWith("profile")) System.out.println(result);
    }

    private Capacity012() {}
}
