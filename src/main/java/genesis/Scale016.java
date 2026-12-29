package genesis;

import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.concurrent.Executors;

/** Compressed proof factory with a deterministic lineage schedule and immutable attempt receipts. */
public final class Scale016 {
    private static final int GOAL = 65_536;
    private static final int QUOTA = 512;
    private static final int WORKERS = 3;
    private static final long CAP = 7_200_000_000_000L;
    private static final String EXTENSION = "ccc3a6d98bff8131d91e5fa69c8c530215199e9b2f37d7ff30564111d4c796d6";
    record Recorded(int site, int attempt, String status, long nanos, long sessionNanos, String detail) {}
    record Verified(Path scratch, Factory013.Commit result, String failure, long nanos) {}
    record Job(Factory013.Prepared draft, int attempt, Path scratch, java.util.concurrent.Future<Verified> result) {}
    record Plan(String folder, int roots, long seed, long cap, boolean extension) {}

    public static void main(String[] args) throws Exception {
        Panel016.registration();
        long started = System.nanoTime();
        var run = Path.of(args[0]).toRealPath();
        if (args.length > 2 || args.length == 2 && !args[1].equals("million")) throw new IllegalArgumentException("Unknown stage");
        var plan = args.length == 1 ? new Plan("scaling", GOAL, 160803, CAP, false) : qualify(run);
        var dir = Files.createDirectories(run.resolve(plan.folder()));
        try (var channel = FileChannel.open(dir.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock == null) throw new IllegalStateException("Scaling already active");
            execute(run, dir, plan, started);
        }
    }

    private static Plan qualify(Path run) throws Exception {
        Factory012.check(Path.of("V016_SCALE_EXTENSION.md"), EXTENSION);
        var parent = run.resolve("scaling");
        var summary = JsonFiles.JSON.readTree(parent.resolve("summary.json").toFile());
        var keys = new HashSet<String>();
        var diversity = new Diversity();
        int failures = 0, attempts = 0;
        try (var files = Files.list(parent.resolve("attempts"))) {
            for (var file : files.toList()) {
                attempts++;
                if (!JsonFiles.JSON.readTree(file.toFile()).required("status").asText().equals("VERIFIED")) failures++;
            }
        }
        int sites = restore(parent, keys, new HashMap<>(), diversity).size();
        boolean pass = summary.required("status").asText().equals("TRANCHE_COMPLETE") && diversity.roots >= 64_000 &&
            diversity.roots == summary.required("roots").asInt() && sites >= 100 && diversity.qualified() &&
            summary.required("rootsPerSecond").asDouble() >= 30 && failures * 100 <= attempts * 15L;
        Storage015.commit(run.resolve("scaling-qualification.json"), Map.of("qualified", pass, "sites", sites,
            "failures", failures, "attempts", attempts, "protocol", EXTENSION,
            "tranche", Curriculum.sha(parent.resolve("summary.json")), "diversity", diversity.describe()));
        if (!pass) throw new IllegalStateException("The million-root extension gate did not qualify");
        return new Plan("scaling-million", 1_000_000 - 343_410 - diversity.roots, 160907, 18_000_000_000_000L, true);
    }

    private static void execute(Path run, Path dir, Plan plan, long started) throws Exception {
        var markers = Files.createDirectories(dir.resolve("commits"));
        var ledger = Files.createDirectories(dir.resolve("attempts"));
        Files.createDirectories(dir.resolve("objects"));
        var sessions = Files.createDirectories(dir.resolve("sessions"));
        var sealed = run.resolve("policy/registration.json");
        var snapshot = run.resolve("dataset.json");
        var protocol = Map.of("protocol", plan.extension() ? EXTENSION : Panel016.PROTOCOL, "panels", Curriculum.sha(sealed),
            "dataset", Curriculum.sha(snapshot), "seed", plan.seed(), "workers", WORKERS, "roots", plan.roots(), "capNanos", plan.cap(),
            "parent", plan.extension() ? Curriculum.sha(run.resolve("scaling-qualification.json")) : "initial");
        var commitment = dir.resolve("registration.json");
        if (!Files.exists(commitment)) Storage015.commit(commitment, protocol);
        else if (!JsonFiles.JSON.readTree(commitment.toFile()).equals(JsonFiles.JSON.valueToTree(protocol)))
            throw new IllegalStateException("Scaling declaration changed");
        long old = 0;
        try (var files = Files.list(sessions)) {
            for (var file : files.filter(p -> p.toString().endsWith(".json")).toList())
                old += JsonFiles.JSON.readTree(file.toFile()).required("elapsedNanos").asLong();
        }
        var session = Files.createTempDirectory(sessions, "session-");
        var clock = sessions.resolve(session.getFileName() + ".json");
        Storage015.commit(clock, Map.of("elapsedNanos", 0));
        long previous = old;
        var seen = new HashSet<String>();
        Panel016.dataset(run, seen);
        Panel016.historical(seen);
        for (String name : List.of("familiar", "composition")) {
            var file = run.resolve("policy/" + name + ".json");
            Factory012.check(file, JsonFiles.JSON.readTree(sealed.toFile()).required("panels").required(name).asText());
            for (var row : JsonFiles.JSON.readTree(file.toFile())) seen.add(row.required("key").asText());
        }
        if (plan.extension()) restore(run.resolve("scaling"), seen, new HashMap<>(), null);
        var rng = new SplittableRandom(plan.seed());
        var objects = new HashMap<String,Storage015.ObjectRef>();
        var missing = new ArrayList<Factory013.Site>();
        var diversity = new Diversity();
        var committed = restore(dir, seen, objects, diversity);
        var window = new Diversity();
        int windows = 0, failures = 0, consecutiveShortfalls = 0;
        for (int i = 0; i * QUOTA < plan.roots(); i++) {
            boolean fold = i % 4 == 0;
            var site = new Factory013.Site("scale-%03d".formatted(i), "train", fold ? "fold" : "mixed", i,
                Math.floorMod(7 + i * 19, fold ? 48 : 64), rng.nextLong(), Math.min(QUOTA, plan.roots() - i * QUOTA));
            var marker = markers.resolve(site.id() + ".json");
            if (!Files.exists(marker)) {
                missing.add(site);
                continue;
            }
            var restored = JsonFiles.JSON.readValue(marker.toFile(), Fresh015.Stored.class);
            if (!restored.verification().site().equals(site)) throw new IllegalStateException("Resume altered lineage");
        }
        String stop = "TRANCHE_COMPLETE";
        try (var workers = Executors.newFixedThreadPool(WORKERS)) {
            for (int i = 0; i < missing.size(); i += WORKERS) {
                if (previous + System.nanoTime() - started >= plan.cap() || Files.getFileStore(dir).getUsableSpace() < (5L << 30)) {
                    stop = "RESOURCE_CAP";
                    break;
                }
                var jobs = new ArrayList<Job>();
                for (var site : missing.subList(i, Math.min(i + WORKERS, missing.size()))) {
                    var prefix = site.id() + "-";
                    int count;
                    try (var files = Files.list(ledger)) {
                        count = Math.toIntExact(files.filter(p -> p.getFileName().toString().startsWith(prefix)).count());
                    }
                    if (count >= 2) continue;
                    var draft = Factory013.prepare(site, seen, true);
                    if (draft.roots().size() != site.quota()) {
                        failures++;
                        attempt(ledger, draft, count, "DIVERSITY_CAP", 0, System.nanoTime() - started, "" + draft.roots().size());
                        for (var row : draft.roots()) seen.remove(row.key());
                        continue;
                    }
                    var scratch = Files.createTempDirectory(dir, "uncommitted-" + prefix);
                    var future = workers.submit(() -> verify(scratch, draft));
                    jobs.add(new Job(draft, count, scratch, future));
                }
                for (var job : jobs) {
                    var result = job.result().get();
                    if (result.result() == null) {
                        failures++;
                        attempt(ledger, job.draft(), job.attempt(), "NATIVE_FAILURE", result.nanos(), System.nanoTime() - started, result.failure());
                        for (var row : job.draft().roots()) seen.remove(row.key());
                        continue;
                    }
                    var paths = new TreeMap<String,Storage015.ObjectRef>();
                    try (var walk = Files.walk(result.scratch())) {
                        for (var file : walk.filter(Files::isRegularFile).sorted().toList()) {
                            var ref = Storage015.pack(dir, file, Curriculum.sha(file), objects);
                            paths.put(result.scratch().relativize(file).toString(), ref);
                        }
                    }
                    var item = new Fresh015.Stored(result.result(), paths);
                    Storage015.commit(markers.resolve(job.draft().site().id() + ".json"), item);
                    committed.add(item);
                    var rowFile = Storage015.object(dir, item.verification().digest());
                    for (var row : Panel016.rows(rowFile, item.verification().digest())) {
                        diversity.observe(item.verification().site().environment(), row.required("program"));
                        window.observe(item.verification().site().environment(), row.required("program"));
                    }
                    attempt(ledger, job.draft(), job.attempt(), "VERIFIED", result.nanos(), System.nanoTime() - started,
                        dir.relativize(result.scratch()).toString());
                    if (plan.extension()) reclaimCommitted(result.scratch());
                }
                long elapsed = System.nanoTime() - started;
                Storage015.commit(clock, Map.of("elapsedNanos", elapsed));
                summary(dir, committed, objects, previous + elapsed, "RUNNING", diversity);
                if (plan.extension() && window.roots >= GOAL) {
                    consecutiveShortfalls = window.qualified() ? 0 : consecutiveShortfalls + 1;
                    Storage015.commit(session.resolve("diversity-" + windows++ + ".json"), window.describe());
                    window = new Diversity();
                    if (consecutiveShortfalls >= 2 || failures * 100 > (i + WORKERS) * 15L) {
                        stop = "DIVERSITY_OR_FAILURE_GATE";
                        break;
                    }
                }
            }
        }
        long elapsed = System.nanoTime() - started;
        Storage015.commit(clock, Map.of("elapsedNanos", elapsed));
        if (diversity.roots < plan.roots() && stop.equals("TRANCHE_COMPLETE")) stop = "LINEAGE_SHORTFALL";
        summary(dir, committed, objects, previous + elapsed, stop, diversity);
    }

    private static Verified verify(Path scratch, Factory013.Prepared prepared) {
        long time = System.nanoTime();
        try { return new Verified(scratch, Factory013.verify(scratch, prepared, 90_000), "", System.nanoTime() - time); }
        catch (Exception problem) {
            return new Verified(scratch, null, problem + " " + scratch.getFileName(), System.nanoTime() - time);
        }
    }

    private static void attempt(Path ledger, Factory013.Prepared draft, int index, String status, long elapsed,
                                long session, String detail) throws Exception {
        Storage015.commit(ledger.resolve(draft.site().id() + "-" + index + ".json"),
            new Recorded(draft.site().lineage(), index, status, elapsed, session, detail));
    }

    private static void summary(Path dir, List<Fresh015.Stored> commits, Map<String,Storage015.ObjectRef> objects,
                                long elapsed, String status, Diversity diversity) throws Exception {
        int roots = commits.stream().mapToInt(c -> c.verification().roots()).sum();
        var families = new TreeMap<String,Integer>();
        for (var c : commits) families.merge(c.verification().site().environment(), c.verification().roots(), Integer::sum);
        Storage015.commit(dir.resolve("summary.json"), Map.of("status", status, "roots", roots,
            "wallNanos", elapsed, "rootsPerSecond", roots * 1e9 / Math.max(1, elapsed), "families", families,
            "shards", commits.size(), "compressedBytes", objects.values().stream().mapToLong(Storage015.ObjectRef::compressedBytes).sum(),
            "draws", commits.stream().mapToInt(c -> c.verification().draws()).sum(),
            "nativeNanos", commits.stream().mapToLong(c -> c.verification().oracleNanos()).sum(), "diversity", diversity.describe()));
        System.out.printf("Scaling committed %,d roots across %d sites in %.1f seconds (%s)%n", roots, commits.size(), elapsed / 1e9, status);
    }

    private static ArrayList<Fresh015.Stored> restore(Path dir, Set<String> seen,
                                                      Map<String,Storage015.ObjectRef> objects, Diversity diversity) throws Exception {
        var restored = new ArrayList<Fresh015.Stored>();
        try (var files = Files.list(dir.resolve("commits"))) {
            for (var file : files.sorted().toList()) {
                var item = JsonFiles.JSON.readValue(file.toFile(), Fresh015.Stored.class);
                for (var ref : item.files().values()) if (objects.putIfAbsent(ref.digest(), ref) == null)
                    Storage015.verify(Storage015.object(dir, ref.digest()), ref.digest());
                var selected = item.files().get(item.verification().rows());
                for (var row : Panel016.rows(Storage015.object(dir, selected.digest()), item.verification().digest())) {
                    if (!seen.add(row.required("key").asText())) throw new IllegalStateException("Cross-shard or panel exposure on resume");
                    if (diversity != null) diversity.observe(item.verification().site().environment(), row.required("program"));
                }
                restored.add(item);
            }
        }
        return restored;
    }

    private static void reclaimCommitted(Path scratch) throws Exception {
        try (var files = Files.walk(scratch)) {
            for (var path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
        }
    }

    private static final class Diversity {
        final Map<String,Integer> environments = new TreeMap<>();
        final Map<String,Integer> shapes = new HashMap<>();
        int roots;

        void observe(String environment, com.fasterxml.jackson.databind.JsonNode program) {
            roots++;
            environments.merge(environment, 1, Integer::sum);
            var shape = new StringBuilder();
            for (var token : program) {
                String word = token.asText();
                if (word.matches("(M_[HV]|F_I)[0-9]+")) word = word.substring(0, word.length() - 1);
                shape.append(word).append(' ');
            }
            shapes.merge(shape.toString(), 1, Integer::sum);
        }

        boolean qualified() {
            return shapes.size() >= 24 && largest() * 4L <= roots && environments.size() >= 2 &&
                environments.values().stream().allMatch(n -> n * 5L >= roots);
        }

        int largest() { return shapes.values().stream().mapToInt(Integer::intValue).max().orElse(0); }

        Map<String,Object> describe() {
            return Map.of("roots", roots, "proofSkeletons", shapes.size(), "largestSkeletonCount", largest(), "environments", environments);
        }
    }

    private Scale016() {}
}
