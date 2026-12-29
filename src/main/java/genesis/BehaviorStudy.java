package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import static genesis.Typed.*;

final class BehaviorStudy {
    record Construction(int candidatesPerSlot, int slots, int exploreSlot, int panelDiscovery, int panelChallenge, int evaluationWork) {}
    record Cost(int work, int investigationsPerContextArm, int nativeMillis, long salt) {}
    record Readiness(int rankingTrain, int rankingValidation, int pointTrain, int pointValidation, int validationGroups,
                     int testGroups, int minimumEachCompletionLabel, int minimumCompletedCosts, int minimumExhaustedCosts,
                     int developmentEpochs, int developmentSeed, List<Integer> checkFamilies) {}
    record Plan(int version, String reference, List<ObservationPlan.Family> families, Construction construction, Cost proof,
                Readiness readiness, String scope) {
        Plan {
            if (version != 1 || families.size() > 16 || families.size() < 3 || construction.candidatesPerSlot() != 4
                || construction.slots() != 6 || construction.exploreSlot() < 0 || construction.exploreSlot() >= construction.slots()
                || construction.panelDiscovery() != 6 || construction.panelChallenge() != 16 || construction.evaluationWork() != 40000
                || proof.work() != 384 || proof.investigationsPerContextArm() != 12 || proof.nativeMillis() != 8000
                || readiness.rankingTrain() != 100 || readiness.rankingValidation() != 30 || readiness.developmentEpochs() != 4
                || families.stream().map(ObservationPlan.Family::id).distinct().count() != families.size()) {
                throw new IllegalArgumentException("Invalid bounded behavior study");
            }
        }
    }

    record Slot(int id, int selected, boolean exploration, List<BehaviorOperation.Candidate> candidates, LeanVerifier.Outcome receipt) {}
    record Stress(List<List<Term>> inputs, List<ObservationFrontier.Comparison> observations, String status, int work) {}
    record Surface(int scope, String behaviorClass, ObservationFrontier.Candidate candidate, Stress stress) {}
    record Prefix(String kind, List<TypedStudy.Admission> declarations, List<Slot> operations,
                  List<ObservationFrontier.Evidence> evidence, List<Surface> surfaces, long elapsedNanos) {}
    record World(ObservationPlan.Family family, Prefix reference, Prefix behavioral) {}
    record Menu(String arm, int scope, int band, List<Surface> options) {}
    record Enrollment(int family, String role, String source, List<Menu> menus, Map<String,Integer> excluded) {}
    record Seal(String engine, String profile, String reference, String exposure, List<Enrollment> worlds,
                Map<String,Integer> prospectiveCompetition, int crossRoleTargets, int crossRoleOperations,
                boolean scientificCollectionReady, boolean testOutcomesOpened) {}

    static void prepare(Path output, Path profile, Path reference, Path exposure) throws IOException, InterruptedException {
        var plan = JsonFiles.JSON.readValue(profile.toFile(), Plan.class);
        var ref = JsonFiles.JSON.readValue(reference.toFile(), ObservationPlan.class);
        var registry = JsonFiles.JSON.readValue(exposure.toFile(), ObservationStudy.Registry.class);
        if (registry.version() != 1 || registry.sources().isEmpty()) throw new IOException("Missing exposure registration");
        for (var entry : registry.sources().entrySet()) {
            if (!Curriculum.sha(Path.of(entry.getKey())).equals(entry.getValue())) throw new IOException("Historical exposure changed");
        }
        Files.createDirectory(output);
        Files.copy(profile, output.resolve("profile.json"));
        Files.copy(reference, output.resolve("reference.json"));
        Files.copy(exposure, output.resolve("exposure.json"));
        var verifier = ObservationStudy.verifier();
        var worlds = new ArrayList<World>();
        for (var family : plan.families()) {
            var dir = Files.createDirectory(output.resolve("world-" + family.id()));
            var world = new World(family, construct(Files.createDirectory(dir.resolve("reference")), family, false, plan, ref.generation(), verifier),
                construct(Files.createDirectory(dir.resolve("behavioral")), family, true, plan, ref.generation(), verifier));
            worlds.add(world);
            JsonFiles.write(dir.resolve("world.json"), world);
        }
        var seal = screen(output, plan, registry, worlds);
        JsonFiles.write(output.resolve("seal.json"), seal);
    }

    private static ObservationPlan.Generation panelPlan(ObservationPlan.Generation g, Construction c) {
        return new ObservationPlan.Generation(g.nodes(), g.depth(), g.calls(), g.maxVariables(), g.terms(), g.perRootPerSize(),
            g.generationWork(), g.recursionDepth(), g.valueNodes(), g.cacheEntries(), g.evaluationWork(), g.valueDepth(), 24,
            c.panelDiscovery(), c.panelChallenge(), g.representatives(), g.pairs(), g.offers(), g.frontierMillis());
    }

    private static Prefix construct(Path output, ObservationPlan.Family family, boolean behavioral, Plan plan,
                                    ObservationPlan.Generation generation, LeanVerifier verifier) throws IOException, InterruptedException {
        long start = System.nanoTime();
        var corpus = new Corpus(verifier);
        var admissions = new ArrayList<TypedStudy.Admission>();
        var slots = new ArrayList<Slot>();
        var accepted = new ArrayList<BehaviorOperation.Fingerprint>();
        var identities = new HashSet<String>();
        var panelPlan = panelPlan(generation, plan.construction());
        admit(output, corpus, admissions, 100, ObservationLineage.carrier(family.lower(), U));
        admit(output, corpus, admissions, 101, ObservationLineage.carrier(family.upper(), 100));
        for (int i = 0; i < plan.construction().slots(); i++) {
            int id = 110 + i;
            var ctx = new Context(corpus.concepts());
            var drafted = BehaviorOperation.propose(ctx, i, family.seed(), plan.construction().candidatesPerSlot());
            var panel = ObservationFrontier.inputs(ctx, drafted.getFirst().inputs(), family.seed(), panelPlan,
                new ObservationalTerms.Budget(30000, () -> false), true);
            var candidates = new ArrayList<BehaviorOperation.Candidate>();
            for (var op : drafted) {
                ctx.validate(op);
                var definitions = new ArrayList<>(corpus.concepts());
                definitions.add(new Concept.Proposal(id, op, List.of()));
                var probe = new Context(definitions);
                String key = new ResearchIdentity(probe).symbol(id);
                var fingerprint = BehaviorOperation.measure(probe, id, op, panel, plan.construction().evaluationWork());
                candidates.add(new BehaviorOperation.Candidate(key, op, fingerprint, BehaviorOperation.novelty(fingerprint, accepted),
                    !identities.contains(key)));
            }
            int picked = behavioral ? select(candidates, i == plan.construction().exploreSlot()) : 0;
            var chosen = candidates.get(picked);
            var receipt = admit(output, corpus, admissions, id, chosen.operation());
            slots.add(new Slot(id, picked, behavioral && i == plan.construction().exploreSlot(), List.copyOf(candidates), receipt));
            identities.add(chosen.key());
            accepted.add(chosen.fingerprint());
        }
        verifier.recheck(output.resolve("recheck"), ObservationStudy.declarations(admissions), 8000);
        var context = new Context(corpus.concepts());
        var evidence = new ArrayList<ObservationFrontier.Evidence>();
        var surfaces = new ArrayList<Surface>();
        var scopes = List.of(List.of(100), List.of(101), List.of(100, 100), List.of(101, 101), List.of(100, 101));
        for (int i = 0; i < scopes.size(); i++) {
            long seed = family.seed() ^ ((long) i << 20);
            var scope = scopes.get(i);
            var record = ObservationFrontier.generate("B", context, scope, seed, generation);
            evidence.add(record);
            var challengers = ObservationFrontier.inputs(context, scope, seed ^ 0x640643L, panelPlan,
                new ObservationalTerms.Budget(30000, () -> false), true).challenge().stream()
                .filter(row -> !record.inputs().discovery().contains(row) && !record.inputs().challenge().contains(row)).toList();
            var budget = new ObservationalTerms.Budget(plan.construction().evaluationWork(), () -> false);
            var eval = new ObservationalEvaluator(context, 40, 96, 4096, budget);
            for (var candidate : record.candidates()) {
                if (!Set.of("PLAUSIBLE", "PLAUSIBLE_OUTSIDE_MENU").contains(candidate.status())) continue;
                var values = candidate.observations().stream().filter(o -> o.panel().equals("discovery"))
                    .map(ObservationFrontier.Comparison::left).toList();
                String behaviorClass = Experiment.digest(scope + "/" + context.type(candidate.statement().goal().left(), scope) + "/" + values);
                surfaces.add(new Surface(i, behaviorClass, candidate, stress(candidate, challengers, eval, budget)));
            }
        }
        return new Prefix(behavioral ? "behavioral" : "reference", List.copyOf(admissions), List.copyOf(slots),
            List.copyOf(evidence), List.copyOf(surfaces), System.nanoTime() - start);
    }

    static int select(List<BehaviorOperation.Candidate> candidates, boolean exploration) {
        var eligible = java.util.stream.IntStream.range(0, candidates.size()).filter(i -> candidates.get(i).structuralNew());
        if (exploration) return eligible.filter(i -> i != 0).findFirst().orElse(0);
        return eligible.boxed().max(Comparator.<Integer>comparingInt(i -> candidates.get(i).novelty())
            .thenComparingInt(i -> candidates.get(i).fingerprint().descriptor().distinctOutputs()).thenComparingInt(i -> -i)).orElse(0);
    }

    private static Stress stress(ObservationFrontier.Candidate candidate, List<List<Term>> tuples, ObservationalEvaluator eval,
                                 ObservationalTerms.Budget budget) {
        int start = budget.work();
        var log = new ArrayList<ObservationFrontier.Comparison>();
        String result = tuples.isEmpty() ? "NO_ADDITIONAL_INPUTS" : "AGREES";
        for (int i = 0; i < tuples.size(); i++) {
            var left = eval.evaluate(candidate.statement().goal().left(), tuples.get(i));
            var right = eval.evaluate(candidate.statement().goal().right(), tuples.get(i));
            log.add(new ObservationFrontier.Comparison("stress", i, left == null ? null : left.term(), right == null ? null : right.term()));
            if (left == null || right == null) { result = "UNKNOWN"; break; }
            if (!left.equals(right)) { result = "COUNTEREXAMPLE"; break; }
        }
        return new Stress(tuples, List.copyOf(log), result, budget.work() - start);
    }

    private static LeanVerifier.Outcome admit(Path output, Corpus corpus, List<TypedStudy.Admission> admissions, int id,
                                               Concept.Shape shape) throws IOException, InterruptedException {
        var proposal = new Concept.Proposal(id, shape, List.of());
        var receipt = corpus.submit(proposal, output.resolve(proposal.name()), 8000);
        if (receipt.decision().status() != LeanVerifier.Status.VERIFIED) throw new IOException("Unverified construction at " + output);
        admissions.add(new TypedStudy.Admission(proposal, receipt.decision()));
        return receipt;
    }

    private static Seal screen(Path output, Plan plan, ObservationStudy.Registry registry, List<World> worlds) throws IOException {
        var targets = new HashMap<String,Set<String>>();
        var operationRoles = new HashMap<String,Set<String>>();
        for (var world : worlds) for (var prefix : List.of(world.reference(), world.behavioral())) {
            for (var item : prefix.surfaces()) add(targets, item.candidate().key(), world.family().role());
            for (var slot : prefix.operations()) add(operationRoles, slot.candidates().get(slot.selected()).key(), world.family().role());
        }
        var enrollment = new ArrayList<Enrollment>();
        var competition = new TreeMap<String,Integer>();
        var history = Set.copyOf(registry.historical());
        var risks = Set.copyOf(registry.curriculumRisks());
        for (var world : worlds) {
            var menus = new ArrayList<Menu>();
            var excluded = new TreeMap<String,Integer>();
            for (String arm : List.of("A", "B", "C", "D")) {
                var prefix = arm.equals("A") || arm.equals("C") ? world.reference() : world.behavioral();
                var pool = new LinkedHashMap<String,Surface>();
                for (var surface : prefix.surfaces()) {
                    var c = surface.candidate();
                    if (history.contains(c.key()) || risks.contains(c.risk())) excluded.merge(arm + "/historical", 1, Integer::sum);
                    else if (targets.get(c.key()).size() > 1) excluded.merge(arm + "/role-target", 1, Integer::sum);
                    else if (c.operations().stream().anyMatch(op -> operationRoles.get(op).size() > 1)) excluded.merge(arm + "/role-operation", 1, Integer::sum);
                    else if (surface.stress().status().equals("UNKNOWN") || surface.stress().status().equals("COUNTEREXAMPLE")) {
                        excluded.merge(arm + "/" + surface.stress().status(), 1, Integer::sum);
                    } else if (arm.equals("A") || arm.equals("B")) {
                        if (c.status().equals("PLAUSIBLE") && pool.putIfAbsent(c.key(), surface) != null) excluded.merge(arm + "/repeat", 1, Integer::sum);
                    } else if (pool.putIfAbsent(c.key(), surface) != null) excluded.merge(arm + "/repeat", 1, Integer::sum);
                }
                if (arm.equals("C") || arm.equals("D")) menus.add(new Menu(arm, 0, 0, balanced(List.copyOf(pool.values()), 12)));
                else for (int i = 0; i < 5; i++) for (int j = 0; j < 4; j++) {
                    final int scope = i, band = j;
                    menus.add(new Menu(arm, i, j, pool.values().stream().filter(s -> s.scope() == scope && s.candidate().band() == band).toList()));
                }
            }
            menus.stream().filter(m -> m.options().size() >= 2).forEach(m -> competition.merge(world.family().role() + "/" + m.arm(), 1, Integer::sum));
            enrollment.add(new Enrollment(world.family().id(), world.family().role(),
                Curriculum.sha(output.resolve("world-" + world.family().id()).resolve("world.json")), List.copyOf(menus), excluded));
        }
        boolean eligible = plan.families().stream().filter(f -> f.role().equals("validation")).count() >= plan.readiness().validationGroups()
            && plan.families().stream().filter(f -> f.role().equals("test")).count() >= plan.readiness().testGroups();
        return new Seal(Experiment.engineHash(), Curriculum.sha(output.resolve("profile.json")), Curriculum.sha(output.resolve("reference.json")),
            Curriculum.sha(output.resolve("exposure.json")), List.copyOf(enrollment), competition, overlaps(targets), overlaps(operationRoles),
            eligible, false);
    }

    static List<Surface> balanced(List<Surface> options, int cap) {
        var remaining = new ArrayList<>(options);
        var chosen = new ArrayList<Surface>();
        var classes = new HashMap<String,Integer>();
        var operations = new HashMap<String,Integer>();
        var scopes = new HashMap<Integer,Integer>();
        while (chosen.size() < cap && !remaining.isEmpty()) {
            var next = remaining.stream().min(Comparator.<Surface>comparingInt(s -> classes.getOrDefault(s.behaviorClass(), 0))
                .thenComparingInt(s -> scopes.getOrDefault(s.scope(), 0))
                .thenComparingInt(s -> s.candidate().operations().stream().mapToInt(op -> operations.getOrDefault(op, 0)).sum())
                .thenComparingInt(s -> s.candidate().nodes())
                .thenComparing(Comparator.comparingInt((Surface s) -> s.candidate().diversity()).reversed())
                .thenComparing(s -> s.candidate().key())).orElseThrow();
            chosen.add(next);
            remaining.remove(next);
            classes.merge(next.behaviorClass(), 1, Integer::sum);
            scopes.merge(next.scope(), 1, Integer::sum);
            next.candidate().operations().forEach(op -> operations.merge(op, 1, Integer::sum));
        }
        return List.copyOf(chosen);
    }

    static void investigate(Path output, Path prepared, int family) throws IOException, InterruptedException {
        var plan = JsonFiles.JSON.readValue(prepared.resolve("profile.json").toFile(), Plan.class);
        var seal = JsonFiles.JSON.readValue(prepared.resolve("seal.json").toFile(), Seal.class);
        var worldSpec = plan.families().stream().filter(f -> f.id() == family).findFirst().orElseThrow();
        if (worldSpec.role().equals("test") || seal.testOutcomesOpened()) throw new IOException("Reserved behavior-study outcomes remain sealed");
        if (!seal.engine().equals(Experiment.engineHash()) || !seal.profile().equals(Curriculum.sha(prepared.resolve("profile.json")))
            || !seal.reference().equals(Curriculum.sha(prepared.resolve("reference.json")))
            || !seal.exposure().equals(Curriculum.sha(prepared.resolve("exposure.json")))) throw new IOException("Changed behavioral seal");
        var enrollment = seal.worlds().stream().filter(e -> e.family() == family).findFirst().orElseThrow();
        var source = prepared.resolve("world-" + family).resolve("world.json");
        if (!enrollment.role().equals(worldSpec.role()) || !enrollment.source().equals(Curriculum.sha(source))) throw new IOException("Changed world");
        var world = JsonFiles.JSON.readValue(source.toFile(), World.class);
        if (!worldSpec.equals(world.family())) throw new IOException("Mismatched family");
        long start = System.nanoTime();
        Files.createDirectory(output);
        var verifier = ObservationStudy.verifier();
        for (var prefix : List.of(world.reference(), world.behavioral())) {
            verifier.recheck(output.resolve("recheck-" + prefix.kind()), ObservationStudy.declarations(prefix.declarations()), 8000);
        }
        var out = new ArrayList<ObservationStudy.Frontier>();
        for (String arm : List.of("A", "B", "C", "D")) {
            var prefix = arm.equals("A") || arm.equals("C") ? world.reference() : world.behavioral();
            var ctx = new Context(prefix.declarations().stream().map(TypedStudy.Admission::declaration).toList());
            var declarations = ObservationStudy.declarations(prefix.declarations());
            var menus = enrollment.menus().stream().filter(m -> m.arm().equals(arm)).toList();
            int n = menus.stream().mapToInt(menu -> menu.options().size()).sum();
            int limit = Math.min(n, plan.proof().investigationsPerContextArm());
            var slots = new ArrayList<>(java.util.stream.IntStream.range(0, n).boxed().toList());
            Collections.shuffle(slots, new Random(plan.proof().salt() ^ family ^ arm.hashCode()));
            Set<Integer> selected = Set.copyOf(slots.subList(0, limit));
            int at = 0;
            for (var menu : menus) {
                var chance = new ArrayList<ResearchFrontier.Chance>();
                for (int i = 0; i < menu.options().size(); i++) chance.add(new ResearchFrontier.Chance(limit, n, selected.contains(at++)));
                var available = menu.options().stream().map(Surface::candidate).toList();
                out.add(ObservationStudy.investigateMenu(output, available, available.size(), menu.scope(), menu.band(), arm, List.of(),
                    0, declarations, ctx, verifier, new ObservationPlan.Investigation(384, 8000, 5, 5, plan.proof().salt()), chance));
            }
        }
        JsonFiles.write(output.resolve("results.json"), Map.of("family", family, "role", worldSpec.role(), "source", enrollment.source(),
            "elapsedNanos", System.nanoTime() - start, "frontiers", out, "productionPromotion", false));
    }

    private static void add(Map<String,Set<String>> roles, String key, String role) {
        roles.computeIfAbsent(key, ignored -> new HashSet<>()).add(role);
    }

    private static int overlaps(Map<String,Set<String>> roles) {
        return (int) roles.values().stream().filter(set -> set.size() > 1).count();
    }

    private BehaviorStudy() {}
}
