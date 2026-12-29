package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/** Supervised dynamic procedure selection using the frozen Genesis proof grammar. */
public final class Select016 {
    private static final String REGISTRATION = "b6c084e9349d766b52a50784897a5604c8ac09795dd54378ffd71f3b5d5ae157";
    private static final String START = "d16fa9e1b98567c6327cc69a7f729e83689582a8ad4c6927e532ecee2abc6dbb";
    private static final int CHECKS = 3;
    private static final long CPU_CAP = 85_000_000;
    record Example(Transformer012.Example sample, String key) {}
    record SetRows(List<JsonNode> queries, Map<String,Map<String,JsonNode>> answers, int excluded) {}
    record Pick(String key, String lineage, String kind, String policy, boolean verified, String address,
                int checks, int neuralCalls, int inspections, int expanded, long measuredScoreNanos,
                long measuredScoreCpu, long recordedMatchNanos, String certificate, String digest) {}
    record Point(int step, int successes, int attempts, long elapsedNanos, String file, String hash, int uniqueExamples) {}

    public static void main(String[] args) throws Exception {
        Data.require(Data.sha(Path.of("V016_NEURAL_REGISTRATION.md")).equals(REGISTRATION), "Selector registration changed");
        var root = Path.of(args[0]).toRealPath();
        var out = root.resolve("selector");
        var bind = Data.read(out.resolve("registration.json"));
        Data.require(bind.required("protocol").asText().equals(REGISTRATION), "Selector corpus protocol changed");
        var history = Path.of("runs/v015-multiverse/fit/step-12288.weights");
        Data.require(Data.sha(history).equals(START), "Frozen selector starting weights changed");
        var codec = new ArrayList<String>();
        Data.read(Path.of("runs/v015-multiverse/corpus/vocabulary.json")).forEach(x -> codec.add(x.asText()));
        var prompts = new HashSet<String>();
        var train = data(root, out, bind, "train", prompts);
        var validation = data(root, out, bind, "validate", prompts);
        var positives = new ArrayList<Example>();
        var negatives = new ArrayList<Example>();
        var lineages = new HashSet<String>();
        var kinds = new HashSet<String>();
        for (var query : train.queries()) {
            String id = query.required("key").asText();
            for (var choice : query.required("candidates")) {
                var outcome = answer(train, id, address(choice));
                var status = outcome.required("status").asText();
                if (status.equals("CENSORED")) continue;
                boolean verified = status.equals("VERIFIED");
                var prefix = tokens(choice, codec);
                var extended = java.util.Arrays.copyOf(prefix, prefix.length + 1);
                extended[prefix.length] = codec.indexOf(verified ? "N1" : "N0");
                var row = new Transformer012.Example(extended, prefix.length, "selector", query.required("kind").asText(), 0, id);
                if (verified) {
                    positives.add(new Example(row, id + "/" + address(choice)));
                    lineages.add(query.required("lineage").asText());
                    kinds.add(query.required("kind").asText());
                } else negatives.add(new Example(row, id + "/" + address(choice)));
            }
        }
        long goodValidation = validation.queries().stream().filter(q -> validation.answers().getOrDefault(q.required("key").asText(), Map.of())
            .values().stream().anyMatch(a -> a.required("status").asText().equals("VERIFIED"))).count();
        boolean qualified = positives.size() >= 24 && kinds.size() >= 2 && lineages.size() >= 6 && goodValidation >= 8 &&
            negatives.size() >= 24;
        Fit014.save(out.resolve("qualification.json"), Map.of("qualified", qualified, "positivePairs", positives.size(),
            "negativePairs", negatives.size(), "trainingLineages", lineages, "mechanisms", kinds,
            "validationWithVerified", goodValidation, "trainExcluded", train.excluded(), "validationExcluded", validation.excluded(),
            "checksPerTarget", CHECKS, "matchingAndScoringCpuNanos", CPU_CAP));
        if (!qualified) return;
        var points = new ArrayList<Point>();
        var seen = new HashSet<String>();
        var random = new Random(161509);
        var manifest = out.resolve("trained.json");
        Point best;
        if (!Files.exists(manifest)) {
            long start = System.nanoTime();
            try (var model = Fit014.model(codec.size(), history)) {
                for (int step = 0; step <= 192; step++) {
                    if (step % 48 == 0) {
                        try (var prediction = model.prediction()) {
                            var choices = compare(validation, "neural", codec, prediction);
                            int success = (int)choices.stream().filter(Pick::verified).count();
                            int attempts = choices.stream().mapToInt(Pick::checks).sum();
                            String file = "selection-step-" + step + ".weights";
                            var destination = out.resolve(file);
                            if (Files.exists(destination)) {
                                var diagnostic = Files.createTempDirectory(out, "replay-").resolve(file);
                                model.save(diagnostic);
                                Data.require(Data.sha(diagnostic).equals(Data.sha(destination)), "Orphan selector checkpoint changed");
                            } else model.save(destination);
                            points.add(new Point(step, success, attempts, System.nanoTime() - start, file, Data.sha(destination), seen.size()));
                            Fit014.save(out.resolve("curve.json"), points);
                        }
                    }
                    if (step == 192) break;
                    var batch = new ArrayList<Transformer012.Example>();
                    for (int i = 0; i < 8; i++) {
                        var pool = i % 2 == 0 ? positives : negatives;
                        var selected = pool.get(random.nextInt(pool.size()));
                        seen.add(selected.key());
                        batch.add(selected.sample());
                    }
                    Data.require(Float.isFinite(model.trainProofTargets(batch)), "Nonfinite selector training loss");
                }
            }
            best = points.stream().max(Comparator.<Point>comparingInt(Point::successes).thenComparingInt(p -> -p.step())).orElseThrow();
            Fit014.save(manifest, best);
        } else best = Data.JSON.readValue(manifest.toFile(), Point.class);
        // Final outcome labels are opened only after the validation-selected weights are committed.
        var assessed = data(root, out, bind, "evaluate", prompts);
        var file = out.resolve(best.file());
        Data.require(Data.sha(file).equals(best.hash()), "Frozen selector checkpoint changed");
        try (var model = Fit014.model(codec.size(), file); var pred = model.prediction()) {
            var results = new ArrayList<Pick>();
            results.addAll(compare(assessed, "library", codec, null));
            results.addAll(compare(assessed, "specificity", codec, null));
            results.addAll(compare(assessed, "neural", codec, pred));
            Fit014.save(out.resolve("assessment.json"), Map.of("checkpoint", best, "results", results,
                "screenedGoals", assessed.excluded(), "qualified", true));
        }
    }

    private static SetRows data(Path root, Path out, JsonNode bind, String id, HashSet<String> seen) throws Exception {
        var queries = out.resolve(id + "-queries.json");
        var answers = out.resolve(id + "-answers.json");
        Data.require(Data.sha(queries).equals(bind.required(id + "Queries").asText()) &&
            Data.sha(answers).equals(bind.required(id + "Answers").asText()), "Uncommitted selector cohort");
        var judgments = new HashMap<String,Map<String,JsonNode>>();
        var validated = new HashSet<String>();
        for (var a : Data.read(answers)) {
            if (a.required("status").asText().equals("VERIFIED") && validated.add(a.required("file").asText()))
                Data.require(Data.sha(root.resolve(a.required("file").asText())).equals(a.required("hash").asText()), "Selector certificate changed");
            judgments.computeIfAbsent(a.required("key").asText(), missing -> new HashMap<>()).put(address(a), a);
        }
        var tasks = new ArrayList<JsonNode>();
        int rejected = 0;
        for (var q : Data.read(queries)) {
            if (!seen.add(q.required("context").toString())) { rejected++; continue; }
            if (!q.required("candidates").isEmpty()) tasks.add(q);
        }
        return new SetRows(tasks, judgments, rejected);
    }

    private static List<Pick> compare(SetRows set, String method, List<String> vocab, Transformer012.Prediction predictor) throws Exception {
        var results = new ArrayList<Pick>();
        var timer = java.lang.management.ManagementFactory.getThreadMXBean();
        for (var task : set.queries()) {
            var candidates = new ArrayList<JsonNode>();
            task.required("candidates").forEach(candidates::add);
            var measures = new TreeMap<String,Float>();
            long started = System.nanoTime(), cpuStart = timer.getCurrentThreadCpuTime();
            if (method.equals("specificity")) {
                candidates.sort(Comparator.<JsonNode>comparingInt(c -> -c.required("acquiredSupport").asInt())
                    .thenComparingInt(c -> -c.required("work").asInt()).thenComparing(Select016::address));
            } else if (method.equals("neural")) {
                int yes = vocab.indexOf("N1"), no = vocab.indexOf("N0");
                for (var candidate : candidates) {
                    if (timer.getCurrentThreadCpuTime() - cpuStart >= CPU_CAP) break;
                    var logits = predictor.next(tokens(candidate, vocab));
                    measures.put(address(candidate), logits[yes] - logits[no]);
                }
                candidates.sort(Comparator.<JsonNode>comparingDouble(c -> -measures.getOrDefault(address(c), Float.NEGATIVE_INFINITY))
                    .thenComparing(Select016::address));
            }
            long scoreElapsed = System.nanoTime() - started, scoreCpu = timer.getCurrentThreadCpuTime() - cpuStart;
            String id = task.required("key").asText();
            int checks = 0, tally = 0;
            long match = 0;
            JsonNode solved = null;
            for (var choice : candidates) {
                if (checks == CHECKS || scoreCpu + match >= CPU_CAP) break;
                var outcome = answer(set, id, address(choice));
                checks++;
                tally += outcome.required("inspections").asInt();
                match += outcome.required("nanos").asLong();
                if (outcome.required("status").asText().equals("VERIFIED") && scoreCpu + match <= CPU_CAP) {
                    solved = outcome;
                    break;
                }
            }
            results.add(new Pick(id, task.required("lineage").asText(), task.required("kind").asText(), method,
                solved != null, solved == null ? "" : address(solved), checks, measures.size(), tally,
                solved == null ? 0 : solved.required("expansions").asInt(), scoreElapsed, scoreCpu, match,
                solved == null ? "" : solved.required("file").asText(), solved == null ? "" : solved.required("hash").asText()));
        }
        return results;
    }

    private static JsonNode answer(SetRows data, String key, String candidate) { return data.answers().get(key).get(candidate); }
    private static String address(JsonNode candidate) { return candidate.required("address").asText(); }

    private static int[] tokens(JsonNode candidate, List<String> vocabulary) throws Exception {
        var context = candidate.required("context");
        var tokens = new int[context.size()];
        for (int i = 0; i < tokens.length; i++) {
            tokens[i] = vocabulary.indexOf(context.get(i).asText());
            Data.require(tokens[i] >= 0, "Selector vocabulary mismatch");
        }
        Data.require(tokens.length < Transformer012.CAP, "Selector context exceeds sequence limit");
        return tokens;
    }

    private Select016() {}
}
