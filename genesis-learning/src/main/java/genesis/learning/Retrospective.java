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
import java.util.TreeMap;

final class Retrospective {
    static Object analyze(Path collection, List<String> names) throws IOException {
        var perUniverse = new LinkedHashMap<String,Object>();
        int structuralAttempts = 0, admitted = 0, reused = 0, continuations = 0;
        var structuralOutcomes = new TreeMap<String,Integer>();
        for (String name : names) {
            Path snapshot = collection.resolve(name + "-export");
            var earlier = new LinkedHashMap<Long,JsonNode>();
            var dependants = new HashMap<Long,List<Long>>();
            var categories = new TreeMap<String,Integer>();
            var statuses = new TreeMap<String,Integer>();
            try (var ledger = Files.newBufferedReader(snapshot.resolve("experience.jsonl"))) {
                for (String line; (line = ledger.readLine()) != null;) {
                    var event = Data.JSON.readTree(line);
                    var decision = event.path("decision");
                    if (!decision.isObject()) continue;
                    statuses.merge(decision.required("action").required("status").asText(), 1, Integer::sum);
                    if (!decision.required("outcomes").path("verified").asBoolean()) continue;
                    long sequence = event.required("sequence").asLong();
                    earlier.put(sequence, event);
                    categories.merge(decision.required("category").asText(), 1, Integer::sum);
                    var credited = new HashSet<Long>();
                    for (String basis : List.of("usedLemmas", "auditedGeneratedDependencies")) {
                        for (var edge : decision.required("outcomes").required(basis)) {
                            long origin = edge.required("discoveredAt").asLong();
                            Data.require(earlier.containsKey(origin) && origin < sequence, "Invalid delayed reward lineage");
                            if (credited.add(origin)) dependants.computeIfAbsent(origin, ignored -> new ArrayList<>()).add(sequence);
                        }
                    }
                }
            }
            var observations = new ArrayList<Object>();
            for (var e : earlier.entrySet()) {
                var event = e.getValue();
                var decision = event.required("decision");
                var downstream = dependants.getOrDefault(e.getKey(), List.of());
                long crossEpoch = downstream.stream().filter(n -> earlier.get(n).path("epoch").asInt() > event.path("epoch").asInt()).count();
                long laterProofs = downstream.stream().filter(n -> earlier.get(n).at("/decision/action/theorem").isObject()).count();
                var instances = decision.at("/action/concept/shape/instances");
                var facts = new LinkedHashMap<String,Object>();
                facts.put("event", e.getKey()); facts.put("epoch", event.required("epoch"));
                facts.put("candidateId", decision.required("candidateId")); facts.put("category", decision.required("category"));
                facts.put("verification", "VERIFIED"); facts.put("downstream", downstream);
                facts.put("crossEpochReuse", crossEpoch); facts.put("laterEqualityProofs", laterProofs);
                facts.put("certifiedInstances", instances.size()); facts.put("cost", decision.required("costs"));
                facts.put("observedCredit", Math.min(1.0, 0.1 * downstream.size() + 0.2 * crossEpoch + 0.1 * instances.size()));
                observations.add(facts);
            }
            Path structural = collection.resolve(name + "-structural");
            if (Files.isDirectory(structural)) {
                try (var paths = Files.list(structural)) {
                    for (Path state : paths.filter(Files::isDirectory).sorted().toList()) {
                        var record = Data.read(state.resolve("structural-experience.json"));
                        for (int i = 0; i < record.required("actions").size(); i++) {
                            var action = record.required("actions").get(i);
                            var outcome = record.required("outcomes").get(i);
                            structuralAttempts++;
                            if (Data.verified(outcome)) admitted++;
                            if (outcome.path("auditedReuse").asBoolean()) reused++;
                            continuations += outcome.path("continuations").size();
                            structuralOutcomes.merge(action.required("kind").asText() + ":" + outcome.required("status").asText(), 1, Integer::sum);
                        }
                    }
                }
            }
            perUniverse.put(name, Map.of("snapshot", Data.read(snapshot.resolve("checkpoint.json")).required("snapshot"),
                "experienceHash", Data.sha(snapshot.resolve("experience.jsonl")), "admissions", observations,
                "categories", categories, "statuses", statuses, "representationCost", Data.read(snapshot.resolve("corpus-cost.json"))));
        }
        return Map.of("version", 1, "creditRule", "Observed audited descendant edges with bounded credit for later epochs and certified instances",
            "universes", perUniverse, "structural", Map.of("attempts", structuralAttempts, "admitted", admitted,
                "auditedReuse", reused, "continuationTrials", continuations, "outcomes", structuralOutcomes));
    }
}
