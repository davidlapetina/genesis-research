package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class Main {
    static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    static final String HASH = "[a-f0-9]{64}";

    public static void main(String[] args) throws Exception {
        if (args.length == 3 && args[0].equals("constructive-study")) {
            ConstructionReport017.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("amplification")) {
            AmplificationReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("multiverse")) {
            MultiverseReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("mathematical-scaling")) {
            ScalingReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("pretraining-scale")) {
            ScaleReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("grounded-learning")) {
            GroundedReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("search-distillation")) {
            SearchDistillationReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("expert-iteration")) {
            ExpertIterationReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("proof-search")) {
            ProofFirstReport.renderSearch(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("proof-first")) {
            ProofFirstReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("witness")) {
            WitnessReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("theory")) {
            TheoryReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("curriculum")) {
            CurriculumReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length == 3 && args[0].equals("invention")) {
            InventionReport.render(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        require(args.length >= 4, "Use report OUTPUT.html INTERNAL_CYCLE.json EXPORT... or compare OUTPUT_DIR LEAN EXPORT [CATALOG...]");
        Path output = Path.of(args[1]).toAbsolutePath().normalize();
        if (args[0].equals("catalog-audit")) {
            require(args.length >= 6, "Use catalog-audit OUTPUT_DIR LEAN CATALOG CHECKOUT OLEAN_DIR...");
            protect(output, Path.of(args[4]).toRealPath());
            External.auditCatalog(output, Path.of(args[2]).toRealPath(), Path.of(args[3]), Path.of(args[4]).toRealPath(),
                Arrays.stream(args, 5, args.length).map(Path::of).toList());
            return;
        }
        if (args[0].equals("compare")) {
            var snapshot = snapshot(Path.of(args[3]));
            protect(output, snapshot.root());
            External.compare(snapshot, output, Path.of(args[2]).toAbsolutePath(), Arrays.stream(args, 4, args.length).map(Path::of).toList());
            return;
        }
        require(args[0].equals("report") || args[0].equals("annotated"), "Unknown Observatory command");
        boolean annotated = args[0].equals("annotated");
        require(!annotated || args.length >= 5, "Annotated report requires a comparison");
        var metadata = args[2].equals("-") ? JSON.createObjectNode() : read(Path.of(args[2]));
        JsonNode comparisons = annotated ? read(Path.of(args[3])) : JSON.createObjectNode();
        var snapshots = new ArrayList<Object>();
        for (int i = annotated ? 4 : 3; i < args.length; i++) {
            var snapshot = snapshot(Path.of(args[i]));
            protect(output, snapshot.root());
            snapshots.add(view(snapshot, annotated ? External.validateAnnotations(snapshot, comparisons) : comparisons));
        }
        String payload = JSON.writeValueAsString(Map.of("schema", 1, "cycle", metadata, "universes", snapshots))
            .replace("<", "\\u003c").replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        String html = resource("dashboard.html").replace("/*PAYLOAD*/", payload);
        Files.writeString(output, html, StandardOpenOption.CREATE_NEW);
    }

    private static void protect(Path output, Path root) throws IOException {
        Path parent = output.getParent().toRealPath();
        require(!parent.resolve(output.getFileName()).startsWith(root), "Output cannot be inside the read-only export");
        for (Path ancestor = parent; ancestor != null; ancestor = ancestor.getParent()) {
            require(!(Files.isRegularFile(ancestor.resolve("universe.json")) && Files.exists(ancestor.resolve(".lock"))),
                "Output cannot be inside a live discovery universe");
        }
    }

    record Snapshot(Path root, JsonNode universe, JsonNode checkpoint, JsonNode graph,
                    Map<Long, JsonNode> events, JsonNode metrics, JsonNode compression, JsonNode chronology, String corpusHash) {}

    static Snapshot snapshot(Path path) throws IOException {
        Path root = path.toRealPath();
        var universe = read(root.resolve("universe.json"));
        var checkpoint = read(root.resolve("checkpoint.json"));
        var graph = read(root.resolve("graph.json"));
        require(universe.required("id").equals(graph.required("universe"))
            && checkpoint.required("snapshot").equals(graph.required("snapshot")), "Export identity mismatch");
        var events = new TreeMap<Long, JsonNode>();
        try (var rows = Files.newBufferedReader(root.resolve("experience.jsonl"))) {
            for (String line; (line = rows.readLine()) != null;) {
                var event = JSON.readTree(line);
                require(event.required("universe").equals(universe.required("id")), "Cross-universe event");
                long sequence = event.required("sequence").asLong();
                require(sequence == events.size() + 1, "Gap in export timeline");
                events.put(sequence, event);
            }
        }
        require(events.size() == checkpoint.required("lastEvent").asLong(), "Incomplete event export");
        require(sha(root.resolve("Foundation.lean")).equals(universe.required("setup").required("foundation").asText()),
            "Foundation checksum mismatch");
        return new Snapshot(root, universe, checkpoint, graph, events, read(root.resolve("metrics.json")),
            read(root.resolve("corpus-cost.json")), Files.isRegularFile(root.resolve("chronology.json"))
                ? read(root.resolve("chronology.json")) : JSON.createObjectNode(), sha(root.resolve("Corpus.lean")));
    }

    private static Object view(Snapshot snapshot, JsonNode comparisons) throws IOException {
        var entries = new ArrayList<Object>();
        var graph = snapshot.graph();
        boolean bound = comparisons.path("snapshot").equals(snapshot.checkpoint().required("snapshot"))
            && comparisons.path("corpusSha256").asText().equals(snapshot.corpusHash());
        var direct = new HashMap<String, List<String>>();
        var transitive = new HashMap<String, List<String>>();
        var reused = new HashMap<String, List<String>>();
        var edges = new ArrayList<JsonNode>();
        for (var edge : graph.required("edges")) {
            String from = edge.required("from").asText(), to = edge.required("to").asText();
            switch (edge.required("relation").asText()) {
                case "DEPENDS_ON" -> {
                    direct.computeIfAbsent(from, ignored -> new ArrayList<>()).add(to);
                    edges.add(edge);
                }
                case "AUDITED_TRANSITIVE" -> transitive.computeIfAbsent(from, ignored -> new ArrayList<>()).add(to);
                case "REUSES" -> reused.computeIfAbsent(to, ignored -> new ArrayList<>()).add(from);
                case "GENERALIZES", "ABSTRACTS", "REFACTORS", "CERTIFIED_INSTANCE" -> edges.add(edge);
                default -> { }
            }
        }
        var timeline = new TreeMap<Integer, Integer>();
        var dates = new TreeMap<Integer, String>();
        for (var node : graph.required("nodes")) {
            String key = node.required("id").asText(), kind = node.required("kind").asText();
            String label = node.required("label").asText();
            int epoch = node.required("epoch").asInt();
            if (key.startsWith("foundation:")) {
                entries.add(Map.of("id", key, "name", label, "kind", kind, "verification", node.required("status").asText(),
                    "notation", label, "domain", "Foundations", "epoch", 0, "reuse", reused.getOrDefault(key, List.of())));
                continue;
            }
            if (!key.startsWith("knowledge:")) continue;
            var event = snapshot.events().get(node.required("event").asLong());
            require(event != null && event.path("decision").path("outcomes").path("verified").asBoolean(), "Graph references an unverified event");
            var decision = event.required("decision");
            var action = decision.required("action");
            require(label.equals("Genesis." + action.required("id").asText()), "Declaration name mismatch");
            var artifacts = decision.required("artifacts");
            String declaration = object(snapshot, artifacts, "declaration");
            String certificate = object(snapshot, artifacts, "input");
            String diagnostics = object(snapshot, artifacts, "diagnostics");
            require(artifacts.required("declaration").equals(node.required("artifact")), "Graph declaration hash mismatch");
            var verification = decision.required("verification").required("decision");
            require(verification.required("status").asText().equals("VERIFIED") && verification.required("axioms").isEmpty()
                && verification.required("forbidden").isEmpty(), "Exported admission has an incomplete audit");
            var entry = new LinkedHashMap<String,Object>();
            entry.put("id", key); entry.put("name", label); entry.put("kind", kind); entry.put("verification", "VERIFIED");
            entry.put("epoch", epoch); entry.put("event", node.required("event"));
            entry.put("discoveredAt", snapshot.chronology().path(node.required("event").asText()).asText(""));
            entry.put("session", event.required("session")); entry.put("lean", declaration);
            entry.put("proof", action.path("method").asText("Lean declaration check"));
            entry.put("notation", Notation.notation(action, declaration));
            entry.put("interpretation", Notation.explain(action));
            entry.put("domain", Notation.domain(action)); entry.put("category", decision.path("category").asText(""));
            entry.put("symbols", Notation.symbols(action));
            entry.put("direct", direct.getOrDefault(key, List.of()));
            entry.put("transitive", transitive.getOrDefault(key, List.of()));
            entry.put("audit", verification);
            entry.put("reuse", reused.getOrDefault(key, List.of()));
            String form = action.path("concept").path("shape").path("form").asText();
            if (form.startsWith("typed") || action.path("method").asText().startsWith("certified-corpus")) {
                entry.put("retrieval", decision.path("retrieval").path("strategies"));
                entry.put("expressionNodes", decision.path("outcomes").path("expressionNodes"));
            }
            entry.put("depth", graph.path("dependencyDepth").path(key).asInt());
            entry.put("artifacts", artifacts);
            entry.put("certificate", certificate); entry.put("diagnostics", diagnostics);
            var match = bound ? comparisons.path("matches").path(label) : JSON.missingNode();
            entry.put("match", match.isMissingNode() ? Map.of("status", "Not assessed") : match);
            entries.add(entry);
            timeline.merge(epoch, 1, Integer::sum);
            if (!entry.get("discoveredAt").equals("")) dates.putIfAbsent(epoch, entry.get("discoveredAt").toString());
        }
        var view = new LinkedHashMap<String,Object>();
        view.put("id", snapshot.universe().required("id")); view.put("snapshot", snapshot.checkpoint().required("snapshot"));
        view.put("entries", entries); view.put("edges", edges); view.put("metrics", snapshot.metrics());
        view.put("compression", snapshot.compression()); view.put("timeline", timeline); view.put("dates", dates);
        view.put("toolchain", snapshot.universe().required("setup")); view.put("family", snapshot.universe().path("family"));
        view.put("influential", graph.path("influential")); view.put("corpusSha256", snapshot.corpusHash());
        var redundant = snapshot.events().values().stream().filter(event ->
            event.path("decision").path("action").path("status").asText().equals("REDUNDANCY_FILTERED"))
            .map(event -> Map.of("event", event.path("sequence"), "method", event.path("decision").path("action").path("method")))
            .toList();
        view.put("redundant", redundant);
        if (bound) view.put("external", comparisons);
        return view;
    }

    static String object(Snapshot s, JsonNode ids, String key) throws IOException {
        String hash = ids.required(key).asText();
        require(hash.matches(HASH), "Malformed artifact ID");
        Path path = s.root().resolve("objects").resolve(hash).toRealPath();
        require(path.startsWith(s.root().resolve("objects")), "Artifact escaped the exported object directory");
        require(sha(path).equals(hash), "Artifact checksum mismatch");
        return Files.readString(path);
    }

    static JsonNode read(Path file) throws IOException { return JSON.readTree(file.toFile()); }

    static String sha(Path file) throws IOException {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            try (var in = Files.newInputStream(file)) {
                byte[] bytes = new byte[16384];
                for (int count; (count = in.read(bytes)) != -1;) digest.update(bytes, 0, count);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String resource(String name) throws IOException {
        try (var stream = Main.class.getResourceAsStream("/" + name)) {
            if (stream == null) throw new IOException("Missing " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static void require(boolean valid, String why) throws IOException { if (!valid) throw new IOException(why); }
}
