package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Local interactive view of corpus exposure and qualified construction outcomes. */
final class ConstructionReport017 {
    static void render(Path output,Path study) throws Exception {
        var data=Main.read(study.resolve("analysis.json"));
        var html=new StringBuilder("""
            <!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Genesis Constructive Intelligence</title>
            <style>
            :root{color:#162f32;background:#f1f7f5;font:1rem/1.5 system-ui,sans-serif}
            body{max-width:76rem;margin:auto;padding:2rem clamp(1rem,3vw,3rem)}header{border-bottom:1px solid #adc1bb;padding-bottom:1rem}
            h1{font-size:clamp(2rem,4vw,4rem);line-height:1.04;letter-spacing:-.04em;margin:.2rem 0}section{margin:2rem 0}
            a{color:#075b54;text-underline-offset:.2em}nav{display:flex;flex-wrap:wrap;gap:1rem} .cards{display:flex;flex-wrap:wrap;gap:.8rem}
            article{flex:1;background:#fff;border:1px solid #adbfba;border-radius:.65rem;padding:1rem;min-width:12rem}
            strong{font-variant-numeric:tabular-nums} article strong{display:block;color:#17625b;font-size:1.9rem}
            .scroll{overflow:auto}table{border-collapse:collapse;width:100%;background:#fff;font-variant-numeric:tabular-nums}
            td,th{padding:.55rem .65rem;border-bottom:1px solid #b9cbc6;text-align:left;white-space:nowrap}th{background:#dcece5}
            select{font:inherit;margin:0 .4rem;padding:.3rem;color:#162f32;background:#fff;border:1px solid #557270;border-radius:.3rem}
            progress{width:min(100%,25rem);accent-color:#17625b}p.note{color:#345453}
            </style>
            <header><p>Genesis Observatory · v0.17</p><h1>Constructive mathematics</h1>
            <nav aria-label="Sections"><a href="#training">Million-root training</a><a href="#construction">Construction benchmark</a>
            <a href="#discovery">Research Laboratory</a><a href="analysis.json">Recorded evidence</a></nav></header>
            """);
        var corpus=data.path("corpus");
        var training=data.path("training");
        html.append("<section id=training><h2>Million-root training</h2><div class=cards><article>Eligible proof roots<strong>")
            .append(corpus.path("eligibleRoots").asLong()).append("</strong></article><article>Canonical statements without world tags<strong>")
            .append(corpus.path("canonicalWorldUntagged").asLong()).append("</strong></article><article>Scoped program skeletons<strong>")
            .append(corpus.path("scopedProgramSkeletons").asLong()).append("</strong></article></div>");
        for (var entry : training.path("arms").properties()) {
            var progress=entry.getValue().path("progress");
            int count=progress.isEmpty()?0:progress.get(progress.size()-1).path("draws").asInt();
            html.append("<p><label for=progress-").append(esc(entry.getKey())).append(">").append(esc(entry.getKey())).append(" · ")
                .append(count).append(" root draws</label><br><progress id=progress-").append(esc(entry.getKey())).append(" value=")
                .append(count).append(" max=").append(Math.max(1,corpus.path("eligibleRoots").asInt())).append("></progress></p>");
        }
        html.append("<p class=note>The supplemental frontier uses a frozen call budget of ")
            .append(training.path("frontierAllowance").path("cap").asInt()).append(" when calibrated.</p>");
        begin(html,"Endpoint","Updates","Familiar","Original hard panel","Calibrated frontier");
        for (var row : training.path("endpoints"))
            row(html,row.path("arm").asText(),row.path("step").asText(),ratio(row.path("familiar")),ratio(row.path("hard")),ratio(row.path("frontier")));
        end(html);
        var construction=data.path("construction");
        html.append("</section><section id=construction><h2>Construction benchmark</h2><p>Closure requires an independently checked Lean proof.</p>")
            .append("<label for=cohort>Problem stream</label><select id=cohort><option value=evaluate>Proof-backed</option><option value=unplanted>Unplanted</option></select>");
        begin(html,"Treatment","Verified proofs","Search inspections","Model calls","Candidate attempts");
        for (String part : new String[]{"evaluate","unplanted"}) for (var entry : construction.path("cohorts").path(part).path("arms").properties()) {
            var result=entry.getValue();
            html.append("<tr data-cohort=").append(part);
            if (!part.equals("evaluate")) html.append(" hidden");
            html.append(">");
            cells(html,entry.getKey(),ratio(result),result.path("inspections").asText(),result.path("modelCalls").asText(),
                result.path("attempts").asText());
            html.append("</tr>");
        }
        end(html);
        var lab=data.path("laboratory");
        html.append("</section><section id=discovery><h2>Research Laboratory</h2><p><a href=\"http://127.0.0.1:8097/\">Open the local laboratory</a> to submit a typed goal and follow its proof obligations.</p><p>")
            .append(lab.path("acquiredFacts").asInt()).append(" independently admitted facts during development acquisition.</p>");
        begin(html,"Discovery strategy","Verified goals","Verified unplanted","Proofs using memory","Search inspections");
        for (var entry : lab.path("arms").properties()) {
            var x=entry.getValue();
            row(html,entry.getKey(),x.path("proved").asInt()+"/"+x.path("targets").asInt(),x.path("unplantedProved").asText(),
                x.path("novelMemoryProofs").asText(),x.path("inspections").asText());
        }
        end(html);
        html.append("""
            <p>Historical evaluation reserves remain sealed.</p></section>
            <script>const select=document.getElementById('cohort');select.addEventListener('change',()=>document.querySelectorAll('tr[data-cohort]').forEach(row=>row.hidden=row.dataset.cohort!==select.value));</script>
            </html>
            """);
        Files.writeString(output,html,StandardOpenOption.CREATE_NEW);
    }

    private static String ratio(JsonNode r) { return r.isMissingNode() ? "—" : r.path("verified").asInt()+"/"+r.path("targets").asInt(); }
    private static String esc(String s) { return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;"); }
    private static void begin(StringBuilder html,String... columns) {
        html.append("<div class=scroll><table><thead><tr>");
        for (var column : columns) html.append("<th scope=col>").append(esc(column)).append("</th>");
        html.append("</tr></thead><tbody>");
    }
    private static void cells(StringBuilder html,String... values) {
        for (var value : values) html.append("<td>").append(esc(value)).append("</td>");
    }
    private static void row(StringBuilder html,String... values) {
        html.append("<tr>"); cells(html,values); html.append("</tr>");
    }
    private static void end(StringBuilder html) { html.append("</tbody></table></div>"); }
    private ConstructionReport017() {}
}
