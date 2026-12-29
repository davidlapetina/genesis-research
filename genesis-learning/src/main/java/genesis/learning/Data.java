package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class Data {
    static final ObjectMapper JSON = com.fasterxml.jackson.databind.json.JsonMapper.builder()
        .enable(com.fasterxml.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION)
        .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .enable(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();
    static final List<String> PARTS = List.of("train", "validation", "test");

    record Row(JsonNode request, JsonNode outcomes) {
        Row(JsonNode batch) { this(batch.required("request"), batch.required("outcomes")); }
        JsonNode actions() { return request.required("actions"); }
        String id() { return request.required("id").asText(); }
        String snapshot() { return request.required("snapshot").asText(); }
        String universe() { return request.required("universe").asText(); }
        String family() { return request.required("family").asText(); }

        List<Integer> legal() {
            var indices = new ArrayList<Integer>();
            for (int i = 0; i < actions().size(); i++) if (actions().get(i).required("valid").asBoolean()) indices.add(i);
            return indices;
        }

        List<Integer> observed() {
            return legal().stream().filter(i -> outcomes.get(i).path("explored").asBoolean()
                && outcomes.get(i).path("utility").isNumber()).toList();
        }

        Set<String> keys() {
            var keys = new HashSet<String>();
            keys.add("snapshot:" + snapshot());
            keys.add("family:" + family());
            for (int index : legal()) keys.add(actions().get(index).required("encoding").asText());
            if (!request.path("followup").isNull()) keys.add(request.required("followup").required("encoding").asText());
            for (JsonNode edge : request.required("dependencies")) keys.addAll(List.of(edge.asText().split(">")));
            return keys;
        }

        double utility(int index) { return outcomes.get(index).required("utility").asDouble(); }

        void validate() throws IOException {
            require(request.path("version").asInt() == 1, "Unrecognized frontier protocol");
            require(actions().isArray() && outcomes.isArray() && actions().size() == outcomes.size()
                && !legal().isEmpty() && request.required("limits").required("proofWork").asInt() > 0, "Inconsistent frontier");
            var ids = new HashSet<String>();
            for (int i = 0; i < actions().size(); i++) {
                JsonNode action = actions().get(i);
                JsonNode outcome = outcomes.get(i);
                require(action.required("valid").isBoolean() && outcome.required("explored").isBoolean()
                    && ids.add(action.required("id").asText())
                    && action.required("id").equals(outcome.required("action")), "Action/outcome alignment failed");
                if (!outcome.required("explored").asBoolean()) {
                    require(outcome.required("utility").isNull() && outcome.required("primary").isNull()
                        && outcome.required("downstream").isNull(), "Unexplored action was assigned an outcome");
                    continue;
                }
                require(action.required("valid").asBoolean() && outcome.required("primary").isObject(),
                    "Invalid observed action");
                var primary = outcome.required("primary");
                var downstream = outcome.required("downstream");
                require(request.required("followup").isNull() == downstream.isNull(), "Continuation evidence is incomplete");
                boolean unresolved = false;
                for (String phase : List.of("primary", "downstream")) {
                    JsonNode trial = outcome.required(phase);
                    if (trial.isNull()) continue;
                    String status = trial.required("status").asText();
                    require(Set.of("VERIFIED", "REJECTED", "UNKNOWN", "TIMEOUT", "COUNTEREXAMPLE", "UNPROVED", "REDUNDANT")
                        .contains(status) && trial.required("steps").isIntegralNumber() && trial.required("steps").asLong() >= 0
                        && trial.required("steps").asLong() <= request.required("limits").required("proofWork").asInt()
                        && trial.required("millis").isIntegralNumber() && trial.required("millis").asLong() >= 0,
                        "Invalid trial status or computational budget");
                    if (verified(trial)) {
                        JsonNode audit = trial.required("audit");
                        require(verified(audit) && trial.required("proofConstructed").asBoolean()
                            && audit.required("dependencies").isArray() && audit.required("axioms").isArray()
                            && audit.required("forbidden").isArray() && audit.required("axioms").isEmpty() && audit.required("forbidden").isEmpty()
                            && trial.required("checkedSource").asText().matches("[0-9a-f]{64}"), "Incomplete Lean audit");
                    }
                    unresolved |= status.equals("UNKNOWN") || status.equals("TIMEOUT");
                }
                String lemma = "Genesis.t" + primary.path("candidateTheorem").asInt();
                boolean reused = verified(primary) && verified(downstream)
                    && java.util.stream.StreamSupport.stream(downstream.path("audit").path("dependencies").spliterator(), false)
                        .anyMatch(node -> node.asText().equals(lemma));
                require(outcome.required("reused").isIntegralNumber()
                    && outcome.required("reused").asInt() == (reused ? 1 : 0), "Invalid reuse label");
                var utility = outcome.required("utility");
                require(unresolved ? utility.isNull() : utility.isNumber() && Double.isFinite(utility.asDouble())
                    && Math.abs(utility.asDouble() - Objectives.reward(this, i)) <= 1e-12, "Invalid exploration reward");
            }
        }
    }

    static boolean verified(JsonNode trial) { return trial.path("status").asText().equals("VERIFIED"); }

    static List<Row> split(Path directory, String name) throws IOException {
        require(PARTS.contains(name), "Unknown partition");
        JsonNode manifest = read(directory.resolve("dataset.json"));
        require(manifest.path("version").asInt() == 1, "Unrecognized dataset protocol");
        JsonNode part = manifest.required("splits").required(name);
        Path file = directory.resolve(name + ".jsonl");
        require(sha(file).equals(part.required("sha256").asText()), "Partition checksum mismatch: " + name);
        var rows = new ArrayList<Row>();
        var requests = new LinkedHashSet<String>();
        try (var lines = Files.newBufferedReader(file)) {
            for (String line; (line = lines.readLine()) != null;) {
                var row = new Row(JSON.readTree(line));
                row.validate();
                require(requests.add(row.id()), "Duplicate frontier");
                rows.add(row);
            }
        }
        require(rows.size() == part.required("states").asInt(), "Partition state count mismatch");
        return rows;
    }

    static JsonNode read(Path file) throws IOException { return JSON.readTree(file.toFile()); }

    static void write(Path file, Object value) throws IOException {
        JSON.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), value);
    }

    static String sha(Path file) throws IOException {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            try (var stream = Files.newInputStream(file)) {
                byte[] buffer = new byte[16384];
                for (int count; (count = stream.read(buffer)) != -1;) digest.update(buffer, 0, count);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static boolean same(JsonNode observed, Object expected) throws IOException {
        return observed.equals(JSON.readTree(JSON.writeValueAsBytes(expected)));
    }

    static void require(boolean condition, String reason) throws IOException {
        if (!condition) throw new IOException(reason);
    }
}
