package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static genesis.Typed.*;

/** Separate preparation and formal-investigation phases for the observational generator. */
final class ObservationStudy {
    record Registry(int version, List<String> historical, List<String> curriculumRisks, Map<String,String> sources) {}
    record Registration(int version, String profile, String registry, String engine, String foundation, String auditor, String lean) {}
    record Lineage(int id, String stage, String key, List<String> parents, boolean composition, LeanVerifier.Outcome receipt) {}
    record World(ObservationPlan.Family family, List<TypedStudy.Admission> declarations, int baseSize, List<Lineage> lineages,
                 LeanVerifier.Batch recheck, List<ObservationFrontier.Evidence> evidence) {}
    record Screening(int scope, String arm, int band, String target, List<String> reasons) {}
    record Enrollment(int family, String role, String sha256, List<Screening> screening) {}
    record Seal(int version, String registration, List<Enrollment> worlds, int sharedTargetKeys, int sharedOperationKeys,
                Map<String,Integer> prospectiveCompetition, Map<String,Integer> prospectiveTargetKeys,
                boolean scientificCollectionReady, boolean testOutcomesOpened) {}
    record Formal(String outcome, String method, int proofWork, long searchNanos, InductionStudy.Check check, List<String> retrieval) {
        Formal verified(Map<String,LeanVerifier.Decision> decisions) {
            var actual = check.verified(decisions);
            return new Formal(actual.outcome(), method, proofWork, searchNanos, actual, retrieval);
        }
    }
    record Offer(String key, int index, int nodes, int diversity, int interest, List<String> operations,
                 ResearchFrontier.Chance probability, String inputFile, String inputSha256, Formal formal) {}
    record Frontier(int scope, String arm, int band, List<Integer> binders, int offered, int quarantined, List<Offer> offers,
                    long sharedFilterNanos, long featureNanos, long elapsedNanos, InductionStudy.Batch nativeCheck) {}
    record Results(int family, String role, String source, List<Frontier> frontiers, boolean productionPromotion) {}

    static Seal prepare(Path output, Path profile, Path exposure) throws IOException, InterruptedException {
        var plan = JsonFiles.JSON.readValue(profile.toFile(), ObservationPlan.class);
        var registry = JsonFiles.JSON.readValue(exposure.toFile(), Registry.class);
        if (registry.version() != 1 || registry.sources().isEmpty()) throw new IOException("Missing exposure registration");
        for (var entry : registry.sources().entrySet()) {
            if (!Curriculum.sha(Path.of(entry.getKey())).equals(entry.getValue())) throw new IOException("Exposure source changed");
        }
        Files.createDirectory(output);
        Files.copy(profile, output.resolve("profile.json"));
        Files.copy(exposure, output.resolve("exposure.json"));
        var verifier = verifier();
        var registration = new Registration(1, Curriculum.sha(profile), Curriculum.sha(exposure), Experiment.engineHash(),
            Curriculum.sha(Path.of("lean/Foundation.lean")), Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")), verifier.binaryHash());
        JsonFiles.write(output.resolve("registration.json"), registration);
        var worlds = new ArrayList<World>();
        for (var family : plan.families()) {
            var dir = Files.createDirectory(output.resolve("world-" + family.id()));
            var world = construct(dir, family, plan.generation(), verifier);
            JsonFiles.write(dir.resolve("world.json"), world);
            worlds.add(world);
        }
        var seal = screen(output, plan, registry, worlds);
        JsonFiles.write(output.resolve("target-seal.json"), seal);
        return seal;
    }

    private static World construct(Path directory, ObservationPlan.Family family, ObservationPlan.Generation generation,
                                   LeanVerifier verifier) throws IOException, InterruptedException {
        var corpus = new Corpus(verifier);
        var admissions = new ArrayList<TypedStudy.Admission>();
        var lineages = new ArrayList<Lineage>();
        var keys = new HashSet<String>();
        admit(directory, corpus, admissions, ObservationLineage.LOWER, ObservationLineage.carrier(family.lower(), U));
        admit(directory, corpus, admissions, ObservationLineage.UPPER, ObservationLineage.carrier(family.upper(), ObservationLineage.LOWER));
        for (int i = 0; i < ObservationLineage.BASE_OPERATIONS; i++) {
            var base = new Context(corpus.concepts());
            register(directory, corpus, admissions, lineages, keys, 110 + i, ObservationLineage.base(base, i, family.seed()), "BASE");
        }
        int baseSize = admissions.size();
        var base = new Context(corpus.concepts());
        for (int i = 0; i < 5; i++) {
            var context = new Context(corpus.concepts());
            register(directory, corpus, admissions, lineages, keys, 120 + i, ObservationLineage.compose(context, i, family.seed()), "COMPOSED");
        }
        var rich = new Context(corpus.concepts());
        var recheck = verifier.recheck(directory.resolve("context"), declarations(admissions), 8000);
        var scopes = List.of(List.of(ObservationLineage.LOWER), List.of(ObservationLineage.UPPER),
            List.of(ObservationLineage.LOWER, ObservationLineage.LOWER), List.of(ObservationLineage.UPPER, ObservationLineage.UPPER),
            List.of(ObservationLineage.LOWER, ObservationLineage.UPPER));
        var generated = new ArrayList<ObservationFrontier.Evidence>();
        for (int i = 0; i < scopes.size(); i++) {
            var scope = scopes.get(i);
            long seed = family.seed() ^ ((long) i << 20);
            generated.add(ObservationFrontier.generate("A", base, scope, seed, generation));
            generated.add(ObservationFrontier.generate("B", base, scope, seed, generation));
            generated.add(ObservationFrontier.generate("C", rich, scope, seed, generation));
        }
        return new World(family, List.copyOf(admissions), baseSize, List.copyOf(lineages), recheck, List.copyOf(generated));
    }

    private static void register(Path directory, Corpus corpus, List<TypedStudy.Admission> admissions, List<Lineage> lineages,
                                 Set<String> keys, int id, Operation operation, String stage) throws IOException, InterruptedException {
        var proposal = new Concept.Proposal(id, operation, List.of());
        new Context(corpus.concepts()).validate(operation);
        var extended = new ArrayList<>(corpus.concepts());
        extended.add(proposal);
        var identity = new ResearchIdentity(new Context(extended));
        String key = identity.symbol(id);
        var parents = (operation.body() == null ? operation.branches().stream() : java.util.stream.Stream.of(operation.body()))
            .flatMap(term -> ObservationalTerms.references(term).stream()).distinct().map(identity::symbol).sorted().toList();
        var receipt = keys.add(key) ? admit(directory, corpus, admissions, id, operation) : null;
        lineages.add(new Lineage(id, stage, key, parents, operation.body() != null, receipt));
    }

    private static LeanVerifier.Outcome admit(Path directory, Corpus corpus, List<TypedStudy.Admission> admissions,
                                                int id, Concept.Shape shape) throws IOException, InterruptedException {
        var proposal = new Concept.Proposal(id, shape, List.of());
        new Context(corpus.concepts()).validate(shape);
        var receipt = corpus.submit(proposal, directory.resolve(proposal.name()), 8000);
        if (receipt.decision().status() != LeanVerifier.Status.VERIFIED) {
            throw new IOException("Construction failed independent verification at " + directory.resolve(proposal.name()));
        }
        admissions.add(new TypedStudy.Admission(proposal, receipt.decision()));
        return receipt;
    }

    private static Seal screen(Path dir, ObservationPlan plan, Registry registry, List<World> worlds) throws IOException {
        var targetRoles = new HashMap<String,Set<String>>();
        var operationRoles = new HashMap<String,Set<String>>();
        for (var world : worlds) {
            String role = world.family().role();
            world.lineages().stream().filter(line -> line.receipt() != null).forEach(line -> add(operationRoles, line.key(), role));
            world.evidence().stream().flatMap(e -> e.candidates().stream()).filter(ObservationStudy::plausible)
                .forEach(candidate -> add(targetRoles, candidate.key(), role));
        }
        var historical = Set.copyOf(registry.historical());
        var oldRisks = Set.copyOf(registry.curriculumRisks());
        var overlap = new ArrayList<Enrollment>();
        var competitions = new TreeMap<String,Integer>();
        var keys = new TreeMap<String,Set<String>>();
        for (var world : worlds) {
            var rows = new ArrayList<Screening>();
            for (int i = 0; i < world.evidence().size(); i++) {
                var evidence = world.evidence().get(i);
                var count = new int[4];
                for (var candidate : evidence.candidates()) {
                    if (!candidate.status().equals("PLAUSIBLE")) continue;
                    var reasons = new ArrayList<String>();
                    if (historical.contains(candidate.key()) || oldRisks.contains(candidate.risk())) reasons.add("historical-exposure");
                    if (targetRoles.get(candidate.key()).size() > 1) reasons.add("cross-role-target");
                    if (candidate.operations().stream().anyMatch(key -> operationRoles.get(key).size() > 1)) reasons.add("cross-role-operation");
                    if (reasons.isEmpty()) {
                        count[candidate.band()]++;
                        add(keys, world.family().role() + "/" + evidence.arm(), candidate.key());
                    }
                    rows.add(new Screening(i / 3, evidence.arm(), candidate.band(), candidate.key(), List.copyOf(reasons)));
                }
                for (int band : count) if (band >= 2) competitions.merge(world.family().role() + "/" + evidence.arm(), 1, Integer::sum);
            }
            overlap.add(new Enrollment(world.family().id(), world.family().role(),
                Curriculum.sha(dir.resolve("world-" + world.family().id()).resolve("world.json")), List.copyOf(rows)));
        }
        var sizes = new TreeMap<String,Integer>();
        keys.forEach((role, values) -> sizes.put(role, values.size()));
        boolean plausibleScale = competitions.getOrDefault("train/C", 0) >= plan.readiness().train()
            && competitions.getOrDefault("validation/C", 0) >= plan.readiness().validation()
            && sizes.getOrDefault("train/C", 0) >= plan.readiness().distinctTrain()
            && sizes.getOrDefault("validation/C", 0) >= plan.readiness().distinctValidation();
        return new Seal(1, Curriculum.sha(dir.resolve("registration.json")), List.copyOf(overlap),
            (int) targetRoles.values().stream().filter(roles -> roles.size() > 1).count(),
            (int) operationRoles.values().stream().filter(roles -> roles.size() > 1).count(),
            competitions, sizes, plausibleScale, false);
    }

    private static boolean plausible(ObservationFrontier.Candidate c) {
        return c.status().equals("PLAUSIBLE") || c.status().equals("PLAUSIBLE_OUTSIDE_MENU");
    }

    private static void add(Map<String,Set<String>> map, String key, String value) {
        map.computeIfAbsent(key, unused -> new TreeSet<>()).add(value);
    }

    static int investigate(Path output, Path prepared, int family) throws IOException, InterruptedException {
        var seal = JsonFiles.JSON.readValue(prepared.resolve("target-seal.json").toFile(), Seal.class);
        var registration = JsonFiles.JSON.readValue(prepared.resolve("registration.json").toFile(), Registration.class);
        var plan = JsonFiles.JSON.readValue(prepared.resolve("profile.json").toFile(), ObservationPlan.class);
        if (seal.version() != 1 || seal.testOutcomesOpened() || registration.version() != 1
            || !seal.registration().equals(Curriculum.sha(prepared.resolve("registration.json")))
            || !registration.profile().equals(Curriculum.sha(prepared.resolve("profile.json")))
            || !registration.registry().equals(Curriculum.sha(prepared.resolve("exposure.json")))
            || !registration.engine().equals(Experiment.engineHash())) throw new IOException("Observational seal changed");
        var enrollment = seal.worlds().stream().filter(row -> row.family() == family).findFirst().orElseThrow();
        var role = plan.families().stream().filter(spec -> spec.id() == family).findFirst().orElseThrow();
        if (!role.role().equals(enrollment.role()) || !Set.of("train", "validation").contains(role.role())) {
            throw new IOException("Reserved observational outcomes remain sealed");
        }
        Path source = prepared.resolve("world-" + family).resolve("world.json");
        if (!enrollment.sha256().equals(Curriculum.sha(source))) throw new IOException("Observation surface changed");
        var world = JsonFiles.JSON.readValue(source.toFile(), World.class);
        if (!world.family().equals(role)) throw new IOException("Construction family does not match the registration");
        var verifier = verifier();
        if (!registration.lean().equals(verifier.binaryHash())
            || !registration.foundation().equals(Curriculum.sha(Path.of("lean/Foundation.lean")))
            || !registration.auditor().equals(Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")))) {
            throw new IOException("Observational verification environment changed");
        }
        Files.createDirectory(output);
        var full = declarations(world.declarations());
        var base = declarations(world.declarations().subList(0, world.baseSize()));
        verifier.recheck(output.resolve("context-full"), full, plan.investigation().nativeMillis());
        verifier.recheck(output.resolve("context-base"), base, plan.investigation().nativeMillis());
        var frontiers = new ArrayList<Frontier>();
        for (int i = 0; i < world.evidence().size(); i++) {
            var evidence = world.evidence().get(i);
            boolean rich = evidence.arm().equals("C");
            var prefix = rich ? full : base;
            var admitted = world.declarations().subList(0, rich ? world.declarations().size() : world.baseSize());
            var context = new Context(admitted.stream().map(TypedStudy.Admission::declaration).toList());
            for (int band = 0; band < 4; band++) {
                final int complexity = band;
                final int scope = i / 3;
                var candidates = evidence.candidates().stream().filter(c -> c.status().equals("PLAUSIBLE") && c.band() == complexity).toList();
                var screened = enrollment.screening().stream().filter(row -> row.scope() == scope && row.arm().equals(evidence.arm())
                    && row.band() == complexity && row.reasons().isEmpty()).map(Screening::target).collect(java.util.stream.Collectors.toSet());
                var available = candidates.stream().filter(c -> screened.contains(c.key())).toList();
                var frontier = investigateFrontier(output, available, candidates.size(), scope, band, evidence, prefix,
                    context, verifier, plan.investigation(), world.family().seed());
                frontiers.add(frontier);
            }
        }
        var result = new Results(family, enrollment.role(), enrollment.sha256(), List.copyOf(frontiers), false);
        JsonFiles.write(output.resolve("results.json"), result);
        return frontiers.stream().mapToInt(f -> f.offers().size()).sum();
    }

    private static Frontier investigateFrontier(Path output, List<ObservationFrontier.Candidate> available, int offered,
                                                int scope, int band, ObservationFrontier.Evidence evidence,
                                                List<LeanVerifier.Declaration> prefix, Context context, LeanVerifier verifier,
                                                ObservationPlan.Investigation plan, long seed) throws IOException, InterruptedException {
        var decisions = ResearchFrontier.sample(java.util.Collections.nCopies(available.size(), true), plan.exhaustiveThrough(),
            plan.sampleAbove(), plan.salt(), seed ^ ((long) scope << 20) ^ ((long) band << 10) ^ evidence.arm().hashCode());
        return investigateMenu(output, available, offered, scope, band, evidence.arm(), evidence.scope(),
            evidence.generationNanos() + evidence.evaluationNanos(), prefix, context, verifier, plan, decisions);
    }

    static Frontier investigateMenu(Path output, List<ObservationFrontier.Candidate> available, int offered, int scope,
                                    int band, String arm, List<Integer> binders, long filters,
                                    List<LeanVerifier.Declaration> prefix, Context context, LeanVerifier verifier,
                                    ObservationPlan.Investigation plan, List<ResearchFrontier.Chance> decisions)
            throws IOException, InterruptedException {
        long start = System.nanoTime();
        var records = new ArrayList<Offer>();
        var certificates = new ArrayList<LeanVerifier.Declaration>();
        String label = "%s-%d-%d".formatted(arm, scope, band);
        var directory = available.isEmpty() ? null : Files.createDirectory(output.resolve(label));
        long features = 0;
        for (int i = 0; i < available.size(); i++) {
            var candidate = available.get(i);
            var statement = candidate.statement();
            long preparing = System.nanoTime();
            var world = new MultiGoalProof(context, statement, 64);
            var initial = world.initial();
            var graph = InductionGraph.make(world, initial, world.offer(initial, new ProofEnvironment.Work(1)), plan.proofWork());
            int interest = Interest.score(new Interest.Signals(candidate.operations().size(), Math.max(0, candidate.operations().size() - 1),
                1, statement.sorts().size(), 0, Math.abs(nodes(statement.goal().left()) - nodes(statement.goal().right())),
                candidate.nodes(), List.of()), Interest.Weights.defaults());
            var input = new ResearchFrontier.Inputs(true, candidate.nodes(), statement.sorts().size(), statement.premises().size(),
                candidate.operations().size(), interest, plan.proofWork(), 4096, 32, graph, List.of());
            String filename = "input-%02d.json".formatted(i);
            var path = directory.resolve(filename);
            JsonFiles.write(path, input);
            String digest = Curriculum.sha(path);
            features += System.nanoTime() - preparing;
            var probability = decisions.get(i);
            Formal formal = probability.observed() ? proof(context, statement, plan, certificates)
                : new Formal("UNEXECUTED", "unexecuted", 0, 0, new InductionStudy.Check(null, "UNEXECUTED", List.of()), List.of());
            records.add(new Offer(candidate.key(), i, candidate.nodes(), candidate.diversity(), interest, candidate.operations(),
                probability, filename, digest, formal));
        }
        var checked = new InductionStudy.Batch(null, Map.of(), null);
        if (!certificates.isEmpty()) {
            try {
                var nativeResult = verifier.checkExercises(directory.resolve("certificates"), prefix, certificates, plan.nativeMillis());
                checked = new InductionStudy.Batch(nativeResult.batch(), nativeResult.roots(), null);
            } catch (IOException failure) {
                checked = new InductionStudy.Batch(null, Map.of(), failure.getMessage());
            }
        }
        var checks = checked.decisions();
        return new Frontier(scope, arm, band, binders, offered, offered - available.size(),
            records.stream().map(r -> new Offer(r.key(), r.index(), r.nodes(), r.diversity(), r.interest(), r.operations(), r.probability(),
                r.inputFile(), r.inputSha256(), r.formal().verified(checks))).toList(),
            filters, features, System.nanoTime() - start, checked);
    }

    private static Formal proof(Context context, Statement statement, ObservationPlan.Investigation plan,
                                List<LeanVerifier.Declaration> certificates) {
        long start = System.nanoTime();
        // Same typed prover and effort cap for all arms. The observational panel never enters proof search.
        var result = new TypedProofSearch(context, plan.proofWork(), () -> false, true).prove(statement);
        long elapsed = System.nanoTime() - start;
        var check = InductionStudy.candidate(statement, result.proof(), certificates);
        return new Formal(check.outcome(), result.method(), result.steps(), elapsed, check, result.retrieval());
    }

    static LeanVerifier verifier() throws IOException, InterruptedException {
        return new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean/StructuralAuditV2.lean")),
            Files.readString(Path.of("lean/Foundation.lean")), Config.defaults(0));
    }

    static List<LeanVerifier.Declaration> declarations(List<TypedStudy.Admission> entries) {
        return entries.stream().map(entry -> {
            var p = entry.declaration();
            return new LeanVerifier.Declaration("Genesis." + p.name(), p.kind(), Concept.lean(p), entry.audit());
        }).toList();
    }

    private ObservationStudy() {}
}
