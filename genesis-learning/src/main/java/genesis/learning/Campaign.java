package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;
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

final class Campaign {
    record Cohort(String universe, String family, int variant, long seed, Set<String> keys, List<Path> branches) {}
    record Locked(List<Data.Row> rows, Map<String, JsonNode> cohorts) {}

    static Map<String, Set<String>> trajectory(Path root) throws IOException {
        var directory = root.resolve("trajectory-learning");
        JsonNode manifest = Data.read(directory.resolve("learning.json"));
        var result = new HashMap<String, Set<String>>();
        for (String part : Data.PARTS) {
            Path file = directory.resolve(part + ".jsonl");
            Data.require(Data.sha(file).equals(manifest.required("partitionHashes").required(part).asText()), "Trajectory hash mismatch");
            try (var lines = Files.newBufferedReader(file)) {
                for (String line; (line = lines.readLine()) != null;) {
                    var row = Data.JSON.readTree(line);
                    var keys = result.computeIfAbsent(row.required("universe").asText(), ignored -> new HashSet<>());
                    row.required("family").forEach(key -> keys.add(key.asText()));
                }
            }
        }
        return result;
    }

    static List<Path> branches(Path lab) throws IOException {
        try (var paths = Files.list(lab)) {
            return paths.map(p -> p.resolve("counterfactual.json")).filter(Files::isRegularFile).sorted().toList();
        }
    }

    static Data.Row audited(Path batch) throws IOException {
        var row = new Data.Row(Data.read(batch));
        row.validate();
        Data.require(row.request().equals(Data.read(batch.resolveSibling("frontier.json"))), "Stored frontier changed");
        for (var outcome : row.outcomes()) {
            for (String phase : List.of("primary", "downstream")) {
                var trial = outcome.required(phase);
                if (Data.verified(trial)) {
                    String path = trial.required("artifactDirectory").asText();
                    Data.require(path.matches("branch-[0-9]+/(primary|followup)"), "Invalid proof artifact path");
                    Data.require(Data.sha(batch.getParent().resolve(path).resolve("Candidate.lean"))
                        .equals(trial.required("checkedSource").asText()), "Lean proof source hash mismatch");
                }
            }
        }
        return row;
    }

    static List<Cohort> cohort(Path root) throws IOException {
        var lineage = trajectory(root);
        var result = new ArrayList<Cohort>();
        try (var labs = Files.list(root)) {
            for (Path lab : labs.filter(p -> p.getFileName().toString().matches("family-[0-9]+-[0-9]+-lab")).sorted().toList()) {
                var paths = branches(lab);
                Data.require(!paths.isEmpty(), "Empty cohort");
                var name = lab.getFileName().toString().replace("-lab", "-export");
                var universe = Data.read(root.resolve(name).resolve("universe.json"));
                String id = universe.required("id").asText(), family = universe.required("family").required("fingerprint").asText();
                Data.require(lineage.containsKey(id), "No checked lineage for cohort");
                var keys = new HashSet<>(lineage.get(id));
                for (Path branch : paths) {
                    var row = audited(branch);
                    Data.require(id.equals(row.universe()) && family.equals(row.family()), "Inconsistent cohort provenance");
                    keys.addAll(row.keys());
                }
                result.add(new Cohort(id, family, universe.required("family").required("structure").required("variant").asInt(),
                    universe.required("family").required("seed").asLong(), keys, paths));
            }
        }
        return result;
    }

    static void lock(Path historical, Path output, List<Path> inputs) throws IOException {
        lock(historical.resolve("dataset"), output, inputs, List.of(historical));
    }

    static void lock(Path trainingDataset, Path output, List<Path> inputs, List<Path> excludedRoots) throws IOException {
        Data.write(output, lockEvidence(trainingDataset, inputs, excludedRoots));
    }

    static Object lockEvidence(Path trainingDataset, List<Path> inputs, List<Path> excludedRoots) throws IOException {
        Set<String> excluded = new HashSet<>();
        for (String part : Data.PARTS) for (var row : Data.split(trainingDataset, part)) excluded.addAll(row.keys());
        for (Path root : excludedRoots) for (Cohort cohort : cohort(root)) excluded.addAll(cohort.keys());
        Path dataset = trainingDataset.resolve("dataset.json");
        var all = new ArrayList<Cohort>();
        for (Path input : inputs) all.addAll(cohort(input));
        var components = connected(all);
        var decisions = new ArrayList<Map<String, Object>>();
        var locked = new LinkedHashMap<String, Object>();
        var paths = new LinkedHashMap<String, String>();
        for (List<Cohort> component : components) {
            var overlap = new HashSet<String>();
            for (Cohort member : component) for (String key : member.keys()) if (excluded.contains(key)) overlap.add(key);
            var variants = component.stream().map(Cohort::variant).distinct().sorted().toList();
            decisions.add(Map.of("variants", variants, "universes", component.size(), "overlapKeys", overlap.stream().sorted().toList(),
                "included", overlap.isEmpty()));
            if (!overlap.isEmpty()) continue;
            for (Cohort member : component) {
                locked.put(member.universe(), Map.of("seed", member.seed(), "variant", member.variant(),
                    "family", member.family(), "componentVariants", variants));
                for (Path branch : member.branches()) paths.put(branch.toString(), Data.sha(branch));
            }
        }
        return Map.of("version", 1, "trainingDataset", Data.sha(dataset),
            "rule", "Whole components linked by family, snapshots, action encodings, dependencies and trajectory keys; exclude any historical overlap",
            "candidates", decisions, "cohorts", locked, "branches", paths);
    }

    static void accumulate(Path bootstrap, Path output, List<Path> inputs, List<Path> excludedRoots) throws IOException {
        var excluded = new HashSet<String>();
        var baseData = bootstrap.resolve("dataset");
        var train = new ArrayList<>(Data.split(baseData, "train"));
        var validation = Data.split(baseData, "validation");
        var test = Data.split(baseData, "test");
        var protectedUniverses = new HashSet<String>();
        for (var row : java.util.stream.Stream.concat(validation.stream(), test.stream()).toList()) {
            excluded.addAll(row.keys());
            protectedUniverses.add(row.universe());
        }
        for (var cohort : cohort(bootstrap)) if (protectedUniverses.contains(cohort.universe())) excluded.addAll(cohort.keys());
        for (Path root : excludedRoots) for (var cohort : cohort(root)) excluded.addAll(cohort.keys());
        var grouped = new LinkedHashMap<String,Cohort>();
        for (Path input : inputs) {
            for (var cohort : cohort(input)) {
                var previous = grouped.get(cohort.universe());
                if (previous == null) grouped.put(cohort.universe(), cohort);
                else {
                    var keys = new HashSet<>(previous.keys());
                    keys.addAll(cohort.keys());
                    var paths = new ArrayList<>(previous.branches());
                    paths.addAll(cohort.branches());
                    grouped.put(cohort.universe(), new Cohort(cohort.universe(), cohort.family(), cohort.variant(), cohort.seed(),
                        keys, paths));
                }
            }
        }
        var states = new HashSet<String>();
        for (var row : train) states.add(row.snapshot());
        var choices = new ArrayList<Map<String,Object>>();
        var lineage = new LinkedHashMap<String,String>();
        for (var component : connected(new ArrayList<>(grouped.values()))) {
            var overlaps = new java.util.TreeSet<String>();
            for (var cohort : component) for (String key : cohort.keys()) if (excluded.contains(key)) overlaps.add(key);
            choices.add(Map.of("variants", component.stream().map(Cohort::variant).distinct().sorted().toList(),
                "overlapKeys", overlaps, "included", overlaps.isEmpty()));
            if (!overlaps.isEmpty()) continue;
            for (var cohort : component) {
                for (Path branch : cohort.branches()) {
                    var row = audited(branch);
                    if (states.add(row.snapshot())) {
                        lineage.put(branch.toString(), Data.sha(branch));
                        train.add(row);
                    }
                }
            }
        }
        Files.createDirectory(output);
        var partitions = new LinkedHashMap<String,Object>();
        for (var name : Data.PARTS) {
            List<Data.Row> rows = name.equals("train") ? train : name.equals("validation") ? validation : test;
            Path file = output.resolve(name + ".jsonl");
            try (var writer = Files.newBufferedWriter(file)) {
                for (var row : rows) {
                    writer.write(Data.JSON.writeValueAsString(Map.of("request", row.request(), "outcomes", row.outcomes())));
                    writer.newLine();
                }
            }
            partitions.put(name, Map.of("states", rows.size(), "actions", rows.stream().mapToInt(r -> r.observed().size()).sum(),
                "sha256", Data.sha(file)));
        }
        Data.write(output.resolve("dataset.json"), Map.of("version", 1, "splits", partitions, "sourceBranches", lineage,
            "bootstrap", Data.sha(baseData.resolve("dataset.json")), "components", choices,
            "rule", "Retrospective whole-component exclusion against validation, test and reserved evaluation lineages"));
    }

    static void assemble(Path output, List<Path> inputs) throws IOException {
        var all = new ArrayList<Cohort>();
        for (Path input : inputs) all.addAll(cohort(input));
        var groups = connected(all);
        Data.require(groups.size() >= 3, "At least three independent components are required");
        groups.sort(java.util.Comparator.comparingInt(group -> group.stream().mapToInt(Cohort::variant).min().orElseThrow()));
        var partition = new LinkedHashMap<String, List<List<Cohort>>>();
        for (String part : Data.PARTS) partition.put(part, new ArrayList<>());
        for (int i = 0; i < groups.size(); i++) partition.get(Data.PARTS.get(i < 3 ? i : 0)).add(groups.get(i));
        Files.createDirectory(output);
        var counts = new LinkedHashMap<String, Object>();
        var sources = new LinkedHashMap<String, Object>();
        for (var part : partition.entrySet()) {
            Path file = output.resolve(part.getKey() + ".jsonl");
            int states = 0, explored = 0, successful = 0, duplicateSnapshots = 0;
            Set<String> snapshots = new HashSet<>();
            try (var writer = Files.newBufferedWriter(file)) {
                for (var group : part.getValue()) {
                    for (Cohort member : group) {
                        var branches = new LinkedHashMap<String, String>();
                        for (Path path : member.branches()) {
                            var row = audited(path);
                            if (!snapshots.add(row.snapshot())) {
                                duplicateSnapshots++;
                                continue;
                            }
                            branches.put(path.toString(), Data.sha(path));
                            writer.write(Data.JSON.writeValueAsString(Data.read(path)));
                            writer.newLine();
                            states++;
                            for (var outcome : row.outcomes()) {
                                if (outcome.required("explored").asBoolean()) explored++;
                                if (Data.verified(outcome.required("primary"))) successful++;
                            }
                        }
                        sources.put(member.universe(), Map.of("variant", member.variant(), "seed", member.seed(),
                            "family", member.family(), "branches", branches, "partition", part.getKey()));
                    }
                }
            }
            counts.put(part.getKey(), Map.of("states", states, "groups", part.getValue().size(), "actions", explored,
                "verifiedPrimary", successful, "duplicateSnapshotsRemoved", duplicateSnapshots, "sha256", Data.sha(file)));
        }
        Data.write(output.resolve("dataset.json"), Map.of("version", 1, "sources", sources, "splits", counts,
            "rule", "Group by whole universe, structural fingerprint, trajectories, dependency keys and shared snapshots"));
    }

    private static ArrayList<List<Cohort>> connected(List<Cohort> all) throws IOException {
        Data.require(all.stream().map(Cohort::universe).distinct().count() == all.size(), "Repeated cohort");
        var components = new ArrayList<List<Cohort>>();
        for (Cohort candidate : all) {
            var merged = new ArrayList<Cohort>();
            for (var members : List.copyOf(components)) {
                if (members.stream().anyMatch(member -> intersects(member.keys(), candidate.keys()))) {
                    merged.addAll(members);
                    components.remove(members);
                }
            }
            merged.add(candidate);
            components.add(merged);
        }
        return components;
    }

    private static boolean intersects(Set<String> a, Set<String> b) {
        return a.size() < b.size() ? a.stream().anyMatch(b::contains) : b.stream().anyMatch(a::contains);
    }

    static int components(List<? extends Set<String>> groups) {
        var components = new ArrayList<Set<String>>();
        for (var keys : groups) {
            var joined = new HashSet<>(keys);
            for (var old : List.copyOf(components)) {
                if (intersects(old, keys)) {
                    joined.addAll(old);
                    components.remove(old);
                }
            }
            components.add(joined);
        }
        return components.size();
    }

    static Locked readLock(Path manifest) throws IOException {
        JsonNode json = Data.read(manifest);
        Data.require(json.required("version").asInt() == 1, "Unrecognized cohort lock");
        var rows = new ArrayList<Data.Row>();
        var requests = new HashSet<String>();
        for (var field : json.required("branches").properties().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            Path path = Path.of(field.getKey());
            Data.require(Data.sha(path).equals(field.getValue().asText()), "Locked branch changed");
            var row = audited(path);
            var declared = json.required("cohorts").path(row.universe());
            Data.require(declared.isObject() && declared.required("family").asText().equals(row.family())
                && requests.add(row.id()), "Invalid locked request or missing family");
            rows.add(row);
        }
        var cohorts = new HashMap<String, JsonNode>();
        for (var entry : json.required("cohorts").properties()) cohorts.put(entry.getKey(), entry.getValue());
        return new Locked(rows, cohorts);
    }

    static List<Data.Row> narrow(Path historical, Path lab) throws IOException {
        Set<String> keys = new HashSet<>(), snapshots = new HashSet<>(), known = new HashSet<>();
        for (String part : Data.PARTS) {
            for (Data.Row row : Data.split(historical.resolve("dataset"), part)) {
                snapshots.add(row.snapshot());
                if (part.equals("test")) continue;
                keys.addAll(row.keys());
                known.add(row.universe());
            }
        }
        for (var row : trajectory(historical).entrySet()) if (known.contains(row.getKey())) keys.addAll(row.getValue());
        var retained = new ArrayList<Data.Row>();
        for (Path path : branches(lab)) {
            var row = audited(path);
            if (snapshots.contains(row.snapshot())) continue;
            var request = (com.fasterxml.jackson.databind.node.ObjectNode) row.request().deepCopy();
            var outcomes = (com.fasterxml.jackson.databind.node.ArrayNode) row.outcomes().deepCopy();
            for (int i = 0; i < row.actions().size(); i++) {
                var original = row.actions().get(i);
                if (!original.required("valid").asBoolean()) continue;
                var outcome = (com.fasterxml.jackson.databind.node.ObjectNode) outcomes.get(i);
                if (keys.contains(original.required("encoding").asText())) {
                    ((com.fasterxml.jackson.databind.node.ObjectNode) request.get("actions").get(i)).put("valid", false);
                    outcome.put("explored", false).put("reused", 0).putNull("primary").putNull("downstream").putNull("utility");
                } else {
                    outcome.putNull("downstream").put("reused", 0);
                    if (outcome.required("utility").isNumber())
                        outcome.put("utility", Objectives.reward(new Data.Row(request, outcomes), i));
                }
            }
            var masked = new Data.Row(request, outcomes);
            if (masked.legal().size() >= 2) retained.add(masked);
        }
        return retained;
    }
}
