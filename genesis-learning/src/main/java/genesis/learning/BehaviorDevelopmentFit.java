package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/** Development comparison inside the training role. The controller and checkpoint format are shared. */
final class BehaviorDevelopmentFit {
    record Sample(int family, List<String> keys, ResearchController.Batch batch, List<ResearchController.Observation> observed,
                  List<String> costs, List<JsonNode> inputs, List<Integer> variation, boolean ranking) {
        boolean mixed() { return observed.stream().anyMatch(ResearchController.Observation::complete)
            && observed.stream().anyMatch(o -> !o.complete()); }
    }
    record Forecast(String target, ResearchController.Prediction predicted, boolean complete, int work, String costKind) {}

    static void run(Path output, Path dataset, Path profile, Device device) throws IOException {
        var plan = Data.read(profile);
        var manifest = Data.read(dataset.resolve("manifest.json"));
        var registered = plan.required("readiness");
        var train = new HashSet<Integer>();
        for (var family : plan.required("families")) {
            if (family.required("role").asText().equals("train")) train.add(family.required("id").intValue());
        }
        var held = new HashSet<Integer>();
        registered.required("checkFamilies").forEach(value -> held.add(value.intValue()));
        Data.require(train.containsAll(held) && !held.isEmpty(), "Invalid training-side check groups");
        train.removeAll(held);
        var fitPath = dataset.resolve("fit.jsonl");
        var checkPath = dataset.resolve("check.jsonl");
        Data.require(manifest.required("protocol").asText().equals("v064-development-1")
            && manifest.required("authorized").booleanValue() && !manifest.required("productionPromotion").booleanValue()
            && manifest.required("profile").asText().equals(Data.sha(profile))
            && manifest.required("fit").asText().equals(Data.sha(fitPath)) && manifest.required("check").asText().equals(Data.sha(checkPath)),
            "Missing registered development authorization");
        var fit = read(fitPath, train);
        var check = read(checkPath, held);
        var fitTargets = new HashSet<String>();
        fit.forEach(row -> fitTargets.addAll(row.keys()));
        Data.require(fit.stream().map(Sample::family).distinct().count() >= 2 && !check.isEmpty()
            && fit.stream().anyMatch(Sample::mixed)
            && check.stream().flatMap(row -> row.keys().stream()).noneMatch(fitTargets::contains), "Unqualified development split");
        Files.createDirectory(output);
        int seed = registered.required("developmentSeed").intValue();
        int epochs = registered.required("developmentEpochs").intValue();
        Data.require(seed == 6409301 && epochs == 4, "Unregistered fit allowance");
        Data.write(output.resolve("setup.json"), Map.of("profile", Data.sha(profile), "dataset", Data.sha(dataset.resolve("manifest.json")),
            "seed", seed, "epochs", epochs, "scope", "DEVELOPMENT-ONLY"));
        var results = new TreeMap<String,Object>();
        try (var random = new ResearchController(device, seed, false)) { results.put("untrained", evaluate(random, check, false)); }
        results.put("joint", fit(output, "joint", fit, check, device, seed, epochs, false, true));
        var pairedMenus = fit.stream().filter(Sample::ranking).toList();
        results.put("jointSame", fit(output, "joint-same", pairedMenus, check, device, seed, epochs, false, true));
        results.put("pairwise", fit(output, "pairwise", pairedMenus, check, device, seed, epochs, false, false));
        results.put("linear", fit(output, "linear", fit, check, device, seed, epochs, true, true));
        results.put("heuristics", heuristics(check, seed));
        Data.write(output.resolve("results.json"), Map.of("type", "DEVELOPMENT-ONLY", "scientificallyValidated", false,
            "productionPromotion", false, "variants", results));
    }

    private static List<Sample> read(Path file, Set<Integer> allowed) throws IOException {
        var rows = new ArrayList<Sample>();
        var unique = new HashSet<String>();
        for (String line : Files.readAllLines(file)) {
            var row = Data.JSON.readTree(line);
            int family = row.required("family").intValue();
            Data.require(row.required("role").asText().equals("train") && allowed.contains(family), "Evidence is outside training role");
            var keys = new ArrayList<String>();
            for (var key : row.required("keys")) {
                Data.require(unique.add(key.asText()), "Repeated development target");
                keys.add(key.asText());
            }
            var inputs = new ArrayList<JsonNode>();
            row.required("inputs").forEach(inputs::add);
            var observed = new ArrayList<ResearchController.Observation>();
            var variation = new ArrayList<Integer>();
            var costs = new ArrayList<String>();
            for (var label : row.required("outcomes")) {
                boolean complete = label.required("status").asText().equals("VERIFIED");
                Data.require(complete || label.required("status").asText().equals("UNRESOLVED"), "Ineligible outcome label");
                String kind = label.required("costKind").asText();
                int work = label.required("work").intValue();
                Data.require(work >= 0 && work <= 384 && (complete ? kind.equals("VERIFIED")
                    : (kind.equals("EXHAUSTED") && work == 384) || kind.equals("UNRESOLVED")), "Inconsistent cost label");
                costs.add(kind);
                variation.add(label.required("variation").intValue());
                observed.add(new ResearchController.Observation(observed.size(), complete, complete, work));
            }
            Data.require(!keys.isEmpty() && keys.size() == inputs.size() && keys.size() == observed.size(), "Incomplete development evidence");
            rows.add(new Sample(family, keys, ResearchController.encode(ResearchController.Objective.CONJECTURE, inputs), observed,
                costs, inputs, variation, row.required("rankingEligible").booleanValue()));
        }
        return List.copyOf(rows);
    }

    private static Map<String,Object> fit(Path root, String name, List<Sample> all, List<Sample> check, Device device, int seed,
                                          int epochs, boolean linear, boolean pointwise) throws IOException {
        Path out = Files.createDirectory(root.resolve(name));
        var curve = new ArrayList<Map<String,Object>>();
        try (var controller = new ResearchController(device, seed, linear)) {
            controller.save(out.resolve("initial.weights"));
            for (int epoch = 1; epoch <= epochs; epoch++) {
                var batches = new ArrayList<>(all);
                Collections.shuffle(batches, new Random(seed ^ ((long) epoch << 16)));
                double loss = 0;
                int updates = 0;
                for (var sample : batches) {
                    if (!pointwise && !sample.mixed()) continue;
                    loss += controller.loss(sample.batch(), sample.observed(), true, pointwise, sample.ranking());
                    updates++;
                }
                var weights = out.resolve("epoch-%02d.weights".formatted(epoch));
                controller.save(weights);
                curve.add(Map.of("epoch", epoch, "updates", controller.updates(), "loss", loss / updates, "sha256", Data.sha(weights)));
            }
            return Map.of("parameters", controller.parameterCount(), "curve", curve, "check", evaluate(controller, check, pointwise));
        }
    }

    private static List<Map<String,Object>> evaluate(ResearchController model, List<Sample> check, boolean pointwise) {
        var groups = new ArrayList<Map<String,Object>>();
        for (var sample : check) {
            var predictions = model.predict(sample.batch());
            var reports = new ArrayList<Forecast>();
            double brier = 0, costError = 0;
            for (var prediction : predictions) {
                int i = prediction.action();
                var actual = sample.observed().get(i);
                double delta = prediction.completion() - (actual.complete() ? 1 : 0);
                brier += delta * delta;
                costError += Math.abs(prediction.searchWork() - actual.work());
                reports.add(new Forecast(sample.keys().get(i), prediction, actual.complete(), actual.work(), sample.costs().get(i)));
            }
            int winner = predictions.stream().max(Comparator.comparingDouble(p -> p.rank() + (pointwise
                ? 0.5 * p.completion() - 0.1 * Math.log1p(p.searchWork() / 384) : 0))).orElseThrow().action();
            groups.add(Map.of("family", sample.family(), "brier", brier / predictions.size(), "costMAE", costError / predictions.size(),
                "selected", winner, "verified", sample.observed().get(winner).complete(), "work", sample.observed().get(winner).work(),
                "predictions", reports, "pointwiseTrained", pointwise));
        }
        return List.copyOf(groups);
    }

    private static List<Map<String,Object>> heuristics(List<Sample> check, int seed) {
        var out = new ArrayList<Map<String,Object>>();
        for (var sample : check) {
            var options = java.util.stream.IntStream.range(0, sample.keys().size()).boxed().toList();
            var strategies = Map.of("random", new Random(seed ^ sample.family()).nextInt(options.size()),
                "interest", options.stream().max(Comparator.<Integer>comparingInt(i -> sample.inputs().get(i).required("interest").intValue())
                    .thenComparingInt(i -> -i)).orElseThrow(),
                "complexity", options.stream().min(Comparator.comparingInt(i -> sample.inputs().get(i).required("nodes").intValue())).orElseThrow(),
                "variation", options.stream().max(Comparator.<Integer>comparingInt(sample.variation()::get)
                    .thenComparingInt(i -> -i)).orElseThrow());
            var selections = new TreeMap<String,Object>();
            strategies.forEach((name, i) -> selections.put(name, Map.of("slot", i, "verified",
                sample.observed().get(i).complete(), "work", sample.observed().get(i).work())));
            out.add(Map.of("family", sample.family(), "choices", selections));
        }
        return out;
    }

    private BehaviorDevelopmentFit() {}
}
