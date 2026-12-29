package genesis;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static genesis.Typed.*;

/** Matched, isolated experiments for construction policies. No outcomes enter a reserved model input. */
final class GenerativeStudy {
    record Family(int id, String role, long seed, List<String> lower, List<String> upper) {}
    record Plan(int version, int attempts, int proofs, int wallMillis, int proofWork, int nativeMillis,
                int modelSeed, int bootstrapEpochs, int adaptEpochs, double threshold, List<Family> families) {
        Plan {
            if (version < 1 || version > 2 || attempts < 24 || attempts > 200
                || (version == 1 ? proofs != 12 : proofs != 30 && proofs != 40) || wallMillis < 8000 || wallMillis > 60000
                || proofWork != 384 || nativeMillis != 8000 || threshold != .20
                || bootstrapEpochs < 1 || bootstrapEpochs > 20 || adaptEpochs < 1 || adaptEpochs > 8
                || families.size() > 40 || families.stream().map(Family::id).distinct().count() != families.size()
                || families.stream().filter(f -> f.role().equals("adapt")).count() < 4
                || families.stream().filter(f -> f.role().equals("validation")).count() < 6
                || families.stream().filter(f -> f.role().equals("test")).count() < 12
                || families.stream().filter(f -> f.role().equals("trajectory")).count() < 4
                || families.stream().anyMatch(f -> !Set.of("adapt", "validation", "test", "trajectory").contains(f.role()))) {
                throw new IllegalArgumentException("Invalid generative protocol");
            }
        }
    }
    record World(Family family, List<TypedStudy.Admission> declarations, List<String> operations, List<String> supportTargets) {}
    record ArchivedResult(int family, String role, String source, long elapsedNanos,
                          List<ObservationStudy.Frontier> frontiers, boolean productionPromotion) {}
    record Exposure(Set<String> targets, Set<String> risks, Set<String> operations, Map<String,String> sources) {}
    record Seal(String engine, String learner, String plan, String reference, String exposure, String bootstrap,
                String nativeBinary, String auditor, String foundation, Map<Integer,String> worlds) {}
    record Attempt(int epoch, int index, List<Integer> trace, Integer mutationParent, Statement statement, String key, String outcome,
                   List<String> operations, Counterexample witness, int samples, int filterWork, int proofWork,
                   String method, List<String> retrieval, String nativeSource, LeanVerifier.Outcome verification,
                   long generationNanos, long filterNanos, long searchNanos, long nativeNanos) {}
    record Results(int family, String role, String policy, String snapshot, String checkpoint, String fullExposure,
                   long preprocessingNanos, long elapsedNanos, int nativeSubmissions, boolean wallExhausted, List<Attempt> attempts,
                   List<TypedStudy.Admission> discoveries) {}
    record Counterexample(String panel, int index, List<Term> inputs, Term left, Term right) {}
    record Verdict(String outcome, Counterexample witness, int samples, int work) {}
    private record Request(GenerativeGrammar.Input input, double uniform) {}
    private record Symbolic(List<Statement> statements, List<ObservationFrontier.Evidence> evidence) {}

    static void prepare(Path output, Path profile, Path learner, Path historical) throws IOException, InterruptedException {
        var plan = read(profile, Plan.class);
        var referencePath = historical.resolve("prepared/reference.json");
        var reference = read(referencePath, ObservationPlan.class);
        Files.createDirectory(output);
        Files.copy(profile, output.resolve("plan.json"));
        if (plan.version() == 1) Files.copy(referencePath, output.resolve("reference.json"));
        else {
            var g = reference.generation();
            var deep = new ObservationPlan.Generation(9, 5, 4, g.maxVariables(), g.terms(), g.perRootPerSize(),
                g.generationWork(), g.recursionDepth(), g.valueNodes(), g.cacheEntries(), g.evaluationWork(), g.valueDepth(),
                g.valuesPerSort(), g.discoveryInputs(), g.challengeInputs(), g.representatives(), g.pairs(), g.offers(), g.frontierMillis());
            reference = new ObservationPlan(reference.version(), reference.families(), deep, reference.investigation(), reference.readiness(),
                reference.scope(), reference.competition(), reference.identity(), reference.productionPromotion());
            JsonFiles.write(output.resolve("reference.json"), reference);
        }
        var sources = new TreeMap<String,String>();
        var archive = read(historical.resolve("exposure.json"), ObservationStudy.Registry.class);
        var targetKeys = new TreeSet<>(archive.historical());
        var operationKeys = new TreeSet<String>();
        var proofs = new ArrayList<GenerativeGrammar.Row>();
        var used = new HashSet<String>();
        var sourceRows = new ArrayList<Map<String,Object>>();
        track(historical.resolve("exposure.json"), sources);
        var checked = archiveHashes(historical.resolve("evidence.sha256"));
        track(historical.resolve("evidence.sha256"), sources);
        var priorPlan = read(historical.resolve("prepared/profile.json"), BehaviorStudy.Plan.class);
        for (var family : priorPlan.families()) {
            var path = historical.resolve("prepared/world-" + family.id() + "/world.json");
            authenticate(path, checked, sources);
            var prior = read(path, BehaviorStudy.World.class);
            for (var prefix : List.of(prior.reference(), prior.behavioral())) {
                prefix.surfaces().forEach(s -> targetKeys.add(s.candidate().key()));
                collectOperations(prefix.declarations(), operationKeys);
            }
            if (!family.role().equals("train")) continue;
            var results = historical.resolve("formal/" + family.id() + "/evidence/results.json");
            authenticate(results, checked, sources);
            var result = read(results, ArchivedResult.class);
            require(result.family() == family.id() && result.role().equals("train"), "Historical role mismatch");
            for (var menu : result.frontiers()) {
                var prefix = menu.arm().equals("A") || menu.arm().equals("C") ? prior.reference() : prior.behavioral();
                var context = context(prefix.declarations());
                var byKey = new HashMap<String,Statement>();
                prefix.surfaces().forEach(s -> byKey.put(s.candidate().key(), s.candidate().statement()));
                for (var offer : menu.offers()) {
                    if (!offer.formal().outcome().equals("VERIFIED") || !used.add(offer.key())) continue;
                    var batch = menu.nativeCheck();
                    require(batch.decisions().get(offer.formal().check().root()).status() == LeanVerifier.Status.VERIFIED,
                        "Historical statement missing its native verification");
                    var statement = byKey.get(offer.key());
                    require(statement != null && new ResearchIdentity(context).target(statement).equals(offer.key()), "Historical target changed");
                    appendDemo(proofs, sourceRows, context, reference.generation(), family.id(), offer.key(), statement, offer.formal().check().root());
                }
            }
        }
        // Historical v0.6.3 operation keys are read from construction-only records, including reservations.
        Path old = historical.resolveSibling("v063-observation");
        var oldHashes = archiveHashes(old.resolve("evidence.sha256"));
        track(old.resolve("evidence.sha256"), sources);
        for (var family : reference.families()) {
            var path = old.resolve("prepared-corrected/world-" + family.id() + "/world.json");
            authenticate(path, oldHashes, sources);
            var prior = read(path, ObservationStudy.World.class);
            collectOperations(prior.declarations(), operationKeys);
            prior.evidence().forEach(e -> e.candidates().forEach(c -> targetKeys.add(c.key())));
            if (!family.role().equals("train")) continue;
            var resultPath = old.resolve("formal/" + family.id() + "/evidence/results.json");
            authenticate(resultPath, oldHashes, sources);
            var results = read(resultPath, ObservationStudy.Results.class);
            require(results.family() == family.id() && results.role().equals("train"), "Historical role mismatch");
            for (var menu : results.frontiers()) {
                var entries = menu.arm().equals("C") ? prior.declarations() : prior.declarations().subList(0, prior.baseSize());
                var context = context(entries);
                var byKey = new HashMap<String,Statement>();
                for (var evidence : prior.evidence()) {
                    if (evidence.arm().equals(menu.arm())) evidence.candidates().forEach(c -> byKey.put(c.key(), c.statement()));
                }
                for (var offer : menu.offers()) {
                    if (!offer.formal().outcome().equals("VERIFIED") || !used.add(offer.key())) continue;
                    require(menu.nativeCheck().decisions().get(offer.formal().check().root()).status() == LeanVerifier.Status.VERIFIED,
                        "Historical statement missing its native verification");
                    var statement = byKey.get(offer.key());
                    require(statement != null && new ResearchIdentity(context).target(statement).equals(offer.key()), "Historical target changed");
                    appendDemo(proofs, sourceRows, context, reference.generation(), family.id(), offer.key(), statement, offer.formal().check().root());
                }
            }
        }
        if (plan.version() == 2) {
            var prior = historical.resolveSibling("v065-generation");
            var manifest = prior.resolve("evidence.sha256");
            var hashes = archiveHashes(manifest);
            track(manifest, sources);
            var generationPlan = read(prior.resolve("prepared/plan.json"), Plan.class);
            authenticate(prior.resolve("prepared/plan.json"), hashes, sources);
            authenticate(prior.resolve("evaluation-lock.json"), hashes, sources);
            for (var family : generationPlan.families()) {
                var oldWorld = prior.resolve("prepared/family-" + family.id() + "/world.json");
                authenticate(oldWorld, hashes, sources);
                var world = read(oldWorld, World.class);
                operationKeys.addAll(world.operations());
                targetKeys.addAll(world.supportTargets());
                for (String arm : family.role().equals("adapt") ? List.of("C") : List.of("A", "B", "C", "D", "E")) {
                    var path = prior.resolve("episodes/" + family.id() + "/" + arm + "/results.json");
                    authenticate(path, hashes, sources);
                    read(path, Results.class).attempts().stream().map(Attempt::key).filter(java.util.Objects::nonNull).forEach(targetKeys::add);
                }
            }
        }
        require(sourceRows.size() >= 48 && sourceRows.stream().map(s -> s.get("family")).distinct().count() >= 6,
            "Insufficient screened bootstrap evidence");
        var bootstrap = Files.createDirectory(output.resolve("bootstrap"));
        dataset(bootstrap, "bootstrap", proofs, sourceRows, sources);
        JsonFiles.write(output.resolve("exposure.json"), new Exposure(targetKeys, new TreeSet<>(archive.curriculumRisks()), operationKeys, sources));
        var verifier = ObservationStudy.verifier();
        var worlds = new TreeMap<Integer,String>();
        int supportedTest = 0;
        var all = new HashSet<>(operationKeys);
        for (var family : plan.families()) {
            var dir = Files.createDirectory(output.resolve("family-" + family.id()));
            var corpus = new Corpus(verifier);
            var declarations = new ArrayList<TypedStudy.Admission>();
            admit(dir, corpus, declarations, 100, ObservationLineage.carrier(family.lower(), U));
            admit(dir, corpus, declarations, 101, ObservationLineage.carrier(family.upper(), 100));
            for (int i = 0; i < ObservationLineage.BASE_OPERATIONS; i++) {
                admit(dir, corpus, declarations, 110 + i, ObservationLineage.base(context(declarations), i, family.seed()));
            }
            if (plan.version() == 2) {
                for (int i = 0; i < 2; i++) {
                    admit(dir, corpus, declarations, 120 + i, ObservationLineage.compose(context(declarations), i, family.seed()));
                }
            }
            var identity = new ResearchIdentity(context(declarations));
            var ops = context(declarations).operations.keySet().stream().map(identity::symbol).sorted().toList();
            for (String op : ops) require(all.add(op), "Operation lineage shared with archive or another reserved family: " + family.id());
            var support = bootstrapContext(dir, corpus, declarations, reference.generation(), family.seed());
            if (family.role().equals("test") && declarations.size() > (plan.version() == 2 ? 10 : 8)) supportedTest++;
            var path = dir.resolve("world.json");
            JsonFiles.write(path, new World(family, declarations, ops, support));
            worlds.put(family.id(), Curriculum.sha(path));
        }
        require(supportedTest >= 10, "Too few test worlds with symbolic mutation parents");
        JsonFiles.write(output.resolve("seal.json"), new Seal(Experiment.engineHash(), Curriculum.sha(learner), Curriculum.sha(profile),
            Curriculum.sha(output.resolve("reference.json")), Curriculum.sha(output.resolve("exposure.json")), Curriculum.sha(bootstrap.resolve("manifest.json")),
            verifier.binaryHash(), Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")), Curriculum.sha(Path.of("lean/Foundation.lean")), worlds));
    }

    private static List<String> bootstrapContext(Path output, Corpus corpus, List<TypedStudy.Admission> declarations,
                                        ObservationPlan.Generation generation, long seed) throws IOException, InterruptedException {
        var context = context(declarations);
        var generated = symbolic(context, generation, seed ^ 0x45bcL, System.nanoTime() + 8_000_000_000L);
        var tried = new ArrayList<Map<String,Object>>();
        var seen = new HashSet<String>();
        var identity = new ResearchIdentity(context);
        int verified = 0;
        for (var statement : generated.statements()) {
            if (tried.size() >= 12 || verified >= 2) break;
            String key = identity.target(statement);
            if (!allBound(statement) || !seen.add(key) || ObservationLineage.operationAncestors(context, statement, identity).isEmpty()) continue;
            var proof = new TypedProofSearch(context, 384, () -> false, true).prove(statement);
            LeanVerifier.Outcome receipt = null;
            if (proof.proof() != null && !(proof.proof() instanceof Convert)) {
                var claim = new Concept.Proposal(800 + verified, new Claim(statement, proof.proof()), List.of());
                receipt = corpus.submit(claim, output.resolve("support-" + tried.size()), 8000);
                if (receipt.decision().status() == LeanVerifier.Status.VERIFIED) {
                    declarations.add(new TypedStudy.Admission(claim, receipt.decision()));
                    verified++;
                }
            }
            var trace = new TreeMap<String,Object>();
            trace.put("key", key);
            trace.put("statement", statement);
            trace.put("work", proof.steps());
            trace.put("receipt", receipt);
            tried.add(trace);
        }
        JsonFiles.write(output.resolve("support.json"), tried);
        return seen.stream().sorted().toList();
    }

    private static void collectOperations(List<TypedStudy.Admission> declarations, Set<String> output) {
        var context = context(declarations);
        var identity = new ResearchIdentity(context);
        context.operations.keySet().forEach(id -> output.add(identity.symbol(id)));
    }

    private static void admit(Path output, Corpus corpus, List<TypedStudy.Admission> declarations, int id, Concept.Shape shape)
            throws IOException, InterruptedException {
        context(declarations).validate(shape);
        var candidate = new Concept.Proposal(id, shape, List.of());
        var outcome = corpus.submit(candidate, output.resolve(candidate.name()), 8000);
        require(outcome.decision().status() == LeanVerifier.Status.VERIFIED, "Construction declaration was not verified");
        declarations.add(new TypedStudy.Admission(candidate, outcome.decision()));
    }

    private static void appendDemo(List<GenerativeGrammar.Row> rows, List<Map<String,Object>> inventory, Context context,
                                   ObservationPlan.Generation limits, int family, String key, Statement statement, String proof) {
        if (statement.sorts().isEmpty() || statement.sorts().size() > 2 || !allowed(statement.goal().left(), limits)
            || !allowed(statement.goal().right(), limits)) return;
        var forward = new GenerativeGrammar(context, limits).demonstration(statement, 1);
        var swapped = new Statement(statement.sorts(), new Equality(statement.goal().right(), statement.goal().left()), List.of(), 0);
        var backward = new GenerativeGrammar(context, limits).demonstration(swapped, 1);
        rows.addAll(forward);
        rows.addAll(backward);
        inventory.add(Map.of("family", family, "key", key, "proof", proof, "rows", forward.size() + backward.size()));
    }

    static void adapt(Path output, Path prepared, Path runs, Path learner, Path frozen) throws IOException, InterruptedException {
        var seal = checkSeal(prepared, learner);
        var plan = read(prepared.resolve("plan.json"), Plan.class);
        var generation = read(prepared.resolve("reference.json"), ObservationPlan.class).generation();
        var rows = new ArrayList<GenerativeGrammar.Row>();
        var inventory = new ArrayList<Map<String,Object>>();
        var sources = new TreeMap<String,String>();
        var used = new HashSet<String>();
        String parent = Curriculum.sha(frozen);
        track(prepared.resolve("seal.json"), sources);
        track(frozen, sources);
        track(frozen.resolveSibling("fit.json"), sources);
        for (var family : plan.families()) {
            if (!family.role().equals("adapt")) continue;
            var path = runs.resolve(family.id() + "/C/results.json");
            var result = read(path, Results.class);
            require(result.family() == family.id() && result.role().equals("adapt") && result.policy().equals("C")
                && result.checkpoint().equals(parent) && result.snapshot().equals(seal.worlds().get(family.id())), "Invalid self-generated experience");
            track(path, sources);
            var context = context(world(prepared, family.id(), seal).declarations());
            for (var attempt : result.attempts()) {
                if (!attempt.outcome().equals("USEFUL_VERIFIED") || !used.add(attempt.key())) continue;
                require(attempt.verification().decision().status() == LeanVerifier.Status.VERIFIED, "Unverified adaptation label");
                var certificate = path.getParent().resolve(attempt.nativeSource()).resolve("Candidate.lean");
                require(Curriculum.sha(certificate).equals(attempt.verification().sourceSha256()), "Adaptation certificate changed");
                track(certificate, sources);
                var reconstructed = new GenerativeGrammar(context, generation);
                attempt.trace().forEach(reconstructed::advance);
                require(reconstructed.statement().equals(attempt.statement()), "Adaptation trace changed");
                appendDemo(rows, inventory, context, generation, family.id(), attempt.key(), attempt.statement(), certificate.toString());
            }
        }
        Files.createDirectory(output);
        dataset(output, "adapt", rows, inventory, sources);
        // Every own generated target, including bounded failures, is exposed to the research process.
        for (var family : plan.families()) {
            if (!family.role().equals("adapt")) continue;
            var result = read(runs.resolve(family.id() + "/C/results.json"), Results.class);
            result.attempts().stream().map(Attempt::key).filter(java.util.Objects::nonNull).forEach(used::add);
        }
        JsonFiles.write(output.resolve("exposed-targets.json"), new TreeSet<>(used));
    }

    static void run(Path output, Path prepared, int id, String policy, Path learner, Path weights, Path adapted)
            throws IOException, InterruptedException {
        var seal = checkSeal(prepared, learner);
        var plan = read(prepared.resolve("plan.json"), Plan.class);
        var reference = read(prepared.resolve("reference.json"), ObservationPlan.class).generation();
        var exposure = read(prepared.resolve("exposure.json"), Exposure.class);
        var world = world(prepared, id, seal);
        String role = world.family().role();
        boolean confirmation = plan.version() == 2;
        String adaptPolicy = confirmation ? "D" : "C";
        boolean neural = policy.equals("C") || policy.equals("D") || (confirmation && policy.equals("E"));
        boolean mutation = policy.equals(confirmation ? "B" : "E");
        require(Set.of("A", "B", "C", "D", "E").contains(policy) && (!role.equals("adapt") || policy.equals(adaptPolicy)),
            "Policy unavailable in role");
        require(neural == (weights != null) && (confirmation
            ? (!policy.equals("E") || adapted != null)
            : (role.equals("adapt") == (adapted == null))), "Missing role-specific model or exposure");
        var historical = new HashSet<>(exposure.targets());
        historical.addAll(world.supportTargets());
        if (adapted != null) {
            var history = read(adapted.resolve("exposed-targets.json"), String[].class);
            historical.addAll(List.of(history));
        }
        String checkpoint = neural ? Curriculum.sha(weights) : "none";
        if (neural) {
            var fit = JsonFiles.JSON.readTree(weights.resolveSibling("fit.json").toFile());
            require(checkpoint.equals(fit.required("checkpoint").asText()), "Altered checkpoint");
            if (confirmation && !policy.equals("E")) {
                var frozenLock = Path.of("runs/v065-generation/evaluation-lock.json");
                require(Curriculum.sha(frozenLock).equals(exposure.sources().get(frozenLock.toString()))
                    && checkpoint.equals(JsonFiles.JSON.readTree(frozenLock.toFile()).required("runs/v065-generation/"
                        + (policy.equals("C") ? "frozen" : "updated") + "/decoder.weights").asText()), "Unregistered frozen checkpoint");
            } else {
                require(seal.plan().equals(fit.required("profile").asText())
                    && (!confirmation && policy.equals("C") ? seal.bootstrap() : Curriculum.sha(adapted.resolve("manifest.json")))
                        .equals(fit.required("dataset").asText()), "Unregistered generator checkpoint");
            }
        }
        Files.createDirectory(output);
        var verifier = ObservationStudy.verifier();
        var corpus = new Corpus(verifier);
        long preparation = System.nanoTime();
        var declarations = new ArrayList<>(world.declarations());
        corpus.recheck(declarations.stream().map(d -> new Corpus.Saved(null, null, d.declaration(), d.audit())).toList(),
            output.resolve("prefix"), plan.nativeMillis());
        long prepNanos = System.nanoTime() - preparation;
        long start = System.nanoTime();
        long deadline = start + plan.wallMillis() * 1_000_000L;
        var attempts = new ArrayList<Attempt>();
        var discoveries = new ArrayList<TypedStudy.Admission>();
        var seen = new HashSet<String>();
        var initialIdentity = new ResearchIdentity(context(declarations));
        var startingClaims = context(declarations).claims.values().stream().map(c -> initialIdentity.target(c.statement())).collect(java.util.stream.Collectors.toSet());
        var random = new Random(world.family().seed() ^ 0x651305dL);
        int epochs = role.equals("trajectory") || (confirmation && role.equals("adapt")) ? 2 : 1;
        int submitted = 0;
        try (var decoder = neural ? new Server(learner, weights, output.resolve("decoder.log")) : null) {
            for (int epoch = 0; epoch < epochs && System.nanoTime() < deadline; epoch++) {
                if (epoch > 0) {
                    var restored = new Corpus(verifier);
                    restored.recheck(declarations.stream().map(d -> new Corpus.Saved(null, null, d.declaration(), d.audit())).toList(),
                        output.resolve("resume-" + epoch), remainingMillis(deadline, plan));
                    corpus = restored;
                }
                var context = context(declarations);
                var identity = new ResearchIdentity(context);
                var panels = new HashMap<List<Integer>,ObservationFrontier.Panel>();
                long seed = world.family().seed() ^ epoch;
                long began = System.nanoTime();
                var symbolic = policy.equals("A") ? symbolic(context, reference, seed, deadline) : null;
                long shared = System.nanoTime() - began;
                if (symbolic != null) JsonFiles.write(output.resolve("symbolic-" + epoch + ".json"), symbolic.evidence());
                int epochProofs = 0;
                for (int i = 0; i < plan.attempts() / epochs && System.nanoTime() < deadline; i++) {
                    if (symbolic != null && i >= symbolic.statements().size()) break;
                    began = System.nanoTime();
                    var grammar = symbolic == null && !mutation ? new GenerativeGrammar(context, reference) : null;
                    Integer mutationParent = null;
                    Statement statement;
                    if (grammar != null) {
                        while (!grammar.complete() && System.nanoTime() < deadline) {
                            var in = grammar.input();
                            double draw = random.nextDouble();
                            int next = in.legal().length == 1 || decoder == null
                                ? in.legal()[(int) (draw * in.legal().length)] : decoder.choose(in, draw);
                            grammar.advance(next);
                        }
                        statement = grammar.complete() ? grammar.statement() : null;
                    } else if (symbolic != null) statement = symbolic.statements().get(i);
                    else {
                        var edited = ConjectureMutation.propose(context, random);
                        statement = edited.statement();
                        mutationParent = edited.parent();
                    }
                    long generation = System.nanoTime() - began + shared;
                    shared = 0;
                    began = System.nanoTime();
                    String key = statement == null ? null : identity.target(statement);
                    List<String> ops = statement == null ? List.of() : ObservationLineage.operationAncestors(context, statement, identity);
                    var verdict = status(mutation ? "NO_MUTATION" : "OPEN_AT_WALL_LIMIT");
                    if (statement != null) {
                        if (startingClaims.contains(key)) verdict = status("STARTING_CORPUS_DUPLICATE");
                        else if (!allowed(statement.goal().left(), reference) || !allowed(statement.goal().right(), reference)) verdict = status("COMPLEXITY_LIMIT");
                        else if (historical.contains(key) || exposure.risks().contains(risk(context, statement))) verdict = status("PRIOR_EXPOSURE");
                        else if (!seen.add(key)) verdict = status("EXACT_REPEAT");
                        else if (statement.goal().left().equals(statement.goal().right())) verdict = status("SYNTACTIC_REFLEXIVITY");
                        else if (!allBound(statement) || ops.isEmpty()) verdict = status("OUTSIDE_RESEARCH_FRAGMENT");
                        else verdict = plausibility(context, statement, reference, panels, seed, deadline);
                    }
                    long filtering = System.nanoTime() - began;
                    var status = verdict.outcome();
                    TypedProofSearch.Result proof = null;
                    LeanVerifier.Outcome receipt = null;
                    String nativeSource = null;
                    long search = 0, nativeNanos = 0;
                    int extraWork = 0;
                    if (status.equals("PLAUSIBLE")) {
                        if (epochProofs >= plan.proofs() / epochs || System.nanoTime() >= deadline) status = "BUDGET_CENSORED";
                        else {
                            began = System.nanoTime();
                            var reduction = new TypedProofSearch(context, 96, () -> System.nanoTime() >= deadline, false);
                            boolean trivial = reduction.convertible(statement);
                            extraWork = reduction.consumedWork();
                            if (trivial) status = "DEFINITIONAL";
                            else if (System.nanoTime() < deadline) {
                                epochProofs++;
                                proof = new TypedProofSearch(context, plan.proofWork(), () -> System.nanoTime() >= deadline, true).prove(statement);
                                status = proof.proof() == null ? "BOUNDED_UNRESOLVED" : "VERIFY_CENSORED";
                            } else status = "BUDGET_CENSORED";
                            search = System.nanoTime() - began;
                        }
                    }
                    if (proof != null && proof.proof() != null && System.nanoTime() < deadline) {
                        began = System.nanoTime();
                        var claim = new Concept.Proposal(9200000 + attempts.size(), new Claim(statement, proof.proof()), List.of());
                        nativeSource = "proof-" + attempts.size();
                        submitted++;
                        if (epochs > 1) receipt = corpus.submit(claim, output.resolve(nativeSource), remainingMillis(deadline, plan));
                        else receipt = corpus.forkVerifiedPrefix().submit(claim, output.resolve(nativeSource), remainingMillis(deadline, plan));
                        nativeNanos = System.nanoTime() - began;
                        status = "NATIVE_" + receipt.decision().status();
                        if (receipt.decision().status() == LeanVerifier.Status.VERIFIED) {
                            boolean reusedOnly = proof.proof() instanceof Use;
                            boolean symmetric = confirmation && symmetricUse(proof.proof());
                            status = reusedOnly ? "CERTIFIED_DIRECT_REUSE" : symmetric ? "CERTIFIED_SYMMETRIC_REUSE" : "USEFUL_VERIFIED";
                            var admission = new TypedStudy.Admission(claim, receipt.decision());
                            if (!reusedOnly && !symmetric) discoveries.add(admission);
                            if (epochs > 1) declarations.add(admission);
                        }
                    }
                    attempts.add(new Attempt(epoch, i, grammar == null ? List.of() : grammar.trace(), mutationParent, statement, key, status, ops,
                        verdict.witness(), verdict.samples(), verdict.work() + extraWork, proof == null ? 0 : proof.steps(),
                        proof == null ? "none" : proof.method(), proof == null ? List.of() : proof.retrieval(), nativeSource,
                        receipt, generation, filtering, search, nativeNanos));
                }
                if (epochs > 1) JsonFiles.write(output.resolve("corpus-" + epoch + ".json"), declarations);
            }
            if (confirmation && decoder != null) {
                JsonFiles.write(output.resolve("inference.json"), Map.of("calls", decoder.calls, "roundTripNanos", decoder.roundTripNanos));
            }
        }
        JsonFiles.write(output.resolve("results.json"), new Results(id, role, policy, seal.worlds().get(id), checkpoint,
            adapted == null ? seal.exposure() : Curriculum.sha(adapted.resolve("exposed-targets.json")), prepNanos,
            System.nanoTime() - start, submitted, System.nanoTime() >= deadline, attempts, discoveries));
    }

    static boolean symmetricUse(Proof proof) {
        if (!(proof instanceof Symmetry)) return false;
        while (proof instanceof Symmetry symmetric) proof = symmetric.inner();
        return proof instanceof Use;
    }

    record Probe(String key, String arm, boolean verified, int work, String method, List<String> retrieval,
                 LeanVerifier.Outcome receipt, long elapsedNanos) {}
    record ProbeTarget(String key, Statement statement) {}

    static void withhold(Path output, Path prepared, int id, Path learner, Path episodes) throws IOException, InterruptedException {
        var seal = checkSeal(prepared, learner);
        var world = world(prepared, id, seal);
        require(world.family().role().equals("trajectory"), "Withholding uses trajectory-role contexts");
        var generation = read(prepared.resolve("reference.json"), ObservationPlan.class).generation();
        var exposure = read(prepared.resolve("exposure.json"), Exposure.class);
        var initial = context(world.declarations());
        var identity = new ResearchIdentity(initial);
        var generated = symbolic(initial, generation, world.family().seed() ^ 0x6510aeL, System.nanoTime() + 8_000_000_000L);
        var forbidden = new HashSet<>(exposure.targets());
        forbidden.addAll(world.supportTargets());
        initial.claims.values().forEach(c -> forbidden.add(identity.target(c.statement())));
        var corpora = new TreeMap<String,List<TypedStudy.Admission>>();
        corpora.put("WITHHELD", world.declarations());
        for (String arm : List.of("A", "B", "C", "D", "E")) {
            var dir = episodes.resolve(arm);
            var results = read(dir.resolve("results.json"), Results.class);
            require(results.family() == id && results.policy().equals(arm) && results.snapshot().equals(seal.worlds().get(id)),
                "Unmatched trajectory");
            results.attempts().stream().map(Attempt::key).filter(java.util.Objects::nonNull).forEach(forbidden::add);
            var persisted = Files.isRegularFile(dir.resolve("corpus-1.json")) ? dir.resolve("corpus-1.json") : dir.resolve("corpus-0.json");
            var list = List.of(read(persisted, TypedStudy.Admission[].class));
            require(list.subList(0, world.declarations().size()).equals(world.declarations()), "Trajectory context changed");
            corpora.put(arm, list);
        }
        var goals = new ArrayList<ProbeTarget>();
        for (var statement : generated.statements()) {
            String key = identity.target(statement);
            if (allBound(statement) && !exposure.risks().contains(risk(initial, statement)) && forbidden.add(key)) {
                goals.add(new ProbeTarget(key, statement));
                if (goals.size() == 6) break;
            }
        }
        Files.createDirectory(output);
        JsonFiles.write(output.resolve("probes.json"), goals);
        var verifier = ObservationStudy.verifier();
        var observed = new ArrayList<Probe>();
        for (var entry : corpora.entrySet()) {
            var prefix = Files.createDirectory(output.resolve(entry.getKey()));
            var corpus = new Corpus(verifier);
            corpus.recheck(entry.getValue().stream().map(d -> new Corpus.Saved(null, null, d.declaration(), d.audit())).toList(),
                prefix.resolve("context"), 8000);
            var context = context(entry.getValue());
            for (int i = 0; i < goals.size(); i++) {
                var goal = goals.get(i);
                long start = System.nanoTime();
                var result = new TypedProofSearch(context, 384, () -> false, true).prove(goal.statement());
                LeanVerifier.Outcome receipt = null;
                if (result.proof() != null) {
                    var claim = new Concept.Proposal(9300000 + i, new Claim(goal.statement(), result.proof()), List.of());
                    receipt = corpus.forkVerifiedPrefix().submit(claim, prefix.resolve("probe-" + i), 8000);
                }
                observed.add(new Probe(goal.key(), entry.getKey(), receipt != null && receipt.decision().status() == LeanVerifier.Status.VERIFIED,
                    result.steps(), result.method(), result.retrieval(), receipt, System.nanoTime() - start));
            }
        }
        JsonFiles.write(output.resolve("results.json"), observed);
    }

    private static Symbolic symbolic(Context context, ObservationPlan.Generation plan, long seed, long deadline) {
        var evidence = new ArrayList<ObservationFrontier.Evidence>();
        var candidates = new ArrayList<Statement>();
        var scopes = List.of(List.of(100), List.of(101), List.of(100, 100), List.of(101, 101), List.of(100, 101), List.of(101, 100));
        for (int i = 0; i < scopes.size() && System.nanoTime() < deadline; i++) {
            var record = ObservationFrontier.generate("B", context, scopes.get(i), seed ^ ((long) i << 20), plan);
            evidence.add(record);
            record.candidates().stream().filter(c -> c.status().equals("PLAUSIBLE"))
                .map(ObservationFrontier.Candidate::statement).forEach(candidates::add);
        }
        java.util.Collections.shuffle(candidates, new Random(seed ^ 0x615d98L));
        return new Symbolic(candidates, evidence);
    }

    private static Verdict plausibility(Context context, Statement statement, ObservationPlan.Generation plan,
                                        Map<List<Integer>,ObservationFrontier.Panel> panels, long seed, long deadline) {
        var panelWork = new ObservationalTerms.Budget(plan.generationWork() / 3, () -> System.nanoTime() >= deadline);
        var panel = panels.computeIfAbsent(statement.sorts(), s -> ObservationFrontier.inputs(context, s,
            seed ^ Long.rotateLeft(s.hashCode(), 17), plan, panelWork, true));
        if (panel.discovery().size() < plan.discoveryInputs() || panel.challenge().size() < 4) return new Verdict("OBSERVATION_UNKNOWN", null, 0, panelWork.work());
        var work = new ObservationalTerms.Budget(plan.evaluationWork() / 3, () -> System.nanoTime() >= deadline);
        var evaluator = new ObservationalEvaluator(context, plan.recursionDepth(), plan.valueNodes(), plan.cacheEntries(), work);
        int tested = 0;
        for (var part : List.of(panel.discovery(), panel.challenge())) {
            for (int i = 0; i < part.size(); i++) {
                var tuple = part.get(i);
                var a = evaluator.evaluate(statement.goal().left(), tuple);
                var b = evaluator.evaluate(statement.goal().right(), tuple);
                if (a == null || b == null) return new Verdict("OBSERVATION_UNKNOWN", null, tested, panelWork.work() + work.work());
                tested++;
                if (!a.equals(b)) return new Verdict("OBSERVED_COUNTEREXAMPLE",
                    new Counterexample(part == panel.discovery() ? "discovery" : "challenge", i, tuple, a.term(), b.term()),
                    tested, panelWork.work() + work.work());
            }
        }
        return new Verdict("PLAUSIBLE", null, tested, panelWork.work() + work.work());
    }

    private static Verdict status(String status) { return new Verdict(status, null, 0, 0); }

    private static boolean allBound(Statement statement) {
        int mask = variableMask(statement.goal().left()) | variableMask(statement.goal().right());
        return mask == (1 << statement.sorts().size()) - 1;
    }

    private static int variableMask(Term term) {
        if (term instanceof Variable v) return 1 << v.index();
        int result = 0;
        for (var child : children(term)) result |= variableMask(child);
        return result;
    }

    private static String risk(Context context, Statement st) {
        return CurriculumGraph.riskFingerprint(new CurriculumWorld.Task("", 0, st.sorts(), st.premises(), st.goal(), 1), context);
    }

    private static boolean allowed(Term term, ObservationPlan.Generation limits) {
        return nodes(term) <= limits.nodes() && ObservationFrontier.depth(term) <= limits.depth() && calls(term) <= limits.calls();
    }

    private static int calls(Term term) {
        return (term instanceof Apply ? 1 : 0) + children(term).stream().mapToInt(GenerativeStudy::calls).sum();
    }

    private static long remainingMillis(long deadline, Plan plan) {
        return Math.max(1, Math.min(plan.nativeMillis(), (deadline - System.nanoTime()) / 1_000_000));
    }

    private static Context context(List<TypedStudy.Admission> admissions) {
        return new Context(admissions.stream().map(TypedStudy.Admission::declaration).toList());
    }

    private static Seal checkSeal(Path prepared, Path learner) throws IOException, InterruptedException {
        var seal = read(prepared.resolve("seal.json"), Seal.class);
        require(seal.engine().equals(Experiment.engineHash()) && seal.learner().equals(Curriculum.sha(learner))
            && seal.reference().equals(Curriculum.sha(prepared.resolve("reference.json")))
            && seal.plan().equals(Curriculum.sha(prepared.resolve("plan.json")))
            && seal.exposure().equals(Curriculum.sha(prepared.resolve("exposure.json")))
            && seal.bootstrap().equals(Curriculum.sha(prepared.resolve("bootstrap/manifest.json")))
            && seal.nativeBinary().equals(ObservationStudy.verifier().binaryHash())
            && seal.foundation().equals(Curriculum.sha(Path.of("lean/Foundation.lean")))
            && seal.auditor().equals(Curriculum.sha(Path.of("lean/StructuralAuditV2.lean"))), "Registration artifact changed");
        return seal;
    }

    private static World world(Path prepared, int id, Seal seal) throws IOException {
        var path = prepared.resolve("family-" + id + "/world.json");
        require(Curriculum.sha(path).equals(seal.worlds().get(id)), "Unregistered context");
        var world = read(path, World.class);
        require(world.family().id() == id, "Context identity mismatch");
        return world;
    }

    private static void dataset(Path output, String phase, List<GenerativeGrammar.Row> rows,
                                List<Map<String,Object>> inventory, Map<String,String> sources) throws IOException {
        var path = output.resolve("rows.json");
        JsonFiles.atomic(path, JsonFiles.JSON.writeValueAsBytes(rows));
        JsonFiles.write(output.resolve("inventory.json"), inventory);
        JsonFiles.write(output.resolve("manifest.json"), Map.of("phase", phase, "rowsSha", Curriculum.sha(path),
            "contexts", Math.max(1, inventory.stream().map(x -> x.get("family")).distinct().count()),
            "examples", inventory.size(), "sources", sources));
    }

    private static Map<String,String> archiveHashes(Path file) throws IOException {
        var hashes = new HashMap<String,String>();
        for (String line : Files.readAllLines(file)) {
            if (line.length() > 66) hashes.put(line.substring(66), line.substring(0, 64));
        }
        return hashes;
    }

    private static void authenticate(Path path, Map<String,String> archived, Map<String,String> sources) throws IOException {
        track(path, sources);
        require(sources.get(path.toString()).equals(archived.get(path.toString())), "Archive file changed: " + path);
    }

    private static void track(Path path, Map<String,String> sources) throws IOException {
        sources.put(path.toString(), Curriculum.sha(path));
    }

    private static <T> T read(Path file, Class<T> type) throws IOException { return JsonFiles.JSON.readValue(file.toFile(), type); }

    private static void require(boolean passed, String message) throws IOException {
        if (!passed) throw new IOException(message);
    }

    static final class Server implements AutoCloseable {
        private final Process process;
        private final BufferedWriter input;
        private final BufferedReader output;
        private long roundTripNanos;
        private int calls;

        Server(Path learner, Path weights, Path log) throws IOException {
            var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            process = new ProcessBuilder(java, "-Xmx384m", "-jar", learner.toString(), "conjecture-serve", weights.toString())
                .redirectError(log.toFile()).start();
            input = process.outputWriter();
            output = process.inputReader();
            if (!"genesis-conjecture-decoder-1".equals(output.readLine())) {
                process.destroyForcibly();
                throw new IOException("Decoder handshake failed, see " + log);
            }
        }

        int choose(GenerativeGrammar.Input features, double draw) throws IOException {
            long start = System.nanoTime();
            input.write(JsonFiles.JSON.writeValueAsString(new Request(features, draw)));
            input.newLine();
            input.flush();
            var value = output.readLine();
            if (value == null) throw new IOException("Decoder exited before a decision");
            roundTripNanos += System.nanoTime() - start;
            calls++;
            return Integer.parseInt(value);
        }

        @Override public void close() throws IOException {
            try {
                input.close();
                output.close();
            } finally {
                try {
                    if (!process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly();
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    process.destroyForcibly();
                }
            }
        }
    }
}
