package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class ProofFirstReport {
    static void render(Path target, Path study) throws IOException {
        var root = study.toRealPath();
        var output = target.toAbsolutePath().normalize();
        var payload = Main.JSON.createObjectNode();
        var cohorts = payload.putObject("cohorts");
        var experience = payload.putObject("experience");
        payload.set("gate", read(root, "gate.json"));
        for (var role : java.util.List.of("train", "validation", "development", "unplanted")) {
            var rows = read(root, role + "/rows.json");
            for (var row : rows) certificate(row, root, output);
            cohorts.set(role, rows);
            var basis = (ObjectNode)read(root, role + "/basis-derivation.json");
            basis.put("rendered", TheoryReport.notation(basis.path("statement"), 0));
            for (var entry : read(root, role + "/basis.json").path("entries")) {
                var shape = entry.path("declaration").path("shape");
                if (shape.has("certificate")) basis.set("proof", shape.path("certificate"));
            }
            certificate(basis, root, output);
            experience.set(role, basis);
        }
        var training = root.resolve("model/fit.json");
        if (Files.isRegularFile(training)) payload.set("training", read(root, "model/fit.json"));
        var benchmark = root.resolve("benchmark/summary.json");
        if (Files.isRegularFile(benchmark)) {
            payload.set("summary", read(root, "benchmark/summary.json"));
            var trials = read(root, "benchmark/trials.json");
            for (var trial : trials) for (var attempt : trial.path("attempts")) certificate(attempt, root, output);
            payload.set("trials", trials);
        }
        write(output, payload);
    }

    static void renderSearch(Path target, Path study) throws IOException {
        var root = study.toRealPath();
        var output = target.toAbsolutePath().normalize();
        var payload = Main.JSON.createObjectNode();
        payload.put("version", "v0.9.1");
        payload.set("summary", read(root, "benchmark/summary.json"));
        payload.set("checkpoints", read(root, "fit/checkpoints.json"));
        payload.set("selected", read(root, "fit/selected.json"));
        var analysis = read(root, "analysis.json");
        payload.set("witnessDiagnostics", analysis.path("witnessDiagnostics"));
        if (analysis.has("scientificA")) payload.set("scientificA", analysis.path("scientificA"));
        payload.putObject("experience");
        var cohorts = payload.putObject("cohorts");
        cohorts.putArray("development");
        cohorts.putArray("unplanted");
        var seen = new java.util.HashSet<String>();
        var comparisons = payload.putArray("trials");
        var lineageRows = new java.util.HashMap<String,JsonNode>();
        for (var item : read(root, "benchmark/trials.json")) {
            var input = item.path("target").path("ref");
            String lineage = item.path("cohort").asText();
            String site = item.path("target").path("site").asText();
            int index = input.path("index").asInt();
            if (seen.add(lineage + ":" + index)) {
                if (!lineageRows.containsKey(site)) lineageRows.put(site, read(root, site + "/rows.json"));
                for (var row : lineageRows.get(site)) {
                    if (row.path("index").asInt() != index) continue;
                    certificate(row, root, output);
                    ((com.fasterxml.jackson.databind.node.ArrayNode)cohorts.path(lineage)).add(row);
                    break;
                }
            }
            var trial = comparisons.addObject();
            var result = item.path("result");
            trial.put("index", index);
            trial.put("lineage", lineage);
            trial.put("arm", item.path("arm").asText());
            trial.put("status", result.path("status").asText());
            trial.set("elapsedNanos", result.path("nanos"));
            trial.set("work", result.path("counters").path("states"));
            trial.set("counters", result.path("counters"));
            var attempts = trial.putArray("attempts");
            for (var entry : result.path("submissions")) {
                certificate(entry, root, output);
                attempts.add(entry);
            }
        }
        write(output, payload);
    }

    static void write(Path output, ObjectNode payload) throws IOException {
        var json = Main.JSON.writeValueAsString(payload).replace("<", "\\u003c")
            .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        Files.writeString(output, Main.resource("proof-first.html").replace("/*DATA*/", json), StandardOpenOption.CREATE_NEW);
    }

    private static JsonNode read(Path root, String file) throws IOException {
        return Main.JSON.readTree(root.resolve(file).toFile());
    }

    static void certificate(JsonNode item, Path root, Path output) throws IOException {
        if (!item.path("certificate").isTextual()) return;
        var source = root.resolve(item.path("certificate").asText()).toRealPath();
        var hash = item.path("audit").path("sourceSha256").asText();
        Main.require(source.startsWith(root) && Main.sha(source).equals(hash), "Proof-first certificate digest mismatch");
        ((ObjectNode)item).put("href", output.getParent().relativize(source).toString());
    }

    private ProofFirstReport() {}
}
