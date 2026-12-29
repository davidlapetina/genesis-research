package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Local dashboard for audited procedure inheritance and paired leverage. */
final class AmplificationReport {
    static void render(Path output, Path study) throws Exception {
        var root = study.toRealPath();
        var report = Main.read(root.resolve("analysis.json"));
        var model = Main.read(root.resolve("amplification.json"));
        var html = new StringBuilder("""
            <!doctype html>
            <html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Genesis Observatory · Reasoning amplification</title>
            <style>
            :root {color-scheme:light; --ink:#172b30; --muted:#4a646c; --line:#b7c8c8; --accent:#196967; background:#f6faf8}
            body {margin:0 auto; max-width:76rem; padding:2rem clamp(1rem, 3vw, 3rem); color:var(--ink);font:1rem/1.5 system-ui,sans-serif}
            header {border-bottom:1px solid var(--line); padding-bottom:1rem}
            h1 {font-size:clamp(2rem,4vw,3.8rem); line-height:1.04; margin:.3em 0;letter-spacing:-.04em}
            h2 {margin-top:0;font-size:1.5rem} h3 {margin-top:0} a {color:#065251;text-underline-offset:.2em}
            nav, .cards, .generations {display:flex;flex-wrap:wrap;gap:1rem}
            section {margin:2rem 0} .cards article,.generations article {flex:1;min-width:13rem;border:1px solid var(--line);padding:1rem;background:white;border-radius:.65rem}
            .cards strong {display:block;font-size:1.8rem;color:var(--accent);font-variant-numeric:tabular-nums}
            article p {margin:.3rem 0} .scroll {overflow:auto}
            table {border-collapse:collapse; width:100%;font-variant-numeric:tabular-nums;background:white}
            th,td {padding:.6rem; border-bottom:1px solid var(--line);text-align:left;vertical-align:top}
            th {background:#dcece7;color:var(--ink);white-space:nowrap} caption {text-align:left;font-weight:bold}
            ol {padding-left:1.2rem} li {margin:.55rem 0} small {color:var(--muted)}
            code {overflow-wrap:anywhere} summary {cursor:pointer;color:#065251}
            progress {width:min(24rem,100%);accent-color:var(--accent)}
            </style>
            <header><p>Genesis Observatory · v0.16</p><h1>Mathematical inheritance</h1>
            <nav aria-label="Report sections"><a href="#leverage">Withholding</a><a href="#generations">Procedures</a>
            <a href="#selector">Neural selection</a><a href="#training">Corpus exposure</a></nav></header>
            """);
        var arms = report.required("abstraction").required("arms");
        html.append("<section id=leverage><h2>Paired reasoning leverage</h2>");
        table(html, "Arm", "Verified goals", "Attributed proofs", "Search inspections", "Expanded work", "Search CPU (ms)", "Lean group wall (s)");
        for (String arm : new String[]{"primitive","concrete","local","transfer"}) {
            var a = arms.required(arm).required("all");
            row(html, arm, frac(a, "verified", "targets"), a.required("attributed").asText(),
                a.required("inspections").asText(), a.required("expanded").asText(),
                fmt(a.required("cpuNanos").asLong() / 1e6), fmt(a.required("nativeGroupWallNanos").asLong() / 1e9));
        }
        end(html);
        html.append("<p>All arms start with the same formal context. Search CPU and grouped Lean verification time are measured separately.</p>");
        html.append("<div class=cards>");
        for (String family : new String[]{"recursion","algebra","predicate"}) {
            var baseline = arms.required("primitive").required(family);
            var transferred = arms.required("transfer").required(family);
            html.append("<article><h3>").append(escape(family)).append("</h3><strong>")
                .append(frac(transferred,"verified","targets")).append("</strong><p>Transfer. Primitives verified ")
                .append(frac(baseline, "verified", "targets")).append(".</p><p>")
                .append(transferred.required("attributed").asInt()).append(" proofs reference a transferred procedure.</p></article>");
        }
        html.append("</div></section><section id=generations><h2>Abstraction generations</h2><div class=generations>");
        var source = model.required("source");
        var procedures = source.required("procedures");
        Map<String,String> labels = new HashMap<>();
        for (var p : procedures) labels.put(p.required("id").asText(), p.required("address").asText().substring(0, 12));
        html.append("<article><h3>Generation 0</h3><p>Scoped premises, equality, congruence, predicate transport and witness introduction.</p></article>");
        for (int generation = 1; generation <= 3; generation++) {
            var generations = new ArrayList<JsonNode>();
            for (var p : procedures) if (p.required("generation").asInt() == generation) generations.add(p);
            html.append("<article><h3>Generation ").append(generation).append("</h3><p>").append(generations.size())
                .append(" independently checked procedures</p><details><summary>Inspect ancestry</summary><ol>");
            for (var p : generations) {
                String address = labels.get(p.required("id").asText());
                html.append("<li id=proc-").append(address).append("><code>").append(address).append("</code> · ")
                    .append(p.required("lineages").size()).append(" source lineages");
                for (var parent : p.required("parents")) {
                    String dependency = labels.get(parent.asText());
                    if (dependency == null) throw new IOException("Unknown procedure dependency");
                    html.append(" <a href=#proc-").append(dependency).append(">").append(dependency).append("</a>");
                }
                html.append("</li>");
            }
            html.append("</ol></details></article>");
        }
        html.append("</div>");
        var factoring = report.path("refactoring");
        if (factoring.has("netBytesSaved")) {
            int modified = 0;
            int generationThree = 0;
            for (var domain : factoring.required("domains")) {
                modified += domain.required("altered").asInt();
                generationThree += domain.required("attributedProofs").path("3").asInt();
            }
            html.append("<p>The acquisition-catalog refactoring probe rechecked ").append(modified)
                .append(" modified proofs. Generation three appeared in ").append(generationThree)
                .append(". Net source bytes saved after storing the dictionary: ")
                .append(factoring.required("netBytesSaved").asInt()).append(".</p>");
        }
        html.append("<details><summary>Independently checked Lean certificates</summary><ul>");
        var digests = new HashMap<Path,String>();
        for (var cert : source.required("certificates")) {
            Path path = Path.of(cert.required("source").asText());
            link(html, root, output, path, cert.required("digest").asText(), digests, path.getParent().getFileName().toString());
        }
        for (var trial : model.required("trials")) if (!trial.required("inferredMapping").isEmpty())
            link(html, root, output, root.resolve(trial.required("certificate").asText()), trial.required("digest").asText(),
                digests, trial.required("id").asText() + " · " + trial.required("arm").asText());
        html.append("</ul></details></section><section id=selector><h2>Neural procedure selection</h2>");
        table(html, "Policy", "Verified goals", "Procedure checks", "Neural calls", "Scoring CPU (ms)");
        var selectors = report.required("neural").required("arms");
        for (var policy : selectors.properties()) {
            var item = policy.getValue();
            row(html, policy.getKey(), frac(item, "verified", "targets"), item.required("attempts").asText(),
                item.required("calls").asText(), fmt(item.required("scoreCpuNanos").asLong() / 1e6));
        }
        end(html);
        html.append("</section><section id=training><h2>Verified corpus and training exposure</h2>");
        int corpus = report.required("datasetRoots").asInt();
        html.append("<p>Frozen training pass contains ").append(corpus).append(" eligible roots. Collection has committed ")
            .append(report.required("confirmedCombinedRoots").asInt()).append(" roots across all included manifests.</p>");
        for (var arm : report.required("model").required("arms")) {
            var history = arm.required("progress");
            int used = history.isEmpty() ? 0 : history.get(history.size() - 1).required("roots").asInt();
            String name = arm.required("arm").asText();
            html.append("<p><label for=coverage-").append(escape(name)).append(">").append(escape(name)).append(" · ")
                .append(used).append(" / ").append(corpus).append("</label><br><progress id=coverage-").append(escape(name))
                .append(" max=").append(corpus).append(" value=").append(used).append(">").append(used).append("</progress></p>");
        }
        table(html, "Arm", "Optimizer updates", "Panel", "Verified goals");
        for (var p : report.required("model").required("endpoints"))
            row(html, p.required("arm").asText(), p.required("step").asText(), p.required("cohort").asText(), frac(p, "verified", "total"));
        end(html);
        html.append("<p>Historical evaluation reserves remain sealed.</p></section></html>");
        Files.writeString(output, html.toString(), StandardOpenOption.CREATE_NEW);
    }

    private static void link(StringBuilder html, Path root, Path output, Path source, String digest,
                             Map<Path,String> cache, String label) throws IOException {
        var path = source.toRealPath();
        if (!path.startsWith(root)) throw new IOException("Certificate outside study evidence");
        if (!cache.containsKey(path)) cache.put(path, Main.sha(path));
        if (!cache.get(path).equals(digest)) throw new IOException("Certificate digest mismatch");
        html.append("<li><a href=\"").append(escape(output.toAbsolutePath().getParent().relativize(path).toString()))
            .append("\">").append(escape(label)).append("</a></li>");
    }

    private static String frac(JsonNode node, String numerator, String denominator) {
        return node.required(numerator).asInt() + " / " + node.required(denominator).asInt();
    }

    private static String fmt(double number) { return String.format(Locale.ROOT, "%.2f", number); }
    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static void table(StringBuilder html, String... columns) {
        html.append("<div class=scroll><table><thead><tr>");
        for (String column : columns) html.append("<th scope=col>").append(escape(column)).append("</th>");
        html.append("</tr></thead><tbody>");
    }

    private static void row(StringBuilder html, String... values) {
        html.append("<tr>");
        for (String value : values) html.append("<td>").append(escape(value)).append("</td>");
        html.append("</tr>");
    }

    private static void end(StringBuilder html) { html.append("</tbody></table></div>"); }

    private AmplificationReport() {}
}
