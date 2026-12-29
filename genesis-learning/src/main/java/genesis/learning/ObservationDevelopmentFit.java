package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Engineering fit of the unchanged controller, restricted to qualified training-role evidence. */
final class ObservationDevelopmentFit {
    record Sample(int family, List<String> keys, ResearchController.Batch batch, List<ResearchController.Observation> evidence) {}
    record Metrics(double loss, int frontiers, int useful, int distinctUseful, long work) {}
    record Epoch(int epoch, long updates, double fittingLoss, Metrics check, String weights) {}
    record Prediction(String target, ResearchController.Prediction estimate, boolean observedCompletion, int observedWork,
                      boolean selected) {}

    static Map<String,Object> run(Path output, Path dataset, Path profile, Device device) throws IOException {
        var plan = Data.read(profile);
        var gate = Data.read(dataset.resolve("manifest.json"));
        var limits = plan.required("readiness");
        int checkFamily = limits.required("developmentCheckFamily").intValue();
        int epochs = limits.required("developmentEpochs").intValue();
        int seed = limits.required("developmentSeed").intValue();
        Data.require(gate.required("protocol").asText().equals("v063-development-only-1")
            && gate.required("developmentAuthorized").booleanValue() && !gate.required("productionPromotion").booleanValue()
            && gate.required("profile").asText().equals(Data.sha(profile)) && epochs == 4 && seed == 6309301,
            "No registered training-side authorization");
        var families = new HashSet<Integer>();
        for (var family : plan.required("families")) {
            if (family.required("role").asText().equals("train")) families.add(family.required("id").intValue());
        }
        Path training = dataset.resolve("fit.jsonl"), checking = dataset.resolve("check.jsonl");
        Data.require(gate.required("fit").asText().equals(Data.sha(training)) && gate.required("check").asText().equals(Data.sha(checking)),
            "Development evidence changed after authorization");
        var fit = read(training, families, checkFamily, false);
        var check = read(checking, families, checkFamily, true);
        Data.require(fit.size() >= limits.required("developmentTrain").intValue()
            && check.size() >= limits.required("developmentCheck").intValue(), "Insufficient development evidence");
        var targets = new HashSet<String>();
        fit.forEach(row -> targets.addAll(row.keys()));
        Data.require(check.stream().flatMap(row -> row.keys().stream()).noneMatch(targets::contains), "Target crosses development fit and check");
        Files.createDirectory(output);
        var receipt = Map.<String,Object>of("type", "DEVELOPMENT-ONLY", "profile", Data.sha(profile),
            "authorization", Data.sha(dataset.resolve("manifest.json")), "seed", seed, "epochs", epochs, "fit", Data.sha(training),
            "check", Data.sha(checking), "productionPromotion", false);
        Data.write(output.resolve("setup.json"), receipt);
        var typed = fit(output, fit, check, epochs, seed, device, false);
        var linear = fit(output, fit, check, epochs, seed, device, true);
        var results = Map.<String,Object>of("type", "DEVELOPMENT-ONLY", "scientificallyValidated", false,
            "typed", typed, "linear", linear, "productionPromotion", false);
        Data.write(output.resolve("results.json"), results);
        return results;
    }

    static Map<String,Object> predictions(Path fitted, Path dataset, Path profile, Device device) throws IOException {
        var plan = Data.read(profile);
        var setup = Data.read(fitted.resolve("setup.json"));
        var results = Data.read(fitted.resolve("results.json"));
        Path checking = dataset.resolve("check.jsonl");
        Data.require(results.required("type").asText().equals("DEVELOPMENT-ONLY")
            && !results.required("scientificallyValidated").booleanValue()
            && Data.sha(checking).equals(setup.required("check").asText())
            && Data.sha(profile).equals(setup.required("profile").asText()), "Development prediction inputs changed");
        int checkFamily = plan.required("readiness").required("developmentCheckFamily").intValue();
        Data.require(java.util.stream.StreamSupport.stream(plan.required("families").spliterator(), false).anyMatch(
            family -> family.required("id").intValue() == checkFamily && family.required("role").asText().equals("train")),
            "Prediction cohort is outside training role");
        var samples = read(checking, new HashSet<>(List.of(checkFamily)), checkFamily, true);
        var models = new java.util.TreeMap<String,Object>();
        for (boolean linear : List.of(false, true)) {
            String name = linear ? "linear" : "typed";
            var epoch = results.required(name).required("final");
            Path checkpoint = fitted.resolve(name).resolve("epoch-%02d.weights".formatted(epoch.required("epoch").intValue()));
            String key = Data.sha(checkpoint);
            Data.require(key.equals(epoch.required("weights").asText()), "Development checkpoint changed");
            var forecasts = new ArrayList<List<Prediction>>();
            try (var model = new ResearchController(device, setup.required("seed").intValue(), linear)) {
                model.load(checkpoint);
                for (var sample : samples) {
                    var guesses = model.predict(sample.batch());
                    int selected = guesses.stream().max(java.util.Comparator.comparingDouble(ResearchController.Prediction::rank))
                        .orElseThrow().action();
                    var rows = new ArrayList<Prediction>();
                    for (var prediction : guesses) {
                        int action = prediction.action();
                        var observed = sample.evidence().stream().filter(o -> o.row() == action).findFirst().orElseThrow();
                        rows.add(new Prediction(sample.keys().get(action), prediction, observed.complete(), observed.work(), action == selected));
                    }
                    forecasts.add(List.copyOf(rows));
                }
            }
            models.put(name, Map.of("checkpoint", key, "forecasts", forecasts));
        }
        return Map.of("type", "DEVELOPMENT-ONLY", "checkFamily", checkFamily, "models", models, "productionPromotion", false);
    }

    private static List<Sample> read(Path file, HashSet<Integer> families, int checkFamily, boolean check) throws IOException {
        var loaded = new ArrayList<Sample>();
        var menus = new HashSet<List<String>>();
        for (String line : Files.readAllLines(file)) {
            var row = Data.JSON.readTree(line);
            int family = row.required("family").intValue();
            Data.require(row.required("role").asText().equals("train") && families.contains(family)
                && ((family == checkFamily) == check), "Evidence is outside the registered training-side split");
            var inputs = new ArrayList<JsonNode>();
            row.required("inputs").forEach(inputs::add);
            var keys = new ArrayList<String>();
            row.required("keys").forEach(key -> keys.add(key.asText()));
            Data.require(inputs.size() == keys.size() && menus.add(keys.stream().sorted().toList()),
                "Duplicate menu or inconsistent development inputs");
            var observed = new ArrayList<ResearchController.Observation>();
            for (var item : row.required("observations")) {
                boolean complete = item.required("outcome").asText().equals("VERIFIED");
                Data.require(complete || item.required("outcome").asText().equals("UNRESOLVED"), "Ineligible development outcome");
                observed.add(new ResearchController.Observation(item.required("row").intValue(), complete, complete,
                    item.required("work").intValue()));
            }
            Data.require(observed.stream().anyMatch(ResearchController.Observation::useful)
                && observed.stream().anyMatch(o -> !o.complete()) && (!check || observed.size() == inputs.size()),
                "Noninformative or incompletely investigated development check");
            loaded.add(new Sample(family, List.copyOf(keys),
                ResearchController.encode(ResearchController.Objective.CONJECTURE, inputs), List.copyOf(observed)));
        }
        return List.copyOf(loaded);
    }

    private static Map<String,Object> fit(Path root, List<Sample> fit, List<Sample> check, int epochs, int seed,
                                          Device device, boolean linear) throws IOException {
        var output = Files.createDirectory(root.resolve(linear ? "linear" : "typed"));
        var curve = new ArrayList<Epoch>();
        try (var model = new ResearchController(device, seed, linear)) {
            model.save(output.resolve("initial.weights"));
            for (int epoch = 1; epoch <= epochs; epoch++) {
                var order = new ArrayList<>(fit);
                Collections.shuffle(order, new Random(seed ^ ((long) epoch << 16)));
                double loss = 0;
                for (var row : order) loss += model.loss(row.batch(), row.evidence(), true);
                var measured = check(model, check);
                var file = output.resolve("epoch-%02d.weights".formatted(epoch));
                model.save(file);
                curve.add(new Epoch(epoch, model.updates(), loss / order.size(), measured, Data.sha(file)));
            }
            return Map.of("parameters", model.parameterCount(), "curve", List.copyOf(curve),
                "final", curve.getLast(), "scope", "development training role only");
        }
    }

    private static Metrics check(ResearchController model, List<Sample> check) throws IOException {
        long work = 0;
        int useful = 0;
        double loss = 0;
        var distinct = new HashSet<String>();
        for (var row : check) {
            loss += model.loss(row.batch(), row.evidence(), false);
            int action = model.predict(row.batch()).stream().max(java.util.Comparator.comparingDouble(ResearchController.Prediction::rank))
                .orElseThrow().action();
            var actual = row.evidence().stream().filter(o -> o.row() == action).findFirst().orElseThrow();
            if (actual.useful()) {
                useful++;
                distinct.add(row.keys().get(action));
            }
            work += actual.work();
        }
        return new Metrics(loss / check.size(), check.size(), useful, distinct.size(), work);
    }

    private ObservationDevelopmentFit() {}
}
