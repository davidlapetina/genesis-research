package genesis.observatory;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class CurriculumReport {
    static void render(Path target, Path study) throws IOException {
        var root = study.toRealPath();
        var output = target.toAbsolutePath().normalize();
        Main.require(Files.isRegularFile(root.resolve("prepared/seal.json")) && !Files.exists(root.resolve("universe.json")),
            "Expected a completed offline curriculum study");
        var payload = Main.JSON.createObjectNode();
        payload.set("summary", Main.JSON.readTree(root.resolve("summary.json").toFile()));
        var episodes = payload.putArray("episodes");
        try (var files = Files.walk(root.resolve("collect"))) {
            for (var file : files.filter(p -> p.getFileName().toString().equals("pair.json")).sorted().toList()) {
                var value = (ObjectNode) Main.JSON.readTree(file.toFile());
                Main.require(value.path("role").asText().matches("train|validation"), "Reserved episode in Observatory input");
                value.put("targetLabel", InventionReport.equation(value.path("target").path("goal")));
                value.put("helperLabel", InventionReport.equation(value.path("hidden").path("goal")));
                for (String field : new String[]{"teaching", "without", "portfolio", "acquisition", "with", "replay"}) {
                    InventionReport.certificate(value.path(field), root, output);
                }
                for (var frame : value.path("obstacle").path("frames")) {
                    ((ObjectNode) frame).put("goalLabel", InventionReport.equation(frame.path("goal").path("goal")));
                    ((ObjectNode) frame).put("residualLabel", InventionReport.equation(frame.path("residual")));
                }
                value.remove("visible");
                episodes.add(value);
            }
        }
        var transfers = payload.putArray("transfers");
        for (var family : payload.path("summary").path("memory")) {
            int id = family.required("family").asInt();
            var trajectory = Main.JSON.readTree(root.resolve("memory/" + id + "/memory/trajectory.json").toFile());
            for (var turn : trajectory.path("turns")) {
                if (turn.path("added").isNull() && turn.path("reused").isEmpty()) continue;
                var value = transfers.addObject().put("family", id).put("target",
                    InventionReport.equation(turn.path("target").path("goal")));
                value.set("added", turn.path("added"));
                value.set("reused", turn.path("reused"));
                value.set("withheld", turn.path("withheld"));
                value.set("replay", turn.path("replay"));
                InventionReport.certificate(value.path("withheld"), root, output);
                InventionReport.certificate(value.path("replay"), root, output);
            }
        }
        String json = Main.JSON.writeValueAsString(payload).replace("<", "\\u003c")
            .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        Files.writeString(output, Main.resource("curriculum.html").replace("/*CURRICULUM_DATA*/", json), StandardOpenOption.CREATE_NEW);
    }

    private CurriculumReport() {}
}
