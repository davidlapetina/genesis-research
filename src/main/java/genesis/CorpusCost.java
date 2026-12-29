package genesis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

final class CorpusCost {
    record Use(String definition, int sourceFamilies, int citingProofs, String category) {}
    record Report(int version, String encoding, int before, int after, int gain, int expandedBefore,
                  int proofReencodingGain, int independentlyCertifiedFamilies, int certifiedInstances,
                  int reusedInstances, List<String> replacedProofs, List<Use> uses) {}
    private record Item(String source, Set<String> dependencies) {}

    static Report export(Path directory, String foundation, List<UniverseLedger.Entry> entries) throws IOException {
        var items = new LinkedHashMap<String, Item>();
        var families = new LinkedHashMap<String, Concept.ProvenFamily>();
        var concepts = new LinkedHashMap<String, Concept.Proposal>();
        var uses = new TreeMap<String, Set<Integer>>();
        var useCounts = new TreeMap<String, Integer>();
        int certificates = 0;
        for (var entry : entries) {
            var decision = entry.decision();
            if (decision == null || !decision.outcomes().verified()) continue;
            var action = decision.action();
            String name = "Genesis." + action.id();
            String source = action.concept() != null ? Concept.lean(action.concept())
                : action.definition() != null ? LeanEmitter.definition(action.definition()) : LeanEmitter.theorem(action.theorem());
            if (action.concept() != null) {
                concepts.put(name, action.concept());
                if (action.concept().shape() instanceof Concept.ProvenFamily f) {
                    families.put(name, f);
                    certificates += f.instances().size();
                }
            }
            items.put(name, new Item(source, Set.copyOf(action.verification().dependencies())));
            for (var ref : decision.outcomes().usedLemmas()) {
                if (!ref.leanName().startsWith("Genesis.c") || action.concept() == null) continue;
                uses.computeIfAbsent(ref.leanName(), ignored -> new HashSet<>()).addAll(action.concept().origins());
                useCounts.merge(ref.leanName(), 1, Integer::sum);
            }
        }
        var baseline = new LinkedHashMap<>(items);
        // Generated family declarations are new infrastructure. Keep any already used by the baseline.
        for (String family : families.keySet()) {
            if (items.entrySet().stream().noneMatch(entry -> !entry.getKey().equals(family)
                && entry.getValue().dependencies().contains(family))) baseline.remove(family);
        }
        var alternative = new LinkedHashMap<>(items);
        var replaced = new ArrayList<String>();
        for (var entry : families.entrySet()) {
            String name = entry.getKey();
            var generalization = items.get(name);
            for (var instance : entry.getValue().instances()) {
                String original = "Genesis.t" + instance.source();
                var current = alternative.get(original);
                if (current == null || generalization.dependencies().contains(original)) continue;
                String replacement = Concept.instanceDeclaration(instance, name.substring("Genesis.".length()));
                if (bytes(replacement) >= bytes(current.source())) continue;
                var dependencies = new HashSet<>(current.dependencies());
                dependencies.add(name);
                alternative.put(original, new Item(replacement, dependencies));
                if (order(alternative) == null) alternative.put(original, current);
                else if (!replaced.contains(original)) replaced.add(original);
            }
        }
        String before = lean(foundation, order(baseline));
        String after = lean(foundation, order(alternative));
        String expanded = lean(foundation, order(items));
        Files.writeString(directory.resolve("Corpus.baseline-representation.lean"), before);
        Files.writeString(directory.resolve("Corpus.compressed-representation.lean"), after);
        var classifications = new ArrayList<Use>();
        for (var concept : concepts.entrySet()) {
            if (concept.getValue().theorem()) continue;
            int familiesUsing = uses.getOrDefault(concept.getKey(), Set.of()).size();
            int citations = useCounts.getOrDefault(concept.getKey(), 0);
            classifications.add(new Use(concept.getKey(), familiesUsing, citations,
                concept.getValue().origins().size() >= 2 && familiesUsing >= 2 && citations >= 2
                    ? "SHARED_STRUCTURE_WITH_INDEPENDENT_REUSE" : "GENERATED_DEFINITION"));
        }
        return new Report(1, "full-lean-source-utf8-1", bytes(before), bytes(after), bytes(before) - bytes(after),
            bytes(expanded), bytes(expanded) - bytes(after), families.size(), certificates, replaced.size(),
            List.copyOf(replaced), List.copyOf(classifications));
    }

    private static List<String> order(Map<String, Item> items) {
        var order = new ArrayList<String>();
        var available = new HashSet<String>();
        while (order.size() < items.size()) {
            int before = order.size();
            for (var entry : items.entrySet()) {
                if (available.contains(entry.getKey())) continue;
                if (entry.getValue().dependencies().stream().allMatch(dep -> !items.containsKey(dep) || available.contains(dep))) {
                    available.add(entry.getKey());
                    order.add(entry.getValue().source());
                }
            }
            if (order.size() == before) return null;
        }
        return order;
    }

    private static String lean(String foundation, List<String> sources) {
        if (sources == null) throw new IllegalStateException("Corpus dependency cycle");
        return "import Init\n" + foundation + LeanEmitter.section(sources);
    }

    private static int bytes(String source) {
        return source.getBytes(StandardCharsets.UTF_8).length;
    }

    private CorpusCost() {}
}
