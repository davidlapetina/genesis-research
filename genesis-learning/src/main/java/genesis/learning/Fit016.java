package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;
import java.lang.reflect.InvocationTargetException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.zip.GZIPInputStream;

/** Exact finite pass over a frozen Genesis proof corpus, with deterministic resumable coverage. */
public final class Fit016 {
    private static final String PROTOCOL = "b13801e1f58e7c93a598f79530f2b02727811c719cce6c2f78642da35645ea19";
    private static final Path START = Path.of("runs/v015-multiverse/fit/step-12288.weights");
    private static final String START_HASH = "d16fa9e1b98567c6327cc69a7f729e83689582a8ad4c6927e532ecee2abc6dbb";
    private static final long SEED = 160307;
    private static final int BATCH = 8;
    private static final int RECOVERY = 1536;
    private record Row(String key, Transformer012.Example sample) {}
    record Point(int step, int roots, long proofTokens, long totalTokens, long elapsedNanos,
                 String coverage, String weights, String digest, boolean assess, Map<String,Long> exposure) {}

    public static void main(String[] args) throws Exception {
        Data.require(args.length >= 2 && args.length <= 5, "Usage: Fit016 RUN audit|train|assess|recheck [continued|random] [step] [track]");
        var run = Path.of(args[0]).toRealPath();
        var mode = args[1];
        var arm = args.length >= 3 ? args[2] : "continued";
        Data.require(arm.equals("continued") || arm.equals("random"), "Unregistered training arm");
        Data.require(Data.sha(Path.of("V016_RESEARCH_PROTOCOL.md")).equals(PROTOCOL), "Protocol changed");
        Data.require(Data.sha(START).equals(START_HASH), "Frozen checkpoint changed");
        var dataset = run.resolve("dataset.json");
        var hash = Data.sha(dataset);
        var reserve = Data.read(run.resolve("policy/registration.json"));
        Data.require(reserve.required("dataset").asText().equals(hash), "Dataset differs from evaluation reservation");
        var snapshot = Data.read(dataset);
        var vocabulary = new ArrayList<String>();
        var words = Path.of(snapshot.required("vocabulary").asText());
        Data.require(Data.sha(words).equals(snapshot.required("vocabularyDigest").asText()), "Vocabulary changed");
        Data.read(words).forEach(x -> vocabulary.add(x.asText()));
        if (mode.equals("audit")) {
            audit(run, snapshot, vocabulary, hash);
            return;
        }
        var directory = Files.createDirectories(run.resolve("fit-" + arm));
        if (mode.equals("recheck")) {
            Data.require(args.length == 5 && arm.equals("continued") && (args[3].equals("0") || args[3].equals("10732")),
                "Unregistered resource recheck");
            doAssess(run, directory, vocabulary.size(), arm, Integer.parseInt(args[3]), args[4]);
            return;
        }
        if (mode.equals("assess")) {
            int step = args.length == 4 ? Integer.parseInt(args[3]) : 0;
            assess(run, directory, vocabulary.size(), arm, step);
            return;
        }
        Data.require(mode.equals("train"), "Unknown mode");
        try (var channel = FileChannel.open(directory.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            Data.require(lock != null, "Another fit process owns this arm");
            var spec = Map.of("arm", arm, "protocol", PROTOCOL, "dataset", hash, "seed", SEED, "rowsPerUpdate", BATCH,
                "start", arm.equals("continued") ? START_HASH : "random");
            var path = directory.resolve("manifest.json");
            if (!Files.exists(path)) Fit014.save(path, spec);
            else Data.require(Data.read(path).equals(Data.JSON.valueToTree(spec)), "Fit manifest drift");
            fit(directory, snapshot, vocabulary, arm);
        }
    }

    private static void audit(Path run, JsonNode snapshot, List<String> vocab, String hash) throws Exception {
        var scanner = new Epoch(snapshot, vocab);
        var keys = new HashSet<String>();
        var order = MessageDigest.getInstance("SHA-256");
        long proof = 0, tokens = 0;
        int longest = 0;
        while (scanner.hasNext()) {
            var row = scanner.next();
            Data.require(keys.add(row.key()), "Audit detected repeated eligible root");
            order.update((row.key() + "\n").getBytes(StandardCharsets.UTF_8));
            int length = row.sample().sequence().length - 1;
            Data.require(length <= Transformer012.CAP, "Registered proof exceeds transformer context");
            longest = Math.max(longest, length);
            proof += length + 1 - row.sample().proofStart();
            tokens += length;
        }
        Data.require(keys.size() == snapshot.required("roots").asInt(), "Audit missed eligible root");
        Fit014.save(run.resolve("epoch-audit.json"), Map.of("dataset", hash, "roots", keys.size(),
            "maxInputTokens", longest, "proofTokens", proof, "targetTokens", tokens, "orderedCoverage", fingerprint(order)));
    }

    private static void fit(Path dir, JsonNode snapshot, List<String> vocabulary, String arm) throws Exception {
        var stream = new Epoch(snapshot, vocabulary);
        int target = snapshot.required("roots").asInt();
        var progress = dir.resolve("progress.json");
        var recorded = points(progress);
        var previous = recorded.isEmpty() ? null : recorded.getLast();
        if (previous != null && previous.roots() == target) return;
        var coverage = MessageDigest.getInstance("SHA-256");
        var seen = new HashSet<String>();
        var exposure = new TreeMap<String,Long>();
        long proofTokens = 0, tokens = 0, started = System.nanoTime();
        long elapsed = previous == null ? 0 : previous.elapsedNanos();
        int last = previous == null ? 0 : previous.step();
        var model = load(dir, previous, vocabulary.size(), arm);
        String stop = "PASS_COMPLETE";
        try (model) {
            if (previous == null) save(model, dir, recorded, 0, 0, 0, 0, 0, coverage, exposure, true);
            for (int step = 1; stream.hasNext(); step++) {
                if (step > last && (elapsed + System.nanoTime() - started > 6L * 3600 * 1_000_000_000L ||
                    (step % 16 == 1 && Files.getFileStore(dir).getUsableSpace() < (5L << 30)))) {
                    stop = Files.getFileStore(dir).getUsableSpace() < (5L << 30) ? "DISK_RESERVE" : "WALL_CAP";
                    break;
                }
                var batch = new ArrayList<Transformer012.Example>(BATCH);
                while (batch.size() < BATCH && stream.hasNext()) {
                    var r = stream.next();
                    Data.require(seen.add(r.key()), "Root repeated within a pass");
                    coverage.update((r.key() + "\n").getBytes(StandardCharsets.UTF_8));
                    var sample = r.sample();
                    int n = sample.sequence().length;
                    proofTokens += n - sample.proofStart();
                    tokens += n - 1;
                    exposure.merge(sample.environment() + "/" + sample.mechanism(), 1L, Long::sum);
                    batch.add(sample);
                }
                if (previous != null && step <= previous.step()) {
                    if (step == previous.step())
                        Data.require(previous.roots() == seen.size() && previous.proofTokens() == proofTokens &&
                            previous.totalTokens() == tokens && previous.coverage().equals(fingerprint(coverage)) &&
                            previous.exposure().equals(exposure), "Exposure prefix differs from checkpoint");
                    continue;
                }
                float loss = model.train(batch);
                Data.require(Float.isFinite(loss), "Nonfinite loss before checkpoint");
                last = step;
                boolean assess = isQuarter(step, target) || !stream.hasNext();
                if (assess || step % RECOVERY == 0) save(model, dir, recorded, last, seen.size(), proofTokens, tokens,
                    elapsed + System.nanoTime() - started, coverage, exposure, assess);
            }
            if (recorded.getLast().step() < last) save(model, dir, recorded, last, seen.size(), proofTokens, tokens,
                elapsed + System.nanoTime() - started, coverage, exposure, false);
        }
        Data.require(!stop.equals("PASS_COMPLETE") || seen.size() == target, "Incomplete unique coverage");
        Fit014.save(dir.resolve("status.json"), Map.of("stop", stop, "step", last, "roots", seen.size(), "target", target));
    }

    private static boolean isQuarter(int step, int roots) {
        for (int quarter = 1; quarter < 4; quarter++)
            if (step == (roots * quarter + 4 * BATCH - 1) / (4 * BATCH)) return true;
        return false;
    }

    private static ArrayList<Point> points(Path progress) throws Exception {
        return Files.exists(progress) ? new ArrayList<>(Arrays.asList(Data.JSON.readValue(progress.toFile(), Point[].class))) :
            new ArrayList<>();
    }

    private static Transformer012 load(Path dir, Point point, int vocabulary, String arm) throws Exception {
        if (point == null && arm.equals("continued")) return Fit014.model(vocabulary, START);
        var model = new Transformer012(vocabulary, 320, 4, SEED);
        try {
            if (point != null) {
                var file = dir.resolve(point.weights());
                Data.require(Data.sha(file).equals(point.digest()), "Optimizer checkpoint changed");
                model.load(file);
            }
            return model;
        } catch (Exception problem) {
            model.close();
            throw problem;
        }
    }

    private static String fingerprint(MessageDigest digest) throws Exception {
        return HexFormat.of().formatHex(((MessageDigest)digest.clone()).digest());
    }

    private static void save(Transformer012 model, Path dir, List<Point> points, int step, int roots, long proof,
                             long tokens, long nanos, MessageDigest coverage, Map<String,Long> exposure,
                             boolean assess) throws Exception {
        var temporary = Files.createTempFile(dir, "optimizer-", ".tmp");
        model.save(temporary);
        var hash = Data.sha(temporary);
        String name = "step-" + step + "-" + hash.substring(0, 16) + ".weights";
        Files.move(temporary, dir.resolve(name), StandardCopyOption.ATOMIC_MOVE);
        var point = new Point(step, roots, proof, tokens, nanos, fingerprint(coverage), name, hash, assess, new TreeMap<>(exposure));
        points.add(point);
        Fit014.save(dir.resolve("progress.json"), points);
        System.out.printf("%,d updates, %,d exact roots, %,d proof targets, %s%n", step, roots, proof, hash);
    }

    private static void assess(Path run, Path dir, int vocabulary, String arm, int step) throws Exception {
        var locks = Files.createDirectories(run.resolve("policy/assessment-locks"));
        var path = locks.resolve(arm + "-" + step + ".lock");
        try (var channel = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock != null) doAssess(run, dir, vocabulary, arm, step, null);
        }
    }

    private static void doAssess(Path run, Path dir, int vocabulary, String arm, int step, String recheck) throws Exception {
        var progress = dir.resolve("progress.json");
        Point selected = step == 0 && arm.equals("continued") ? null : points(progress).stream()
            .filter(p -> p.step() == step && p.assess()).findFirst().orElseThrow();
        try (var model = load(dir, selected, vocabulary, arm); var predictor = model.prediction()) {
            try {
                var panels = Class.forName("genesis.Panel016");
                Function<int[],float[]> next = predictor::next;
                if (recheck == null) panels.getMethod("evaluate", Path.class, String.class, Function.class)
                    .invoke(null, run, arm + "-" + step, next);
                else panels.getMethod("recheck", Path.class, String.class, String.class, Function.class)
                    .invoke(null, run, "budget-recheck-" + step, recheck, next);
            } catch (InvocationTargetException problem) {
                if (problem.getCause() instanceof Exception error) throw error;
                throw problem;
            }
        }
    }

    private static final class Epoch {
        private final PriorityQueue<Lane> lanes = new PriorityQueue<>(Comparator.<Lane>comparingDouble(l -> (double)l.consumed / l.total)
            .thenComparing(l -> l.key));

        Epoch(JsonNode snapshot, List<String> vocabulary) {
            var groups = new TreeMap<String,List<JsonNode>>();
            for (var shard : snapshot.required("shards")) {
                String key = shard.required("source").asText() + "/" + shard.required("environment").asText();
                if (shard.required("eligible").asInt() > 0) groups.computeIfAbsent(key, missing -> new ArrayList<>()).add(shard);
            }
            var tokens = new HashMap<String,Integer>();
            for (int i = 0; i < vocabulary.size(); i++) tokens.put(vocabulary.get(i), i);
            groups.forEach((key, shards) -> lanes.add(new Lane(key, shards, tokens)));
        }

        boolean hasNext() { return !lanes.isEmpty(); }
        Row next() throws Exception {
            var lane = lanes.remove();
            var row = lane.next();
            if (++lane.consumed < lane.total) lanes.add(lane);
            return row;
        }
    }

    private static final class Lane {
        final String key;
        final int total;
        final List<JsonNode> shards;
        final Map<String,Integer> tokens;
        final Random random;
        List<Row> rows = List.of();
        int consumed, shardIndex, rowIndex;

        Lane(String key, List<JsonNode> shards, Map<String,Integer> tokens) {
            this.key = key;
            this.shards = shards;
            this.tokens = tokens;
            total = shards.stream().mapToInt(s -> s.required("eligible").asInt()).sum();
            random = new Random(SEED ^ key.hashCode());
            Collections.shuffle(shards, random);
        }

        Row next() throws Exception {
            if (rowIndex == rows.size()) {
                var shard = shards.get(shardIndex++);
                var digest = MessageDigest.getInstance("SHA-256");
                var skip = new HashSet<Integer>();
                shard.required("omitted").forEach(i -> skip.add(i.asInt()));
                var decoded = new ArrayList<Row>();
                try (var input = new DigestInputStream(new GZIPInputStream(
                    Files.newInputStream(Path.of(shard.required("rows").asText()))), digest)) {
                    int i = 0;
                    for (var row : Data.JSON.readTree(input.readAllBytes())) if (!skip.contains(i++)) decoded.add(example(shard, row));
                }
                Data.require(HexFormat.of().formatHex(digest.digest()).equals(shard.required("digest").asText()) &&
                    decoded.size() == shard.required("eligible").asInt(), "Shard digest or eligibility changed");
                Collections.shuffle(decoded, random);
                rows = decoded;
                rowIndex = 0;
            }
            return rows.get(rowIndex++);
        }

        private Row example(JsonNode shard, JsonNode row) {
            var context = row.required("context");
            var program = row.required("program");
            var sequence = new int[context.size() + program.size() + 1];
            int i = 0;
            for (var token : context) sequence[i++] = tokens.get(token.asText());
            for (var token : program) sequence[i++] = tokens.get(token.asText());
            sequence[i] = tokens.get("EOS");
            String key = row.required("key").asText();
            var example = new Transformer012.Example(sequence, context.size(),
                shard.required("source").asText() + "/" + shard.required("environment").asText(),
                row.required("mechanism").asText(), row.required("level").asInt(), row.required("id").asText());
            return new Row(key, example);
        }
    }

    private Fit016() {}
}
