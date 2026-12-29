package genesis;

import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

/** Feasibility writer for lossless, independently checked new proof shards. */
public final class Fresh015 {
    private static final String REGISTRATION = "8fde809207dd4f5eb9c9f10387a37ae32a8da8d6845571e87647bf02432cc9af";
    record Stored(Factory013.Commit verification, Map<String,Storage015.ObjectRef> files) {}
    record Verified(Path scratch, Factory013.Commit result) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: Fresh015 RUN");
        Factory012.check(Path.of("V015_FRESH_TRANCHE.md"), REGISTRATION);
        var run = Path.of(args[0]).toRealPath();
        var out = Files.createDirectories(run.resolve("fresh"));
        try (var channel = FileChannel.open(out.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock == null) throw new IllegalStateException("Fresh writer already active");
            execute(run, out);
        }
    }

    private static void execute(Path run, Path out) throws Exception {
        Files.createDirectories(out.resolve("objects"));
        Files.createDirectories(out.resolve("commits"));
        var corpus = run.resolve("corpus");
        var manifest = corpus.resolve("manifest.json");
        var sourceHash = Curriculum.sha(manifest);
        var registration = out.resolve("registration.json");
        var bind = Map.of("corpus", sourceHash, "protocol", REGISTRATION, "seed", 155803, "lineages", 16);
        if (!Files.exists(registration)) Storage015.commit(registration, bind);
        else if (!JsonFiles.JSON.readTree(registration.toFile()).equals(JsonFiles.JSON.valueToTree(bind)))
            throw new IllegalStateException("Fresh corpus identity changed");
        var begin = System.nanoTime();
        var seen = new HashSet<String>();
        for (var item : JsonFiles.JSON.readTree(manifest.toFile()).required("shards")) {
            var digest = item.required("rows").required("digest").asText();
            try (var input = new GZIPInputStream(Files.newInputStream(Storage015.object(corpus, digest)))) {
                for (var row : JsonFiles.JSON.readTree(input)) seen.add(row.required("key").asText());
            }
        }
        var commits = new ArrayList<Stored>();
        var missing = new ArrayList<Factory013.Site>();
        var objects = new HashMap<String,Storage015.ObjectRef>();
        var rng = new SplittableRandom(155803);
        for (int i = 0; i < 16; i++) {
            boolean fold = i % 4 == 0;
            var site = new Factory013.Site("fresh-%02d".formatted(i), "train", fold ? "fold" : "mixed", i,
                Math.floorMod(31 + i * 19, fold ? 48 : 64), rng.nextLong(), 512);
            var marker = out.resolve("commits/" + site.id() + ".json");
            if (!Files.exists(marker)) {
                missing.add(site);
                continue;
            }
            var restored = JsonFiles.JSON.readValue(marker.toFile(), Stored.class);
            if (!restored.verification().site().equals(site)) throw new IllegalStateException("Fresh lineage changed");
            for (var object : restored.files().values()) if (!objects.containsKey(object.digest())) {
                Storage015.verify(Storage015.object(out, object.digest()), object.digest());
                objects.put(object.digest(), object);
            }
            var keyHash = restored.files().get(restored.verification().keys()).digest();
            try (var input = new GZIPInputStream(Files.newInputStream(Storage015.object(out, keyHash)));
                 var reader = new java.io.BufferedReader(new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8))) {
                for (String line; (line = reader.readLine()) != null;) if (!seen.add(line))
                    throw new IllegalStateException("Fresh root duplicate");
            }
            commits.add(restored);
        }
        if (missing.isEmpty() && Files.exists(out.resolve("summary.json"))) return;
        long previous = Files.exists(out.resolve("summary.json")) ?
            JsonFiles.JSON.readTree(out.resolve("summary.json").toFile()).required("wallNanos").asLong() : 0;
        try (var workers = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < missing.size(); i += 2) {
                if (previous + System.nanoTime() - begin > 25L * 60 * 1_000_000_000L ||
                    Files.getFileStore(out).getUsableSpace() < (2L << 30) + (64L << 20)) break;
                var requests = new ArrayList<java.util.concurrent.Future<Verified>>();
                for (var site : missing.subList(i, Math.min(i + 2, missing.size()))) {
                    var item = Factory013.prepare(site, seen, true);
                    var scratch = Files.createTempDirectory(out, "uncommitted-");
                    requests.add(workers.submit(() -> new Verified(scratch, Factory013.verify(scratch, item, 90_000))));
                }
                for (var task : requests) {
                    var next = task.get();
                    var files = new TreeMap<String,Storage015.ObjectRef>();
                    try (var walk = Files.walk(next.scratch())) {
                        for (var file : walk.filter(Files::isRegularFile).sorted().toList()) {
                            var digest = Curriculum.sha(file);
                            files.put(next.scratch().relativize(file).toString(), Storage015.pack(out, file, digest, objects));
                        }
                    }
                    var stored = new Stored(next.result(), files);
                    Storage015.commit(out.resolve("commits/" + next.result().site().id() + ".json"), stored);
                    commits.add(stored);
                    // Only the private staging data just committed losslessly are reclaimed.
                    try (var walk = Files.walk(next.scratch())) {
                        for (var file : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
                    }
                }
                summary(out, commits, objects, previous + System.nanoTime() - begin);
                System.out.printf("Committed %,d fresh roots%n", commits.stream().mapToInt(c -> c.verification().roots()).sum());
            }
        }
        summary(out, commits, objects, previous + System.nanoTime() - begin);
    }

    private static void summary(Path out, List<Stored> commits, Map<String,Storage015.ObjectRef> objects, long wall) throws Exception {
        Storage015.commit(out.resolve("summary.json"), Map.of("shards", commits.size(),
            "roots", commits.stream().mapToInt(c -> c.verification().roots()).sum(),
            "proofTokens", commits.stream().mapToLong(c -> c.verification().programTokens()).sum(), "wallNanos", wall,
            "originalBytes", objects.values().stream().mapToLong(Storage015.ObjectRef::bytes).sum(),
            "compressedBytes", objects.values().stream().mapToLong(Storage015.ObjectRef::compressedBytes).sum()));
    }

    private Fresh015() {}
}
