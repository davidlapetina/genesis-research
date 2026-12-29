package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.zip.GZIPInputStream;

/** Bounded streaming continuation of the existing DJL transformer from compressed audited data. */
public final class Fit015 {
    private static final String PROTOCOL = "4049a5a437f3d101bff62d8c571549f4617be3ae3a04af540c6ec5c7d4377d14";
    private static final String REGISTRATION = "efd798e9802097d94ba5f090f5246c394530080169370a9c2680146cf4492aec";
    private static final String START_HASH = "56c675e36906b6555b33883d1e9424c10a83073997736177a906159357cc4065";
    private static final Path START = Path.of("runs/v014-cumulative/policy-update-synthetic/round-99.weights");
    private static final int LIMIT = 12_288;
    private static final long FREE = 2L << 30;
    private static final List<String> VERSIONS = List.of("v012-scale", "v013-scale", "v014-cumulative");
    private static final List<String> ENVIRONMENTS = List.of("fold", "mixed");
    record Example(Transformer012.Example sample, String source) {}
    record Progress(int step, long uniqueRoots, long proofTokens, long totalTokens, long wallNanos, String weights,
                    String digest, Transformer012.Validation validation, Map<String,Long> exposure) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length > 3) throw new IllegalArgumentException("Usage: Fit015 RUN reserve|train|assess [endpoint]");
        Data.require(Data.sha(Path.of("V015_RESEARCH_PROTOCOL.md")).equals(PROTOCOL) &&
            Data.sha(Path.of("V015_MODEL_EXECUTION.md")).equals(REGISTRATION), "Registration changed");
        var root = Path.of(args[0]).toRealPath();
        if (args[1].equals("reserve")) {
            call("reserve", new Class<?>[]{Path.class}, root);
            return;
        }
        Data.require(Data.sha(START).equals(START_HASH), "Inherited optimizer changed");
        var vocabulary = new ArrayList<String>();
        Data.read(root.resolve("corpus/vocabulary.json")).forEach(x -> vocabulary.add(x.asText()));
        if (args[1].equals("assess")) {
            evaluate(root, args[2], vocabulary.size());
            return;
        }
        Data.require(args[1].equals("train"), "Unknown mode");
        var archive = root.resolve("corpus");
        var manifest = archive.resolve("manifest.json");
        var dir = Files.createDirectories(root.resolve("fit"));
        try (var channel = java.nio.channels.FileChannel.open(dir.resolve("lock"),
            java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE);
            var lock = channel.tryLock()) {
            Data.require(lock != null, "Fit already active");
            var spec = Map.of("protocol", PROTOCOL, "registration", REGISTRATION, "archive", Data.sha(manifest),
                "start", START_HASH, "seed", 150307, "budget", LIMIT);
            var config = dir.resolve("manifest.json");
            if (Files.exists(config)) Data.require(Data.read(config).equals(Data.JSON.valueToTree(spec)), "Fit corpus or registration drift");
            else Fit014.save(config, spec);
            if (Files.getFileStore(root).getUsableSpace() < FREE) {
                Fit014.save(dir.resolve("status.json"), Map.of("stop", "STORAGE_RESERVE", "freeBytes", Files.getFileStore(root).getUsableSpace()));
                return;
            }
            fit(root, archive, dir, vocabulary);
        }
    }

    private static void fit(Path root, Path archive, Path folder, List<String> vocabulary) throws Exception {
        var stream = new Stream(archive, vocabulary);
        var validation = validation(root, vocabulary);
        var progress = folder.resolve("progress.json");
        var records = Files.exists(progress) ? new ArrayList<>(List.of(Data.JSON.readValue(progress.toFile(), Progress[].class))) :
            new ArrayList<Progress>();
        var prior = records.isEmpty() ? null : records.getLast();
        var inherited = prior == null ? START : folder.resolve(prior.weights());
        if (prior != null) Data.require(Data.sha(inherited).equals(prior.digest()), "Resumed optimizer changed");
        var exposure = new TreeMap<String,Long>();
        var distinct = new HashSet<String>();
        long proof = 0, tokens = 0;
        long stored = prior == null ? 0 : prior.wallNanos();
        int last = prior == null ? 0 : prior.step();
        long started = System.nanoTime();
        String reason = "TARGET_REACHED";
        try (var model = Fit014.model(vocabulary.size(), inherited)) {
            if (prior == null) save(model, folder, records, 0, 0, 0, 0, 0, exposure, validation);
            for (int step = 1; step <= LIMIT; step++) {
                if (step > last && (stored + System.nanoTime() - started > 55L * 60 * 1_000_000_000L ||
                    (step % 16 == 1 && Files.getFileStore(root).getUsableSpace() < FREE))) {
                    reason = Files.getFileStore(root).getUsableSpace() < FREE ? "STORAGE_RESERVE" : "WALL_CAP";
                    break;
                }
                var examples = new ArrayList<Transformer012.Example>();
                for (int i = 0; i < 8; i++) {
                    var picked = stream.next();
                    var row = picked.sample();
                    examples.add(row);
                    distinct.add(row.id());
                    proof += row.sequence().length - row.proofStart();
                    tokens += row.sequence().length - 1;
                    exposure.merge(picked.source() + "/" + row.environment() + "/" + row.mechanism(), 1L, Long::sum);
                }
                if (prior != null && step <= prior.step()) continue;
                model.train(examples);
                last = step;
                if (step % 3072 == 0) save(model, folder, records, last, distinct.size(), proof, tokens,
                    stored + System.nanoTime() - started, exposure, validation);
            }
            if (records.getLast().step() < last) save(model, folder, records, last, distinct.size(), proof, tokens,
                stored + System.nanoTime() - started, exposure, validation);
        }
        Fit014.save(folder.resolve("status.json"), Map.of("step", last, "stop", reason, "uniqueRoots", distinct.size()));
    }

    private static List<Transformer012.Example> validation(Path root, List<String> vocabulary) throws Exception {
        if (!Data.read(root.resolve("corpus/manifest.json")).required("recovery").asBoolean())
            return Fit012.validation(Fit013.dataset(Path.of("runs/v013-scale").toRealPath(), true, true).validation(), 128);
        Data.require(Data.sha(Path.of("V015_ARCHIVE_RECOVERY.md")).equals(
            "87adde49098456ac792929f2233e5507ac9170f813e4e9066a42ebecd13dfb03"), "Recovery registration changed");
        Data.require(Data.sha(Path.of("V015_RESUMPTION_ADDENDUM.md")).equals(
            "a07e3e8ffc310617c224f2daab39a7836027bb97ad1e4fa1fa6bba84c004d7ab"), "Validation recovery changed");
        var archive = Path.of("runs/v014-cumulative");
        var result = new ArrayList<Transformer012.Example>();
        for (int site = 0; site < 8; site++) {
            for (var row : Data.read(archive.resolve("policy/rl-holdout/monitor-" + site + "/teachers.json"))) {
                var receipt = row.required("audit");
                Data.require(receipt.required("status").asText().equals("VERIFIED") && receipt.required("axioms").isEmpty() &&
                    receipt.required("forbidden").isEmpty() &&
                    Data.sha(archive.resolve(row.required("source").asText())).equals(row.required("digest").asText()),
                    "Unverified token validation derivation");
                var goal = row.required("goal");
                var tokens = new ArrayList<Integer>();
                goal.required("context").forEach(word -> tokens.add(vocabulary.indexOf(word.asText())));
                int start = tokens.size();
                row.required("program").forEach(word -> tokens.add(vocabulary.indexOf(word.asText())));
                tokens.add(vocabulary.indexOf("EOS"));
                result.add(new Transformer012.Example(tokens.stream().mapToInt(Integer::intValue).toArray(), start,
                    goal.required("environment").asText(), "fresh-validation", 0, goal.required("id").asText()));
            }
        }
        return result;
    }

    private static void save(Transformer012 model, Path folder, List<Progress> records, int step, long unique, long proof,
                             long tokens, long time, Map<String,Long> exposure, List<Transformer012.Example> validation) throws Exception {
        var path = folder.resolve("step-" + step + ".weights");
        if (!Files.exists(path)) model.save(path);
        else {
            var temporary = Files.createTempDirectory(folder, "recover-").resolve("weights.bin");
            model.save(temporary);
            Data.require(Data.sha(temporary).equals(Data.sha(path)), "Orphan fit checkpoint changed");
        }
        var newRecord = new Progress(step, unique, proof, tokens, time, path.getFileName().toString(), Data.sha(path),
            model.validation(validation), new TreeMap<>(exposure));
        records.add(newRecord);
        Fit014.save(folder.resolve("progress.json"), records);
        System.out.printf("step %,d, unique roots %,d, proof tokens %,d, checked loss %.4f%n",
            step, unique, proof, newRecord.validation().proofLoss());
    }

    private static void evaluate(Path root, String which, int vocabulary) throws Exception {
        Path checkpoint;
        switch (which) {
            case "v013" -> {
                checkpoint = Fit014.CURRENT;
                Data.require(Data.sha(checkpoint).equals(Fit014.CURRENT_HASH), "Historical optimizer changed");
            }
            case "v014" -> checkpoint = START;
            default -> {
                var fit = root.resolve("fit");
                var matched = new ArrayList<JsonNode>();
                for (var row : Data.read(fit.resolve("progress.json"))) if (row.required("step").asText().equals(which)) matched.add(row);
                Data.require(matched.size() == 1, "Missing frozen checkpoint");
                var row = matched.getFirst();
                checkpoint = fit.resolve(row.required("weights").asText());
                Data.require(Data.sha(checkpoint).equals(row.required("digest").asText()), "Evaluation weights changed");
            }
        }
        try (var model = Fit014.model(vocabulary, checkpoint); var predictor = model.prediction()) {
            call("evaluate", new Class<?>[]{Path.class, String.class, Function.class}, root, "track-a-" + which,
                (Function<int[],float[]>)predictor::next);
        }
    }

    private static Object call(String method, Class<?>[] signature, Object... args) throws Exception {
        try {
            return Class.forName("genesis.Panel015").getMethod(method, signature).invoke(null, args);
        } catch (InvocationTargetException problem) {
            if (problem.getCause() instanceof Exception error) throw error;
            throw problem;
        }
    }

    private static final class Stream {
        private final Queue[][] queues = new Queue[3][2];
        private final long[] draws = new long[3];
        private int index;

        Stream(Path root, List<String> vocabulary) throws Exception {
            var byLane = new TreeMap<String,List<JsonNode>>();
            for (var shard : Data.read(root.resolve("manifest.json")).required("shards")) {
                String bucket = shard.required("version").asText() + "/" + shard.required("environment").asText();
                byLane.computeIfAbsent(bucket, ignored -> new ArrayList<>()).add(shard);
            }
            var tokens = new HashMap<String,Integer>();
            for (int i = 0; i < vocabulary.size(); i++) tokens.put(vocabulary.get(i), i);
            for (int i = 0; i < VERSIONS.size(); i++) for (int j = 0; j < ENVIRONMENTS.size(); j++) {
                var rows = byLane.get(VERSIONS.get(i) + "/" + ENVIRONMENTS.get(j));
                Data.require(rows != null && !rows.isEmpty(), "Missing compressed training stratum");
                queues[i][j] = new Queue(root, rows, tokens, 150307L + i * 19 + j);
            }
        }

        Example next() throws Exception {
            int slot = index++ % 8;
            int source = slot == 0 ? 0 : slot <= 3 ? 1 : 2;
            int environment = draws[source]++ % 4 == 0 ? 0 : 1;
            return queues[source][environment].next();
        }
    }

    private static final class Queue {
        private final Path root;
        private final List<JsonNode> shards;
        private final Map<String,Integer> tokens;
        private final Random random;
        private List<Example> rows = List.of();
        private int nextShard, nextRow;

        Queue(Path root, List<JsonNode> shards, Map<String,Integer> tokens, long seed) {
            this.root = root;
            this.shards = new ArrayList<>(shards);
            this.tokens = tokens;
            random = new Random(seed);
            Collections.shuffle(this.shards, random);
        }

        Example next() throws Exception {
            while (nextRow >= rows.size()) {
                if (nextShard >= shards.size()) {
                    nextShard = 0;
                    Collections.shuffle(shards, random);
                }
                var shard = shards.get(nextShard++);
                var digest = shard.required("rows").required("digest").asText();
                Data.require(digest.matches("[0-9a-f]{64}"), "Bad compressed object identity");
                var omitted = new HashSet<Integer>();
                shard.required("omitted").forEach(i -> omitted.add(i.asInt()));
                var entries = new ArrayList<Example>();
                var fingerprint = MessageDigest.getInstance("SHA-256");
                try (var input = new DigestInputStream(new GZIPInputStream(Files.newInputStream(root.resolve("objects/" + digest + ".gz"))),
                    fingerprint)) {
                    var decoded = Data.JSON.readTree(input);
                    int index = 0;
                    for (var row : decoded) {
                        if (omitted.contains(index++)) continue;
                        var context = row.required("context");
                        var program = row.required("program");
                        int[] sequence = new int[context.size() + program.size() + 1];
                        int n = 0;
                        for (var token : context) sequence[n++] = tokens.get(token.asText());
                        for (var token : program) sequence[n++] = tokens.get(token.asText());
                        sequence[n] = tokens.get("EOS");
                        var example = new Transformer012.Example(sequence, context.size(), shard.required("environment").asText(),
                            row.required("mechanism").asText(), row.required("level").asInt(), row.required("id").asText());
                        entries.add(new Example(example, shard.required("version").asText()));
                    }
                }
                Data.require(HexFormat.of().formatHex(fingerprint.digest()).equals(digest), "Compressed shard changed during exposure");
                Data.require(entries.size() == shard.required("eligible").asInt(), "Shard eligibility changed");
                Collections.shuffle(entries, random);
                rows = entries;
                nextRow = 0;
            }
            return rows.get(nextRow++);
        }
    }

    private Fit015() {}
}
