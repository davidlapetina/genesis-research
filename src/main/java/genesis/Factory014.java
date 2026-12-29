package genesis;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.Executors;

/** Resumable scaling of the existing audited v0.13 factory. */
public final class Factory014 {
    static final String PROTOCOL = "12a52e60e36644cd737766071854caaebe07f52a20dc01c58777b2eb9f5cbb1d";
    private static final long GIB = 1L << 30;

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: Factory014 RUN ROOT_LIMIT");
        int target = Integer.parseInt(args[1]);
        if (target < 512 || target > 1_000_000) throw new IllegalArgumentException("Invalid target");
        Path root = Files.createDirectories(Path.of(args[0])).toRealPath();
        try (var channel = FileChannel.open(root.resolve("factory.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Another factory invocation is active");
            execute(root, target);
        }
    }

    private static void execute(Path root, int requested) throws Exception {
        var protocol = Path.of("V014_RESEARCH_PROTOCOL.md");
        Factory012.check(protocol, PROTOCOL);
        var verifier = ObservationStudy.verifier();
        var prior = Path.of("runs/v013-scale");
        var historical = Path.of("runs/v012-scale");
        var gate = root.resolve("factory-registration.json");
        var identity = Map.of("protocol", PROTOCOL, "v013", Curriculum.sha(prior.resolve("factory-summary.json")),
            "v012", Curriculum.sha(historical.resolve("factory-summary.json")), "lean", verifier.binaryHash(),
            "core", verifier.coreHash(), "seed", 140231, "workers", 4, "reserve", 149901);
        var bound = JsonFiles.JSON.readTree(JsonFiles.JSON.writeValueAsBytes(identity));
        if (Files.exists(gate)) {
            if (!JsonFiles.JSON.readTree(gate.toFile()).equals(bound)) throw new IOException("Factory registration drift");
        } else JsonFiles.write(gate, identity);
        if (requested > 100_000) {
            Factory012.check(Path.of("V014_SCALING_TRANCHE.md"),
                "94451b4016c2922f4a039e45d43bb7d7bd157ff51361a36bc35f4997950170bf");
            var qualification = root.resolve("continuation-qualified.json");
            if (!Files.isRegularFile(qualification))
                throw new IOException("Million-root tranche requires documented diversity and resource qualification");
            var decision = JsonFiles.JSON.readTree(qualification.toFile());
            if (!decision.required("approved").asBoolean() &&
                (requested > 250_000 || !decision.required("localApproved").asBoolean()))
                throw new IOException("Requested continuation gate closed");
            Factory012.check(root.resolve("tranche-100k.json"), decision.required("trancheDigest").asText());
            if (Files.getFileStore(root).getUsableSpace() < 5 * GIB)
                throw new IOException("Reserved storage gate closed");
        }

        var seen = new HashSet<String>();
        for (var dir : List.of(historical, prior)) {
            for (var shard : JsonFiles.JSON.readTree(dir.resolve("factory-summary.json").toFile()).required("shards")) {
                if (shard.has("keys")) {
                    var keys = dir.resolve(shard.required("keys").asText());
                    Factory012.check(keys, shard.required("keyDigest").asText());
                    seen.addAll(Files.readAllLines(keys));
                } else {
                    var rows = dir.resolve(shard.required("rows").asText());
                    Factory012.check(rows, shard.required("digest").asText());
                    for (var row : JsonFiles.JSON.readTree(rows.toFile())) seen.add(row.required("key").asText());
                }
            }
        }
        var commits = new ArrayList<Factory013.Commit>();
        var missing = new ArrayList<Factory013.Site>();
        var seeds = new SplittableRandom(140231);
        for (int index = 0; index < 2048; index++) {
            boolean fold = index % 4 == 0;
            var site = new Factory013.Site("scale-%04d".formatted(index), "train", fold ? "fold" : "mixed",
                index, Math.floorMod(13 + index * 19 + index / 4, fold ? 48 : 64), seeds.nextLong(), 512);
            var marker = root.resolve("lineages").resolve(site.id()).resolve("commit.json");
            if (!Files.exists(marker)) {
                missing.add(site);
                continue;
            }
            var committed = JsonFiles.JSON.readValue(marker.toFile(), Factory013.Commit.class);
            if (!site.equals(committed.site())) throw new IOException("Scale lineage changed");
            Factory012.check(root.resolve(committed.rows()), committed.digest());
            Factory012.check(root.resolve(committed.basis()), committed.basisDigest());
            Factory012.check(root.resolve(committed.dependencies()), committed.dependencyDigest());
            var keys = root.resolve(committed.keys());
            Factory012.check(keys, committed.keyDigest());
            for (var key : Files.readAllLines(keys)) if (!seen.add(key)) throw new IOException("Repeated root " + key);
            commits.add(committed);
        }

        long roots = commits.stream().mapToLong(Factory013.Commit::roots).sum();
        var summary = root.resolve("factory-summary.json");
        if (roots >= requested && Files.exists(summary) &&
            JsonFiles.JSON.readTree(summary.toFile()).required("roots").asLong() == roots) {
            System.out.printf("Verified existing inventory of %,d roots without changing its manifest%n", roots);
            return;
        }
        long started = System.nanoTime();
        long historicalWall = Files.exists(summary) ?
            JsonFiles.JSON.readTree(summary.toFile()).path("wallNanos").asLong() : 0;
        long remaining = Math.min(45L * 60, Math.max(0, 150L * 60 - historicalWall / 1_000_000_000L));
        try (var workers = Executors.newFixedThreadPool(4)) {
            for (int offset = 0; offset < missing.size() && roots < requested; offset += 4) {
                if (Files.getFileStore(root).getUsableSpace() < 5 * GIB + 96 * (1L << 20) ||
                    System.nanoTime() - started > remaining * 1_000_000_000L) break;
                var wave = new ArrayList<java.util.concurrent.Future<Factory013.Commit>>();
                for (var site : missing.subList(offset, Math.min(missing.size(), offset + 4))) {
                    var prepared = Factory013.prepare(site, seen, true);
                    wave.add(workers.submit(() -> Factory013.verify(root, prepared)));
                }
                for (var result : wave) {
                    var shard = result.get();
                    commits.add(shard);
                    roots += shard.roots();
                }
                checkpoint(root, commits, roots, requested, historicalWall + System.nanoTime() - started);
                System.out.printf("Verified roots %d, shards %d%n", roots, commits.size());
            }
        }
        checkpoint(root, commits, roots, requested, historicalWall + System.nanoTime() - started);
    }

    private static void checkpoint(Path root, List<Factory013.Commit> commits, long roots, int target, long wall) throws IOException {
        var temp = Files.createTempFile(root, "summarize-", ".tmp");
        JsonFiles.write(temp, Map.of("shards", commits, "roots", roots, "target", target, "wallNanos", wall,
            "bytes", commits.stream().mapToLong(Factory013.Commit::bytes).sum(), "finalOpened", false));
        Files.move(temp, root.resolve("factory-summary.json"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private Factory014() {}
}
