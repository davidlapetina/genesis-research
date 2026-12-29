package genesis.learning;

import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/** Terminal-reward study on independently verified, teacher-withheld internal exercises. */
public final class Policy014 {
    private static final List<String> ARMS = List.of("synthetic", "expert", "rl", "rl-replay");
    private static final int ROUNDS = 100;
    private static final double TEMPERATURE = .55;
    private static final String REGISTRATION = "381a099dd30d6915604a961b1d113935b811f0f03a44e1ded4b48331dfc95389";
    record Update(int round, int episodes, int verified, int learnedExamples, long trainingTokens, int updates,
                  double reward, Double loss, long elapsedNanos, String checkpoint, String hash) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: Policy014 RUN reserve|ARM|assess");
        var root = Path.of(args[0]).toRealPath();
        Fit014.check();
        Data.require(Data.sha(Path.of("V014_POLICY_EXECUTION.md")).equals(REGISTRATION), "Policy registration changed");
        var gate = Data.read(root.resolve("competence-gate.json"));
        var qualified = new ArrayList<String>();
        gate.required("qualified").forEach(value -> qualified.add(value.asText()));
        Data.require(!qualified.isEmpty(), "Balanced competence gate closed");
        var results = gate.required("comparisons");
        String chosen = qualified.stream().sorted(Comparator.<String>comparingInt(s ->
            Math.min(results.required(s + "-140513").get(1).asInt(), results.required(s + "-140657").get(1).asInt()))
            .reversed().thenComparing(Comparator.<String>comparingInt(s ->
                Math.min(results.required(s + "-140513").get(0).asInt(), results.required(s + "-140657").get(0).asInt()))
                .reversed()).thenComparing(Comparator.naturalOrder())).findFirst().orElseThrow();
        var checkpoint = Study014.checkpoint(root, "fit-" + chosen + "-140513");
        var selectedFile = root.resolve("policy-selection.json");
        var selected = Map.of("arm", chosen, "seed", 140513, "start", Data.sha(checkpoint), "registration", REGISTRATION,
            "competenceGate", Data.sha(root.resolve("competence-gate.json")));
        if (Files.exists(selectedFile))
            Data.require(Data.read(selectedFile).equals(Data.JSON.valueToTree(selected)), "Policy selection drift");
        else Fit014.save(selectedFile, selected);
        var vocabulary = Fit014.vocabulary();
        String mode = args[1];
        if (mode.equals("reserve"))
            Study014.invoke("genesis.Role014", "reservePolicy", new Class<?>[]{Path.class}, root);
        else if (mode.equals("assess")) assess(root, checkpoint, vocabulary.size());
        else {
            Data.require(ARMS.contains(mode), "Unregistered treatment");
            var directory = Files.createDirectories(root.resolve("policy-update-" + mode));
            try (var channel = FileChannel.open(directory.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                 var lock = channel.tryLock()) {
                Data.require(lock != null, "Policy treatment already active");
                train(root, directory, mode, checkpoint, vocabulary);
            }
        }
    }

    private static void train(Path root, Path output, String arm, Path baseline, List<String> vocabulary) throws Exception {
        var archive = Path.of("runs/v013-scale").toRealPath();
        var old = arm.equals("synthetic") || arm.equals("rl-replay") ? Fit013.dataset(archive, false, false).train() : List.<Transformer012.Example>of();
        var newRows = arm.equals("synthetic") ? Fit013.dataset(archive, true, true).train() : List.<Transformer012.Example>of();
        var state = output.resolve("progress.json");
        var history = Files.exists(state) ? new ArrayList<>(List.of(Data.JSON.readValue(state.toFile(), Update[].class))) :
            new ArrayList<Update>();
        if (history.size() == ROUNDS) return;
        Update prior = history.stream().filter(entry -> !entry.checkpoint().isEmpty()).reduce((a,b) -> b).orElse(null);
        Path starting = prior == null ? baseline : output.resolve(prior.checkpoint());
        if (prior != null) Data.require(Data.sha(starting).equals(prior.hash()), "Optimizer checkpoint changed");
        int begin = prior == null ? 0 : prior.round() + 1;
        history.subList(begin, history.size()).clear();
        double competence = prior == null || prior.episodes() == 0 ? .4 : prior.verified() / (double)prior.episodes();
        long elapsed = prior == null ? 0 : prior.elapsedNanos();
        long start = System.nanoTime();
        long cap = 65L * 60 * 1_000_000_000L;
        try (var model = Fit014.model(vocabulary.size(), starting)) {
            for (int round = begin; round < ROUNDS && elapsed + System.nanoTime() - start < cap; round++) {
                var rng = new Random(140813L + 2017L * round);
                int verified = 0, episodes = 0;
                long before = model.updates();
                double reward = 0;
                Double loss = null;
                var rehearsed = new ArrayList<Transformer012.Example>();
                if (arm.equals("synthetic")) {
                    for (int idx = 0; idx < 12; idx++) {
                        rehearsed.add(old.get(rng.nextInt(old.size())));
                        rehearsed.add(newRows.get(rng.nextInt(newRows.size())));
                    }
                    loss = (double)model.trainProofTargets(rehearsed);
                } else {
                    var all = new ArrayList<Transformer012.MaskedEpisode>();
                    var successes = new ArrayList<Transformer012.Example>();
                    String evidence;
                    try (var prediction = model.prediction()) {
                        evidence = (String)Study014.invoke("genesis.Role014", "policyRound",
                            new Class<?>[]{Path.class, String.class, int.class, double.class, Function.class},
                            root, "rl14-" + arm + "-round-" + round, round, competence,
                            (Function<int[],float[]>)prediction::next);
                    }
                    for (var row : Data.read(Path.of(evidence))) {
                        episodes++;
                        var trajectory = Campaign013.example(vocabulary, row);
                        boolean good = Campaign013.verified(root, row);
                        float terminal = good ? 1f + .05f * Math.max(0, 1 -
                            row.required("trace").required("validSteps").asInt() / 120f) : 0f;
                        if (good) {
                            verified++;
                            successes.add(trajectory.trace());
                        }
                        if (!trajectory.allowedAtStep().isEmpty())
                            all.add(new Transformer012.MaskedEpisode(trajectory.trace(), trajectory.allowedAtStep(), terminal));
                        reward += terminal;
                    }
                    if (arm.equals("expert")) {
                        if (!successes.isEmpty()) {
                            while (rehearsed.size() < 24) rehearsed.add(successes.get(rng.nextInt(successes.size())));
                            loss = (double)model.trainProofTargets(rehearsed);
                        }
                    } else {
                        float mean = (float)all.stream().mapToDouble(Transformer012.MaskedEpisode::advantage).average().orElse(0);
                        var batch = new ArrayList<Transformer012.MaskedEpisode>();
                        for (var item : all) batch.add(new Transformer012.MaskedEpisode(item.trace(), item.allowedAtStep(), item.advantage() - mean));
                        if (arm.equals("rl-replay")) for (int i = 0; i < 4; i++) {
                            var row = old.get(rng.nextInt(old.size()));
                            var mask = Campaign013.lexical(vocabulary, row.environment());
                            batch.add(new Transformer012.MaskedEpisode(row,
                                java.util.Collections.nCopies(row.sequence().length - row.proofStart(), mask), .5f));
                        }
                        if (batch.stream().anyMatch(x -> x.advantage() != 0)) {
                            loss = (double)model.maskedPolicyGradient(batch, TEMPERATURE);
                            batch.forEach(item -> rehearsed.add(item.trace()));
                        }
                    }
                    competence = episodes == 0 ? 0 : verified / (double)episodes;
                }
                long nanos = elapsed + System.nanoTime() - start;
                String name = "", digest = "";
                if ((round + 1) % 5 == 0 || nanos >= cap) {
                    var checkpoint = output.resolve("round-" + round + ".weights");
                    if (!Files.exists(checkpoint)) model.save(checkpoint);
                    else {
                        var temp = Files.createTempDirectory(output, "ack-").resolve("weights.bin");
                        model.save(temp);
                        Data.require(Data.sha(temp).equals(Data.sha(checkpoint)), "Orphan policy checkpoint changed");
                    }
                    name = checkpoint.getFileName().toString();
                    digest = Data.sha(checkpoint);
                }
                long tokens = rehearsed.stream().mapToLong(row -> row.sequence().length - row.proofStart()).sum();
                var entry = new Update(round, episodes, verified, rehearsed.size(), tokens, (int)(model.updates() - before),
                    episodes == 0 ? 0 : reward / episodes, loss, nanos, name, digest);
                history.add(entry);
                Fit014.save(state, history);
                System.out.println(entry);
            }
        }
    }

    private static void assess(Path root, Path starting, int vocabulary) throws Exception {
        var endpoints = new java.util.TreeMap<String,String>();
        endpoints.put("frozen", Data.sha(starting));
        for (String arm : ARMS) {
            var directory = root.resolve("policy-update-" + arm);
            var steps = Data.read(directory.resolve("progress.json"));
            var end = steps.get(steps.size() - 1);
            Data.require(end.required("round").asInt() == ROUNDS - 1, "Treatment did not finish matched rounds");
            var checkpoint = directory.resolve(end.required("checkpoint").asText());
            Data.require(Data.sha(checkpoint).equals(end.required("hash").asText()), "Final optimizer checkpoint changed");
            endpoints.put(arm, end.required("hash").asText());
        }
        var freeze = root.resolve("policy-assessment-freeze.json");
        if (Files.exists(freeze)) Data.require(Data.read(freeze).equals(Data.JSON.valueToTree(endpoints)), "Assessment checkpoint drift");
        else Fit014.save(freeze, endpoints);
        evaluate(root, "rl14-frozen", starting, vocabulary, List.of("rl-familiar", "rl-composition", "rl-monitor"));
        for (String arm : ARMS) {
            var directory = root.resolve("policy-update-" + arm);
            var steps = Data.read(directory.resolve("progress.json"));
            for (int round : List.of(24, 49, 99)) {
                var row = steps.get(round);
                var checkpoint = directory.resolve(row.required("checkpoint").asText());
                Data.require(Data.sha(checkpoint).equals(row.required("hash").asText()), "Policy monitor weights changed");
                evaluate(root, "rl14-" + arm + "-" + (round + 1), checkpoint, vocabulary, round == 99 ?
                    List.of("rl-familiar", "rl-composition", "rl-monitor") : List.of("rl-monitor"));
            }
        }
    }

    private static void evaluate(Path root, String name, Path weights, int vocabulary, List<String> panels) throws Exception {
        try (var model = Fit014.model(vocabulary, weights); var prediction = model.prediction()) {
            for (String panel : panels) Study014.rollout(root, name + "-" + panel, panel, "TYPED", prediction::next);
        }
    }

    private Policy014() {}
}
