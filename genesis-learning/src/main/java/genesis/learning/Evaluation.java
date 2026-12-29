package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

final class Evaluation {
    record Decision(String policy, int action, long inferenceNanos, long rankingNanos) {}
    record Cost(long steps, long milliseconds, long finiteEvaluations, long symbolicNanos,
                long proofNanos, long leanMillis, long submissionOverheadNanos) {
        static Cost of(JsonNode trial) {
            return new Cost(trial.path("steps").asLong(), trial.path("millis").asLong(), trial.path("evaluated").asLong(),
                trial.path("symbolicNanos").asLong(), trial.path("proofNanos").asLong(),
                trial.path("verificationMillis").asLong(), trial.path("submissionOverheadNanos").asLong());
        }
        Cost plus(Cost other) {
            return new Cost(steps + other.steps, milliseconds + other.milliseconds, finiteEvaluations + other.finiteEvaluations,
                symbolicNanos + other.symbolicNanos, proofNanos + other.proofNanos,
                leanMillis + other.leanMillis, submissionOverheadNanos + other.submissionOverheadNanos);
        }
    }

    private static double[] ridge(List<Training.Example> training) {
        var system = new double[9][10];
        for (int i = 0; i < system.length; i++) system[i][i] = .8;
        for (Training.Example example : training) {
            for (int choice : example.row().observed()) {
                var x = features(example.input(), choice);
                for (int i = 0; i < x.length; i++) {
                    for (int j = 0; j < x.length; j++) system[i][j] += x[i] * x[j];
                    system[i][x.length] += x[i] * example.row().utility(choice);
                }
            }
        }
        for (int i = 0; i < system.length; i++) {
            double diagonal = system[i][i];
            for (int j = i; j <= system.length; j++) system[i][j] /= diagonal;
            for (int k = 0; k < system.length; k++) {
                if (k == i) continue;
                double scale = system[k][i];
                for (int j = i; j <= system.length; j++) system[k][j] -= scale * system[i][j];
            }
        }
        var weights = new double[system.length];
        for (int i = 0; i < weights.length; i++) weights[i] = system[i][system.length];
        return weights;
    }

    private static double[] features(Encoding.Input input, int action) {
        var x = new double[9];
        x[0] = 1;
        for (int i = 0; i < 8; i++) x[i + 1] = input.simple()[action * 8 + i];
        return x;
    }

    private static double dot(double[] a, double[] b) {
        double product = 0;
        for (int i = 0; i < a.length; i++) product += a[i] * b[i];
        return product;
    }

    private static Decision choose(String name, Data.Row row, java.util.function.IntToDoubleFunction score) {
        long start = System.nanoTime();
        var legal = row.legal();
        int winner = legal.getFirst();
        double maximum = score.applyAsDouble(winner);
        for (int i : legal) {
            double value = score.applyAsDouble(i);
            if (value > maximum) {
                winner = i;
                maximum = value;
            }
        }
        return new Decision(name, winner, 0, System.nanoTime() - start);
    }

    private static final class Summary {
        int states, observed, verified, continuation, unknown, capturedCeiling, reused, depth;
        long inference, ranking;
        double regret, utility;
        Cost cost = new Cost(0, 0, 0, 0, 0, 0, 0);
        Set<String> encodings = new HashSet<>(), shapes = new HashSet<>();
        Map<String, Integer> statuses = new TreeMap<>();

        void include(Data.Row row, Decision decision, double best) {
            states++;
            var output = row.outcomes().get(decision.action());
            var primary = output.required("primary");
            var followup = output.required("downstream");
            if (Data.verified(primary)) verified++;
            if (Data.verified(followup)) continuation++;
            for (JsonNode trial : List.of(primary, followup)) {
                if (!Data.verified(trial)) continue;
                String encoding = trial.required("canonical").asText();
                encodings.add(encoding);
                shapes.add(encoding.replaceAll("[a-f0-9]{64}", "symbol"));
                depth = Math.max(depth, trial.required("auditDepth").asInt());
            }
            statuses.merge(primary.path("status").asText("UNEXPLORED"), 1, Integer::sum);
            if (output.required("utility").isNumber()) {
                observed++;
                utility += output.required("utility").asDouble();
                double difference = best - output.required("utility").asDouble();
                regret += difference;
                if (difference < 1e-8) capturedCeiling++;
            } else unknown++;
            reused += output.required("reused").asInt();
            cost = cost.plus(Cost.of(primary)).plus(Cost.of(followup));
            inference += decision.inferenceNanos();
            ranking += decision.rankingNanos();
        }

        Map<String, Object> report(int successfulStates, int successfulActions) {
            var result = new LinkedHashMap<String, Object>();
            result.put("states", states);
            result.put("verifiedPrimary", verified);
            result.put("verifiedContinuation", continuation);
            result.put("distinctVerified", encodings.size());
            result.put("structuralShapes", shapes.size());
            result.put("maximumDependencyDepth", depth);
            result.put("auditedReuse", reused);
            result.put("unknownUtility", unknown);
            result.put("statusCounts", statuses);
            result.put("fractionSuccessfulStatesSelected", successfulStates == 0 ? null : (double) verified / successfulStates);
            result.put("fractionSuccessfulActionsSelected", successfulActions == 0 ? null : (double) verified / successfulActions);
            result.put("matchesBestObserved", capturedCeiling);
            result.put("meanUtility", observed == 0 ? null : utility / observed);
            result.put("meanRegret", observed == 0 ? null : regret / observed);
            result.put("cost", cost);
            int discoveries = verified + continuation;
            result.put("stepsPerAdmission", discoveries == 0 ? null : (double) cost.steps() / discoveries);
            result.put("branchMsPerAdmission", discoveries == 0 ? null : (double) cost.milliseconds() / discoveries);
            result.put("inferenceNanos", inference);
            result.put("rankingNanos", ranking);
            return result;
        }
    }

    private static final class Ceiling {
        int states, successfulStates, successfulActions, explored, mixedStates, differingCosts;
        long firstVerifiedSteps, firstVerifiedMillis, context, actions;
        Map<String, Integer> status = new TreeMap<>();
        Map<String, Summary> summaries = new LinkedHashMap<>();

        double observe(Data.Row row, Encoding.Input input) {
            states++;
            context += input.contextNanos();
            actions += input.actionNanos();
            double best = Double.NEGATIVE_INFINITY;
            long steps = 0, millis = 0;
            int successes = 0;
            var costs = new HashSet<Long>();
            for (int index : row.legal()) {
                var outcome = row.outcomes().get(index);
                if (!outcome.required("explored").asBoolean()) continue;
                explored++;
                var trial = outcome.required("primary");
                status.merge(trial.path("status").asText(), 1, Integer::sum);
                steps += trial.path("steps").asLong();
                costs.add(trial.path("steps").asLong());
                millis += trial.path("millis").asLong();
                if (Data.verified(trial) && ++successes == 1) {
                    firstVerifiedSteps += steps;
                    firstVerifiedMillis += millis;
                }
                if (outcome.required("utility").isNumber()) best = Math.max(best, row.utility(index));
            }
            if (successes > 0) successfulStates++;
            if (successes > 0 && successes < row.legal().size()) mixedStates++;
            if (costs.size() > 1) differingCosts++;
            successfulActions += successes;
            return best;
        }

        Map<String, Object> report() {
            var report = new LinkedHashMap<String, Object>();
            report.put("states", states);
            report.put("successfulStates", successfulStates);
            report.put("fractionStatesWithSuccessfulAction", states == 0 ? null : (double) successfulStates / states);
            report.put("successfulActions", successfulActions);
            report.put("exploredActions", explored);
            report.put("mixedStates", mixedStates);
            report.put("statesWithDifferentCosts", differingCosts);
            report.put("costToFirstSuccessInFrontierOrder", Map.of("steps", firstVerifiedSteps, "ms", firstVerifiedMillis));
            report.put("statuses", status);
            report.put("stateEncodingNanos", context);
            report.put("actionEncodingNanos", actions);
            var results = new LinkedHashMap<String, Object>();
            summaries.forEach((policy, totals) -> results.put(policy, totals.report(successfulStates, successfulActions)));
            report.put("policies", results);
            return report;
        }
    }

    static void evaluate(List<Data.Row> rows, Map<String, JsonNode> cohorts, Path dataset, Path reference,
                         Path selection, Path output, List<Path> models, Device device,
                         Map<String, String> provenance) throws IOException {
        evaluate(rows, cohorts, dataset, reference, selection, output, models, device, provenance, null);
    }

    static void evaluate(List<Data.Row> rows, Map<String, JsonNode> cohorts, Path dataset, Path reference,
                         Path selection, Path output, List<Path> models, Device device,
                         Map<String, String> provenance, Path incumbent) throws IOException {
        var encoder = new Encoding();
        double[] ridge = ridge(Training.encode(Data.split(dataset, "train"), encoder));
        var all = new Ceiling();
        var distinct = new Ceiling();
        var snapshots = new HashSet<String>();
        var groups = new TreeMap<String, Ceiling>();
        var loaded = new LinkedHashMap<String, Policy>();
        try {
            if (reference != null) loaded.put("v04a-transferred", Migration.historical(reference, device));
            if (incumbent != null) loaded.put("incumbent", Training.restore(incumbent, device));
            if (!models.isEmpty()) {
                JsonNode predeclared = Data.read(selection);
                String hash = Data.sha(dataset.resolve("dataset.json"));
                Data.require(predeclared.required("dataset").asText().equals(hash)
                    && !predeclared.required("testAccessed").asBoolean(), "Invalid frozen checkpoint selection");
                for (Path model : models) {
                    var checkpoint = Training.inspect(model);
                    boolean declared = false;
                    for (JsonNode candidate : predeclared.required("candidates"))
                        declared |= candidate.required("weights").asText().equals(checkpoint.weights());
                    Data.require(declared, "Checkpoint was not frozen before held-out evaluation");
                    var label = "java-" + checkpoint.architecture().name().toLowerCase(java.util.Locale.ROOT);
                    Data.require(!loaded.containsKey(label), "Only one frozen model per architecture");
                    loaded.put(label, Training.restore(model, device));
                }
            }
            var decisions = new ArrayList<Object>();
            for (Data.Row row : rows) {
                var input = encoder.encode(row.request());
                var group = cohorts.get(row.universe());
                String label = group == null ? "historical" : "variant-" + group.required("variant").asInt()
                    + "-seed-" + group.required("seed").asLong();
                var family = groups.computeIfAbsent(label, ignored -> new Ceiling());
                double expectedBest = all.observe(row, input);
                family.observe(row, input);
                boolean firstSnapshot = snapshots.add(row.snapshot());
                if (firstSnapshot) distinct.observe(row, input);
                var choices = new ArrayList<Decision>();
                var legal = row.legal();
                for (int seed : new int[]{17, 71, 443}) {
                    var random = new Random(seed * 1_000_003L + row.id().hashCode());
                    choices.add(new Decision("random-" + seed, legal.get(random.nextInt(legal.size())), 0, 0));
                }
                choices.add(choose("v02-size", row, i -> -row.actions().get(i).required("legacyRank").asInt()));
                choices.add(choose("interest", row, i -> row.actions().get(i).required("heuristic").asInt()));
                choices.add(choose("ridge", row, i -> dot(ridge, features(input, i))));
                loaded.forEach((name, model) -> {
                    var prediction = model.predict(input);
                    choices.add(new Decision(name, prediction.selected(), prediction.inferenceNanos(), prediction.rankingNanos()));
                });
                for (Decision decision : choices) {
                    all.summaries.computeIfAbsent(decision.policy(), ignored -> new Summary()).include(row, decision, expectedBest);
                    family.summaries.computeIfAbsent(decision.policy(), ignored -> new Summary()).include(row, decision, expectedBest);
                    if (firstSnapshot) distinct.summaries.computeIfAbsent(decision.policy(), ignored -> new Summary())
                        .include(row, decision, expectedBest);
                }
                var best = row.observed().stream().max(java.util.Comparator.comparingDouble(row::utility));
                var state = new LinkedHashMap<String, Object>();
                state.put("request", row.id());
                state.put("cohort", label);
                state.put("bestObservedAction", best.map(i -> row.actions().get(i).required("id").asText()).orElse(null));
                state.put("bestObservedUtility", best.map(row::utility).orElse(null));
                state.put("choices", choices);
                decisions.add(state);
            }
            var byFamily = new TreeMap<String, Object>();
            groups.forEach((name, result) -> byFamily.put(name, result.report()));
            Data.write(output, Map.of("version", 1, "boundary", "Experimentally observed actions only",
                "provenance", provenance, "aggregate", all.report(), "uniqueSnapshots", distinct.report(),
                "byFamilyAndSeed", byFamily, "decisions", decisions));
        } finally {
            loaded.values().forEach(Policy::close);
        }
    }

    static void profile(Path reference, Path output, Device device) throws IOException {
        JsonNode fixtures = Data.read(reference.resolve("fixtures.json"));
        var requests = new ArrayList<byte[]>();
        for (JsonNode fixture : fixtures) requests.add(Data.JSON.writeValueAsBytes(fixture.required("record").required("request")));
        var timing = new ArrayList<Map<String, Long>>();
        try (Policy model = Migration.historical(reference, device)) {
            var encoder = new Encoding();
            for (int i = -10; i < 25; i++) {
                long start = System.nanoTime();
                JsonNode request = Data.JSON.readTree(requests.get(Math.floorMod(i, requests.size())));
                long parse = System.nanoTime() - start;
                var encoded = encoder.encode(request);
                var prediction = model.predict(encoded);
                start = System.nanoTime();
                Data.JSON.writeValueAsBytes(Map.of("version", 1, "request", request.required("id").asText(),
                    "action", request.required("actions").get(prediction.selected()).required("id").asText()));
                long serialize = System.nanoTime() - start;
                if (i >= 0) timing.add(Map.of("stateNanos", encoded.contextNanos(), "actionNanos", encoded.actionNanos(),
                    "inferenceNanos", prediction.inferenceNanos(), "rankingNanos", prediction.rankingNanos(),
                    "parseNanos", parse, "choiceSerializationNanos", serialize));
            }
            Data.write(output, Map.of("version", 1, "device", device.toString(), "samples", timing));
        }
    }
}
