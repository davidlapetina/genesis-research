package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.function.Function;

/** Terminal-reward Level 1 experiment with per-action semantic masks from actual on-policy rollouts. */
public final class Campaign013 {
    private static final String ORIGINAL = "7421cd7e4c9f60d047d3ad6657d29f376bfa5a51d2cc8e0fa609a759f477ceda";
    private static final int WIDTH = 320, LAYERS = 4, ROUNDS = 12;
    private static final long SEED = 130907;
    private static final double TEMPERATURE = .55;
    record Progress(String arm, int round, int attempted, int verified, int positiveLineages, double meanReward,
                    int optimizerUpdates, int replayExamples, Double loss, String weights, String digest) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 2 || args.length > 3) throw new IllegalArgumentException("Usage: Campaign013 ROOT reserve|qualify|ARM [rounds]");
        var root = Path.of(args[0]).toRealPath();
        var mode = args[1];
        if (mode.equals("reserve")) {
            reserve(root);
            return;
        }
        var original = Path.of("runs/v012-scale/capacity-5m/step-3072.weights");
        Data.require(Data.sha(original).equals(ORIGINAL), "Frozen 5.04M checkpoint changed");
        if (mode.equals("freeze")) {
            freeze(root);
            return;
        }
        var vocabulary = new ArrayList<String>();
        Data.read(root.resolve("vocabulary.json")).forEach(x -> vocabulary.add(x.asText()));
        if (mode.equals("qualify")) {
            qualify(root, original, vocabulary.size());
        } else if (List.of("synthetic", "expert", "rl", "rl-replay").contains(mode)) {
            var gate = Data.read(root.resolve("policy/gate.json"));
            Data.require(gate.required("qualified").asBoolean(), "Level 1 qualification closed");
            train(root, mode, original, vocabulary, args.length == 3 ? Integer.parseInt(args[2]) : ROUNDS);
        } else if (List.of("lexical", "typed", "beam", "symbolic", "retrieval", "hybrid", "composition", "unplanted").contains(mode)) {
            requireFrozen(root);
            if (List.of("symbolic", "retrieval").contains(mode)) run(root, "benchmark-" + mode, "assessment", -1, 0, mode, null);
            else {
                String role = List.of("composition", "unplanted").contains(mode) ? mode : "assessment";
                String decoder = mode.equals("hybrid") ? mode :
                    role.equals("assessment") ? mode.toUpperCase(java.util.Locale.ROOT) : "TYPED";
                try (var model = open(original, vocabulary.size()); var prediction = model.prediction()) {
                    run(root, "benchmark-" + mode, role, -1, 0, decoder, prediction::next);
                }
            }
        } else if (mode.startsWith("assess-")) {
            requireFrozen(root);
            var arm = mode.substring(7);
            var folder = root.resolve("policy/update-" + arm);
            var progress = progress(folder).getLast();
            Data.require(progress.round() == ROUNDS - 1, "Policy arm has not finished");
            var path = folder.resolve(progress.weights());
            Data.require(Data.sha(path).equals(progress.digest()), "Selected policy checkpoint changed");
            try (var model = open(path, vocabulary.size()); var prediction = model.prediction()) {
                run(root, mode, "assessment", -1, 0, "TYPED", prediction::next);
            }
        } else if (mode.startsWith("transfer-")) {
            requireFrozen(root);
            transfer(root, mode, vocabulary.size());
        } else if (mode.startsWith("scaling-")) {
            requireFrozen(root);
            boolean matched = mode.endsWith("-matched");
            boolean firstPass = mode.endsWith("-pass");
            int suffix = matched ? "-matched".length() : firstPass ? "-pass".length() : 0;
            String fit = mode.substring(8, mode.length() - suffix);
            var dir = root.resolve("fit-" + fit);
            var all = Data.read(dir.resolve("progress.json"));
            int targetStep = Fit013.MATCHED;
            if (!matched) {
                var complete = Data.read(dir.resolve("complete.json"));
                targetStep = complete.required(firstPass ? "firstPass" : "updates").asInt();
            }
            int step = targetStep;
            var chosen = java.util.stream.StreamSupport.stream(all.spliterator(), false)
                .filter(row -> row.required("step").asInt() == step).findFirst().orElseThrow();
            var path = dir.resolve(chosen.required("checkpoint").asText());
            Data.require(Data.sha(path).equals(chosen.required("hash").asText()), "Scaling checkpoint changed");
            int width = Data.read(dir.resolve("manifest.json")).required("width").asInt();
            try (var model = new Transformer012(vocabulary.size(), width, LAYERS, SEED)) {
                model.load(path);
                try (var prediction = model.prediction()) {
                    run(root, mode, "assessment", -1, 0, "TYPED", prediction::next);
                }
            }
        } else throw new IllegalArgumentException("Unknown policy arm");
    }

    private static Transformer012 open(Path path, int vocabulary) throws Exception {
        return open(path, vocabulary, WIDTH);
    }

    private static Transformer012 open(Path path, int vocabulary, int width) throws Exception {
        var model = new Transformer012(vocabulary, width, LAYERS, SEED);
        try {
            model.load(path);
            return model;
        } catch (Exception problem) {
            model.close();
            throw problem;
        }
    }

    private static void reserve(Path root) throws Exception {
        call("reserve", new Class<?>[]{Path.class}, root);
    }

    private static void requireFrozen(Path root) throws Exception {
        Data.require(Files.isRegularFile(root.resolve("policy/freeze.json")), "Assessment weights must freeze first");
        freeze(root);
    }

    private static void transfer(Path root, String mode, int vocabulary) throws Exception {
        Data.require(Data.sha(Path.of("V013_TRANSFER_ADDENDUM.md")).equals(
            "2fe6445e2d1b26018583460d758218b44eb3b8183eecd984db01e1283b1177ba"), "Transfer registration changed");
        var fields = mode.split("-", 3);
        Data.require(fields.length == 3 && List.of("composition", "unplanted").contains(fields[1]), "Invalid transfer panel");
        String panel = fields[1];
        Path weights;
        int width = WIDTH;
        switch (fields[2]) {
            case "symbolic" -> {
                run(root, mode, panel, -1, 0, "symbolic", null);
                return;
            }
            case "rl" -> {
                var directory = root.resolve("policy/update-rl");
                var state = progress(directory).getLast();
                weights = directory.resolve(state.weights());
                Data.require(Data.sha(weights).equals(state.digest()), "Policy transfer weights changed");
            }
            case "5m", "1m-100k", "1m-10k-current", "5m-10k-current" -> {
                boolean supplemental = !fields[2].equals("5m");
                if (supplemental) {
                    Data.require(panel.equals("composition") && Data.sha(Path.of("V013_COMPOSITION_CONTROLS.md")).equals(
                        "ad0195a54baa9a7ddac9ae303c4a9f8b3b090d7c96026c7fa4de72d186d994b0"), "Composition control registration changed");
                }
                var directory = root.resolve(supplemental ? "fit-" + fields[2] : "fit-5m-100k");
                var states = Data.read(directory.resolve("progress.json"));
                int firstPass = Data.read(directory.resolve("complete.json")).required("firstPass").asInt();
                var state = java.util.stream.StreamSupport.stream(states.spliterator(), false)
                    .filter(row -> row.required("step").asInt() == firstPass).findFirst().orElseThrow();
                weights = directory.resolve(state.required("checkpoint").asText());
                Data.require(Data.sha(weights).equals(state.required("hash").asText()), "Scaling transfer weights changed");
                width = Data.read(directory.resolve("manifest.json")).required("width").asInt();
            }
            default -> throw new IllegalArgumentException("Invalid transfer arm");
        }
        try (var model = open(weights, vocabulary, width); var inference = model.prediction()) {
            run(root, mode, panel, -1, 0, "TYPED", inference::next);
        }
    }

    private static void freeze(Path root) throws Exception {
        var benchmark = Path.of("V013_BENCHMARK_ADDENDUM.md");
        String protocol = "2952aba7daa30a7abf30a412c25a0b724d823d088d14127722755c44f21f11cc";
        Data.require(Data.sha(benchmark).equals(protocol), "Benchmark registration changed");
        var directory = root.resolve("policy");
        var gate = Data.read(directory.resolve("gate.json"));
        var digests = new java.util.TreeMap<String,String>();
        digests.put("frozen", ORIGINAL);
        if (gate.required("qualified").asBoolean()) {
            for (var arm : List.of("synthetic", "expert", "rl", "rl-replay")) {
                var folder = directory.resolve("update-" + arm);
                var steps = progress(folder);
                Data.require(steps.size() == ROUNDS && steps.getLast().round() == ROUNDS - 1, "Policy arm still training: " + arm);
                var last = steps.getLast();
                Data.require(Data.sha(folder.resolve(last.weights())).equals(last.digest()), "Policy checkpoint changed: " + arm);
                digests.put(arm, last.digest());
            }
        }
        var file = directory.resolve("freeze.json");
        var manifest = Data.JSON.valueToTree(Map.of("benchmarkProtocol", protocol, "weights", digests,
            "gate", Data.sha(directory.resolve("gate.json")), "panels", Data.sha(directory.resolve("registration.json"))));
        if (Files.exists(file)) Data.require(Data.read(file).equals(manifest), "Frozen assessment manifest drift");
        else Data.JSON.writeValue(file.toFile(), manifest);
    }

    private static void qualify(Path root, Path original, int vocabulary) throws Exception {
        try (var model = open(original, vocabulary); var prediction = model.prediction()) {
            var rollout = run(root, "qualification-frozen", "qualification", -1, 0, "SAMPLE", prediction::next);
            int good = 0;
            var distinct = new TreeSet<String>();
            for (var trial : rollout) if (verified(root, trial)) {
                good++;
                distinct.add(trial.required("goal").required("lineage").asText());
            }
            int independent = Data.read(root.resolve("policy/assessment.json")).size();
            var gate = Map.of("qualified", good >= 16 && distinct.size() >= 4 && independent == 64,
                "proofs", good, "acquisitionGoals", rollout.size(), "lineages", distinct.size(), "assessmentGoals", independent,
                "level", 1, "level3Required", false, "start", ORIGINAL);
            var output = root.resolve("policy/gate.json");
            if (!Files.exists(output)) Data.JSON.writeValue(output.toFile(), gate);
            else Data.require(Data.read(output).equals(Data.JSON.readTree(Data.JSON.writeValueAsBytes(gate))), "Qualification gate changed");
            System.out.println(gate);
        }
    }

    private static void train(Path root, String arm, Path original, List<String> vocab, int roundsHere) throws Exception {
        Data.require(roundsHere > 0 && roundsHere <= ROUNDS, "Invalid policy invocation cap");
        var directory = Files.createDirectories(root.resolve("policy/update-" + arm));
        var progress = progress(directory);
        var historical = Fit013.dataset(root, false, false).train();
        double competence = .4;
        int previous = 0;
        var active = original;
        if (!progress.isEmpty()) {
            var prior = progress.getLast();
            active = directory.resolve(prior.weights());
            Data.require(Data.sha(active).equals(prior.digest()), "Policy optimizer checkpoint drift");
            previous = prior.round() + 1;
            competence = prior.attempted() == 0 ? .4 : (double)prior.verified() / prior.attempted();
        }
        try (var model = open(active, vocab.size())) {
            for (int round = previous; round < Math.min(ROUNDS, previous + roundsHere); round++) {
                var rng = new Random(SEED + round * 1613L);
                int attempted = 0, good = 0, replay = 0;
                Double loss = null;
                double total = 0;
                var sites = new TreeSet<String>();
                var before = model.updates();
                if (arm.equals("synthetic")) {
                    var demonstration = sample(historical, rng, 24);
                    loss = (double)model.train(demonstration);
                    replay = demonstration.size();
                } else {
                    JsonNode trials;
                    try (var prediction = model.prediction()) {
                        trials = run(root, arm + "-round-" + round, "courses", round, competence, "SAMPLE", prediction::next);
                    }
                    var acquired = new ArrayList<Transformer012.Example>();
                    var trajectories = new ArrayList<Transformer012.MaskedEpisode>();
                    for (var row : trials) {
                        attempted++;
                        var trajectory = example(vocab, row);
                        boolean success = verified(root, row);
                        double reward = success ? 1 + .05 * Math.max(0, 1 - row.required("trace").required("validSteps").asInt() / 120.0) : 0;
                        if (success) {
                            good++;
                            sites.add(row.required("goal").required("lineage").asText());
                            acquired.add(trajectory.trace());
                        }
                        if (!trajectory.allowedAtStep().isEmpty())
                            trajectories.add(new Transformer012.MaskedEpisode(trajectory.trace(), trajectory.allowedAtStep(), (float)reward));
                        total += reward;
                    }
                    if (arm.equals("expert")) {
                        if (!acquired.isEmpty()) loss = (double)model.train(sample(acquired, rng, 24));
                    } else {
                        float mean = (float)trajectories.stream().mapToDouble(Transformer012.MaskedEpisode::advantage).average().orElse(0);
                        var updates = new ArrayList<Transformer012.MaskedEpisode>();
                        for (var trace : trajectories)
                            updates.add(new Transformer012.MaskedEpisode(trace.trace(), trace.allowedAtStep(), trace.advantage() - mean));
                        if (arm.equals("rl-replay")) {
                            for (var row : sample(historical, rng, 4)) {
                                var legal = lexical(vocab, row.environment());
                                updates.add(new Transformer012.MaskedEpisode(row,
                                    java.util.Collections.nCopies(row.sequence().length - row.proofStart(), legal), .5f));
                                replay++;
                            }
                        }
                        if (updates.stream().anyMatch(x -> x.advantage() != 0))
                            loss = (double)model.maskedPolicyGradient(updates, TEMPERATURE);
                    }
                    competence = attempted == 0 ? 0 : (double)good / attempted;
                }
                var checkpoint = directory.resolve("round-" + round + ".weights");
                if (!Files.exists(checkpoint)) model.save(checkpoint);
                else {
                    var candidate = Files.createTempDirectory(directory, "recover-").resolve("weights.bin");
                    model.save(candidate);
                    Data.require(Data.sha(checkpoint).equals(Data.sha(candidate)), "Orphan policy checkpoint differs");
                }
                var entry = new Progress(arm, round, attempted, good, sites.size(), attempted == 0 ? 0 : total / attempted,
                    Math.toIntExact(model.updates() - before), replay, loss, checkpoint.getFileName().toString(), Data.sha(checkpoint));
                progress.add(entry);
                var temp = Files.createTempFile(directory, "policy-progress-", ".tmp");
                Data.JSON.writeValue(temp.toFile(), progress);
                Files.move(temp, directory.resolve("progress.json"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                System.out.println(entry);
            }
        }
    }

    private static ArrayList<Progress> progress(Path folder) throws Exception {
        var file = folder.resolve("progress.json");
        return Files.exists(file) ? new ArrayList<>(List.of(Data.JSON.readValue(file.toFile(), Progress[].class))) : new ArrayList<>();
    }

    static Transformer012.MaskedEpisode example(List<String> vocab, JsonNode sample) {
        var goal = sample.required("goal");
        var prompt = goal.required("context");
        var moves = sample.required("trace").required("moves");
        var sequence = new int[prompt.size() + moves.size()];
        int next = 0;
        for (var token : prompt) sequence[next++] = vocab.indexOf(token.asText());
        var masks = new ArrayList<int[]>();
        for (var step : moves) {
            sequence[next++] = step.required("action").asInt();
            var options = step.required("mask");
            int[] mask = new int[options.size()];
            for (int i = 0; i < mask.length; i++) mask[i] = options.get(i).asInt();
            masks.add(mask);
        }
        var datum = new Transformer012.Example(sequence, prompt.size(), goal.required("environment").asText(),
            "policy", goal.required("difficulty").asInt(), goal.required("id").asText());
        return new Transformer012.MaskedEpisode(datum, List.copyOf(masks), 0);
    }

    static int[] lexical(List<String> vocabulary, String environment) {
        String tag = environment.equals("mixed") ? "M_" : "F_";
        return java.util.stream.IntStream.range(0, vocabulary.size())
            .filter(i -> vocabulary.get(i).startsWith(tag) || vocabulary.get(i).equals("EOS")).toArray();
    }

    private static List<Transformer012.Example> sample(List<Transformer012.Example> rows, Random rng, int size) {
        var chosen = new ArrayList<Transformer012.Example>();
        for (int i = 0; i < size; i++) chosen.add(rows.get(rng.nextInt(rows.size())));
        return chosen;
    }

    static boolean verified(Path root, JsonNode row) throws Exception {
        if (!row.required("status").asText().equals("VERIFIED")) return false;
        var source = root.resolve(row.required("source").asText()).toRealPath();
        Data.require(source.startsWith(root) && Data.sha(source).equals(row.required("digest").asText()), "Policy reward source changed");
        var audit = row.required("audit");
        Data.require(audit.required("status").asText().equals("VERIFIED") && audit.required("axioms").isEmpty() &&
            audit.required("forbidden").isEmpty(), "Policy reward lacks independent verification");
        return true;
    }

    private static JsonNode run(Path root, String tag, String panel, int round, double previous, String mode,
                                Function<int[],float[]> model) throws Exception {
        String path = (String)call("run", new Class<?>[]{Path.class, String.class, String.class, int.class, double.class,
            String.class, Function.class}, root, tag, panel, round, previous, mode, model);
        return Data.read(Path.of(path));
    }

    private static Object call(String method, Class<?>[] signature, Object... args) throws Exception {
        try {
            return Class.forName("genesis.Policy013").getMethod(method, signature).invoke(null, args);
        } catch (InvocationTargetException problem) {
            if (problem.getCause() instanceof Exception cause) throw cause;
            throw problem;
        }
    }

    private Campaign013() {}
}
