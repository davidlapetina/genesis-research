package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Gate {
    static final String DEDUPLICATION = "first-snapshot-in-lexical-branch-path-order";
    static final String SYMBOLIC = "procedural-family-1-size";

    record Protocol(String candidate, List<String> baselines, Set<Integer> families,
                    int minimumComponents, int minimumStarts) {}
    record Start(Data.Row row, String component, int variant, Map<String, Integer> actions) {}

    private static final class Score {
        int primary, downstream;
        long work, time;
        double utility;

        void add(Data.Row row, int i) {
            var outcome = row.outcomes().get(i);
            var first = outcome.required("primary");
            var second = outcome.required("downstream");
            if (Data.verified(first)) primary++;
            if (Data.verified(second)) downstream++;
            work += first.path("steps").asLong() + second.path("steps").asLong();
            time += first.path("millis").asLong() + second.path("millis").asLong();
            utility += row.utility(i);
        }

        int admissions() { return primary + downstream; }
    }

    /** Legacy aggregates have no authority over the active policy. */
    static Map<String,Object> judge(JsonNode lock, JsonNode report, String candidate, List<String> baselines,
                                   int minimumComponents, int minimumStarts) {
        return Map.of("version", 2, "candidate", candidate, "promoted", false,
            "reasons", List.of("LEGACY_AGGREGATE_HAS_NO_PROMOTION_AUTHORITY"), "baselines", baselines);
    }

    static Map<String,Object> adjudicate(Protocol protocol, List<Start> starts) throws IOException {
        var policies = new ArrayList<>(protocol.baselines());
        policies.add(protocol.candidate());
        Data.require(new HashSet<>(policies).size() == policies.size() && policies.contains("interest"),
            "Invalid declared baseline set");
        var reasons = new ArrayList<String>();
        var families = new HashSet<Integer>();
        var snapshots = new HashSet<String>();
        var requests = new HashSet<String>();
        var components = new LinkedHashMap<String, Map<String, Score>>();
        var totals = new LinkedHashMap<String, Score>();
        policies.forEach(policy -> totals.put(policy, new Score()));
        for (var start : starts) {
            var row = start.row();
            row.validate();
            Data.require(requests.add(row.id()), "Duplicate locked start");
            families.add(start.variant());
            Data.require(start.actions().keySet().containsAll(policies), "Required baseline or candidate evidence is missing");
            var measured = row.observed();
            Data.require(measured.size() == row.legal().size(), "Incomplete locked action evidence");
            for (String policy : policies) {
                Data.require(measured.contains(start.actions().get(policy)), "Selected action lacks a measured outcome");
            }
            if (!snapshots.add(row.snapshot())) continue;
            var scores = components.computeIfAbsent(start.component(), ignored -> new LinkedHashMap<>());
            for (String policy : policies) {
                int index = start.actions().get(policy);
                scores.computeIfAbsent(policy, ignored -> new Score()).add(row, index);
                totals.get(policy).add(row, index);
            }
        }
        if (starts.isEmpty()) reasons.add("NO_LOCKED_BRANCHES");
        if (!families.equals(protocol.families())) reasons.add("MISSING_REGISTERED_EVALUATION_FAMILIES");
        if (components.size() < protocol.minimumComponents()) reasons.add("INSUFFICIENT_INDEPENDENT_COMPONENTS");
        if (snapshots.size() < protocol.minimumStarts()) reasons.add("INSUFFICIENT_DISTINCT_STARTS");
        var chosen = totals.get(protocol.candidate());
        for (String baseline : protocol.baselines()) {
            var other = totals.get(baseline);
            if (chosen.primary <= other.primary || chosen.utility <= other.utility) reasons.add("NO_STRICT_GAIN_OVER_" + baseline);
            if (components.values().stream().anyMatch(cell -> cell.get(protocol.candidate()).primary < cell.get(baseline).primary)) {
                reasons.add("COMPONENT_REGRESSION_AGAINST_" + baseline);
            }
        }
        var interest = totals.get("interest");
        if (chosen.admissions() == 0 || interest.admissions() == 0
            || (double) chosen.work / chosen.admissions() > (double) interest.work / interest.admissions()
            || (double) chosen.time / chosen.admissions() > (double) interest.time / interest.admissions()) {
            reasons.add("NO_MATCHED_EFFICIENCY_GAIN");
        }
        var metrics = new LinkedHashMap<String,Object>();
        totals.forEach((policy, score) -> metrics.put(policy, Map.of("verifiedPrimary", score.primary,
            "verifiedContinuation", score.downstream, "utilitySum", score.utility, "steps", score.work, "branchMs", score.time)));
        return Map.of("version", 2, "candidate", protocol.candidate(), "promoted", reasons.isEmpty(), "reasons", reasons,
            "components", components.size(), "distinctStarts", snapshots.size(), "baselines", protocol.baselines(),
            "deduplication", DEDUPLICATION, "metrics", metrics);
    }
}
