package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.Constructive.*;

/** Internal conjecturer, prover routing, and guide calibration inspired by Self-Guided Self-Play. */
public final class Role014 {
    private static final String EXECUTION = "b3afd2dd9226610860c3ff303c2e4d55a0a09e29ab2f3a399d0e88a79462243c";
    private static final Path PRIOR = Path.of("runs/v013-scale").toAbsolutePath();
    record Observation(double[] features, boolean completed) {}
    record Predictor(double[] weights, int trainingRows, int validationRows, double brier, double nullBrier, double accuracy) {
        double prediction(double[] values) {
            double dot = 0;
            for (int i = 0; i < weights.length; i++) dot += weights[i] * values[i];
            return 1 / (1 + Math.exp(-dot));
        }
    }

    public static void reserve(Path root) throws Exception {
        Factory012.check(Path.of("V014_RESEARCH_PROTOCOL.md"), Factory014.PROTOCOL);
        Factory012.check(Path.of("V014_EXECUTION_REGISTRATION.md"), EXECUTION);
        var directory = root.resolve("policy");
        if (Files.exists(directory.resolve("registration.json"))) return;
        Files.createDirectory(directory);
        var seen = exposure();
        var familiar = new ArrayList<Policy013.Goal>();
        var compositions = new ArrayList<Policy013.Goal>();
        Policy013.teacherPanel(root, directory, "familiar", 140357, 8, seen, familiar, null);
        Policy013.teacherPanel(root, directory, "composition", 140471, 8, seen, compositions, null);
        var panels = new TreeMap<String,String>();
        addPanel(directory, panels, "familiar", familiar);
        addPanel(directory, panels, "composition", compositions);
        JsonFiles.write(directory.resolve("registration.json"),
            Map.of("panels", panels, "protocol", EXECUTION, "finalSeed", 149901, "finalOpened", false));
    }

    static HashSet<String> exposure() throws Exception {
        var seen = new HashSet<String>();
        for (var directory : List.of(Path.of("runs/v012-scale"), PRIOR)) {
            for (var shard : JsonFiles.JSON.readTree(directory.resolve("factory-summary.json").toFile()).required("shards")) {
                if (shard.has("keys")) {
                    var path = directory.resolve(shard.required("keys").asText());
                    Factory012.check(path, shard.required("keyDigest").asText());
                    seen.addAll(Files.readAllLines(path));
                } else {
                    var path = directory.resolve(shard.required("rows").asText());
                    Factory012.check(path, shard.required("digest").asText());
                    for (var row : JsonFiles.JSON.readTree(path.toFile())) seen.add(row.required("key").asText());
                }
            }
        }
        var registration = JsonFiles.JSON.readTree(PRIOR.resolve("policy/registration.json").toFile()).required("panels");
        var fields = registration.fields();
        while (fields.hasNext()) {
            var field = fields.next();
            var path = PRIOR.resolve("policy").resolve(field.getKey() + ".json");
            Factory012.check(path, field.getValue().asText());
            for (var goal : JsonFiles.JSON.readTree(path.toFile())) seen.add(goal.required("key").asText());
        }
        return seen;
    }

    public static void calibrate(Path root) throws Exception {
        var path = root.resolve("role-calibration.json");
        if (Files.exists(path)) return;
        var guideTrain = new ArrayList<Observation>();
        var guideValidation = new ArrayList<Observation>();
        var valueTrain = new ArrayList<Observation>();
        var valueValidation = new ArrayList<Observation>();
        var bases = new HashMap<String,Factory013.Basis>();
        var hashes = new HashMap<String,String>();
        for (int round = 0; round < 12; round++) {
            var file = PRIOR.resolve("policy/expert-round-" + round + "/trials.json");
            var trials = JsonFiles.JSON.readTree(file.toFile());
            for (var row : trials) {
                var goal = JsonFiles.JSON.treeToValue(row.required("goal"), Policy013.Goal.class);
                boolean completed = row.required("status").asText().equals("VERIFIED");
                if (completed) {
                    String relative = row.required("source").asText();
                    var source = PRIOR.resolve(relative);
                    if (!hashes.containsKey(relative)) hashes.put(relative, Curriculum.sha(source));
                    var audit = row.required("audit");
                    if (!hashes.get(relative).equals(row.required("digest").asText()) ||
                        !audit.required("status").asText().equals("VERIFIED") ||
                        !audit.required("axioms").isEmpty() || !audit.required("forbidden").isEmpty())
                        throw new IOException("Untrusted training label");
                }
                (round < 8 ? guideTrain : guideValidation).add(new Observation(guideFeatures(goal), completed));
                var basis = bases.get(goal.basisFile());
                if (basis == null) {
                    var filePath = PRIOR.resolve(goal.basisFile());
                    Factory012.check(filePath, goal.basisHash());
                    basis = JsonFiles.JSON.readValue(filePath.toFile(), Factory013.Basis.class);
                    bases.put(goal.basisFile(), basis);
                }
                var actions = List.of(JsonFiles.JSON.treeToValue(row.required("trace").required("moves"), Interactive013.Move[].class));
                for (int i = 0; i <= 3; i++) {
                    int prefix = actions.size() * i / 4;
                    var features = Interactive013.features(basis, goal.proposition(), goal.context(), actions.subList(0, prefix));
                    (round < 8 ? valueTrain : valueValidation).add(new Observation(features, completed));
                }
            }
        }
        JsonFiles.write(path, Map.of("guide", estimate(guideTrain, guideValidation), "value", estimate(valueTrain, valueValidation),
            "positiveLabel", "independently verified under original rollout budget", "negativeLabel", "no verified completion within budget",
            "source", "v013 expert rounds 0-7 fit and 8-11 validation"));
    }

    private static Predictor estimate(List<Observation> training, List<Observation> validation) {
        var weights = new double[training.getFirst().features().length];
        double prevalence = training.stream().filter(Observation::completed).count() / (double) training.size();
        var predictor = new Predictor(weights, training.size(), validation.size(), 0, 0, 0);
        for (int epoch = 0; epoch < 180; epoch++) {
            var gradient = new double[weights.length];
            for (var row : training) {
                double error = predictor.prediction(row.features()) - (row.completed() ? 1 : 0);
                for (int i = 0; i < gradient.length; i++) gradient[i] += error * row.features()[i];
            }
            for (int i = 0; i < weights.length; i++) weights[i] -= .7 * (gradient[i] / training.size() + .001 * weights[i]);
        }
        double brier = 0, baseline = 0;
        int correct = 0;
        for (var row : validation) {
            double predicted = predictor.prediction(row.features());
            int expected = row.completed() ? 1 : 0;
            brier += Math.pow(predicted - expected, 2);
            baseline += Math.pow(prevalence - expected, 2);
            if ((predicted >= .5) == row.completed()) correct++;
        }
        return new Predictor(weights, training.size(), validation.size(), brier / validation.size(),
            baseline / validation.size(), correct / (double)validation.size());
    }

    private static double[] guideFeatures(Policy013.Goal goal) {
        var words = goal.context();
        return new double[]{1, goal.environment().equals("mixed") ? 1 : 0, words.size() / 100.0,
            words.stream().filter(t -> t.equals("IMP")).count() / 4.0,
            words.stream().filter(t -> t.startsWith("SOME")).count(),
            words.stream().filter(t -> t.equals("AND")).count(),
            words.stream().filter(t -> t.startsWith("MF") || t.startsWith("FF")).count() / 10.0};
    }

    public static String run(Path root, String tag, String panel, String mode, Function<int[],float[]> model) throws Exception {
        var value = mode.equals("VALUE") ? predictor(root, "value") : null;
        return Policy013.run(root, tag, panel, -1, 0, mode, model, value == null ? null : value::prediction);
    }

    private static Predictor predictor(Path root, String role) throws Exception {
        var file = root.resolve("role-calibration.json");
        return JsonFiles.JSON.treeToValue(JsonFiles.JSON.readTree(file.toFile()).required(role), Predictor.class);
    }

    public static void conjecture(Path root, int cycle, Function<int[],float[]> model) throws Exception {
        if (cycle < 1 || cycle > 2) throw new IllegalArgumentException("Unregistered cycle");
        var directory = root.resolve("policy");
        var roster = new ArrayList<Policy013.Goal>();
        var random = new Random(140470L + cycle);
        var seen = exposure();
        if (cycle == 2) for (var goal : JsonFiles.JSON.readValue(directory.resolve("cycle-1-pool.json").toFile(), Policy013.Goal[].class))
            seen.add(goal.key());
        var vocabulary = Words012.vocabulary();
        var guide = predictor(root, "guide");
        var origin = new TreeMap<String,String>();
        for (int lineage = 0; lineage < 8; lineage++) {
            var environment = lineage % 4 == 0 ? "fold" : "mixed";
            var basis = Factory013.basis(environment, Math.floorMod(23 + cycle * 9 + lineage * 7, 48));
            String id = "cycle-" + cycle + "-lineage-" + lineage;
            var world = Files.createDirectories(directory.resolve(id));
            var input = world.resolve("basis.json");
            JsonFiles.write(input, basis);
            String stamp = Curriculum.sha(input);
            var context = new Scope(basis.declarations());
            int accepted = 0;
            for (int draw = 0; draw < 384 && accepted < 8; draw++) {
                var statements = new ArrayList<Policy013.Goal>();
                for (int option = 0; option < 2; option++) {
                    Proposition statement = environment.equals("mixed") ?
                        Mixed012.conjecture(new Mixed012.World(basis.declarations(), basis.profile()), random, draw + option) :
                        ProofFirst09.unplanted(random);
                    try {
                        context.validate(statement, List.of(), 0);
                    } catch (IllegalArgumentException ex) { continue; }
                    String key = basis.fingerprint() + "/" + Factory012.canonical(statement);
                    if (seen.contains(key)) continue;
                    statements.add(new Policy013.Goal(Experiment.digest(key), key, id, accepted, -1, 3, environment,
                        root.relativize(input).toString(), stamp, statement, Words012.context(environment, basis.profile(), statement), true));
                }
                if (statements.isEmpty()) continue;
                var selected = statements.getFirst();
                if (statements.size() == 2 && draw % 2 == 0) {
                    var second = statements.getLast();
                    if (statementScore(second.context(), model, vocabulary) > statementScore(selected.context(), model, vocabulary))
                        selected = second;
                    origin.put(selected.id(), "neural-ranked");
                } else origin.put(selected.id(), "grammar-only");
                seen.add(selected.key());
                roster.add(selected);
                accepted++;
            }
        }
        // Both ranking controls consume the same candidate roster and proof budget.
        var uniform = new ArrayList<Policy013.Goal>();
        var informed = new ArrayList<Policy013.Goal>();
        for (var layer : roster.stream().collect(java.util.stream.Collectors.groupingBy(Policy013.Goal::lineage, TreeMap::new,
            java.util.stream.Collectors.toList())).values()) {
            var randomOrder = new ArrayList<>(layer);
            Collections.shuffle(randomOrder, random);
            uniform.addAll(randomOrder.stream().limit(4).toList());
            informed.addAll(layer.stream().sorted(Comparator.comparingDouble((Policy013.Goal goal) ->
                Math.abs(.55 - guide.prediction(guideFeatures(goal))) - .02 * Math.min(3, guideFeatures(goal)[6])).thenComparing(
                Policy013.Goal::id)).limit(4).toList());
        }
        var seal = JsonFiles.JSON.readTree(directory.resolve("registration.json").toFile());
        var panels = new TreeMap<String,String>();
        seal.required("panels").fields().forEachRemaining(entry -> panels.put(entry.getKey(), entry.getValue().asText()));
        addPanel(directory, panels, "cycle-" + cycle + "-pool", roster);
        addPanel(directory, panels, "cycle-" + cycle + "-uniform", uniform);
        addPanel(directory, panels, "cycle-" + cycle + "-guided", informed);
        JsonFiles.write(directory.resolve("cycle-" + cycle + "-origins.json"), origin);
        JsonFiles.write(directory.resolve("registration.json"),
            Map.of("panels", panels, "protocol", EXECUTION, "finalSeed", 149901, "finalOpened", false));
    }

    private static double statementScore(List<String> sentence, Function<int[],float[]> model, List<String> vocab) {
        var words = sentence.stream().mapToInt(vocab::indexOf).toArray();
        int offset = sentence.indexOf("CTX") + 1;
        double total = 0;
        int count = 0;
        for (int i = offset; i < words.length - 1; i += 4) {
            float[] logits = model.apply(Arrays.copyOf(words, i));
            double best = java.util.stream.IntStream.range(0, logits.length).mapToDouble(j -> logits[j]).max().orElseThrow();
            total += logits[words[i]] - best;
            count++;
        }
        return total / Math.max(1, count);
    }

    private static void addPanel(Path directory, Map<String,String> panels, String name, List<Policy013.Goal> goals) throws Exception {
        var file = directory.resolve(name + ".json");
        JsonFiles.write(file, goals);
        panels.put(name, Curriculum.sha(file));
    }

    public static void reservePolicy(Path root) throws Exception {
        Factory012.check(Path.of("V014_POLICY_EXECUTION.md"),
            "381a099dd30d6915604a961b1d113935b811f0f03a44e1ded4b48331dfc95389");
        var gate = JsonFiles.JSON.readTree(root.resolve("competence-gate.json").toFile());
        if (gate.required("qualified").isEmpty()) throw new IOException("Balanced competence gate closed");
        var out = root.resolve("policy");
        var registrationPath = out.resolve("registration.json");
        var prior = JsonFiles.JSON.readTree(registrationPath.toFile());
        if (prior.required("panels").has("rl-courses")) return;
        var seen = exposure();
        var fields = prior.required("panels").fields();
        var panels = new TreeMap<String,String>();
        while (fields.hasNext()) {
            var field = fields.next();
            var file = out.resolve(field.getKey() + ".json");
            Factory012.check(file, field.getValue().asText());
            panels.put(field.getKey(), field.getValue().asText());
            for (var goal : JsonFiles.JSON.readTree(file.toFile())) seen.add(goal.required("key").asText());
        }
        var firstTranche = JsonFiles.JSON.readTree(root.resolve("tranche-100k.json").toFile()).required("shards");
        var courses = new ArrayList<Policy013.Goal>();
        for (int site = 0; site < 8; site++) {
            var shard = firstTranche.get(site);
            var source = root.resolve(shard.required("rows").asText());
            Factory012.check(source, shard.required("digest").asText());
            var basisFile = shard.required("basis").asText();
            var stamp = shard.required("basisDigest").asText();
            Factory012.check(root.resolve(basisFile), stamp);
            String environment = shard.required("site").required("environment").asText();
            String name = "rl-course-" + site;
            var forms = new ArrayList<>(List.of(JsonFiles.JSON.readValue(source.toFile(), Factory012.Row[].class)));
            Collections.shuffle(forms, new Random(140813L + site));
            int enrolled = 0;
            for (var example : forms) {
                if (enrolled == 400) break;
                if (!seen.add(example.key())) continue;
                var audit = example.audit();
                if (audit.status() != LeanVerifier.Status.VERIFIED || !audit.axioms().isEmpty() || !audit.forbidden().isEmpty())
                    throw new IOException("Unverified exercise");
                courses.add(new Policy013.Goal(example.id(), example.key(), name, enrolled, enrolled / 4, example.level(),
                    environment, basisFile, stamp, example.statement(), example.context(), false));
                enrolled++;
            }
            if (enrolled != 400) throw new IOException("Insufficient independent coursework at " + name);
        }
        for (var shard : firstTranche) {
            var path = root.resolve(shard.required("keys").asText());
            Factory012.check(path, shard.required("keyDigest").asText());
            seen.addAll(Files.readAllLines(path));
        }
        var holdout = Files.createDirectory(out.resolve("rl-holdout"));
        var familiar = new ArrayList<Policy013.Goal>();
        var composition = new ArrayList<Policy013.Goal>();
        var monitoring = new ArrayList<Policy013.Goal>();
        Policy013.teacherPanel(root, holdout, "familiar", 140941, 8, seen, familiar, null);
        Policy013.teacherPanel(root, holdout, "composition", 140959, 8, seen, composition, null);
        Policy013.teacherPanel(root, holdout, "monitor", 140977, 2, seen, monitoring, null);
        addPanel(out, panels, "rl-familiar", familiar);
        addPanel(out, panels, "rl-composition", composition);
        addPanel(out, panels, "rl-monitor", monitoring);
        addPanel(out, panels, "rl-courses", courses);
        var updated = (com.fasterxml.jackson.databind.node.ObjectNode) prior;
        updated.set("panels", JsonFiles.JSON.valueToTree(panels));
        JsonFiles.write(registrationPath, updated);
    }

    public static String policyRound(Path root, String tag, int round, double previous,
                                     Function<int[],float[]> model) throws Exception {
        return Policy013.run(root, tag, "rl-courses", round, previous, "SAMPLE", model);
    }

    private Role014() {}
}
