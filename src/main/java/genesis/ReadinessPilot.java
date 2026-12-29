package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

final class ReadinessPilot {
    enum Recipe { FINITE, CHAIN, BRANCH, PAYLOAD, NESTED, BINARY, CONDITIONAL, CROSS_PAIR }
    record Coverage(int enumerateThrough, int largeSample, long salt, int continuationSteps) {
        Coverage {
            if (enumerateThrough < 1 || enumerateThrough > 6 || largeSample < 1 || largeSample > enumerateThrough
                || continuationSteps < 0 || continuationSteps > 2) throw new IllegalArgumentException("Invalid coverage");
        }
    }
    record Limits(int wallMillis, int decisionCap, int proofCap, int leanCap) {
        Limits {
            if (wallMillis < 1000 || wallMillis > 60_000 || decisionCap < 1 || decisionCap > 500
                || proofCap < 1 || proofCap > 20_000 || leanCap < 1 || leanCap > 200) {
                throw new IllegalArgumentException("Invalid registered resource caps");
            }
        }
    }
    record Plan(int version, TypedStudy.Protocol base, Map<Integer,Recipe> recipes, Coverage seededCoverage,
                Limits guestLimits, Map<String,List<Integer>> comparisons, List<Integer> unlockedPilot,
                Map<String,String> partitionRules, List<String> endpoints) {
        Plan {
            if (version != 1 || !recipes.keySet().equals(base.familyReservations().keySet())
                || !unlockedPilot.equals(base.activeFamilies()) || !comparisons.keySet().equals(Set.of("wall","decisions","proof","lean"))
                || comparisons.values().stream().anyMatch(xs -> !unlockedPilot.containsAll(xs))) {
                throw new IllegalArgumentException("Invalid pilot reservation");
            }
        }
    }
    record RunMode(String mode) {}
    record Probability(int numerator, int denominator, boolean sampled) {}
    record Frontier(int state, List<Probability> probabilities) {}
    record Accounting(int decisions, int proofSteps, int nativeCalls, int nativeRecheckCalls, boolean cutoff,
                      List<Frontier> coverage) {}
    record Setup(Plan plan, Recipe recipe, String mode) {
        int decisionLimit() { return mode.equals("decisions") ? plan.guestLimits().decisionCap() : Integer.MAX_VALUE; }
        int proofLimit() { return mode.equals("proof") ? plan.guestLimits().proofCap() : Integer.MAX_VALUE; }
        int leanLimit() { return mode.equals("lean") ? plan.guestLimits().leanCap() : Integer.MAX_VALUE; }
        long wallLimit() { return mode.equals("wall") ? plan.guestLimits().wallMillis() : (plan.base().commandSeconds() - 3L) * 1000; }
    }

    static Plan read(Path plan) throws IOException {
        return JsonFiles.JSON.readValue(plan.toFile(), Plan.class);
    }

    static TypedStudy.Study run(Path output, Path plan, int family, String arm, String mode)
            throws IOException, InterruptedException {
        var registered = read(plan);
        if (!registered.unlockedPilot().contains(family) || !List.of("S", "G", "I").contains(arm)
            || (mode.equals("coverage") ? !arm.equals("I")
                : !List.of("S","G").contains(arm) || !registered.comparisons().getOrDefault(mode, List.of()).contains(family))) {
            throw new IOException("Unregistered run or locked family");
        }
        return TypedStudy.runPilot(output, Files.readAllBytes(plan), family, arm,
            new Setup(registered, registered.recipes().get(family), mode));
    }

    static List<Probability> sample(List<Boolean> mask, Coverage coverage, int remaining, long seed) {
        var indices = new ArrayList<Integer>();
        for (int i = 0; i < mask.size(); i++) if (mask.get(i)) indices.add(i);
        int n = indices.size();
        int k = Math.min(remaining, n <= coverage.enumerateThrough() ? n : coverage.largeSample());
        k = Math.max(0, k);
        java.util.Collections.shuffle(indices, new Random(seed ^ coverage.salt()));
        var sampled = Set.copyOf(indices.subList(0, k));
        var result = new ArrayList<Probability>();
        for (int i = 0; i < mask.size(); i++) {
            result.add(new Probability(mask.get(i) ? k : 0, mask.get(i) ? Math.max(1, n) : 1, sampled.contains(i)));
        }
        return List.copyOf(result);
    }

    static List<List<Integer>> signature(Recipe recipe, long seed, int stage, boolean alternate, int prior) {
        int variation = Math.floorMod(seed + stage + (alternate ? 1 : 0), 3);
        var constructors = new ArrayList<List<Integer>>();
        constructors.add(List.of());
        constructors.add(List.of());
        switch (recipe) {
            case FINITE -> {
                constructors.add(List.of());
                if (variation == 1) constructors.add(List.of());
                if (variation == 2) constructors.add(List.of(U));
            }
            case CHAIN -> {
                constructors.add(List.of(SELF));
                if (variation == 1) constructors.add(List.of(SELF));
                if (variation == 2) constructors.add(List.of(U));
            }
            case BRANCH -> {
                constructors.add(java.util.Collections.nCopies(2 + variation % 2, SELF));
                constructors.add(List.of(SELF, SELF));
            }
            case PAYLOAD -> {
                constructors.add(List.of(prior, SELF));
                constructors.add(List.of(prior, U));
                if (variation == 2) constructors.add(List.of(SELF));
            }
            case NESTED -> {
                constructors.add(List.of(SELF, prior, SELF));
                constructors.add(List.of(prior));
                constructors.add(List.of(SELF));
            }
            case BINARY -> { constructors.add(List.of(SELF, SELF)); constructors.add(List.of(prior)); }
            case CONDITIONAL -> { constructors.add(List.of(prior, SELF, SELF)); constructors.add(List.of()); }
            case CROSS_PAIR -> { constructors.add(List.of(prior, prior, SELF)); constructors.add(List.of(prior, SELF)); }
        }
        return List.copyOf(constructors);
    }

    static Map<String,Object> reservations(Path plan) throws IOException {
        var p = read(plan);
        var families = new ArrayList<Map<String,Object>>();
        for (int id : p.recipes().keySet().stream().sorted().toList()) {
            var mechanism = p.recipes().get(id);
            var ordered = new ArrayList<Object>();
            var unordered = new java.util.TreeSet<String>();
            for (int stage = 0; stage < p.base().stages(); stage++) {
                for (boolean alternate : List.of(false, true)) {
                    // -2 represents a generated predecessor in the matching-audit encoding.
                    var signature = signature(mechanism, p.base().seeds().get(id), stage, alternate, stage == 0 ? 0 : -2);
                    ordered.add(signature);
                    unordered.add(signature.stream().map(Object::toString).sorted().toList().toString());
                }
            }
            var row = new LinkedHashMap<String,Object>();
            row.put("family", id);
            row.put("role", p.base().familyReservations().get(id));
            row.put("mechanism", mechanism);
            row.put("genesisPriorTemplate", Set.of(Recipe.CHAIN, Recipe.BRANCH, Recipe.NESTED).contains(mechanism));
            row.put("canExecute", p.unlockedPilot().contains(id));
            row.put("orderedGenerativeAncestry", ordered);
            row.put("unorderedCandidateSignatures", unordered);
            row.put("fingerprint", JsonFiles.sha256(JsonFiles.JSON.writeValueAsBytes(Map.of("recipe", mechanism, "signatures", ordered))));
            families.add(row);
        }
        return Map.of("format", "genesis-family-reservation-1", "protocolSha256", JsonFiles.sha256(Files.readAllBytes(plan)),
            "families", families, "heldOutOutcomePolicy", "LOCKED", "trackPromotionAuthority", false);
    }

    private static final int U = Typed.U;
    private static final int SELF = Typed.SELF;
    private ReadinessPilot() {}
}
