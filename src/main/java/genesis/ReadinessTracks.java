package genesis;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ReadinessTracks {
    enum Track { A, B, C }
    enum Edge { EXACT_ARTIFACT, CANONICAL_TARGET, CERTIFIED_EQUIVALENCE, GENERATED_LINEAGE, STRUCTURAL_FINGERPRINT,
                GENERIC_PROOF_SCHEMA, COMMON_FOUNDATION, GENERATION_MECHANISM, EXPOSED_OUTCOME, EXPOSURE_ANCESTRY }
    record Pair(int left, int right, Set<Edge> evidence) {}
    record Verdict(boolean runnableResearchEvaluation, boolean productionPromotionAuthority, List<String> reasons) {}

    static boolean blocks(Track track, Edge edge) {
        return switch (edge) {
            case EXACT_ARTIFACT, CANONICAL_TARGET, CERTIFIED_EQUIVALENCE, GENERATED_LINEAGE,
                EXPOSED_OUTCOME, EXPOSURE_ANCESTRY -> true;
            case STRUCTURAL_FINGERPRINT, GENERIC_PROOF_SCHEMA -> track == Track.A;
            case GENERATION_MECHANISM -> track == Track.C;
            case COMMON_FOUNDATION -> false;
        };
    }

    static Verdict adjudicate(Track track, List<Pair> pairEvidence, Map<Integer,String> roles,
                              boolean positiveOutcomeBlindTargetAudit, boolean completeExposureJoin,
                              boolean sufficientLockedCohorts) {
        var reasons = new ArrayList<String>();
        if (pairEvidence.stream().anyMatch(pair -> !roles.get(pair.left()).equals(roles.get(pair.right()))
            && pair.evidence().stream().anyMatch(edge -> blocks(track, edge)))) {
            reasons.add("BLOCKING_CROSS_ROLE_EVIDENCE");
        }
        if (!positiveOutcomeBlindTargetAudit) reasons.add("TARGET_EQUIVALENCE_UNASSESSED");
        if (!completeExposureJoin) reasons.add("INCOMPLETE_EXPOSURE_JOIN");
        if (!sufficientLockedCohorts) reasons.add("NO_VALIDATED_LOCKED_COHORTS");
        if (track == Track.A) reasons.add("ORIGINAL_STRICT_GATE_AUTHORITATIVE");
        return new Verdict(reasons.isEmpty(), false, List.copyOf(reasons));
    }

    static void verifyReservation(Path root, Path plan) throws IOException {
        var actual = JsonFiles.JSON.readTree(root.resolve("reservations.json").toFile());
        var expected = JsonFiles.JSON.readTree(JsonFiles.JSON.writeValueAsBytes(ReadinessPilot.reservations(plan)));
        if (!actual.equals(expected)) throw new IOException("Family reservations differ from registered protocol");
    }

    static Map<String,Object> screen(Path reserve, Path plan) throws IOException {
        verifyReservation(reserve, plan);
        var protocol = ReadinessPilot.read(plan);
        var rows = new ArrayList<JsonNode>();
        JsonFiles.JSON.readTree(reserve.resolve("reservations.json").toFile()).required("families").forEach(rows::add);
        var edges = new ArrayList<Pair>();
        for (int i = 0; i < rows.size(); i++) for (int j = i + 1; j < rows.size(); j++) {
            var a = rows.get(i);
            var b = rows.get(j);
            var evidence = EnumSet.of(Edge.COMMON_FOUNDATION);
            if (a.required("mechanism").equals(b.required("mechanism"))) evidence.add(Edge.GENERATION_MECHANISM);
            if (a.required("genesisPriorTemplate").asBoolean() && b.required("genesisPriorTemplate").asBoolean()) {
                evidence.add(Edge.GENERIC_PROOF_SCHEMA);
            }
            var fingerprints = new HashSet<String>();
            a.required("unorderedCandidateSignatures").forEach(n -> fingerprints.add(n.asText()));
            for (var f : b.required("unorderedCandidateSignatures")) {
                if (fingerprints.contains(f.asText())) evidence.add(Edge.STRUCTURAL_FINGERPRINT);
            }
            edges.add(new Pair(a.required("family").asInt(), b.required("family").asInt(), evidence));
        }
        var result = new java.util.LinkedHashMap<String,Object>();
        for (Track track : Track.values()) {
            var parents = new HashMap<Integer,Integer>();
            rows.forEach(r -> parents.put(r.required("family").asInt(), r.required("family").asInt()));
            // The extrapolation constraint is a train-exposure rule rather than a test/evaluation split.
            for (var pair : edges) {
                boolean connects = pair.evidence().stream().anyMatch(edge -> blocks(track, edge)
                    && (edge != Edge.GENERATION_MECHANISM || exposureBoundary(protocol.base().familyReservations(), pair)));
                if (connects) parents.put(root(parents, pair.left()), root(parents, pair.right()));
            }
            var components = new java.util.TreeMap<Integer,List<Integer>>();
            for (int family : parents.keySet().stream().sorted().toList()) {
                components.computeIfAbsent(root(parents, family), ignored -> new ArrayList<>()).add(family);
            }
            var counts = new java.util.TreeMap<String,Integer>();
            for (var component : components.values()) {
                var roles = component.stream().map(protocol.base().familyReservations()::get).distinct().toList();
                if (roles.size() == 1) counts.merge(roles.getFirst(), 1, Integer::sum);
            }
            var relevant = edges.stream().map(e -> {
                var evidence = EnumSet.copyOf(e.evidence());
                if (!exposureBoundary(protocol.base().familyReservations(), e)) evidence.remove(Edge.GENERATION_MECHANISM);
                return new Pair(e.left(), e.right(), evidence);
            }).toList();
            var decision = adjudicate(track, relevant, protocol.base().familyReservations(), false, false, false);
            result.put(track.name(), Map.of("metadataComponents", List.copyOf(components.values()),
                "singleRoleProspects", counts, "decision", decision));
        }
        return Map.of("status", "OUTCOME_BLIND_PROSPECTIVE_SCREEN", "edges", edges, "tracks", result,
            "note", "Possible signature overlap and anticipated generic schemas are metadata risk proxies, not certified equivalence");
    }

    private static boolean exposureBoundary(Map<Integer,String> roles, Pair pair) {
        return isExposed(roles.get(pair.left())) != isExposed(roles.get(pair.right()));
    }
    private static boolean isExposed(String role) { return role.equals("train") || role.equals("validation"); }
    private static int root(Map<Integer,Integer> parents, int family) {
        int p = family;
        while (parents.get(p) != p) p = parents.get(p);
        return p;
    }
    private ReadinessTracks() {}
}
