package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class InventionReport {
    static void render(Path target, Path study) throws IOException {
        var root = study.toRealPath();
        var output = target.toAbsolutePath().normalize();
        Main.require(Files.isRegularFile(root.resolve("prepared/seal.json")), "Expected an archived invention study");
        Main.require(!Files.exists(root.resolve("universe.json")), "Use a completed research study, never a live universe");
        var payload = Main.JSON.createObjectNode();
        var summary = Main.JSON.readTree(root.resolve("summary.json").toFile());
        payload.set("summary", summary);
        var episodes = payload.putArray("episodes");
        try (var files = Files.walk(root.resolve("episodes"))) {
            for (Path file : files.filter(p -> p.getFileName().toString().equals("episodes.json")).sorted().toList()) {
                for (var entry : Main.JSON.readTree(file.toFile())) {
                    var value = (ObjectNode) entry;
                    value.put("kind", "Prospective");
                    enrich(value, root, output);
                    episodes.add(value);
                }
            }
        }
        for (var entry : Main.JSON.readTree(root.resolve("withholding/episodes.json").toFile())) {
            var value = (ObjectNode) entry;
            value.put("kind", "Withholding");
            value.put("arm", "K / K + L");
            value.put("outcome", value.required("usefulness").asText());
            value.set("statement", value.required("targetStatement"));
            value.set("direct", value.required("without"));
            enrich(value, root, output);
            episodes.add(value);
        }
        var downstream = payload.putArray("downstream");
        var reuse = root.resolve("reuse-diagnostics/summary.json");
        if (Files.isRegularFile(reuse)) {
            for (var entry : Main.JSON.readTree(reuse.toFile()).required("downstream")) {
                var value = (ObjectNode) entry;
                for (String field : new String[]{"without", "acquisition", "with"}) certificate(value.path(field), root, output);
                downstream.add(value);
            }
        }
        String json = Main.JSON.writeValueAsString(payload).replace("<", "\\u003c")
            .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        Files.writeString(output, Main.resource("invention.html").replace("/*INVENTION_DATA*/", json), StandardOpenOption.CREATE_NEW);
    }

    private static void enrich(ObjectNode episode, Path root, Path output) throws IOException {
        episode.put("label", equation(episode.path("statement").path("goal")));
        for (var frame : episode.path("obstacle").path("frames")) {
            ((ObjectNode) frame).put("label", equation(frame.path("goal").path("goal")));
            ((ObjectNode) frame).put("residualLabel", equation(frame.path("residual")));
            for (var ih : frame.path("inductionHypotheses")) {
                ((ObjectNode) ih).put("label", equation(ih.path("equality")));
            }
        }
        for (String field : new String[]{"direct", "replay", "with", "acquisition"}) {
            certificate(episode.path(field), root, output);
        }
        for (var attempt : episode.path("attempts")) {
            ((ObjectNode) attempt).put("label", equation(attempt.path("statement").path("goal")));
            certificate(attempt.path("acquisition"), root, output);
            certificate(attempt.path("retry"), root, output);
        }
        if (episode.has("lemmaStatement")) episode.put("lemmaLabel", equation(episode.path("lemmaStatement").path("goal")));
    }

    static void certificate(JsonNode trial, Path root, Path output) throws IOException {
        if (!trial.path("certificate").isTextual()) return;
        Path file = Path.of(trial.path("certificate").asText()).toRealPath();
        String digest = trial.path("audit").path("sourceSha256").asText();
        Main.require(file.startsWith(root) && Main.sha(file).equals(digest), "Certificate outside the study or digest mismatch");
        String href = output.getParent().relativize(file).toString();
        ((ObjectNode) trial).put("certificateHref", href);
    }

    static String equation(JsonNode value) {
        return value.has("left") && value.has("right")
            ? Notation.term(value.path("left")) + " = " + Notation.term(value.path("right")) : "";
    }

    private InventionReport() {}
}
