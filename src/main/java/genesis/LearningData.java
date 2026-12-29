package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static genesis.JsonFiles.JSON;
import static genesis.Syntax.*;
import static genesis.UniverseLedger.require;

final class LearningData {
    static final int VERSION = 2;
    private static final List<String> PARTITIONS = List.of("train", "validation", "test");

    record Row(String universe, long event, String state, String action, String encoding, List<String> alternatives,
               List<String> family, String status, String proofArtifact, List<String> dependencies,
               List<String> consideredLemmas, List<String> selectedLemmas, List<String> strategies,
               int immediate, int delayed, long work, int availableActions, String alternativeOutcome,
               Experience.Category category, Integer verifierExit, String verifierStatus) {}
    record State(String universe, String snapshot, String parent, String declaration, long event,
                 String representation, List<String> dependencies) {}
    record Quality(int rows, int independentUniverses, int trajectoryComponents, int uniqueEncodings,
                   int repeatedEncodings, Map<String, Integer> actions, Map<String, Integer> outcomes,
                   Map<String, Integer> partitionRows, Map<String, Integer> partitionUniverses,
                   int uniqueStates, int uniqueActionSequences, int nearDuplicateRows, int mathematicalFamilies,
                   int crossUniverseFamilies, int connectedDependencyRows, int untriedOfferedActions,
                   Map<String, Integer> partitionGroups, Map<String, Integer> overlapByAction) {}
    record Manifest(int version, Map<String, String> sourceDatasets, Map<String, String> partitionHashes,
                    String stateHash, Quality quality) {}
    record Comparison(int decisionsPerArm, boolean sameBudgets, Map<String, Object> first, Map<String, Object> second,
                      int sharedAdmitted, double admittedJaccard) {}
    private record Loaded(Universe.Manifest manifest, ResearchData.Dataset dataset, List<UniverseLedger.Entry> events) {}

    static Manifest build(Path output, List<Path> inputs) throws IOException {
        var source = new TreeMap<String, String>();
        var byUniverse = new TreeMap<String, List<Row>>();
        var states = new TreeMap<String, List<State>>();
        for (Path input : inputs) {
            var loaded = load(input);
            String universe = loaded.manifest().id();
            require(!source.containsKey(universe), "Only one export per universe is allowed in a training build");
            source.put(universe, hash(input.resolve("dataset.json")));
            var rows = encode(loaded);
            byUniverse.put(universe, rows);
            states.put(universe, states(loaded, rows));
        }
        var groups = groups(byUniverse);
        var partitions = new TreeMap<String, List<Row>>();
        PARTITIONS.forEach(p -> partitions.put(p, new ArrayList<>()));
        int group = 0;
        for (var member : groups.values()) {
            String partition = switch (group++) {
                case 0 -> "train";
                case 1 -> "validation";
                case 2 -> "test";
                default -> group % 10 == 0 ? "test" : group % 10 == 1 ? "validation" : "train";
            };
            for (String id : member) partitions.get(partition).addAll(byUniverse.get(id));
        }
        Files.createDirectory(output);
        var hashes = new TreeMap<String, String>();
        for (String name : PARTITIONS) {
            Path path = output.resolve(name + ".jsonl");
            try (var writer = Files.newBufferedWriter(path)) {
                for (Row row : partitions.get(name)) {
                    writer.write(JSON.writeValueAsString(row));
                    writer.newLine();
                }
            }
            hashes.put(name, hash(path));
        }
        Path stateFile = output.resolve("states.jsonl");
        try (var writer = Files.newBufferedWriter(stateFile)) {
            for (var universe : states.values()) {
                for (State state : universe) {
                    writer.write(JSON.writeValueAsString(state));
                    writer.newLine();
                }
            }
        }
        var manifest = new Manifest(VERSION, source, hashes, hash(stateFile), quality(partitions, groups.size()));
        JsonFiles.write(output.resolve("learning.json"), manifest);
        return validate(output);
    }

    static Manifest validate(Path directory) throws IOException {
        var saved = JSON.readValue(directory.resolve("learning.json").toFile(), Manifest.class);
        require(saved.version() == VERSION && saved.partitionHashes().keySet().equals(Set.copyOf(PARTITIONS)),
            "Unknown learning dataset format");
        var byUniverse = new TreeMap<String, List<Row>>();
        var partitions = new TreeMap<String, List<Row>>();
        var owner = new HashMap<String, String>();
        var states = new HashMap<String, Set<String>>();
        Path stateFile = directory.resolve("states.jsonl");
        require(hash(stateFile).equals(saved.stateHash()), "Modified learning states");
        try (var lines = Files.lines(stateFile)) {
            for (var it = lines.iterator(); it.hasNext();) {
                var state = JSON.readValue(it.next(), State.class);
                var prior = states.computeIfAbsent(state.universe(), ignored -> new HashSet<>());
                require(saved.sourceDatasets().containsKey(state.universe())
                    && (state.parent() == null ? prior.isEmpty() : prior.contains(state.parent()))
                    && prior.add(state.snapshot()), "Invalid state graph");
            }
        }
        for (String partition : PARTITIONS) {
            Path file = directory.resolve(partition + ".jsonl");
            require(hash(file).equals(saved.partitionHashes().get(partition)), "Modified learning partition " + partition);
            var rows = new ArrayList<Row>();
            try (var lines = Files.lines(file)) {
                for (var it = lines.iterator(); it.hasNext();) {
                    var row = JSON.readValue(it.next(), Row.class);
                    require(saved.sourceDatasets().containsKey(row.universe()) && row.event() > 0
                        && states.getOrDefault(row.universe(), Set.of()).contains(row.state())
                        && row.work() >= 0 && row.immediate() >= 0 && row.immediate() <= 1 && row.delayed() >= 0,
                        "Invalid learning row");
                    String previous = owner.putIfAbsent(row.universe(), partition);
                    require(previous == null || previous.equals(partition), "Universe split across partitions");
                    rows.add(row);
                    byUniverse.computeIfAbsent(row.universe(), unused -> new ArrayList<>()).add(row);
                }
            }
            partitions.put(partition, rows);
        }
        var groups = groups(byUniverse);
        for (var group : groups.values()) {
            require(group.stream().map(owner::get).distinct().count() == 1,
                "Equivalent or linked mathematical trajectories cross partitions");
        }
        require(saved.quality().equals(quality(partitions, groups.size())), "Learning quality report changed");
        return saved;
    }

    private static Map<String, List<String>> groups(Map<String, List<Row>> byUniverse) {
        var parent = new HashMap<String, String>();
        var owner = new HashMap<String, String>();
        byUniverse.keySet().forEach(id -> parent.put(id, id));
        for (var trajectory : byUniverse.entrySet()) {
            String universe = trajectory.getKey();
            for (Row row : trajectory.getValue()) {
                for (String key : row.family()) {
                    String first = owner.putIfAbsent(key, universe);
                    if (first == null) continue;
                    String a = root(parent, first);
                    String b = root(parent, universe);
                    if (a.compareTo(b) < 0) parent.put(b, a);
                    else parent.put(a, b);
                }
            }
        }
        var result = new TreeMap<String, List<String>>();
        for (String universe : byUniverse.keySet()) {
            result.computeIfAbsent(root(parent, universe), unused -> new ArrayList<>()).add(universe);
        }
        return result;
    }

    private static String root(Map<String, String> parent, String id) {
        String current = id;
        while (!parent.get(current).equals(current)) current = parent.get(current);
        parent.put(id, current);
        return current;
    }

    private static Quality quality(Map<String, List<Row>> data, int groups) {
        var encodings = new HashSet<String>();
        var coarse = new HashSet<String>();
        var states = new HashSet<String>();
        var families = new HashMap<String, Set<String>>();
        var actionsByFamily = new HashMap<String, Set<String>>();
        var byUniverse = new TreeMap<String, List<Row>>();
        var universes = new HashSet<String>();
        var counts = new TreeMap<String, Integer>();
        var unique = new TreeMap<String, Integer>();
        var actions = new TreeMap<String, Integer>();
        var outcomes = new TreeMap<String, Integer>();
        int total = 0;
        int dependencies = 0;
        int untried = 0;
        for (var partition : data.entrySet()) {
            var seen = new HashSet<String>();
            counts.put(partition.getKey(), partition.getValue().size());
            for (Row row : partition.getValue()) {
                total++;
                universes.add(row.universe());
                seen.add(row.universe());
                encodings.add(row.encoding());
                coarse.add(row.encoding().replaceAll("[0-9a-f]{64}", "symbol"));
                states.add(row.state());
                byUniverse.computeIfAbsent(row.universe(), ignored -> new ArrayList<>()).add(row);
                for (String family : row.family()) {
                    families.computeIfAbsent(family, ignored -> new HashSet<>()).add(row.universe());
                    actionsByFamily.computeIfAbsent(family, ignored -> new HashSet<>()).add(row.action());
                }
                if (!row.dependencies().isEmpty()) dependencies++;
                untried += row.alternatives().size();
                actions.merge(row.action(), 1, Integer::sum);
                outcomes.merge(row.status(), 1, Integer::sum);
            }
            unique.put(partition.getKey(), seen.size());
        }
        var sequences = byUniverse.values().stream().map(rows -> rows.stream().map(Row::encoding).toList()).distinct().count();
        int shared = 0;
        var overlap = new TreeMap<String, Integer>();
        var owner = new HashMap<String, String>();
        for (var entry : families.entrySet()) {
            if (entry.getValue().size() < 2) continue;
            shared++;
            actionsByFamily.get(entry.getKey()).forEach(action -> overlap.merge(action, 1, Integer::sum));
        }
        for (var partition : data.entrySet()) partition.getValue().forEach(row -> owner.put(row.universe(), partition.getKey()));
        var groupCounts = new TreeMap<String, Integer>();
        PARTITIONS.forEach(p -> groupCounts.put(p, 0));
        for (var group : groups(byUniverse).values()) groupCounts.merge(owner.get(group.getFirst()), 1, Integer::sum);
        return new Quality(total, universes.size(), groups, encodings.size(), total - encodings.size(), actions, outcomes,
            counts, unique, states.size(), Math.toIntExact(sequences), total - coarse.size(), families.size(), shared,
            dependencies, untried, groupCounts, overlap);
    }

    private static Loaded load(Path directory) throws IOException {
        var dataset = ResearchData.validate(directory);
        var manifest = JSON.readValue(directory.resolve("universe.json").toFile(), Universe.Manifest.class);
        if (manifest.correction().version() == 2) {
            throw new IOException("Experimental discovery profiles supply raw experience only, with no legacy training eligibility");
        }
        var entries = new ArrayList<UniverseLedger.Entry>();
        try (var lines = Files.lines(directory.resolve("experience.jsonl"))) {
            for (var it = lines.iterator(); it.hasNext();) entries.add(JSON.readValue(it.next(), UniverseLedger.Entry.class));
        }
        return new Loaded(manifest, dataset, entries);
    }

    private static List<Row> encode(Loaded input) {
        var out = new ArrayList<Row>();
        var symbols = new HashMap<String, String>();
        var delayed = new HashMap<Long, Integer>();
        for (var e : input.events()) {
            if (e.decision() == null) continue;
            e.decision().outcomes().usedLemmas().forEach(dep -> delayed.merge(dep.discoveredAt(), 1, Integer::sum));
        }
        for (var e : input.events()) {
            var d = e.decision();
            if (d == null) continue;
            var a = d.action();
            var family = new TreeSet<String>();
            family.add(d.candidateId());
            String encoding;
            String action;
            java.util.function.IntFunction<String> functions = n -> symbols.getOrDefault("f" + n, "unresolved");
            if (a.concept() != null) {
                encoding = a.concept().canonical(functions, n -> symbols.getOrDefault("c" + n, "unresolved"));
                action = a.concept().shape().getClass().getSimpleName().toUpperCase(java.util.Locale.ROOT);
                var equation = underlying(a.concept().shape());
                if (equation != null) family.add(equation.canonical(functions));
                for (int origin : a.concept().origins()) {
                    if (symbols.containsKey("t" + origin)) family.add(symbols.get("t" + origin));
                }
            } else if (a.definition() != null) {
                var binders = new java.util.EnumMap<Variable, Integer>(Variable.class);
                binders.put(Variable.A, 0); binders.put(Variable.P, 1); binders.put(Variable.R, 2);
                encoding = "DEFINE:" + a.definition().base().key(binders, functions) + "/" + a.definition().step().key(binders, functions);
                action = "DEFINE_RECURSION";
            } else {
                encoding = a.conjecture().equation().canonical(functions);
                family.add(encoding);
                action = "PROVE_EQUALITY";
            }
            var alternatives = d.alternatives().stream().map(option -> {
                var matcher = java.util.regex.Pattern.compile("f([0-9]+)").matcher(option.canonical());
                return matcher.replaceAll(match -> symbols.getOrDefault(match.group(), "unresolved"));
            }).toList();
            var dependencies = d.outcomes().auditedGeneratedDependencies().stream().map(Experience.Dependency::canonicalId).toList();
            out.add(new Row(e.universe(), e.sequence(), e.inputSnapshot(), action, encoding, alternatives,
                List.copyOf(family), a.status().name(), d.artifacts() == null ? null : d.artifacts().input(), dependencies,
                d.retrieval().considered().stream().map(n -> symbols.getOrDefault("t" + n, "unresolved")).toList(),
                d.retrieval().selected().stream().map(n -> symbols.getOrDefault("t" + n, "unresolved")).toList(),
                d.retrieval().strategies(),
                d.outcomes().verified() ? 1 : 0, delayed.getOrDefault(e.sequence(), 0), d.costs().proofSteps(),
                d.optionCount(), "UNEXPLORED", d.category(), d.verification() == null ? null : d.verification().exitCode(),
                a.verification() == null ? null : a.verification().status().name()));
            if (d.outcomes().verified()) symbols.put(a.id(), d.candidateId());
        }
        return out;
    }

    private static List<State> states(Loaded loaded, List<Row> rows) {
        var byEvent = new HashMap<Long, Row>();
        rows.forEach(row -> byEvent.put(row.event(), row));
        String universe = loaded.manifest().id();
        var result = new ArrayList<State>();
        result.add(new State(universe, Experiment.digest("foundation:" + loaded.manifest().setup().foundation()),
            null, null, 0, loaded.manifest().setup().foundationVersion(), List.of()));
        for (var entry : loaded.events()) {
            if (entry.decision() == null || !entry.decision().outcomes().verified()) continue;
            var row = byEvent.get(entry.sequence());
            result.add(new State(universe, entry.outputSnapshot(), entry.inputSnapshot(), entry.decision().candidateId(),
                entry.sequence(), row.encoding(), row.dependencies()));
        }
        return result;
    }

    private static Equation underlying(Concept.Shape shape) {
        return switch (shape) {
            case Concept.Relation r -> r.equation();
            case Concept.Fold f -> f.statement();
            case Concept.Lift l -> l.statement();
            case Concept.Witness w -> w.body().equation();
            case Concept.Conditional c -> c.statement();
            case Concept.Generalized g -> g.statement();
            case Concept.ProvenFamily g -> g.statement();
            default -> null;
        };
    }

    static Comparison compare(Path first, Path second) throws IOException {
        var a = load(first);
        var b = load(second);
        require(!a.manifest().id().equals(b.manifest().id()), "Comparison requires independent universes");
        int count = Math.min(a.dataset().rows(), b.dataset().rows());
        var left = decisions(a, count);
        var right = decisions(b, count);
        var l = admitted(left);
        var r = admitted(right);
        var union = new HashSet<>(l);
        union.addAll(r);
        var common = new HashSet<>(l);
        common.retainAll(r);
        return new Comparison(count, a.manifest().profile().equals(b.manifest().profile()),
            arm(a.manifest(), left), arm(b.manifest(), right), common.size(),
            union.isEmpty() ? 1 : (double) common.size() / union.size());
    }

    private static List<UniverseLedger.Entry> decisions(Loaded run, int count) {
        return run.events().stream().filter(e -> e.decision() != null).limit(count).toList();
    }

    private static Set<String> admitted(List<UniverseLedger.Entry> entries) {
        var ids = new HashSet<String>();
        for (var e : entries) if (e.decision().outcomes().verified()) ids.add(e.decision().candidateId());
        return ids;
    }

    private static Map<String, Object> arm(Universe.Manifest manifest, List<UniverseLedger.Entry> entries) {
        var forms = new TreeMap<String, Integer>();
        var outcomes = new TreeMap<String, Integer>();
        var encodings = new HashSet<String>();
        int uses = 0, proofs = 0, attempts = 0;
        long work = 0, millis = 0;
        for (var e : entries) {
            var d = e.decision();
            var action = d.action();
            outcomes.merge(action.status().name(), 1, Integer::sum);
            encodings.add(d.candidateId());
            work += d.costs().proofSteps();
            millis += d.costs().decisionMillis();
            boolean theorem = action.concept() == null ? action.conjecture() != null : action.concept().theorem();
            if (theorem && action.method() != null) attempts++;
            if (!d.outcomes().verified()) continue;
            if (theorem) proofs++;
            String kind = action.concept() == null ? (theorem ? "equality" : "recursive")
                : action.concept().shape().getClass().getSimpleName();
            forms.merge(kind, 1, Integer::sum);
            uses += (int) d.outcomes().usedLemmas().stream().filter(dep -> dep.leanName().startsWith("Genesis.c")).count();
        }
        var arm = new LinkedHashMap<String, Object>();
        arm.put("universe", manifest.id());
        arm.put("seed", manifest.profile().budget().seed());
        arm.put("extensions", manifest.concepts());
        arm.put("correction", manifest.correction());
        arm.put("forms", forms);
        arm.put("outcomes", outcomes);
        arm.put("uniqueDecisions", encodings.size());
        arm.put("abstractionUses", uses);
        arm.put("proofSuccess", attempts == 0 ? 0 : (double) proofs / attempts);
        arm.put("steps", work);
        arm.put("actionMillisPerDiscovery", admitted(entries).isEmpty() ? 0 : (double) millis / admitted(entries).size());
        return arm;
    }

    private static String hash(Path path) throws IOException {
        return JsonFiles.sha256(Files.readAllBytes(path));
    }

    private LearningData() {}
}
