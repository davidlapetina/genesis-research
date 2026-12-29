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

/** Exact streaming coverage and a length-matched replay control from the same inherited optimizer. */
public final class Fit017 {
    static final String PROTOCOL = "4897fa79645d5f081438f273acdc6b74527732e4fd14152e540cb35d4c9be8c3";
    static final String START_HASH = "d42586074d9a9a249aeb76b6efdc97d32bab567cad19ff86d34377d2696d40b7";
    static final Path PRIOR = Path.of("runs/v016-amplification");
    static final long SEED = 170307;
    private static final int BATCH = 8;
    private record Row(String key, Transformer012.Example sample) {}
    private record Length(int full, int proof) {
        static Length of(Row r) { return new Length(r.sample().sequence().length - 1, r.sample().sequence().length - r.sample().proofStart()); }
    }
    record Point(int step, int draws, int unique, long proofTokens, long totalTokens, long wallNanos, String ordered,
                 String weights, String digest, boolean assess, Map<String,Long> sources) {}

    static Path start() throws Exception {
        var path = PRIOR.resolve("fit-continued");
        var checkpoint = Data.read(path.resolve("progress.json"));
        var latest = checkpoint.get(checkpoint.size() - 1);
        var file = path.resolve(latest.required("weights").asText());
        Data.require(latest.required("digest").asText().equals(START_HASH) && Data.sha(file).equals(START_HASH), "Frozen v0.16 optimizer changed");
        return file;
    }

    public static void main(String[] args) throws Exception {
        Data.require(Data.sha(Path.of("V017_RESEARCH_PROTOCOL.md")).equals(PROTOCOL), "Protocol changed");
        var run = Path.of(args[0]).toRealPath();
        String mode = args[1], arm = args[2];
        Data.require(arm.equals("broad") || arm.equals("replay"), "Unregistered fit arm");
        var dataset = run.resolve("dataset.json");
        var hash = Data.sha(dataset);
        var reservation = Data.read(run.resolve("policy/registration.json"));
        Data.require(reservation.required("dataset").asText().equals(hash), "Exposure screen differs from the reserved goals");
        var frame = Data.read(dataset);
        var tokens = vocabulary(frame);
        var directory = Files.createDirectories(run.resolve("fit-" + arm));
        var inherited = start();
        if (mode.equals("assess") || mode.equals("frontier")) {
            int step = Integer.parseInt(args[3]);
            try (var channel = FileChannel.open(directory.resolve(mode + "-" + step + ".lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 var lock = channel.tryLock()) {
                if (lock != null) assess(run, directory, arm, step, inherited, tokens.size(), mode.equals("frontier"));
            }
            return;
        }
        Data.require(mode.equals("train"), "Unknown mode");
        try (var channel = FileChannel.open(directory.resolve("fit.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            Data.require(lock != null, "Fit already active");
            var spec = Map.of("arm", arm, "protocol", PROTOCOL, "dataset", hash, "seed", SEED, "start", START_HASH, "batchSize", BATCH);
            var manifest = directory.resolve("manifest.json");
            if (!Files.exists(manifest)) Fit014.save(manifest, spec);
            else Data.require(Data.read(manifest).equals(Data.JSON.readTree(Data.JSON.writeValueAsBytes(spec))), "Fit manifest drift");
            fit(directory, frame, tokens, inherited, arm.equals("replay"));
        }
    }

    static List<String> vocabulary(JsonNode frame) throws Exception {
        var file = Path.of(frame.required("vocabulary").asText());
        Data.require(Data.sha(file).equals(frame.required("vocabularyDigest").asText()), "Vocabulary changed");
        var words = new ArrayList<String>();
        Data.read(file).forEach(n -> words.add(n.asText()));
        return List.copyOf(words);
    }

    private static void fit(Path dir, JsonNode frame, List<String> vocab, Path start, boolean replay) throws Exception {
        long clock = System.nanoTime();
        var cards = readPoints(dir);
        var lastSaved = cards.isEmpty() ? null : cards.getLast();
        int expected = frame.required("roots").asInt();
        if (lastSaved != null && lastSaved.draws() == expected) {
            finish(dir, lastSaved, expected, "PASS_COMPLETE");
            return;
        }
        var codec = new HashMap<String,Integer>();
        for (int i = 0; i < vocab.size(); i++) codec.put(vocab.get(i), i);
        var sequence = new Epoch(frame, codec);
        var control = replay ? new Replay(frame, codec) : null;
        var seen = new HashSet<String>();
        var mix = new TreeMap<String,Long>();
        var order = MessageDigest.getInstance("SHA-256");
        long proofTokens = 0, targetTokens = 0;
        long storedWall = lastSaved == null ? 0 : lastSaved.wallNanos();
        int exposures = 0, step = 0;
        String end = "PASS_COMPLETE";
        try (var model = Fit014.model(vocab.size(), checkpoint(dir, lastSaved, start))) {
            if (lastSaved == null) save(dir, model, cards, 0, 0, 0, 0, 0, 0, fingerprint(order), true, mix);
            while (sequence.hasNext()) {
                boolean skipped = lastSaved != null && step < lastSaved.step();
                if (!skipped && (storedWall + System.nanoTime() - clock >= 36_000_000_000_000L ||
                    (step % 32 == 0 && Files.getFileStore(dir).getUsableSpace() < (10L << 30)))) {
                    end = Files.getFileStore(dir).getUsableSpace() < (10L << 30) ? "DISK_RESERVE" : "WALL_CAP";
                    break;
                }
                var batch = new ArrayList<Transformer012.Example>(BATCH);
                while (batch.size() < BATCH && sequence.hasNext()) {
                    var requested = sequence.next();
                    var row = replay ? control.pick(Length.of(requested)) : requested;
                    if (!seen.add(row.key()) && !replay) throw new IllegalStateException("Root repeated within broad pass");
                    exposures++;
                    order.update((row.key() + "\n").getBytes(StandardCharsets.UTF_8));
                    var n = Length.of(row);
                    proofTokens += n.proof();
                    targetTokens += n.full();
                    mix.merge(row.sample().environment() + "/" + row.sample().mechanism(), 1L, Long::sum);
                    batch.add(row.sample());
                }
                step++;
                if (skipped) {
                    if (step == lastSaved.step()) Data.require(lastSaved.draws() == exposures && lastSaved.unique() == seen.size()
                        && lastSaved.proofTokens() == proofTokens && lastSaved.totalTokens() == targetTokens &&
                        lastSaved.ordered().equals(fingerprint(order)) && lastSaved.sources().equals(mix), "Resume exposure prefix changed");
                    continue;
                }
                Data.require(Float.isFinite(model.train(batch)), "Nonfinite optimizer update");
                boolean evaluate = !sequence.hasNext() || quarter(step, expected);
                if (evaluate || step % 4096 == 0)
                    save(dir, model, cards, step, exposures, seen.size(), proofTokens, targetTokens, storedWall + System.nanoTime() - clock,
                        fingerprint(order), evaluate, mix);
            }
            if (cards.getLast().step() != step)
                save(dir, model, cards, step, exposures, seen.size(), proofTokens, targetTokens, storedWall + System.nanoTime() - clock,
                    fingerprint(order), false, mix);
        }
        Data.require(!end.equals("PASS_COMPLETE") || exposures == expected, "Pass did not cover the planned exposure");
        if (!replay && end.equals("PASS_COMPLETE"))
            Data.require(seen.size() == expected && proofTokens == frame.required("proofTokens").asLong() &&
                targetTokens == frame.required("targetTokens").asLong(), "Broad training did not match the preflight corpus");
        finish(dir, cards.getLast(), expected, end);
    }

    private static void finish(Path dir, Point finalPoint, int expected, String disposition) throws Exception {
        Fit014.save(dir.resolve("status.json"), Map.of("status", disposition, "step", finalPoint.step(),
            "draws", finalPoint.draws(), "unique", finalPoint.unique(), "plannedRoots", expected));
    }

    private static ArrayList<Point> readPoints(Path dir) throws Exception {
        var path = dir.resolve("progress.json");
        return Files.exists(path) ? new ArrayList<>(Arrays.asList(Data.JSON.readValue(path.toFile(), Point[].class))) :
            new ArrayList<>();
    }

    private static boolean quarter(int step, int roots) {
        for (int q = 1; q < 4; q++) if (step == (q * roots + 31) / 32) return true;
        return false;
    }

    private static Path checkpoint(Path dir, Point point, Path fallback) throws Exception {
        if (point == null) return fallback;
        var path = dir.resolve(point.weights());
        Data.require(Data.sha(path).equals(point.digest()), "Saved optimizer changed");
        return path;
    }

    private static String fingerprint(MessageDigest digest) throws Exception {
        return HexFormat.of().formatHex(((MessageDigest)digest.clone()).digest());
    }

    private static void save(Path dir, Transformer012 model, ArrayList<Point> history, int step, int draws, int unique,
                             long proof, long total, long spent, String order, boolean assess, Map<String,Long> mix) throws Exception {
        var temporary = Files.createTempFile(dir, "pending-optimizer-", ".tmp");
        model.save(temporary);
        var hash = Data.sha(temporary);
        String name = "step-" + step + "-" + hash.substring(0, 20) + ".weights";
        var destination = dir.resolve(name);
        if (Files.exists(destination)) {
            Data.require(Data.sha(destination).equals(hash), "Checkpoint identity collision");
            Files.delete(temporary);
        } else Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE);
        history.add(new Point(step, draws, unique, proof, total, spent, order, name, hash, assess, new TreeMap<>(mix)));
        Fit014.save(dir.resolve("progress.json"), history);
        System.out.printf("%,d updates  %,d draws  %,d unique  %,d proof targets  %,d total targets%n", step, draws, unique, proof, total);
    }

    private static void assess(Path run, Path dir, String arm, int step, Path inherited, int vocabulary, boolean frontier) throws Exception {
        var point = step == 0 ? null : readPoints(dir).stream().filter(p -> p.step() == step && p.assess()).findFirst().orElseThrow();
        try (var model = Fit014.model(vocabulary, checkpoint(dir, point, inherited)); var predictor = model.prediction()) {
            var method = Class.forName(frontier ? "genesis.Frontier017" : "genesis.Study017").getMethod("evaluate", Path.class, String.class, Function.class);
            try {
                method.invoke(null, run, step == 0 ? "frozen-0" : arm + "-" + step, (Function<int[],float[]>)predictor::next);
            } catch (InvocationTargetException problem) {
                if (problem.getCause() instanceof Exception error) throw error;
                throw problem;
            }
        }
    }

    private static List<Row> decode(JsonNode shard, Map<String,Integer> codec) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        JsonNode rows;
        try (var source = new DigestInputStream(new GZIPInputStream(Files.newInputStream(Path.of(shard.required("rows").asText()))), digest)) {
            rows = Data.JSON.readTree(source.readAllBytes());
        }
        Data.require(HexFormat.of().formatHex(digest.digest()).equals(shard.required("digest").asText()), "Authenticated training shard changed");
        var skip = new HashSet<Integer>();
        shard.required("omitted").forEach(i -> skip.add(i.asInt()));
        var admitted = new ArrayList<Row>();
        String source = shard.required("source").asText() + "/" + shard.required("environment").asText();
        for (int i = 0; i < rows.size(); i++) {
            if (skip.contains(i)) continue;
            var row = rows.get(i);
            var context = row.required("context");
            var program = row.required("program");
            var ids = new int[context.size() + program.size() + 1];
            int k = 0;
            for (var token : context) ids[k++] = codec.get(token.asText());
            for (var token : program) ids[k++] = codec.get(token.asText());
            ids[k] = codec.get("EOS");
            String key = row.required("key").asText();
            admitted.add(new Row(key, new Transformer012.Example(ids, context.size(), source,
                row.required("mechanism").asText(), row.required("level").asInt(), row.required("id").asText())));
        }
        Data.require(admitted.size() == shard.required("eligible").asInt(), "Frozen shard eligibility mismatch");
        return admitted;
    }

    private static final class Epoch {
        final PriorityQueue<Lane> lanes = new PriorityQueue<>(Comparator.<Lane>comparingDouble(l -> (double)l.used / l.size).thenComparing(l -> l.key));

        Epoch(JsonNode frame, Map<String,Integer> codec) {
            var groups = new TreeMap<String,List<JsonNode>>();
            for (var s : frame.required("shards"))
                groups.computeIfAbsent(s.required("source").asText() + "/" + s.required("environment").asText(), k -> new ArrayList<>()).add(s);
            groups.forEach((key, shards) -> lanes.add(new Lane(key, shards, codec)));
        }

        boolean hasNext() { return !lanes.isEmpty(); }
        Row next() throws Exception {
            var lane = lanes.remove();
            var value = lane.next();
            if (++lane.used < lane.size) lanes.add(lane);
            return value;
        }
    }

    private static final class Lane {
        final String key;
        final List<JsonNode> shards;
        final Map<String,Integer> codec;
        final Random random;
        final int size;
        List<Row> rows = List.of();
        int used, shard, position;

        Lane(String key, List<JsonNode> shards, Map<String,Integer> codec) {
            this.key = key;
            this.shards = shards;
            this.codec = codec;
            size = shards.stream().mapToInt(s -> s.required("eligible").asInt()).sum();
            random = new Random(SEED ^ key.hashCode());
            Collections.shuffle(shards, random);
        }

        Row next() throws Exception {
            if (position == rows.size()) {
                rows = decode(shards.get(shard++), codec);
                Collections.shuffle(rows, random);
                position = 0;
            }
            return rows.get(position++);
        }
    }

    private static final class Replay {
        final Map<Length,Pool> byLength = new HashMap<>();
        final Map<Length,Pool> cached = new HashMap<>();

        Replay(JsonNode frame, Map<String,Integer> codec) throws Exception {
            for (var shard : frame.required("shards")) {
                if (shard.required("source").asText().startsWith("v016-")) continue;
                for (var row : decode(shard, codec)) {
                    var size = Length.of(row);
                    byLength.computeIfAbsent(size, n -> new Pool(n)).rows.add(row);
                }
            }
            for (var pool : byLength.values()) Collections.shuffle(pool.rows, pool.random);
        }

        Row pick(Length target) {
            var bucket = cached.computeIfAbsent(target, t -> {
                if (byLength.containsKey(t)) return byLength.get(t);
                var edge = byLength.keySet().stream().min(Comparator.<Length>comparingInt(n ->
                    2 * Math.abs(n.full() - t.full()) + Math.abs(n.proof() - t.proof()))
                    .thenComparingInt(Length::full).thenComparingInt(Length::proof)).orElseThrow();
                return byLength.get(edge);
            });
            if (bucket.index == bucket.rows.size()) {
                Collections.shuffle(bucket.rows, bucket.random);
                bucket.index = 0;
            }
            return bucket.rows.get(bucket.index++);
        }
    }

    private static final class Pool {
        final ArrayList<Row> rows = new ArrayList<>();
        final Random random;
        int index;
        Pool(Length size) { random = new Random(SEED + size.full() * 313L + size.proof()); }
    }

    private Fit017() {}
}
