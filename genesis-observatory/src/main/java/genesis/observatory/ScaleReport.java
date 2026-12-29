package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/** Local v0.12 corpus, pretraining and reward evidence. */
final class ScaleReport {
    static void render(Path output, Path study) throws IOException {
        var root = study.toRealPath();
        output = output.toAbsolutePath().normalize();
        var run = Main.JSON.readTree(root.resolve("analysis.json").toFile());
        var html = new StringBuilder("""
            <!doctype html><html lang="en"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Genesis 0.12 · Mathematical pretraining</title>
            <style>
            :root{color-scheme:light dark}body{max-width:76rem;margin:auto;padding:2rem;font:16px/1.5 system-ui}
            h1{font-size:clamp(2rem,4vw,3rem);margin-bottom:0}nav{display:flex;flex-wrap:wrap;gap:1rem}
            section{padding-block:1.2rem;border-top:1px solid #8886}table{border-collapse:collapse;width:100%}
            th,td{text-align:left;padding:.45rem .6rem;border-bottom:1px solid #8885}th{white-space:nowrap}
            .scroll{overflow:auto}summary{cursor:pointer}a{color:inherit}meter{width:7rem}
            </style>
            <body><header><p>Genesis Observatory · v0.12</p><h1>Mathematical pretraining</h1>
            <p>Local engineering and developmental evidence. Confirmatory evaluation remains sealed.</p></header>
            <nav aria-label="Sections"><a href="#data">Dataset growth</a><a href="#fit">Learning curves</a>
            <a href="#rewards">Reward outcomes</a><a href="#knowledge">Discovery and knowledge</a></nav>
            """);
        html.append("<section id=data><h2>Dataset growth</h2>");
        begin(html, "Role", "Verified roots", "Proof positions", "Proof target tokens", "Context tokens");
        run.path("roles").fields().forEachRemaining(item -> {
            var data = item.getValue();
            row(html, item.getKey(), text(data, "roots"), text(data, "positions"), text(data, "targets"), text(data, "contextTokens"));
        });
        end(html);
        html.append("<details><summary>Lineage growth and native throughput</summary>");
        begin(html, "Lineage", "Environment", "Roots in shard", "Cumulative role roots", "Native verification seconds");
        for (var point : run.path("growth"))
            row(html, text(point, "lineage"), text(point, "environment"), text(point, "roots"), text(point, "roleCumulative"),
                number(point.path("nativeNanos").asLong() / 1e9));
        end(html);
        html.append("</details></section><section id=fit><h2>Learning curves</h2>");
        begin(html, "Arm", "Parameters", "Updates", "Validation proof loss", "Correct proof tokens");
        run.path("fit").fields().forEachRemaining(entry -> {
            for (var point : entry.getValue()) {
                var val = point.path("validation");
                if (!val.isObject()) continue;
                row(html, text(point, "arm"), text(point, "parameters"), point.path("step").asText(point.path("updates").asText()),
                    number(val.path("proofLoss").asDouble()), text(val, "proofCorrect") + "/" + text(val, "proofTokens"));
            }
        });
        end(html);
        html.append("</section><section id=rewards><h2>Reward outcomes</h2>");
        var reward = run.path("reward");
        html.append("<p>Verified developmental proofs ").append(reward.path("developmentVerified").asInt())
            .append(". Verified unplanted rollouts ").append(reward.path("rolloutVerified").asInt())
            .append(". Policy updates ").append(reward.path("optimizerUpdates").asInt()).append(".</p>");
        if (Files.exists(root.resolve("reinforcement/rewards.json"))) {
            var entries = Main.JSON.readTree(root.resolve("reinforcement/rewards.json").toFile());
            html.append("<details><summary>Ordered rollout rewards</summary>");
            begin(html, "Episode", "Lineage", "Outcome", "Reward");
            int episode = 0;
            for (var entry : entries) row(html, Integer.toString(++episode), text(entry, "lineage"), text(entry, "status"), text(entry, "reward"));
            end(html);
            html.append("</details>");
        }
        html.append("</section><section id=knowledge><h2>Discovery and accumulated knowledge</h2>");
        begin(html, "Reasoning arm", "Verified goals", "Targets", "Stored lemma uses");
        run.path("development").fields().forEachRemaining(entry -> {
            var values = entry.getValue();
            row(html, entry.getKey(), values.path("counts").path("VERIFIED").asText("0"),
                text(values, "goals"), text(values.path("counts"), "storedLemmaUses"));
        });
        end(html);
        begin(html, "Arm", "Environment", "Proposition", "Verified dependencies", "Lean evidence");
        for (String arm : java.util.List.of("pretrained", "proof-small", "proof-5m")) {
            var file = root.resolve("development-" + arm + "/trials.json");
            if (!Files.isRegularFile(file)) continue;
            for (var proof : Main.JSON.readTree(file.toFile())) {
                if (!proof.path("status").asText().equals("VERIFIED")) continue;
                var goal = proof.path("goal");
                var source = root.resolve(text(proof, "source")).toRealPath();
                if (!source.startsWith(root) || !Main.sha(source).equals(text(proof, "digest")))
                    throw new IOException("Verified proof source changed");
                html.append("<tr>");
                cell(html, arm);
                cell(html, text(goal, "environment"));
                cell(html, TheoryReport.notation(goal.path("statement"), 0));
                cell(html, proof.path("audit").path("dependencies").toString());
                html.append("<td><a href=\"").append(escape(output.getParent().relativize(source).toString()))
                    .append("\">Audited Lean source</a></td></tr>");
            }
        }
        end(html);
        html.append("</section></body></html>");
        Files.writeString(output, html.toString(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }

    private static String text(JsonNode row, String name) { return row.path(name).asText(); }
    private static String number(double value) { return String.format(Locale.ROOT, "%.3f", value); }
    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
    private static void cell(StringBuilder html, String text) { html.append("<td>").append(escape(text)).append("</td>"); }
    private static void row(StringBuilder html, String... columns) {
        html.append("<tr>");
        for (String column : columns) cell(html, column);
        html.append("</tr>");
    }
    private static void begin(StringBuilder html, String... columns) {
        html.append("<div class=scroll><table><thead><tr>");
        for (String column : columns) html.append("<th scope=col>").append(escape(column)).append("</th>");
        html.append("</tr></thead><tbody>");
    }
    private static void end(StringBuilder html) { html.append("</tbody></table></div>"); }

    private ScaleReport() {}
}
