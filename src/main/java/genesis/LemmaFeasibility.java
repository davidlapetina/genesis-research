package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static genesis.Typed.*;

/** Bounded usefulness interventions. The paired fixed-prover test adapts UseFor §2.2 (Kasriel et al., 2025). */
public final class LemmaFeasibility {
    static final int SHORT = 320;
    static final int TOTAL = 1440;
    static final int EPISODE_MILLIS = 16000;
    static final int NATIVE_MILLIS = 2200;
    static final int LEMMA_ID = 9700001;
    static final int TARGET_ID = 9700002;
    static final int PROPOSALS = 30;
    static final int INVOCATIONS = 8;
    static final ObservationPlan.Generation GENERATION = new ObservationPlan.Generation(9, 5, 4, 2, 640, 28,
        90000, 40, 96, 4096, 220000, 3, 16, 4, 12, 7, 64, 10, 5000);
    record Family(int id, String role, long seed, List<String> lower, List<String> upper, int extra) {}
    record Target(String key, String skeleton, Statement statement, List<String> ancestors) {}
    record World(Family family, List<TypedStudy.Admission> declarations, List<String> operations, List<Target> targets,
                 int generated, int eligible, long generationNanos) {}
    record Seal(String profile, String engine, String foundation, String auditor, String lean, Map<Integer,String> worlds,
                List<String> historicalOperationKeys, Map<String,String> historicalArchives) {}
    record Trial(String status, int budget, int work, long searchNanos, long verificationNanos,
                 String strategy, String certificate, LeanVerifier.Outcome audit) {
        boolean proved() { return status.equals("VERIFIED"); }
    }
    record Candidate(String method, String key, Statement statement, String outcome, Trial acquisition, Trial retry,
                     int observations, long filterNanos, long storageNanos, TypedProofSearch.Counterexample counterexample) {}
    record Episode(int family, String role, String target, Statement statement, String arm, String outcome, Trial direct,
                   ProofObstacle obstacle, List<Candidate> attempts, int candidateSpace, Trial replay,
                   long generationNanos, long elapsedNanos, int proofWork, int nativeCalls,
                   TypedProofSearch.Counterexample counterexample, LeanVerifier.Outcome counterexampleAudit) {}
    record Withheld(int family, String target, String lemma, Statement targetStatement, Statement lemmaStatement,
                    List<String> removed, List<String> availableClaims, ProofObstacle obstacle, Trial without, Trial acquisition,
                    Trial with, Trial replay, String usefulness, String source, long elapsedNanos, String sourceSha256) {}
    record ProofAttempt(Trial trial, TypedProofSearch.Result result, List<TypedProofSearch.TraceEvent> events) {}

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "prepare" -> prepare(Path.of(args[1]), Path.of(args[2]));
            case "prospective" -> prospective(Path.of(args[1]), Path.of(args[2]), Integer.parseInt(args[3]), args[4], args.length == 6 ? Path.of(args[5]) : null);
            case "withholding" -> withholding(Path.of(args[1]), Path.of(args[2]));
            default -> throw new IllegalArgumentException("Expected prepare, prospective, or withholding");
        }
    }

    private static void prepare(Path output, Path profile) throws Exception {
        var specs = List.of(read(profile, Family[].class));
        if (specs.size() != 30 || specs.stream().map(Family::id).distinct().count() != 30
            || specs.stream().filter(f -> f.role().equals("train")).count() != 12
            || specs.stream().filter(f -> f.role().equals("validation")).count() != 6
            || specs.stream().filter(f -> f.role().equals("test")).count() != 12) throw new IOException("Unexpected registered family allocation");
        var historical = new TreeMap<String,String>();
        var all = new TreeSet<String>();
        for (String root : List.of("runs/v063-observation", "runs/v064-behavior", "runs/v065-generation", "runs/v066-confirmation")) {
            var directory = Path.of(root);
            var inventory = directory.resolve("evidence.sha256");
            var expected = checksums(inventory);
            historical.put(inventory.toString(), Curriculum.sha(inventory));
            Path source = directory.resolve(root.contains("v063") ? "prepared-corrected" : "prepared");
            try (var files = Files.list(source)) {
                for (Path dir : files.filter(Files::isDirectory).sorted().toList()) {
                    Path world = dir.resolve("world.json");
                    if (!Files.isRegularFile(world)) continue;
                    validateSource(world, expected);
                    if (root.contains("v063")) addSymbols(read(world, ObservationStudy.World.class).declarations(), all);
                    else if (root.contains("v064")) {
                        var old = read(world, BehaviorStudy.World.class);
                        addSymbols(old.reference().declarations(), all);
                        addSymbols(old.behavioral().declarations(), all);
                    } else all.addAll(read(world, GenerativeStudy.World.class).operations());
                }
            }
        }
        var archived = List.copyOf(all);
        Files.createDirectory(output);
        Files.copy(profile, output.resolve("profile.json"));
        var verifier = ObservationStudy.verifier();
        var worlds = new TreeMap<Integer,String>();
        for (var family : specs) {
            var directory = Files.createDirectory(output.resolve("world-" + family.id()));
            var corpus = new Corpus(verifier);
            var admissions = new ArrayList<TypedStudy.Admission>();
            admit(corpus, admissions, directory, 100, ObservationLineage.carrier(family.lower(), U));
            admit(corpus, admissions, directory, 101, ObservationLineage.carrier(family.upper(), 100));
            for (int i = 0; i < ObservationLineage.BASE_OPERATIONS; i++) {
                admit(corpus, admissions, directory, 110 + i, ObservationLineage.base(new Context(corpus.concepts()), i, family.seed()));
            }
            for (int i = 0; i < 2; i++) {
                int recipe = i == 0 ? 0 : family.extra();
                admit(corpus, admissions, directory, 120 + recipe, ObservationLineage.compose(new Context(corpus.concepts()), recipe, family.seed()));
            }
            var context = new Context(corpus.concepts());
            var identity = new ResearchIdentity(context);
            var operationKeys = context.operations.keySet().stream().map(identity::symbol).sorted().toList();
            for (String key : operationKeys) if (!all.add(key)) throw new IOException("Operation ancestry collision: " + family.id());
            long start = System.nanoTime();
            var candidates = new LinkedHashMap<String,Target>();
            int generated = 0;
            var scopes = List.of(List.of(100), List.of(101), List.of(100, 100), List.of(101, 101), List.of(100, 101));
            for (int i = 0; i < scopes.size(); i++) {
                var panel = ObservationFrontier.generate("B", context, scopes.get(i), family.seed() ^ ((long) i << 20), GENERATION, true);
                JsonFiles.write(directory.resolve("surface-" + i + ".json"), panel);
                generated += panel.candidates().size();
                for (var candidate : panel.candidates()) {
                    if (!candidate.status().startsWith("PLAUSIBLE") || candidate.operations().size() < 2
                        || candidate.nodes() < 6 || !usesAll(candidate.statement())) continue;
                    var st = candidate.statement();
                    candidates.putIfAbsent(candidate.key(), new Target(candidate.key(), candidate.risk(), st, candidate.operations()));
                }
            }
            var picked = new ArrayList<Target>();
            var ordered = candidates.values().stream().sorted(Comparator
                .comparingInt((Target t) -> nodes(t.statement().goal())).reversed()
                .thenComparing(Target::key)).toList();
            var skeletons = new HashSet<String>();
            for (Target t : ordered) if (skeletons.add(t.skeleton()) && picked.size() < 4) picked.add(t);
            var path = directory.resolve("world.json");
            JsonFiles.write(path, new World(family, admissions, operationKeys, picked, generated, candidates.size(), System.nanoTime() - start));
            worlds.put(family.id(), Curriculum.sha(path));
        }
        JsonFiles.write(output.resolve("seal.json"), new Seal(Curriculum.sha(profile), Experiment.engineHash(),
            Curriculum.sha(Path.of("lean/Foundation.lean")), Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")),
            verifier.binaryHash(), worlds, archived, historical));
    }

    private static void prospective(Path output, Path prepared, int family, String arm, Path learner) throws Exception {
        Seal seal = read(prepared.resolve("seal.json"), Seal.class);
        var path = prepared.resolve("world-" + family + "/world.json");
        var verifier = ObservationStudy.verifier();
        if (!Curriculum.sha(path).equals(seal.worlds().get(family)) || !seal.engine().equals(Experiment.engineHash())
            || !seal.lean().equals(verifier.binaryHash())
            || !seal.foundation().equals(Curriculum.sha(Path.of("lean/Foundation.lean")))
            || !seal.auditor().equals(Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")))
            || !seal.profile().equals(Curriculum.sha(prepared.resolve("profile.json")))) throw new IOException("Changed registration");
        var world = read(path, World.class);
        if (world.family().role().equals("test") || !Set.of("A", "B", "C").contains(arm)) {
            throw new IOException("Reserved outcome or unsupported feasibility arm");
        }
        Files.createDirectory(output);
        long restore = System.nanoTime();
        var corpus = restore(world.declarations(), verifier, output.resolve("prefix"));
        JsonFiles.write(output.resolve("context-cost.json"), Map.of("recheckNanos", System.nanoTime() - restore));
        var episodes = new ArrayList<Episode>();
        for (var target : world.targets()) {
            var directory = Files.createDirectory(output.resolve(target.key().substring(0, 16)));
            var episode = evaluate(directory, corpus, verifier, world.family(), target, arm, learner);
            JsonFiles.write(directory.resolve("episode.json"), episode);
            episodes.add(episode);
        }
        JsonFiles.write(output.resolve("episodes.json"), episodes);
    }

    private static Episode evaluate(Path directory, Corpus corpus, LeanVerifier verifier, Family family, Target target,
                                    String arm, Path learner) throws Exception {
        long start = System.nanoTime();
        long deadline = start + EPISODE_MILLIS * 1_000_000L;
        var context = new Context(corpus.concepts());
        var st = target.statement();
        var direct = attempt(corpus, st, TARGET_ID, directory.resolve("direct"), arm.equals("A") ? TOTAL : SHORT,
            deadline, true);
        var obstacle = ProofObstacle.from(context, st, direct.result(), direct.events(), direct.trial().budget());
        var attempts = new ArrayList<Candidate>();
        int candidateSpace = 0, calls = nativeCalls(direct.trial()), work = direct.trial().work();
        long generationNanos = 0;
        var counterexample = direct.trial().proved() ? null : TypedProofSearch.finite(st, context, () -> spent(deadline)).counterexample();
        LeanVerifier.Outcome counterexampleAudit = null;
        if (counterexample != null && !spent(deadline)) {
            var tuple = new HashMap<Integer,Term>();
            for (int i = 0; i < counterexample.inputs().size(); i++) tuple.put(i, counterexample.inputs().get(i));
            var grounded = substitute(st.goal(), tuple);
            String source = "theorem v07Refutation : Not (" + TypedLean.term(grounded.left()) + " = "
                + TypedLean.term(grounded.right()) + ") := by intro h; cases h";
            counterexampleAudit = verifier.verify(directory.resolve("counterexample"), corpus.sources(),
                corpus.concepts().stream().map(p -> "Genesis." + p.name()).toList(), "Genesis.v07Refutation", "theorem", source, millis(deadline));
            calls++;
        }
        String outcome = direct.trial().proved() ? "DIRECT_VERIFIED" : counterexample == null ? "UNRESOLVED"
            : counterexampleAudit != null && counterexampleAudit.decision().status() == LeanVerifier.Status.VERIFIED
                ? "VERIFIED_COUNTEREXAMPLE" : "SAMPLED_COUNTEREXAMPLE";
        Trial replay = null;
        if (!arm.equals("A") && counterexample == null && !spent(deadline)) {
            long begin = System.nanoTime();
            var proposed = arm.equals("B") ? ObstacleLemma.propose(context, obstacle, PROPOSALS)
                : FrozenLemmaProposals.generate(context, family.seed() ^ target.key().hashCode(), learner, directory, deadline, PROPOSALS);
            generationNanos = System.nanoTime() - begin;
            candidateSpace = proposed.considered();
            var identity = new ResearchIdentity(context);
            var seen = new HashSet<String>();
            for (var item : proposed.candidates()) {
                var lemma = item.statement();
                long filterStart = System.nanoTime();
                context.validate(new Claim(lemma, null));
                String key = identity.target(lemma);
                Trial acquisition = null, retry = null;
                long storage = 0;
                var finite = new TypedProofSearch.Finite(0, null);
                String status;
                if (!seen.add(key)) status = "REPEATED_PROPOSAL";
                else if (key.equals(target.key()) || ObstacleLemma.instance(st, lemma, context)) status = "TARGET_RESTATEMENT_OR_INSTANCE";
                else if (!usesAll(lemma) || lemma.sorts().isEmpty() || lemma.goal().left().equals(lemma.goal().right())) status = "OUTSIDE_DISCOVERY_FRAGMENT";
                else if (context.claims.values().stream().anyMatch(c -> ObstacleLemma.instance(c.statement(), lemma, context))) status = "EXISTING_THEOREM_INSTANCE";
                else if (spent(deadline) || work >= TOTAL - SHORT || calls >= INVOCATIONS - 1) status = "RESOURCE_CENSORED";
                else {
                    finite = TypedProofSearch.finite(lemma, context, () -> spent(deadline));
                    status = finite.counterexample() != null ? "SAMPLED_COUNTEREXAMPLE" : finite.checked() >= 2 ? "SCREENED" : "EMPIRICAL_UNKNOWN";
                }
                long filter = System.nanoTime() - filterStart;
                if (status.equals("SCREENED")) {
                    int cap = Math.min(SHORT, TOTAL - SHORT - work);
                    var candidateDir = Files.createDirectory(directory.resolve("candidate-" + attempts.size()));
                    var branch = corpus.forkVerifiedPrefix();
                    acquisition = attempt(branch, lemma, LEMMA_ID, candidateDir.resolve("lemma"), cap, deadline, false).trial();
                    calls += nativeCalls(acquisition);
                    work += acquisition.work();
                    status = "ACQUISITION_" + acquisition.status();
                    if (acquisition.proved() && !spent(deadline)) {
                        long storageStart = System.nanoTime();
                        JsonFiles.write(candidateDir.resolve("admission.json"), Map.of("lemma", lemma, "key", key, "audit", acquisition.audit()));
                        storage = System.nanoTime() - storageStart;
                        retry = attempt(branch, st, TARGET_ID, candidateDir.resolve("retry"), SHORT, deadline, false).trial();
                        calls += nativeCalls(retry);
                        work += retry.work();
                        status = usefulness(direct.trial(), retry, LEMMA_ID);
                        if (isUseful(status)) outcome = status;
                    }
                }
                attempts.add(new Candidate(item.method(), key, lemma, status, acquisition, retry, finite.checked(), filter, storage, finite.counterexample()));
                if (isUseful(status)) break;
            }
        }
        long elapsed = System.nanoTime() - start;
        if (isUseful(outcome)) {
            // Independent, separately charged diagnostic replay reconstructs the isolated intervention from K.
            var result = attempts.getLast();
            replay = replay(directory.resolve("independent-replay"), corpus, result.statement(), st);
            if (!uses(replay, LEMMA_ID)) outcome = "REPLAY_NOT_CONFIRMED";
        }
        return new Episode(family.id(), family.role(), target.key(), st, arm, outcome, direct.trial(), obstacle, attempts,
            candidateSpace, replay, generationNanos, elapsed, work, calls, counterexample, counterexampleAudit);
    }

    private static void withholding(Path output, Path archived) throws Exception {
        var expected = checksums(archived.resolve("evidence.sha256"));
        Path profile = archived.resolve("prepared/plan.json");
        validateSource(profile, expected);
        var plan = read(profile, GenerativeStudy.Plan.class);
        Files.createDirectory(output);
        var verifier = ObservationStudy.verifier();
        var data = new ArrayList<Withheld>();
        for (var family : plan.families()) {
            if (!family.role().equals("adapt")) continue;
            var directory = archived.resolve("episodes/" + family.id() + "/D");
            var source = directory.resolve("results.json");
            var firstEpoch = directory.resolve("corpus-0.json");
            validateSource(source, expected);
            validateSource(firstEpoch, expected);
            var reports = read(source, GenerativeStudy.Results.class);
            if (!reports.role().equals("adapt") || !reports.policy().equals("D")) throw new IOException("Non-training provenance");
            var prefix = List.of(read(firstEpoch, TypedStudy.Admission[].class));
            var index = new HashMap<String,TypedStudy.Admission>();
            prefix.forEach(p -> index.put("Genesis." + p.declaration().name(), p));
            var sampled = new HashSet<String>();
            int considered = 0;
            for (var item : reports.attempts()) {
                if (considered >= 3) break;
                if (item.epoch() != 1 || !item.outcome().equals("USEFUL_VERIFIED")) continue;
                validateSource(directory.resolve(item.nativeSource()).resolve("Candidate.lean"), expected);
                for (String dep : item.verification().decision().dependencies()) {
                    var hidden = index.get(dep);
                    if (hidden == null || hidden.declaration().id() < 9200000 || !sampled.add(dep)) continue;
                    if (!(hidden.declaration().shape() instanceof Claim claim)) continue;
                    var pair = Files.createDirectory(output.resolve(family.id() + "-" + considered++));
                    var removed = reverseClosure(prefix, dep);
                    var remaining = prefix.stream().filter(p -> !removed.contains("Genesis." + p.declaration().name())).toList();
                    var corpus = restore(remaining, verifier, pair.resolve("prefix"));
                    var ctx = new Context(corpus.concepts());
                    long started = System.nanoTime();
                    long deadline = started + EPISODE_MILLIS * 1_000_000L;
                    var without = attempt(corpus, item.statement(), TARGET_ID, pair.resolve("without"), SHORT, deadline, true);
                    var obstacle = ProofObstacle.from(ctx, item.statement(), without.result(), without.events(), SHORT);
                    // The hidden proof is never replayed into the model-visible context.
                    var branch = corpus.forkVerifiedPrefix();
                    var acquired = attempt(branch, claim.statement(), LEMMA_ID, pair.resolve("lemma"), SHORT, deadline, false).trial();
                    Trial with = null, replay = null;
                    String effect = "HIDDEN_LEMMA_NOT_REPROVED";
                    if (acquired.proved()) {
                        with = attempt(branch, item.statement(), TARGET_ID, pair.resolve("with"), SHORT, deadline, false).trial();
                        effect = usefulness(without.trial(), with, LEMMA_ID);
                        if (isUseful(effect)) {
                            replay = replay(pair.resolve("independent-replay"), corpus, claim.statement(), item.statement());
                            if (!uses(replay, LEMMA_ID)) effect = "REPLAY_NOT_CONFIRMED";
                        }
                    }
                    var result = new Withheld(family.id(), item.key(), new ResearchIdentity(ctx).target(claim.statement()),
                        item.statement(), claim.statement(), removed.stream().sorted().toList(),
                        ctx.claims.keySet().stream().map(id -> "Genesis.c" + id).toList(), obstacle, without.trial(), acquired,
                        with, replay, effect, source.toString(), System.nanoTime() - started, Curriculum.sha(source));
                    JsonFiles.write(pair.resolve("pair.json"), result);
                    data.add(result);
                    break;
                }
            }
        }
        JsonFiles.write(output.resolve("episodes.json"), data);
    }

    static Set<String> reverseClosure(List<TypedStudy.Admission> prefix, String hidden) {
        var removed = new HashSet<>(Set.of(hidden));
        boolean changed;
        do {
            changed = false;
            for (var p : prefix) {
                if (p.audit().dependencies().stream().anyMatch(removed::contains)) {
                    changed |= removed.add("Genesis." + p.declaration().name());
                }
            }
        } while (changed);
        return removed;
    }

    private static Trial replay(Path path, Corpus corpus, Statement lemma, Statement target) throws Exception {
        Files.createDirectory(path);
        var branch = corpus.forkVerifiedPrefix();
        long deadline = System.nanoTime() + EPISODE_MILLIS * 1_000_000L;
        var acquired = attempt(branch, lemma, LEMMA_ID, path.resolve("lemma"), SHORT, deadline, false).trial();
        if (!acquired.proved()) return acquired;
        return attempt(branch, target, TARGET_ID, path.resolve("target"), SHORT, deadline, false).trial();
    }

    static ProofAttempt attempt(Corpus corpus, Statement st, int id, Path path, int cap, long deadline,
                                        boolean trace) throws Exception {
        long start = System.nanoTime();
        var events = new ArrayList<TypedProofSearch.TraceEvent>();
        var solver = new TypedProofSearch(new Context(corpus.concepts()), cap, () -> spent(deadline),
            true, trace ? events::add : null);
        var result = solver.prove(st);
        long after = System.nanoTime();
        LeanVerifier.Outcome audit = null;
        String status = spent(deadline) ? "WALL_CENSORED" : "BOUNDED_UNRESOLVED";
        if (result.proof() != null && !spent(deadline)) {
            var claim = new Concept.Proposal(id, new Claim(st, result.proof()), List.of());
            // Only auxiliary lemmas may be persisted in an intervention branch.
            var prefix = id == TARGET_ID ? corpus.forkVerifiedPrefix() : corpus;
            audit = prefix.submit(claim, path, millis(deadline));
            status = audit.decision().status().name();
        }
        var trial = new Trial(status, cap, result.steps(), after - start, System.nanoTime() - after,
            result.method(), audit == null ? null : path.resolve("Candidate.lean").toString(), audit);
        return new ProofAttempt(trial, result, events);
    }

    private static int nativeCalls(Trial trial) { return trial.audit() == null ? 0 : 1; }

    static boolean uses(Trial trial, int id) {
        return trial != null && trial.proved() && trial.audit().decision().dependencies().contains("Genesis.c" + id);
    }

    static String usefulness(Trial without, Trial with, int id) {
        if (!with.proved()) return "RETRY_" + with.status();
        if (!uses(with, id)) return "PROVED_WITHOUT_DEPENDENCE";
        if (without.status().equals("BOUNDED_UNRESOLVED")) return "PROOF_ENABLING";
        if (without.proved() && with.work() * 5 <= without.work() * 4) return "PROOF_ACCELERATING";
        return without.proved() ? "USED_WITHOUT_MATERIAL_GAIN" : "NO_VALID_CAUSAL_BASELINE";
    }

    static boolean isUseful(String status) { return Set.of("PROOF_ENABLING", "PROOF_ACCELERATING").contains(status); }

    static boolean usesAll(Statement st) {
        return java.util.stream.Stream.concat(ObstacleLemma.subterms(st.goal().left()).stream(),
            ObstacleLemma.subterms(st.goal().right()).stream()).filter(Variable.class::isInstance)
            .map(Variable.class::cast).map(Variable::index).distinct().count() == st.sorts().size();
    }

    private static void addSymbols(List<TypedStudy.Admission> admissions, Set<String> destination) {
        var context = new Context(admissions.stream().map(TypedStudy.Admission::declaration).toList());
        var identity = new ResearchIdentity(context);
        context.operations.keySet().forEach(op -> destination.add(identity.symbol(op)));
    }

    private static void admit(Corpus corpus, List<TypedStudy.Admission> admissions, Path dir, int id, Concept.Shape shape)
            throws Exception {
        new Context(corpus.concepts()).validate(shape);
        var declaration = new Concept.Proposal(id, shape, List.of());
        var receipt = corpus.submit(declaration, dir.resolve(declaration.name()), 8000);
        if (receipt.decision().status() != LeanVerifier.Status.VERIFIED) throw new IOException("Context admission failed");
        admissions.add(new TypedStudy.Admission(declaration, receipt.decision()));
    }

    static Corpus restore(List<TypedStudy.Admission> declarations, LeanVerifier verifier, Path directory) throws Exception {
        var corpus = new Corpus(verifier);
        corpus.recheck(declarations.stream().map(d -> new Corpus.Saved(null, null, d.declaration(), d.audit())).toList(), directory, 8000);
        return corpus;
    }

    static Map<String,String> checksums(Path manifest) throws Exception {
        var hashes = new HashMap<String,String>();
        for (String line : Files.readAllLines(manifest)) if (line.length() > 66) hashes.put(line.substring(66), line.substring(0, 64));
        return hashes;
    }

    static void validateSource(Path path, Map<String,String> checksums) throws Exception {
        if (!Curriculum.sha(path).equals(checksums.get(path.toString()))) throw new IOException("Changed archive: " + path);
    }

    private static int millis(long deadline) { return (int) Math.max(1, Math.min(NATIVE_MILLIS, (deadline - System.nanoTime()) / 1_000_000)); }
    static boolean spent(long deadline) { return System.nanoTime() >= deadline; }

    private static <T> T read(Path file, Class<T> target) throws IOException { return JsonFiles.JSON.readValue(file.toFile(), target); }

    private LemmaFeasibility() {}
}
