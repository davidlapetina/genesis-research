package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.List;

/** Local, read-only view over the sealed v0.11 study artifacts. */
final class GroundedReport {
    static void render(Path target, Path study) throws IOException {
        var root = study.toRealPath();
        var output = target.toAbsolutePath().normalize();
        var page = new StringBuilder("""
            <!doctype html><html lang="en"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Genesis 0.11 · Grounded learning</title>
            <style>
            :root{color-scheme:light dark}body{max-width:76rem;margin:auto;padding:2rem;font:16px/1.5 system-ui}
            h1{font-size:clamp(2rem,4vw,3rem);margin-bottom:0}nav{display:flex;flex-wrap:wrap;gap:1rem}
            section{padding-block:1.2rem;border-top:1px solid #8886}table{border-collapse:collapse;width:100%}
            th,td{text-align:left;padding:.45rem .6rem;border-bottom:1px solid #8885}th{white-space:nowrap}
            .scroll{overflow:auto}summary{cursor:pointer}code{overflow-wrap:anywhere}a{color:inherit}
            </style>
            <body><header><p>Genesis Observatory · v0.11</p><h1>Grounded mathematical learning</h1>
            <p>Development evidence. Scientific evaluation remains sealed.</p></header>
            <nav aria-label="Sections"><a href="#knowledge">Knowledge and proof dependencies</a>
            <a href="#learning">Learning curves</a><a href="#procedures">Discovered procedures</a>
            <a href="#evidence">Independent verification</a></nav>
            """);
        var gate = read(root, "dataset-gate.json");
        var knowledge = read(root, "knowledge-summary.json");
        page.append("<section id=knowledge><h2>Knowledge and proof dependencies</h2><p>")
            .append(gate.path("roots").asInt()).append(" verified roots across ")
            .append(gate.path("trainingLineages").asInt()).append(" discovery lineages.</p>");
        open(page, "Ablation", "Verified", "Targets", "Primitive work", "Proofs using a stored theorem");
        knowledge.fields().forEachRemaining(item -> {
            var row = item.getValue();
            row(page, item.getKey(), row.path("verified").asText(), row.path("targets").asText(), row.path("work").asText(),
                row.path("lemmaClosures").asText());
        });
        close(page);
        var verifiedSources = new HashMap<Path,String>();
        page.append("<details><summary>Verified stored-theorem dependencies</summary>");
        open(page, "Ablation", "Goal", "Stored theorem IDs", "Lean source");
        for (String arm : List.of("random", "generality", "reprovability", "usefulness")) {
            for (var theorem : read(root, "comparison-" + arm + "/roots.json")) {
                var audit = theorem.path("audit");
                var dependencies = audit.path("dependencies");
                var ids = new java.util.ArrayList<String>();
                for (var dependency : dependencies) {
                    if (dependency.asText().startsWith("Genesis.c")) ids.add(dependency.asText());
                }
                if (ids.isEmpty()) continue;
                String source = source(root, output, theorem.path("source").asText(), theorem.path("digest").asText(), verifiedSources);
                if (source.isEmpty()) throw new IOException("Unverified ablation certificate");
                page.append("<tr>");
                cell(page, arm);
                cell(page, TheoryReport.notation(theorem.path("target").path("statement"), 0));
                cell(page, String.join(", ", ids));
                page.append("<td>").append(link(source, "Audited source")).append("</td></tr>");
            }
        }
        close(page);
        page.append("</details></section><section id=learning><h2>Learning curves</h2><p>")
            .append(gate.path("trainingPositions").asInt()).append(" training positions and ")
            .append(gate.path("validationPositions").asInt()).append(" validation positions.</p>");
        open(page, "Treatment", "Parameters", "Positions", "Updates", "Validation loss", "Strategy", "Premise", "Operand", "Value");
        for (var file : List.of("training/curves.json", "training-extension/curves.json")) {
            if (!Files.isRegularFile(root.resolve(file))) continue;
            for (var curve : read(root, file)) {
                var result = curve.path("validation");
                row(page, curve.path("name").asText(), curve.path("parameters").asText(), curve.path("volume").asText(),
                    curve.path("updates").asText(), "%.3f".formatted(result.path("loss").asDouble()),
                    ratio(result, 0), ratio(result, 1), ratio(result, 2), ratio(result, 3));
            }
        }
        close(page);
        page.append("</section><section id=procedures><h2>Discovered procedures</h2>");
        var procedure = read(root, "procedures/summary.json");
        var selected = procedure.path("selected");
        var pattern = selected.path("pattern");
        if (!selected.isMissingNode()) {
            page.append("<p>").append(escape(pattern.path("outer").asText())).append(" with ")
                .append(escape(pattern.path("inner").asText())).append(" in child ")
                .append(pattern.path("child").asInt() + 1).append(".</p>");
            open(page, "Training calls", "Definition units", "Net compression units", "Validation calls", "Audited validation proofs");
            row(page, selected.path("corpusUses").asText(), selected.path("definitionCost").asText(), selected.path("netUnits").asText(),
                procedure.path("validationCalls").asText(), procedure.path("validationProofs").asText());
            close(page);
        }
        page.append("</section><section id=evidence><h2>Independent verification</h2>");
        open(page, "Lineage", "Family", "Proposition", "Lean source");
        for (var theorem : read(root, "library.json")) {
            if (!theorem.path("audit").path("status").asText().equals("VERIFIED")) continue;
            var proposition = theorem.path("target");
            var url = source(root, output, theorem.path("source").asText(), theorem.path("digest").asText(), verifiedSources);
            if (url.isEmpty()) throw new IOException("Missing verified discovery source");
            page.append("<tr>");
            cell(page, proposition.path("lineage").asText());
            cell(page, proposition.path("family").asText());
            cell(page, TheoryReport.notation(proposition.path("statement"), 0));
            page.append("<td>").append(link(url, "Audited source")).append("</td></tr>");
        }
        close(page);
        page.append("</section></body></html>");
        Files.writeString(output, page.toString(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }

    private static String source(Path root, Path output, String name, String expected, HashMap<Path,String> cache) throws IOException {
        var candidate = root.resolve(name).toRealPath();
        if (!candidate.startsWith(root) || !expected.matches(Main.HASH)) return "";
        String actual = cache.get(candidate);
        if (actual == null) { actual = Main.sha(candidate); cache.put(candidate, actual); }
        return actual.equals(expected) ? output.getParent().relativize(candidate).toString() : "";
    }

    private static String ratio(JsonNode r, int head) {
        return r.path("correct").path(head).asInt() + "/" + r.path("labeled").path(head).asInt();
    }

    private static JsonNode read(Path root, String file) throws IOException {
        return Main.JSON.readTree(root.resolve(file).toFile());
    }

    private static void open(StringBuilder page, String... columns) {
        page.append("<div class=scroll><table><thead><tr>");
        for (String name : columns) page.append("<th scope=col>").append(escape(name)).append("</th>");
        page.append("</tr></thead><tbody>");
    }

    private static void close(StringBuilder page) { page.append("</tbody></table></div>"); }

    private static void row(StringBuilder page, String... cells) {
        page.append("<tr>");
        for (String text : cells) cell(page, text);
        page.append("</tr>");
    }

    private static void cell(StringBuilder page, String text) { page.append("<td>").append(escape(text)).append("</td>"); }

    private static String link(String href, String label) {
        return "<a href=\"" + escape(href) + "\">" + escape(label) + "</a>";
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private GroundedReport() {}
}
