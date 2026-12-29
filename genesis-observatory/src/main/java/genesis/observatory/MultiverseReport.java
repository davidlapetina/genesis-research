package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Static, local evidence view for the Multiverse feasibility study. */
final class MultiverseReport {
    static void render(Path output, Path study) throws IOException {
        var root = study.toRealPath();
        output = output.toAbsolutePath().normalize();
        var studyData = Main.JSON.readTree(root.resolve("multiverse.json").toFile());
        var html = new StringBuilder("""
            <!doctype html><html lang="en"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Genesis Observatory · Multiverse</title>
            <style>
            :root {color-scheme:light dark} body {max-width:76rem;margin:auto;padding:2rem;font:16px/1.5 system-ui}
            header {margin-bottom:1.75rem} h1 {font-size:clamp(2rem,4vw,3rem);margin:.1em 0}
            a {color:inherit;text-underline-offset:.2em} nav {display:flex;flex-wrap:wrap;gap:1rem}
            section {padding-block:1.2rem;border-top:1px solid #8886}
            .map {display:flex;flex-wrap:wrap;align-items:center;gap:.8rem;margin-block:1.2rem}
            .node {border:1px solid #8888;border-radius:.45rem;padding:.65rem .85rem}
            .arrow {font-size:1.4rem} .scroll {overflow:auto}
            table {border-collapse:collapse;width:100%;font-variant-numeric:tabular-nums}
            th,td {text-align:left;padding:.45rem .6rem;border-bottom:1px solid #8885}
            th {white-space:nowrap} summary {cursor:pointer} code {overflow-wrap:anywhere}
            </style>
            <body><header><p>Genesis Observatory · v0.15</p><h1>Mathematical Multiverse</h1>
            <p>Proof transport and withholding under the pinned Lean verifier. Confirmatory evaluation remains sealed.</p></header>
            <nav aria-label="Sections"><a href="#universes">Universes</a><a href="#genealogy">Genealogy</a>
            <a href="#withholding">Withholding</a><a href="#refutations">Counterexamples</a></nav>
            <section id=universes><h2>Mathematical universes</h2>
            <div class=map aria-label="Generation path">
            <a class=node href="#recursive">Recursive structures</a><span class=arrow aria-hidden=true>→</span>
            <a class=node href="#binary-algebra">Generated algebras</a><span class=arrow aria-hidden=true>→</span>
            <a class=node href="#relation-function">Held-out relation and function structures</a></div>
            """);
        for (String family : java.util.List.of("recursive", "binary-algebra", "relation-function")) {
            html.append("<details id=\"").append(family).append("\" open><summary>").append(family).append("</summary>");
            begin(html, "Universe", "Carrier", "Structure", "Predicate", "Map");
            for (var item : studyData.required("universes")) if (text(item, "family").equals(family))
                row(html, text(item, "name"), text(item, "carrier"), text(item, "structure"), text(item, "relation"), text(item, "mapping"));
            end(html);
            html.append("</details>");
        }
        html.append("</section><section id=genealogy><h2>Evolutionary genealogy</h2><ol>");
        for (var idea : studyData.required("abstractions")) {
            html.append("<li><strong>").append(escape(text(idea, "name"))).append("</strong> <code>")
                .append(escape(text(idea, "schema"))).append("</code><p>Origin ")
                .append(escape(text(idea, "home"))).append(". Support ").append(escape(text(idea, "support")))
                .append(".</p><ul>");
            for (var parent : idea.required("parents"))
                html.append("<li>").append(escape(parent.asText())).append("</li>");
            html.append("</ul></li>");
        }
        html.append("</ol><details><summary>Source proof forests</summary>");
        begin(html, "Name", "Universe", "Operation", "Proof shape", "Parent");
        for (var forest : studyData.required("observedForests"))
            row(html, text(forest, "name"), text(forest, "environment"), text(forest, "operation"), text(forest, "proposal"),
                text(forest, "parents"));
        end(html);
        html.append("</details></section><section id=withholding><h2>Knowledge withholding</h2>");
        var counts = new TreeMap<String,int[]>();
        for (var trial : studyData.required("withholding")) {
            String key = text(trial, "environment").substring(0, 1) + " / " + text(trial, "arm") + " / " + text(trial, "cap");
            int[] totals = counts.computeIfAbsent(key, ignored -> new int[4]);
            totals[0]++;
            if (text(trial, "status").equals("VERIFIED")) {
                totals[1]++;
                totals[2] += trial.required("work").asInt();
                totals[3] += trial.required("expanded").asInt();
            }
        }
        begin(html, "Family / treatment / cap", "Verified / goals", "Online work on verified goals", "Expanded work on verified goals");
        counts.forEach((key, totals) -> row(html, key, totals[1] + " / " + totals[0], String.valueOf(totals[2]), String.valueOf(totals[3])));
        end(html);
        html.append("<details><summary>Checked target proofs and dependencies</summary>");
        begin(html, "Target", "Arm", "Budget", "Proof dependencies", "Lean source");
        var sources = new HashMap<Path,String>();
        for (var trial : studyData.required("withholding")) if (text(trial, "status").equals("VERIFIED")) {
            html.append("<tr>");
            cell(html, text(trial, "goal"));
            cell(html, text(trial, "arm"));
            cell(html, text(trial, "cap"));
            cell(html, trial.required("dependencies").toString());
            certificate(html, root, output, trial, sources);
            html.append("</tr>");
        }
        end(html);
        html.append("</details></section><section id=refutations><h2>Certified counterexamples</h2>");
        begin(html, "Universe", "Witness", "Refined law", "Repaired relation", "Lean source");
        for (var row : studyData.required("refutations")) {
            html.append("<tr>");
            cell(html, text(row, "environment"));
            cell(html, row.required("witness").toString());
            cell(html, text(row, "refinedVerified"));
            cell(html, text(row, "repairedRelationVerified"));
            certificate(html, root, output, row, sources);
            html.append("</tr>");
        }
        end(html);
        html.append("</section></body></html>");
        Files.writeString(output, html.toString(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }

    private static void certificate(StringBuilder html, Path root, Path output, JsonNode row, Map<Path,String> cache) throws IOException {
        Path source = root.resolve(text(row, "source")).toRealPath();
        if (!source.startsWith(root)) throw new IOException("Certificate outside run directory");
        if (!cache.containsKey(source)) cache.put(source, Main.sha(source));
        if (!cache.get(source).equals(text(row, "digest"))) throw new IOException("Certificate source hash mismatch");
        html.append("<td><a href=\"").append(escape(output.getParent().relativize(source).toString()))
            .append("\">Audited Lean source</a></td>");
    }

    private static String text(JsonNode row, String name) { return row.required(name).asText(); }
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

    private MultiverseReport() {}
}
