package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Negative overlap screen over unproved reservation targets. */
public final class V054TargetScreen {
    record Plan(int version, String registeredPlan, List<String> roleScope, String method, String scope, String holds) {}

    public static void main(String[] args) throws Exception {
        Path config = Path.of(args[0]);
        var rule = JsonFiles.JSON.readValue(config.toFile(), Plan.class);
        if (rule.version() != 1 || !rule.roleScope().equals(List.of("evaluation","test"))) {
            throw new IllegalArgumentException("Invalid outcome-blind screen");
        }
        var plan = ReadinessPilot.read(Path.of(rule.registeredPlan()));
        Path collected = Path.of(args[1]);
        var known = new TreeMap<String,Set<Integer>>();
        for (int id : plan.unlockedPilot()) {
            Path root = collected.resolve("I-coverage-" + id);
            var prior = JsonFiles.JSON.readTree(root.resolve("replay/encoded.json").toFile());
            var raw = JsonFiles.JSON.readValue(root.resolve("evidence/study.json").toFile(), TypedStudy.Study.class);
            if (!prior.required("studySha256").asText().equals(JsonFiles.sha256(Files.readAllBytes(root.resolve("evidence/study.json"))))) {
                throw new IllegalStateException("Training-side replay evidence is missing or stale");
            }
            for (var state : raw.states()) {
                var prefix = fingerprints(state.context().stream().map(TypedStudy.Admission::declaration).toList());
                for (var offer : state.offers()) if (offer.proposal().shape() instanceof Typed.Claim) {
                    var absolute = identity(offer.proposal(), prefix);
                    known.computeIfAbsent(absolute, ignored -> new TreeSet<>()).add(id);
                }
            }
        }
        var reserved = new TreeMap<Integer,Object>();
        for (var slot : plan.base().familyReservations().entrySet()) {
            if (!rule.roleScope().contains(slot.getValue())) continue;
            int id = slot.getKey();
            var candidates = provisional(plan, id);
            var overlaps = candidates.stream().filter(known::containsKey).toList();
            reserved.put(id, Map.of("role", slot.getValue(), "provisionalTargetDigests", candidates,
                "trainingOverlapDigests", overlaps, "kernelEvaluations", 0, "proofOutcomeLabels", 0,
                "certifiesEquivalenceCoverage", false));
        }
        JsonFiles.write(Path.of(args[2]), Map.of("screen", "OUTCOME_BLIND_NEGATIVE_SCREEN",
            "screenSha256", JsonFiles.sha256(Files.readAllBytes(config)), "executedFamiliesWithOfferExposure", plan.unlockedPilot(),
            "observedCanonicalTargets", known.size(), "reserved", reserved, "promotionAuthority", false));
    }

    private static Set<String> provisional(ReadinessPilot.Plan plan, int family) throws Exception {
        var prefix = new ArrayList<Concept.Proposal>();
        var candidates = new TreeSet<String>();
        var recipe = plan.recipes().get(family);
        int prior = 0;
        for (int stage = 0; stage < plan.base().stages(); stage++) {
            int current = prefix.size() + 1;
            var data = new Typed.Data(ReadinessPilot.signature(recipe, plan.base().seeds().get(family), stage, false, prior));
            new Typed.Context(prefix).validate(data);
            prefix.add(new Concept.Proposal(current, data, List.of()));
            for (boolean auxiliary : List.of(false, true)) {
                var context = new Typed.Context(prefix);
                var operations = ReadinessGrammar.operations(context, current, prior, recipe, auxiliary);
                if (!operations.isEmpty()) {
                    var operation = operations.getFirst();
                    context.validate(operation);
                    prefix.add(new Concept.Proposal(prefix.size() + 1, operation, List.of()));
                }
            }
            var context = new Typed.Context(prefix);
            var names = fingerprints(prefix);
            for (var goal : ReadinessGrammar.goals(context, current, prior, recipe)) {
                var candidate = new Concept.Proposal(0, new Typed.Claim(goal, null), List.of());
                context.validate(candidate.shape());
                candidates.add(identity(candidate, names));
            }
            prior = current;
        }
        return candidates;
    }

    private static Map<Integer,String> fingerprints(List<Concept.Proposal> prefix) {
        var names = new HashMap<Integer,String>();
        for (var declaration : prefix) {
            names.put(declaration.id(), identity(declaration, names));
        }
        return names;
    }

    private static String identity(Concept.Proposal declaration, Map<Integer,String> names) {
        return Experiment.digest(declaration.canonical(n -> "f" + n, n -> {
            String name = names.get(n);
            if (name == null) throw new IllegalStateException("Candidate uses unknown root " + n);
            return name;
        }));
    }
}
