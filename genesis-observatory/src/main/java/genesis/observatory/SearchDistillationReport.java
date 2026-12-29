package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Displays recorded proof evidence for budget-matched search distillation. */
final class SearchDistillationReport {
    static void render(Path target, Path study) throws IOException {
        var root = study.toRealPath();
        var output = target.toAbsolutePath().normalize();
        var analysis = read(root, "analysis.json");
        var data = Main.JSON.createObjectNode();
        data.put("version", "v0.9.3");
        data.put("headline", "Search distillation");
        data.put("evaluationLabel", "Verified proofs by search budget · pilot qualification and local reasoning evidence.");
        data.set("distillation", analysis);
        data.putObject("experience");
        var summary = data.putObject("summary");
        analysis.path("evaluation").fields().forEachRemaining(entry -> {
            var row = (ObjectNode)entry.getValue().deepCopy();
            row.put("elapsedNanos", entry.getValue().path("nanos").asLong());
            summary.set(entry.getKey(), row);
        });
        var cohorts = data.putObject("cohorts");
        cohorts.putArray("evaluation");
        cohorts.putArray("pilot");
        cohorts.putArray("expansion");
        cohorts.putArray("unplanted");
        cohorts.putArray("preservation");
        var known = new HashMap<String,Integer>();
        var attempts = data.putArray("trials");
        var rows = new java.util.ArrayList<JsonNode>();
        for (var entry : read(root, "frontier.json")) for (var attempt : entry.path("runs")) rows.add(attempt);
        for (var item : read(root, "evaluation-search/summary.json")) rows.add(item);
        for (var attempt : rows) {
            var goal = attempt.path("target");
            var key = goal.path("key").asText();
            String role = goal.path("role").asText();
            if (!known.containsKey(key)) {
                int index = known.size();
                known.put(key, index);
                var cohort = (com.fasterxml.jackson.databind.node.ArrayNode)cohorts.path(role);
                var row = cohort.addObject();
                row.put("index", index);
                row.put("level", level(goal.path("family").asText()));
                row.put("rendered", TheoryReport.notation(goal.path("statement"), 0));
                row.put("family", goal.path("recipe").asText());
                row.put("status", role.equals("unplanted") ? "UNPLANTED" : "TEACHER-VERIFIED TARGET");
                row.put("witnessClass", "NONE");
                row.putObject("quality").putArray("labels");
            }
            var trial = attempts.addObject();
            trial.put("index", known.get(key));
            trial.put("lineage", role);
            trial.put("arm", attempt.path("arm").asText() + " · " + attempt.path("budget").asInt() + " states");
            trial.put("status", attempt.path("status").asText());
            trial.put("elapsedNanos", attempt.path("nanos").asLong());
            trial.put("work", attempt.path("counters").path("states").asInt());
            trial.set("counters", attempt.path("counters"));
            var proofs = trial.putArray("attempts");
            if (attempt.path("trace").isTextual()) {
                for (var submitted : read(root, attempt.path("trace").asText()).path("submissions")) {
                    ProofFirstReport.certificate(submitted, root, output);
                    proofs.add(submitted);
                }
            }
        }
        for (String role : List.of("expansion", "preservation")) {
            if (cohorts.path(role).isEmpty()) cohorts.remove(role);
        }
        ProofFirstReport.write(output, data);
    }

    private static int level(String family) {
        return Map.of("SCOPED", 2, "LONG_CHAIN", 4, "THEOREM_REWRITE", 4, "INDUCTION", 5, "REUSE", 3)
            .getOrDefault(family, 0);
    }

    private static JsonNode read(Path root, String file) throws IOException {
        return Main.JSON.readTree(root.resolve(file).toFile());
    }

    private SearchDistillationReport() {}
}
