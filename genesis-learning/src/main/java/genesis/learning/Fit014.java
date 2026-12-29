package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** Matched proof-token replay. Inspired by DoReMi's domain-aware mixture calibration, Xie et al. (2023). */
public final class Fit014 {
    static final String PROTOCOL = "12a52e60e36644cd737766071854caaebe07f52a20dc01c58777b2eb9f5cbb1d";
    static final String EXECUTION = "b3afd2dd9226610860c3ff303c2e4d55a0a09e29ab2f3a399d0e88a79462243c";
    static final Path HISTORICAL = Path.of("runs/v012-scale/capacity-5m/step-3072.weights");
    static final Path CURRENT = Path.of("runs/v013-scale/fit-5m-100k/step-12551.weights");
    static final String HISTORICAL_HASH = "7421cd7e4c9f60d047d3ad6657d29f376bfa5a51d2cc8e0fa609a759f477ceda";
    static final String CURRENT_HASH = "942d9eefac1025a721fb28fcfd17ada792f525b983587b086595b403d26055cf";
    static final int PHASE = 65_536;
    record Row(Transformer012.Example sample, String stratum) {}
    record Corpus(List<Row> train, List<Transformer012.Example> validation, String summary) {}
    record Batch(List<Transformer012.Example> rows, int tokens, int historical, int unique) {}
    record Saved(int step, int tokens, int historicalTokens, int unique, long fitNanos, double loss,
                 String checkpoint, String hash, Transformer012.Validation historical, Transformer012.Validation current) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length > 3) throw new IllegalArgumentException("Usage: Fit014 RUN calibrate|C|D|E [seed]");
        var root = Path.of(args[0]).toRealPath();
        check();
        var vocabulary = vocabulary();
        var keywords = new HashMap<String,Integer>();
        for (int i = 0; i < vocabulary.size(); i++) keywords.put(vocabulary.get(i), i);
        var old = corpus(Path.of("runs/v012-scale"), keywords, false);
        var current = corpus(Path.of("runs/v013-scale"), keywords, true);
        if (args[1].equals("calibrate")) {
            calibrate(root, vocabulary.size(), old, current);
            return;
        }
        String arm = args[1];
        long seed = Long.parseLong(args[2]);
        Data.require(List.of("C", "D", "E").contains(arm) && (seed == 140513 || seed == 140657), "Unregistered fit");
        var folder = Files.createDirectories(root.resolve("fit-" + arm + "-" + seed));
        try (var channel = FileChannel.open(folder.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            Data.require(lock != null, "Already fitting this arm");
            fit(root, folder, arm, seed, vocabulary.size(), old, current);
        }
    }

    static void check() throws Exception {
        Data.require(Data.sha(Path.of("V014_RESEARCH_PROTOCOL.md")).equals(PROTOCOL) &&
            Data.sha(Path.of("V014_EXECUTION_REGISTRATION.md")).equals(EXECUTION), "Research registration changed");
        Data.require(Data.sha(HISTORICAL).equals(HISTORICAL_HASH) && Data.sha(CURRENT).equals(CURRENT_HASH), "Frozen model changed");
    }

    static List<String> vocabulary() throws Exception {
        checkVocabulary();
        var words = new ArrayList<String>();
        Data.read(Path.of("runs/v013-scale/vocabulary.json")).forEach(node -> words.add(node.asText()));
        return List.copyOf(words);
    }

    private static void checkVocabulary() throws Exception {
        Data.require(Data.sha(Path.of("runs/v012-scale/vocabulary.json")).equals(
            Data.sha(Path.of("runs/v013-scale/vocabulary.json"))), "Vocabulary changed");
    }

    static Transformer012 model(int vocabulary, Path checkpoint) throws Exception {
        var model = new Transformer012(vocabulary, 320, 4, 140513);
        try {
            model.load(checkpoint);
            return model;
        } catch (Exception problem) {
            model.close();
            throw problem;
        }
    }

    private static Corpus corpus(Path directory, Map<String,Integer> tokens, boolean sample) throws Exception {
        var summary = directory.resolve("factory-summary.json");
        var train = new ArrayList<Row>();
        var validation = new ArrayList<Transformer012.Example>();
        var sourceHashes = new HashMap<Path,String>();
        for (var shard : Data.read(summary).required("shards")) {
            var site = shard.has("site") ? shard.required("site") : shard.required("schedule");
            boolean training = site.required("role").asText().equals("train");
            var payload = directory.resolve(shard.required("rows").asText());
            Data.require(Data.sha(payload).equals(shard.required("digest").asText()), "Unsealed training rows");
            int index = 0;
            for (var row : Data.read(payload)) {
                if (training && sample && index++ % 8 != 0) continue;
                var audit = row.required("audit");
                Data.require(audit.required("status").asText().equals("VERIFIED") && audit.required("axioms").isEmpty()
                    && audit.required("forbidden").isEmpty(), "Invalid receipt");
                var source = directory.resolve(row.required("source").asText());
                if (!sourceHashes.containsKey(source)) sourceHashes.put(source, Data.sha(source));
                Data.require(sourceHashes.get(source).equals(row.required("sourceHash").asText()), "Native source changed");
                var context = row.required("context");
                var program = row.required("program");
                int[] sequence = new int[context.size() + program.size() + 1];
                int cursor = 0;
                for (var token : context) sequence[cursor++] = tokens.get(token.asText());
                for (var token : program) sequence[cursor++] = tokens.get(token.asText());
                sequence[cursor] = tokens.get("EOS");
                var example = new Transformer012.Example(sequence, context.size(), site.required("environment").asText(),
                    row.required("mechanism").asText(), row.required("level").asInt(), row.required("id").asText());
                String group = String.join("/", example.environment(), example.mechanism(), String.valueOf(example.level()),
                    String.valueOf(audit.required("dependencies").size() / 4), String.valueOf(row.path("primitiveSteps").asInt() / 8));
                if (training) train.add(new Row(example, group));
                else validation.add(example);
            }
        }
        Collections.shuffle(validation, new Random(140357));
        return new Corpus(List.copyOf(train), List.copyOf(validation.subList(0, Math.min(128, validation.size()))), Data.sha(summary));
    }

    private static void calibrate(Path root, int vocabulary, Corpus old, Corpus current) throws Exception {
        var file = root.resolve("mixture-calibration.json");
        if (Files.exists(file)) return;
        try (var a = model(vocabulary, HISTORICAL); var b = model(vocabulary, CURRENT)) {
            var aa = a.validation(old.validation());
            var ab = a.validation(current.validation());
            var ba = b.validation(old.validation());
            var bb = b.validation(current.validation());
            double historyGap = ba.proofLoss() / aa.proofLoss();
            double compositionGap = ab.proofLoss() / bb.proofLoss();
            double ratio = historyGap > 1.25 && compositionGap <= 1.25 ? .75 :
                compositionGap > 1.25 && historyGap <= 1.25 ? .25 : .5;
            save(file, Map.of("historicalRatio", ratio, "historyGap", historyGap, "compositionGap", compositionGap,
                "v012History", aa, "v012Composition", ab, "v013History", ba, "v013Composition", bb,
                "historicalCorpus", old.summary(), "currentCorpus", current.summary(), "registration", EXECUTION));
        }
    }

    private static void fit(Path root, Path folder, String arm, long seed, int vocabulary, Corpus old, Corpus current) throws Exception {
        var calibrationFile = root.resolve("mixture-calibration.json");
        var calibration = Data.read(calibrationFile);
        Data.require(calibration.required("historicalCorpus").asText().equals(old.summary()) &&
            calibration.required("currentCorpus").asText().equals(current.summary()), "Calibration corpus drift");
        double proportion = arm.equals("C") ? 0 : calibration.required("historicalRatio").asDouble();
        var identity = Map.of("arm", arm, "seed", seed, "historicalRatio", proportion, "calibration", Data.sha(calibrationFile),
            "oldCorpus", old.summary(), "currentCorpus", current.summary(), "start", arm.equals("E") ? CURRENT_HASH : HISTORICAL_HASH,
            "oldRows", old.train().size(), "newRows", current.train().size());
        var manifest = folder.resolve("manifest.json");
        if (Files.exists(manifest)) Data.require(Data.read(manifest).equals(Data.JSON.valueToTree(identity)), "Fit manifest drift");
        else save(manifest, identity);
        var progress = folder.resolve("progress.json");
        var history = Files.exists(progress) ? new ArrayList<>(List.of(Data.JSON.readValue(progress.toFile(), Saved[].class))) :
            new ArrayList<Saved>();
        var prior = history.isEmpty() ? null : history.getLast();
        var starting = prior == null ? arm.equals("E") ? CURRENT : HISTORICAL : folder.resolve(prior.checkpoint());
        if (prior != null) Data.require(Data.sha(starting).equals(prior.hash()), "Fit weight drift");
        int tokens = 0, historical = 0, step = 0;
        var seen = new HashSet<String>();
        var random = new Random(seed);
        var olds = new Sampler(old.train(), random);
        var news = new Sampler(current.train(), random);
        var plan = new ArrayList<Batch>();
        while (tokens < 2 * PHASE) {
            int boundary = tokens < PHASE ? PHASE : 2 * PHASE;
            var rows = new ArrayList<Transformer012.Example>();
            while (rows.size() < 4 && tokens < boundary) {
                boolean historicalRow = historical < proportion * (tokens + 15);
                var row = historicalRow ? olds.next() : news.next();
                int proofCount = Math.min(row.sequence().length - row.proofStart(), boundary - tokens);
                int length = row.proofStart() + proofCount;
                rows.add(new Transformer012.Example(Arrays.copyOf(row.sequence(), length), row.proofStart(),
                    row.environment(), row.mechanism(), row.level(), row.id()));
                seen.add(row.id());
                tokens += proofCount;
                if (historicalRow) historical += proofCount;
            }
            plan.add(new Batch(List.copyOf(rows), tokens, historical, seen.size()));
        }
        long start = System.nanoTime();
        long priorNanos = prior == null ? 0 : prior.fitNanos();
        double loss = prior == null ? 0 : prior.loss() * prior.step();
        try (var model = model(vocabulary, starting)) {
            for (var batch : plan) {
                step++;
                if (prior != null && step <= prior.step()) continue;
                loss += model.trainProofTargets(batch.rows());
                boolean endpoint = batch.tokens() % PHASE == 0;
                if (!endpoint && step % 256 != 0) continue;
                var checkpoint = folder.resolve("step-" + step + ".weights");
                if (!Files.exists(checkpoint)) model.save(checkpoint);
                else {
                    var candidate = Files.createTempDirectory(folder, "recover-").resolve("weights.bin");
                    model.save(candidate);
                    Data.require(Data.sha(checkpoint).equals(Data.sha(candidate)), "Orphan checkpoint drift");
                }
                var item = new Saved(step, batch.tokens(), batch.historical(), batch.unique(), priorNanos + System.nanoTime() - start,
                    loss / step, checkpoint.getFileName().toString(), Data.sha(checkpoint),
                    endpoint ? model.validation(old.validation()) : null, endpoint ? model.validation(current.validation()) : null);
                history.add(item);
                save(progress, history);
                System.out.println(item);
            }
        }
    }

    private static final class Sampler {
        private final List<List<Row>> strata;
        private final int[] offsets;
        private final Random random;
        private int index;

        Sampler(List<Row> rows, Random random) {
            this.random = random;
            var byStratum = new TreeMap<String,List<Row>>();
            for (var row : rows) byStratum.computeIfAbsent(row.stratum(), ignored -> new ArrayList<>()).add(row);
            strata = new ArrayList<>(byStratum.values());
            Collections.shuffle(strata, random);
            strata.forEach(group -> Collections.shuffle(group, random));
            offsets = new int[strata.size()];
        }

        Transformer012.Example next() {
            int group = index++ % strata.size();
            var candidates = strata.get(group);
            if (offsets[group] == candidates.size()) {
                Collections.shuffle(candidates, random);
                offsets[group] = 0;
            }
            return candidates.get(offsets[group]++).sample();
        }
    }

    static void save(Path file, Object value) throws Exception {
        var temp = Files.createTempFile(file.getParent(), "commit-", ".tmp");
        Data.JSON.writeValue(temp.toFile(), value);
        Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private Fit014() {}
}
