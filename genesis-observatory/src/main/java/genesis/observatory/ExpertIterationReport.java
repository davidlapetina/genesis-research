package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Displays the evidence after fitting and scoring. No path in this view supplies model inputs. */
final class ExpertIterationReport {
    static void render(Path target, Path study) throws IOException {
        var root = study.toRealPath();
        var output = target.toAbsolutePath().normalize();
        var report = read(root, "analysis.json");
        var data = Main.JSON.createObjectNode();
        data.put("version", "v0.9.2");
        data.put("headline", "Expert iteration");
        data.put("evaluationLabel", "Fresh within-mechanism evaluation · acquired statements excluded from matched inference contexts.");
        data.set("evolution", report);
        var summary = data.putObject("summary");
        report.path("evaluation").fields().forEachRemaining(entry -> {
            var row = entry.getValue().deepCopy();
            ((ObjectNode)row).put("elapsedNanos", entry.getValue().path("elapsedNanos").asLong());
            summary.set(entry.getKey(), row);
        });
        var cohorts = data.putObject("cohorts");
        var rowsByKey = new HashMap<String,Integer>();
        var panel = read(root, "cohorts.json").path("roles");
        for (String role : java.util.List.of("evaluation", "acquisition", "unplanted-acquisition", "unplanted-evaluation", "preservation")) {
            var rows = cohorts.putArray(role);
            for (var item : panel.path(role)) {
                var row = rows.addObject();
                String key = item.path("key").asText();
                int index = rowsByKey.size();
                rowsByKey.put(key, index);
                row.put("index", index);
                row.put("level", level(item.path("band").asText()));
                row.put("rendered", TheoryReport.notation(item.path("statement"), 0));
                row.put("family", item.path("family").asText());
                row.put("status", role.startsWith("unplanted") ? "UNPLANTED" : "TEACHER-VERIFIED TARGET");
                row.put("witnessClass", "NONE");
                row.putObject("quality").putArray("labels");
            }
        }
        var traces = data.putArray("trials");
        var acquired = data.putObject("experience");
        for (var files : java.util.List.of("acquisition-search/trials.json", "outcomes/trials.json")) {
            for (var item : read(root, files)) {
                var goal = item.path("goal");
                String key = goal.path("key").asText();
                var trial = traces.addObject();
                trial.put("index", rowsByKey.get(key));
                trial.put("lineage", goal.path("role").asText());
                trial.put("arm", item.path("arm").asText());
                var result = item.path("result");
                trial.put("status", result.isNull() ? "SAMPLED_REFUTATION" : result.path("status").asText());
                trial.put("elapsedNanos", result.path("nanos").asLong());
                trial.put("work", result.path("counters").path("states").asInt());
                trial.set("counters", result.path("counters").isMissingNode() ? Main.JSON.createObjectNode() : result.path("counters"));
                var entries = trial.putArray("attempts");
                for (var submission : result.path("submissions")) {
                    ProofFirstReport.certificate(submission, root, output);
                    entries.add(submission);
                    if (files.startsWith("acquisition") && submission.path("status").asText().equals("VERIFIED")) {
                        var proof = (ObjectNode)submission.deepCopy();
                        proof.put("rendered", TheoryReport.notation(goal.path("statement"), 0));
                        acquired.set(goal.path("site").asText() + " · " + goal.path("index").asInt(), proof);
                    }
                }
            }
        }
        ProofFirstReport.write(output, data);
    }

    private static int level(String band) {
        return Map.of("SCOPED", 2, "REUSE", 3, "INDUCTION", 5, "LONG_CHAIN", 4, "THEOREM_REWRITE", 4)
            .getOrDefault(band, 0);
    }

    private static JsonNode read(Path root, String file) throws IOException {
        return Main.JSON.readTree(root.resolve(file).toFile());
    }

    private ExpertIterationReport() {}
}
