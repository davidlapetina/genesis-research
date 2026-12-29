package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/** Local v0.13 development curves and independently checked discovery evidence. */
final class ScalingReport {
    static void render(Path output, Path study) throws IOException {
        var root = study.toRealPath();
        output = output.toAbsolutePath().normalize();
        var run = Main.JSON.readTree(root.resolve("analysis.json").toFile());
        var html = new StringBuilder("""
            <!doctype html><html lang="en"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Genesis Observatory · v0.13</title>
            <style>
            :root {color-scheme:light dark} body {max-width:76rem;margin:auto;padding:2rem;font:16px/1.5 system-ui}
            header {margin-bottom:1.75rem} h1 {font-size:clamp(2rem,4vw,3rem);margin:.1em 0}
            nav {display:flex;flex-wrap:wrap;gap:1.25rem} a {color:inherit;text-underline-offset:.2em}
            section {padding-block:1.2rem;border-top:1px solid #8886}
            table {border-collapse:collapse;width:100%;font-variant-numeric:tabular-nums}
            th,td {text-align:left;padding:.45rem .6rem;border-bottom:1px solid #8885}
            th {white-space:nowrap} .scroll {overflow:auto} summary {cursor:pointer}
            figure {margin:1rem 0} canvas {display:block;width:100%;border:1px solid #8886}
            figcaption {display:flex;flex-wrap:wrap;gap:.45rem 1rem;margin-top:.5rem;font-size:.9rem}
            figcaption span::before {content:"";display:inline-block;width:.8rem;height:.3rem;margin-right:.45rem;
                                     background:hsl(var(--hue) 65% 49%)}
            </style>
            <body><header><p>Genesis Observatory · v0.13</p><h1>Mathematical scaling and policy learning</h1>
            <p>Developmental experiments. The confirmatory reserve remains sealed.</p></header>
            <nav aria-label="Sections"><a href="#data">Dataset</a><a href="#training">Training curves</a>
            <a href="#reward">Reward curves</a><a href="#benchmark">Proof benchmark</a>
            <a href="#discovery">Discovery history</a></nav>
            """);
        dataset(html, run);
        training(html, run);
        rewards(html, run);
        benchmark(html, run);
        proofs(html, run, root, output);
        html.append("""
            <script>
            for (const canvas of document.querySelectorAll('canvas[data-curves]')) {
              const draw = () => {
                const curves = JSON.parse(canvas.dataset.curves);
                const ctx = canvas.getContext('2d');
                const width = canvas.clientWidth, height = 220, scale = window.devicePixelRatio || 1;
                canvas.width = width * scale; canvas.height = height * scale;
                canvas.style.height = height + 'px'; ctx.scale(scale, scale);
                const points = Object.values(curves).flat();
                if (!points.length) return;
                const end = Math.max(1, ...points.map(([x]) => x)), peak = Math.max(...points.map(([,y]) => y), .1);
                const left = 44, top = 14, chartHeight = height - 46, chartWidth = width - left - 12;
                const x = n => left + n * chartWidth / end, y = n => top + chartHeight * (1 - n / peak);
                const tone = getComputedStyle(document.body).color;
                ctx.font = '12px system-ui'; ctx.fillStyle = tone;
                for (let i = 0; i <= 4; i++) {
                  const amount = i * peak / 4;
                  ctx.globalAlpha = .25; ctx.strokeStyle = tone; ctx.beginPath();
                  ctx.moveTo(left, y(amount)); ctx.lineTo(width - 12, y(amount)); ctx.stroke();
                  ctx.globalAlpha = 1; ctx.fillText(amount.toFixed(2), 5, y(amount) + 4);
                }
                ctx.fillText('0', left, height - 10); ctx.fillText(String(end), width - 49, height - 10);
                Object.values(curves).forEach((series, index) => {
                  const color = 'hsl(' + ((28 + index * 137.5) % 360) + ' 65% 49%)';
                  ctx.strokeStyle = color; ctx.fillStyle = color; ctx.lineWidth = 2; ctx.beginPath();
                  series.forEach(([t, v], i) => i ? ctx.lineTo(x(t), y(v)) : ctx.moveTo(x(t), y(v))); ctx.stroke();
                  for (const [t, v] of series) { ctx.beginPath(); ctx.arc(x(t), y(v), 3, 0, Math.PI * 2); ctx.fill(); }
                });
              };
              new ResizeObserver(draw).observe(canvas.parentElement);
              draw();
            }
            </script></body></html>
            """);
        Files.writeString(output, html.toString(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }

    private static void dataset(StringBuilder html, JsonNode run) {
        html.append("<section id=data><h2>Verified dataset growth</h2>");
        begin(html, "Role", "Roots", "Canonical statements across worlds", "Lineages", "Proof tokens", "Native worker seconds");
        run.path("roles").fields().forEachRemaining(item -> {
            var data = item.getValue();
            row(html, item.getKey(), value(data, "roots"), value(run.path("canonicalStatements"), item.getKey()),
                value(data, "lineages"), value(data, "programTokens"), seconds(data, "nativeNanos"));
        });
        end(html);
        html.append("<details><summary>Collection history by lineage</summary>");
        begin(html, "Lineage", "Environment", "Shard roots", "Cumulative role roots", "Native seconds");
        for (var point : run.path("growth"))
            row(html, value(point, "lineage"), value(point, "environment"), value(point, "roots"),
                value(point, "roleCumulative"), seconds(point, "nativeNanos"));
        end(html);
        html.append("</details></section>");
    }

    private static void training(StringBuilder html, JsonNode run) {
        html.append("<section id=training><h2>Training curves</h2>");
        curves(html, "Validation proof loss by optimizer update", run.path("fit"), true);
        begin(html, "Arm", "Parameters", "Updates", "Unique roots", "Proof tokens", "Validation proof loss", "Fit seconds");
        run.path("fit").fields().forEachRemaining(item -> {
            for (var point : item.getValue().path("points")) {
                var val = point.path("validation");
                row(html, item.getKey(), value(point, "parameters"), value(point, "step"), value(point, "uniqueConsumed"),
                    value(point, "proofTokens"), val.isObject() ? number(val.path("proofLoss").asDouble()) : "—",
                    seconds(point, "fitNanos"));
            }
        });
        end(html);
        html.append("</section>");
    }

    private static void rewards(StringBuilder html, JsonNode run) {
        html.append("<section id=reward><h2>Reward curves</h2>");
        var gate = run.path("gate");
        if (gate.isObject()) {
            html.append("<p>Level 1 qualification ").append(gate.path("qualified").asBoolean() ? "passed" : "closed")
                .append(" with ").append(gate.path("proofs").asInt()).append(" verified proofs across ")
                .append(gate.path("lineages").asInt()).append(" lineages.</p>");
        }
        curves(html, "Mean terminal reward by curriculum round", run.path("policy"), false);
        begin(html, "Arm", "Round", "Attempts", "Verified proofs", "Mean reward", "Optimizer updates", "Proposal seconds", "Lean seconds");
        run.path("policy").fields().forEachRemaining(item -> {
            for (var point : item.getValue())
                row(html, item.getKey(), value(point, "round"), value(point, "attempted"), value(point, "verified"),
                    point.path("attempted").asInt() == 0 ? "—" : number(point.path("meanReward").asDouble()),
                    value(point, "optimizerUpdates"), seconds(point.path("work"), "proposalNanos"),
                    seconds(point.path("work"), "verificationNanos"));
        });
        end(html);
        html.append("</section>");
    }

    private static void benchmark(StringBuilder html, JsonNode run) {
        html.append("<section id=benchmark><h2>Proof completion and cost</h2>");
        begin(html, "Arm", "Verified / targets", "Neural calls", "Checked prefixes", "Symbolic work", "Proposal seconds", "Lean seconds");
        run.path("benchmark").fields().forEachRemaining(item -> {
            var data = item.getValue();
            row(html, item.getKey(), value(data, "verified") + " / " + value(data, "goals"), value(data, "calls"),
                value(data, "inspections"), value(data, "symbolicWork"), seconds(data, "proposalNanos"),
                seconds(data, "verificationNanos"));
        });
        end(html);
        html.append("</section>");
    }

    private static void proofs(StringBuilder html, JsonNode run, Path root, Path output) throws IOException {
        html.append("<section id=discovery><h2>Discovery history and proof dependencies</h2>");
        var unplanted = run.path("benchmark").path("benchmark-unplanted");
        if (unplanted.isObject()) html.append("<p>Unplanted conjectures verified ").append(unplanted.path("verified").asInt())
            .append(" of ").append(unplanted.path("goals").asInt()).append(".</p>");
        html.append("<details><summary>Unplanted conjecture outcomes</summary>");
        begin(html, "Lineage", "Proposition", "Outcome");
        for (var target : run.path("unplanted"))
            row(html, value(target, "lineage"), TheoryReport.notation(target.path("statement"), 0), value(target, "status"));
        end(html);
        html.append("</details>");
        var fields = run.path("benchmark").fields();
        begin(html, "Arm", "Origin", "Proposition", "Verified dependencies", "Certificate");
        while (fields.hasNext()) {
            var item = fields.next();
            for (var proof : item.getValue().path("proofs")) {
                var source = root.resolve(value(proof, "source")).toRealPath();
                if (!source.startsWith(root) || !Main.sha(source).equals(value(proof, "digest")))
                    throw new IOException("Verified proof source changed");
                html.append("<tr>");
                cell(html, item.getKey());
                cell(html, proof.path("unplanted").asBoolean() ? "Unplanted" : value(proof, "lineage"));
                cell(html, TheoryReport.notation(proof.path("statement"), 0));
                cell(html, proof.path("dependencies").toString());
                html.append("<td><a href=\"").append(escape(output.getParent().relativize(source).toString()))
                    .append("\">Audited Lean source</a></td></tr>");
            }
        }
        end(html);
        html.append("</section>");
    }

    private static String value(JsonNode row, String name) { return row.path(name).asText("—"); }
    private static String seconds(JsonNode row, String name) { return number(row.path(name).asLong() / 1e9); }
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

    private static void curves(StringBuilder html, String label, JsonNode arms, boolean fit) {
        var series = Main.JSON.createObjectNode();
        arms.fields().forEachRemaining(item -> {
            var points = Main.JSON.createArrayNode();
            for (var point : fit ? item.getValue().path("points") : item.getValue()) {
                if (fit && point.path("validation").isObject())
                    points.addArray().add(point.path("step").asInt()).add(point.path("validation").path("proofLoss").asDouble());
                if (!fit && point.path("attempted").asInt() > 0)
                    points.addArray().add(point.path("round").asInt() + 1).add(point.path("meanReward").asDouble());
            }
            if (!points.isEmpty()) series.set(item.getKey(), points);
        });
        if (series.isEmpty()) return;
        html.append("<figure><canvas role=\"img\" aria-label=\"").append(escape(label)).append("\" data-curves=\"")
            .append(escape(series.toString())).append("\"></canvas><figcaption>");
        var labels = series.fieldNames();
        int index = 0;
        while (labels.hasNext())
            html.append("<span style=\"--hue:").append((28 + index++ * 137.5) % 360).append("\">")
                .append(escape(labels.next())).append("</span>");
        html.append("</figcaption></figure>");
    }

    private ScalingReport() {}
}
