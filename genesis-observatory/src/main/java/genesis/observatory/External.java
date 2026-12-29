package genesis.observatory;

import genesis.integrity.LeanTrust;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class External {
    private static final String LEAN = "https://github.com/leanprover/lean4";
    private static final String REVISION = "6caaee842e94";
    static final Map<String,String> REPOSITORIES = Map.of(
        "Mathlib", "https://github.com/leanprover-community/mathlib4",
        "Formal Papers", "https://github.com/google-deepmind/formal-papers",
        "Formal Conjectures", "https://github.com/google-deepmind/formal-conjectures");

    static void compare(Main.Snapshot s, Path output, Path lean, List<Path> input) throws Exception {
        lean = LeanTrust.approve(lean);
        checkedCorpus(s);
        var versionCommand = LeanTrust.clean(new ProcessBuilder(lean.toString(), "--version")).redirectErrorStream(true).start();
        String versionText = new String(versionCommand.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
        Main.require(versionCommand.waitFor() == 0 && versionText.contains(REVISION)
            && s.universe().path("setup").path("lean").asText().contains(REVISION),
            "The built-in correspondence uses the pinned Lean core revision");
        var catalogs = new ArrayList<Object>();
        var declarations = new ArrayList<JsonNode>();
        for (Path path : input) {
            var c = catalog(path);
            String name = c.required("resource").asText(), repository = c.required("repository").asText();
            String version = c.required("revision").asText();
            for (var entry : c.required("declarations")) {
                var record = entry.deepCopy();
                ((com.fasterxml.jackson.databind.node.ObjectNode) record).put("repository", repository).put("revision", version);
                declarations.add(record);
            }
            catalogs.add(Map.of("resource", name, "repository", repository, "revision", version, "sha256", Main.sha(path)));
        }
        Files.createDirectory(output);
        var definitions = new LinkedHashMap<Integer,String>();
        var actionByName = new LinkedHashMap<String,JsonNode>();
        for (var row : s.events().values()) {
            var decision = row.path("decision");
            if (!decision.path("outcomes").path("verified").asBoolean()) continue;
            var act = decision.required("action");
            actionByName.put("Genesis." + act.required("id").asText(), act);
            var d = act.path("definition");
            if (d.at("/base/node").asText().equals("variable") && d.at("/base/variable").asText().equals("A")
                && d.at("/step/node").asText().equals("successor") && d.at("/step/child/variable").asText().equals("R"))
                definitions.put(d.required("id").asInt(), act.required("id").asText());
        }
        var comparison = new LinkedHashMap<String,Object>();
        var rediscovery = new ArrayList<Object>();
        for (var item : actionByName.entrySet()) {
            var action = item.getValue();
            var eq = Notation.equation(action);
            if (!eq.has("left")) continue;
            String candidate = item.getKey();
            var matched = new ArrayList<Object>();
            for (var known : declarations) {
                if (normalized(eq).equals(normalized(known.path("expression"))) && known.path("symbolUniverse").asText()
                    .equals(s.universe().required("id").asText())
                    && known.path("symbolSnapshot").equals(s.checkpoint().required("snapshot")))
                    matched.add(Map.of("status", "Exact match", "method", "Normalized syntax with verified exported symbol identity",
                        "external", known, "axiomStatus", "catalog claim; independent audit pending"));
                else if (matches(eq, known.path("expression"))) matched.add(Map.of("status", "Candidate match",
                    "method", "Variable and symbol renaming with repeated occurrences preserved",
                    "external", known, "axiomStatus", "catalog claim; independent audit pending"));
                else if (shape(eq).equals(shape(known.path("expression")))) matched.add(Map.of("status", "Candidate match",
                    "method", "Structural tree outline", "external", known, "axiomStatus", "catalog claim; independent audit pending"));
            }
            String operator = definitions.get(eq.at("/left/id").asInt(-1));
            boolean commuted = operator != null && Notation.commuted(eq.path("left"), eq.path("right"));
            boolean mapped = commuted && eq.at("/left/left/node").asText().equals("variable")
                && eq.at("/left/right/node").asText().equals("variable");
            if (commuted && candidate.matches("Genesis\\.(t|c)[0-9]+")) {
                Path run = output.resolve(candidate.substring("Genesis.".length()));
                var witness = check(s, lean, run, operator, candidate.substring("Genesis.".length()), mapped ? null : eq);
                var provenance = new LinkedHashMap<String,Object>();
                provenance.put("repository", LEAN); provenance.put("revision", REVISION);
                provenance.put("identifier", "Nat.add_comm");
                provenance.put("source", LEAN + "/blob/" + REVISION + "/src/Init/Data/Nat/Basic.lean");
                provenance.put("typeMapping", "Constructor-preserving bijection Genesis.U ↔ Nat");
                provenance.put("operationMapping", "Genesis." + operator + " ↔ Nat.add");
                provenance.put("status", witness.get("verified").equals(true)
                    ? (mapped ? "Formally verified equivalent" : "Verified one-way implication") : "Candidate match");
                provenance.put("witness", witness);
                comparison.put(candidate, provenance);
                if (mapped && witness.get("verified").equals(true)) {
                    comparison.put("Genesis." + operator, Map.of("status", "Verified operation mapping", "identifier", "Nat.add",
                        "repository", LEAN, "revision", REVISION, "operationMapping", "Preserves addition under the certified constructor bijection",
                        "witness", witness));
                    rediscovery.add(Map.of("symbol", candidate, "concept", "Addition commutativity", "external", "Nat.add_comm"));
                }
            } else if (matched.isEmpty()) comparison.put(candidate, Map.of("status", "No match found",
                "scope", "Constructor-preserving natural addition commutativity and supplied structural catalogs"));
            else comparison.put(candidate, Map.of("status", matched.stream().anyMatch(x -> x instanceof Map<?,?> m
                && "Exact match".equals(m.get("status"))) ? "Exact match" : "Candidate match", "candidates", matched));
        }
        Main.JSON.writerWithDefaultPrettyPrinter().writeValue(output.resolve("comparison.json").toFile(), Map.of(
            "version", 1, "snapshot", s.checkpoint().required("snapshot"), "corpusSha256", s.corpusHash(),
            "verifierVersion", versionText,
            "allowedExternalAxioms", List.of(), "catalogs", catalogs, "matches", comparison, "rediscoveries", rediscovery));
    }

    static JsonNode validateAnnotations(Main.Snapshot snapshot, JsonNode supplied) throws Exception {
        if (!supplied.path("snapshot").equals(snapshot.checkpoint().required("snapshot"))
            || !supplied.path("corpusSha256").asText().equals(snapshot.corpusHash())) {
            return Main.JSON.createObjectNode();
        }
        var matches = Main.JSON.createObjectNode();
        var original = supplied.path("matches");
        boolean hasWitness = original.properties().stream().anyMatch(entry -> entry.getValue().path("witness").isObject());
        JsonNode checked = Main.JSON.createObjectNode();
        Path replay = null;
        try {
            if (hasWitness) {
                replay = Files.createTempDirectory("genesis-witness-replay-");
                compare(snapshot, replay.resolve("comparison"), LeanTrust.executable(), List.of());
                checked = Main.read(replay.resolve("comparison/comparison.json"));
            }
            for (var entry : original.properties()) {
                JsonNode claimed = entry.getValue(), fresh = checked.path("matches").path(entry.getKey());
                var witness = claimed.path("witness");
                var validated = fresh.path("witness");
                if (witness.path("verified").asBoolean() && validated.path("verified").asBoolean()
                    && witness.path("source").equals(validated.path("source"))
                    && witness.path("sourceSha256").equals(validated.path("sourceSha256"))
                    && witness.path("verifierSha256").equals(validated.path("verifierSha256"))
                    && witness.path("diagnosticsSha256").equals(validated.path("diagnosticsSha256"))
                    && witness.path("genesisWitness").equals(validated.path("genesisWitness"))
                    && witness.path("externalWitness").equals(validated.path("externalWitness"))
                    && witness.path("audits").equals(validated.path("audits"))
                    && claimed.path("identifier").equals(fresh.path("identifier"))
                    && claimed.path("repository").equals(fresh.path("repository"))
                    && claimed.path("revision").equals(fresh.path("revision"))) {
                    matches.set(entry.getKey(), fresh);
                } else {
                    String status = switch (claimed.path("status").asText()) {
                        case "Candidate match", "Exact match" -> "Structural similarity";
                        case "No match found" -> "No match found";
                        default -> "Unverified external annotation";
                    };
                    matches.putObject(entry.getKey()).put("status", status);
                }
            }
        } finally {
            if (replay != null) {
                try (var files = Files.walk(replay)) {
                    for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
                }
            }
        }
        return Main.JSON.valueToTree(Map.of("snapshot", snapshot.checkpoint().required("snapshot"),
            "corpusSha256", snapshot.corpusHash(), "matches", matches));
    }

    private static String checkedCorpus(Main.Snapshot snapshot) throws IOException {
        String foundation = Files.readString(snapshot.root().resolve("Foundation.lean"));
        Main.require(LeanTrust.FOUNDATION.equals(LeanTrust.sha(foundation)), "Unapproved Genesis foundation");
        var declarations = new ArrayList<String>();
        for (var event : snapshot.events().values()) {
            var decision = event.path("decision");
            if (!decision.path("outcomes").path("verified").asBoolean()) continue;
            String name = decision.required("action").required("id").asText();
            String declaration = Main.object(snapshot, decision.required("artifacts"), "declaration");
            Main.require(name.matches("[ftc][0-9]+")
                && declaration.matches("(?s)(?:noncomputable def|def|theorem|inductive) " + name + "\\b.*")
                && declaration.matches("[a-zA-Z0-9_ .():=→∀|\\n\\t=>,]*")
                && declaration.lines().skip(1).allMatch(line -> line.isBlank() || line.startsWith("  ")
                    || line.startsWith("example "))
                && !java.util.regex.Pattern.compile("\\b(by|unsafe|partial|sorry|admit|axiom|run_cmd|import|initialize"
                    + "|set_option|macro|elab|namespace|end|attribute|syntax|infix|notation|scoped)\\b").matcher(declaration).find(),
                "Unrecognized generated declaration in comparison corpus");
            declarations.add(declaration);
        }
        String expected = "import Init\n" + foundation + "\nnamespace Genesis\n\n"
            + String.join("\n", declarations) + "\nend Genesis\n";
        Main.require(LeanTrust.sha(expected).equals(snapshot.corpusHash()), "Comparison corpus differs from exact exported declarations");
        return expected;
    }

    private static JsonNode catalog(Path path) throws IOException {
        var catalog = Main.read(path);
        String name = catalog.required("resource").asText(), repository = catalog.required("repository").asText();
        String version = catalog.required("revision").asText();
        Main.require(catalog.required("version").asInt() == 1 && validRepository(name, repository)
            && version.matches("[0-9a-f]{40}"), "External catalog needs a supported pinned repository");
        for (var entry : catalog.required("declarations")) {
            Main.require(entry.required("identifier").asText().matches("[A-Za-z_][A-Za-z0-9_'.]*")
                && entry.required("source").asText().startsWith(repository + "/blob/" + version + "/")
                && entry.required("axioms").isArray() && entry.required("expression").isObject(),
                "Unpinned external declaration");
        }
        return catalog;
    }

    static void auditCatalog(Path output, Path lean, Path catalogPath, Path checkout, List<Path> libraries) throws Exception {
        var catalog = catalog(catalogPath);
        Files.createDirectory(output);
        Main.require(git(checkout, "rev-parse", "HEAD").equals(catalog.required("revision").asText()),
            "Checkout revision differs from the catalog");
        Main.require(git(checkout, "status", "--porcelain", "--untracked-files=no").isEmpty(), "Checkout has modified tracked files");
        String remote = git(checkout, "remote", "get-url", "origin");
        Main.require(remote.equals(catalog.required("repository").asText()) || remote.equals(catalog.required("repository").asText() + ".git"),
            "Checkout repository differs from the catalog");
        var modules = new StringBuilder("import Lean\n");
        for (JsonNode name : catalog.required("imports")) {
            Main.require(name.asText().matches("[A-Za-z_][A-Za-z0-9_.]*"), "Invalid module name");
            modules.append("import ").append(name.asText()).append('\n');
        }
        modules.append(Main.resource("dependencies.lean"));
        for (JsonNode declaration : catalog.required("declarations"))
            modules.append("\n#observatory_audit ").append(declaration.required("identifier").asText()).append('\n');
        Path file = output.resolve("CatalogAudit.lean");
        Files.writeString(file, modules);
        var paths = new ArrayList<String>();
        for (Path dir : libraries) {
            Path real = dir.toRealPath();
            Main.require(real.startsWith(checkout) && Files.isDirectory(real), "Compiled libraries must be in the pinned workspace");
            paths.add(real.toString());
        }
        var builder = new ProcessBuilder(lean.toString(), "--trust=0", "--json", "-j", "1", "CatalogAudit.lean")
            .directory(output.toFile()).redirectOutput(output.resolve("lean.jsonl").toFile())
            .redirectError(output.resolve("stderr.txt").toFile());
        builder.environment().keySet().removeIf(k -> k.startsWith("LEAN_") || k.startsWith("LD_") || k.startsWith("DYLD_"));
        builder.environment().put("LEAN_PATH", String.join(File.pathSeparator, paths));
        var process = builder.start();
        boolean complete;
        try {
            complete = process.waitFor(90, TimeUnit.SECONDS) && process.exitValue() == 0;
        } finally {
            if (process.isAlive()) process.destroyForcibly().waitFor();
        }
        var audits = new ArrayList<Object>();
        var ids = new java.util.HashSet<String>();
        for (var declaration : catalog.required("declarations")) ids.add(declaration.required("identifier").asText());
        for (String line : Files.readAllLines(output.resolve("lean.jsonl"))) {
            var item = Main.JSON.readTree(line);
            String text = item.path("data").asText();
            if (!text.startsWith("OBSERVATORY_AUDIT ")) continue;
            var audit = Main.JSON.readTree(text.substring("OBSERVATORY_AUDIT ".length()));
            if (!ids.remove(audit.required("declaration").asText())) complete = false;
            audits.add(Map.of("audit", audit, "assumptionFree",
                audit.required("axioms").isEmpty() && audit.required("unsafeOrPartial").isEmpty()));
        }
        Path lake = checkout.resolve("lake-manifest.json");
        Main.JSON.writerWithDefaultPrettyPrinter().writeValue(output.resolve("catalog-audit.json").toFile(), Map.of(
            "version", 1, "catalog", Main.sha(catalogPath), "revision", catalog.required("revision"), "checkout", remote,
            "lakeDependencies", Files.isRegularFile(lake) ? Main.sha(lake) : "", "verifier", Main.sha(lean),
            "source", Main.sha(file), "complete", complete && ids.isEmpty(), "declarations", audits));
    }

    private static String git(Path checkout, String... args) throws Exception {
        var command = new ArrayList<>(List.of("git", "-C", checkout.toString()));
        command.addAll(List.of(args));
        var p = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
        Main.require(p.waitFor() == 0, "Could not read pinned checkout metadata");
        return output;
    }

    private static boolean validRepository(String resource, String url) {
        String known = REPOSITORIES.get(resource);
        return known != null && (url.equals(known)
            || resource.equals("Formal Papers") && url.matches(known + "-[0-9]{4}(-[0-9]{4})?"));
    }

    static boolean matches(JsonNode a, JsonNode b) {
        return canonical(a, new LinkedHashMap<>(), new LinkedHashMap<>()).equals(
            canonical(b, new LinkedHashMap<>(), new LinkedHashMap<>()));
    }

    private static String normalized(JsonNode value) {
        return canonical(value, new LinkedHashMap<>(), null);
    }

    private static String shape(JsonNode n) {
        if (n.has("left") && !n.has("node")) return shape(n.get("left")) + "=" + shape(n.get("right"));
        return switch (n.path("node").asText()) {
            case "variable" -> "v";
            case "zero" -> "0";
            case "successor" -> "s(" + shape(n.path("child")) + ")";
            case "call" -> "f(" + shape(n.path("left")) + "," + shape(n.path("right")) + ")";
            default -> n.toString();
        };
    }

    private static String canonical(JsonNode n, Map<String,Integer> variables, Map<String,Integer> calls) {
        if (n.has("left") && !n.has("node"))
            return canonical(n.get("left"), variables, calls) + "=" + canonical(n.get("right"), variables, calls);
        return switch (n.path("node").asText()) {
            case "variable" -> "v" + variables.computeIfAbsent(n.path("variable").asText(), ignored -> variables.size());
            case "zero" -> "0";
            case "successor" -> "s(" + canonical(n.path("child"), variables, calls) + ")";
            case "call" -> "f" + (calls == null ? n.path("id").asText() : calls.computeIfAbsent(n.path("id").asText(), ignored -> calls.size()))
                + "(" + canonical(n.path("left"), variables, calls) + "," + canonical(n.path("right"), variables, calls) + ")";
            default -> n.toString();
        };
    }

    private static String term(JsonNode t, java.util.Set<String> variables) {
        return switch (t.required("node").asText()) {
            case "variable" -> {
                String name = switch (t.required("variable").asText()) {
                    case "X" -> "x";
                    case "Y" -> "y";
                    case "Z" -> "uZ";
                    default -> throw new IllegalArgumentException("Unrecognized closed proof variable");
                };
                variables.add(name);
                yield name;
            }
            case "zero" -> "U.z";
            case "successor" -> "(U.s " + term(t.required("child"), variables) + ")";
            case "call" -> "(Genesis.f" + t.required("id").asInt() + " " + term(t.required("left"), variables)
                + " " + term(t.required("right"), variables) + ")";
            default -> throw new IllegalArgumentException("Unrecognized term in Lean correspondence");
        };
    }

    private static String witnesses(String theorem, JsonNode instance) {
        if (instance == null) return """
            theorem fromGenesis : ∀ x y : Nat, y + x = x + y :=
              statementEquivalence.mp (by intro x y; first | exact Genesis.%s x y | exact (Genesis.%s x y).symm)

            theorem fromEstablished : ∀ x y : U, GenesisOp y x = GenesisOp x y :=
              statementEquivalence.mpr (fun x y => Nat.add_comm y x)
            """.formatted(theorem, theorem);
        var variables = new java.util.HashSet<String>();
        String left = term(instance.at("/left/left"), variables), right = term(instance.at("/left/right"), variables);
        var wanted = List.of("x", "y", "uZ").stream().filter(variables::contains).toList();
        String binder = wanted.isEmpty() ? "" : " (" + String.join(" ", wanted) + " : U)";
        String result = " : GenesisOp " + left + " " + right + " = GenesisOp " + right + " " + left;
        return "theorem fromGenesis" + binder + result + " := Genesis." + theorem + " " + String.join(" ", wanted) + "\n"
            + "theorem fromEstablished" + binder + result + " :=\n"
            + "  statementEquivalence.mpr (fun x y => Nat.add_comm y x) " + right + " " + left + "\n";
    }

    private static Map<String,Object> check(Main.Snapshot s, Path lean, Path run, String operator, String theorem, JsonNode instance) throws Exception {
        Files.createDirectory(run);
        Path file = run.resolve("Bridge.lean"), diagnostics = run.resolve("lean.jsonl"), errors = run.resolve("stderr.txt");
        String corpus = checkedCorpus(s);
        Main.require(corpus.startsWith("import Init\n"), "Unrecognized read-only corpus import");
        String source = "import Lean\n" + Main.resource("dependencies.lean") + "\n" + corpus.substring("import Init\n".length())
            + "\n" + Main.resource("addition.lean").replace("@OP@", operator)
                .replace("@WITNESSES@", witnesses(theorem, instance).replace("GenesisOp", "Genesis." + operator));
        Files.writeString(file, source);
        var builder = new ProcessBuilder(lean.toString(), "--trust=0", "--json", "-j", "1", "Bridge.lean")
            .directory(run.toFile()).redirectOutput(diagnostics.toFile()).redirectError(errors.toFile());
        builder.environment().keySet().removeIf(k -> k.startsWith("LEAN_") || k.startsWith("LD_") || k.startsWith("DYLD_"));
        var process = builder.start();
        boolean exited;
        try {
            exited = process.waitFor(45, TimeUnit.SECONDS);
        } finally {
            if (process.isAlive()) process.destroyForcibly().waitFor();
        }
        var audits = new ArrayList<JsonNode>();
        boolean clean = exited && process.exitValue() == 0 && Files.size(errors) == 0;
        for (String line : Files.readAllLines(diagnostics)) {
            var row = Main.JSON.readTree(line);
            if (row.path("severity").asText().equals("error")) clean = false;
            String data = row.path("data").asText();
            if (data.startsWith("OBSERVATORY_AUDIT ")) {
                var audit = Main.JSON.readTree(data.substring("OBSERVATORY_AUDIT ".length()));
                if (!audit.required("axioms").isEmpty() || !audit.required("unsafeOrPartial").isEmpty()) clean = false;
                audits.add(audit);
            }
        }
        var expected = new java.util.HashSet<>(List.of("Nat.add_comm", "ObservatoryWitness.leftInverse",
            "ObservatoryWitness.rightInverse", "ObservatoryWitness.preservesAddition", "ObservatoryWitness.statementEquivalence",
            "ObservatoryWitness.fromGenesis", "ObservatoryWitness.fromEstablished"));
        for (var audit : audits) if (!expected.remove(audit.required("declaration").asText())) clean = false;
        return Map.of("verified", clean && expected.isEmpty(), "source", source, "sourceSha256", Main.sha(file),
            "verifierSha256", Main.sha(lean), "diagnosticsSha256", Main.sha(diagnostics), "audits", audits,
            "genesisWitness", theorem, "externalWitness", "Nat.add_comm");
    }
}
