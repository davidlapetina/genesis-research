package genesis;

import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.Executors;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.ProofProgram09.Token.*;
import static genesis.Typed.*;

/** Parallel, append-only generation of native-audited proof shards. */
public final class Factory012 {
    private static final String PROTOCOL = "a64e9a4a022e98e2a4e1ed11d4d88da071c3e951f5917d92193f45212494f0c8";
    private static final int BATCH = 64;
    static final int TIME = 10_000;
    private static final com.fasterxml.jackson.databind.ObjectWriter JSON = JsonFiles.JSON.writer().without(SerializationFeature.INDENT_OUTPUT);
    record Schedule(String id, String role, String environment, int lineage, long seed, int world, int quota) {}
    record Row(String id, String key, String mechanism, int level, Proposition statement, Certificate certificate,
               List<String> context, List<String> program, int positions, int binderDepth, int primitiveSteps,
               LeanVerifier.Decision audit, String source, String sourceHash) {}
    record Shard(Schedule schedule, String rows, String digest, String basis, String basisDigest, String dependencies,
                 String dependencyDigest, int roots, int informedPositions, long tokens, int draws, int duplicates,
                 int rejected, long nanos, long nativeNanos, int batches) {}
    record Basis(List<TypedStudy.Admission> entries, List<Integer> profile, String environment, String fingerprint) {}
    private record Stage(String key, String mechanism, int level, Proposition goal, Certificate proof, List<String> input,
                         List<String> program, int positions) {}
    private record World(ProofFirst09.World folds, Mixed012.World mixed, Basis basis) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2) throw new IllegalArgumentException("Usage: genesis.Factory012 RUN [MAX_NEW_SHARDS]");
        Path root = Path.of(args[0]).toAbsolutePath().normalize();
        if (!Files.exists(root)) {
            var staging = Files.createTempDirectory(root.getParent(), ".factory-registration-");
            initialize(staging);
            Files.move(staging, root, StandardCopyOption.ATOMIC_MOVE);
        }
        var protocol = root.resolve("protocol.md");
        if (!Curriculum.sha(protocol).equals(PROTOCOL)) throw new IOException("Protocol changed");
        int quota = args.length == 2 ? Integer.parseInt(args[1]) : 88;
        try (var channel = FileChannel.open(root.resolve("factory.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Factory already active");
            execute(root, quota);
        }
    }

    private static void initialize(Path root) throws Exception {
        var protocol = Path.of("V012_RESEARCH_PROTOCOL.md");
        if (!Curriculum.sha(protocol).equals(PROTOCOL)) throw new IOException("Unexpected protocol");
        Files.createDirectory(root.resolve("lineages"));
        Files.copy(protocol, root.resolve("protocol.md"));
        var all = new ArrayList<Schedule>();
        fill(all, "validation", 120329, 8, 64, 40);
        fill(all, "train", 120217, 80, 128, 0);
        JsonFiles.write(root.resolve("schedule.json"), all);
        JsonFiles.write(root.resolve("vocabulary.json"), Words012.vocabulary());
        JsonFiles.write(root.resolve("evaluation-commitment.json"), Map.of("seed", 120557, "lineages", 12,
            "assignment", "Six tracks, two independently seeded lineages each. Final generation requires a qualified specification.",
            "tracks", List.of("familiar", "unseen-composition", "chain", "construction", "unplanted", "abstraction"),
            "opened", false, "containsTargetsOrProofs", false));
        var verifier = ObservationStudy.verifier();
        JsonFiles.write(root.resolve("registration.json"), Map.of("protocol", PROTOCOL,
            "schedule", Curriculum.sha(root.resolve("schedule.json")), "vocabulary", Curriculum.sha(root.resolve("vocabulary.json")),
            "evaluation", Curriculum.sha(root.resolve("evaluation-commitment.json")), "lean", verifier.binaryHash(), "core", verifier.coreHash()));
    }

    private static void fill(List<Schedule> rows, String role, long seed, int count, int quota, int offset) {
        var sites = new java.util.SplittableRandom(seed);
        for (int i = 0; i < count; i++) rows.add(new Schedule(role + "-" + "%03d".formatted(i), role,
            i % 2 == 0 ? "fold" : "mixed", i, sites.nextLong(), offset + i / 2, quota));
    }

    private static void execute(Path root, int requested) throws Exception {
        long deadline = System.nanoTime() + 25 * 60_000_000_000L;
        var registration = JsonFiles.JSON.readTree(root.resolve("registration.json").toFile());
        check(root.resolve("schedule.json"), registration.required("schedule").asText());
        check(root.resolve("vocabulary.json"), registration.required("vocabulary").asText());
        check(root.resolve("evaluation-commitment.json"), registration.required("evaluation").asText());
        var verifier = ObservationStudy.verifier();
        if (!verifier.binaryHash().equals(registration.required("lean").asText()) ||
            !verifier.coreHash().equals(registration.required("core").asText())) throw new IOException("Pinned toolchain changed");
        var schedule = JsonFiles.JSON.readValue(root.resolve("schedule.json").toFile(), Schedule[].class);
        var committed = new ArrayList<Shard>();
        var missing = new ArrayList<Schedule>();
        for (var item : schedule) {
            var path = root.resolve("lineages").resolve(item.id()).resolve("commit.json");
            if (!Files.exists(path)) { missing.add(item); continue; }
            var shard = JsonFiles.JSON.readValue(path.toFile(), Shard.class);
            if (!item.equals(shard.schedule())) throw new IOException("Misplaced shard");
            check(root.resolve(shard.rows()), shard.digest());
            check(root.resolve(shard.basis()), shard.basisDigest());
            check(root.resolve(shard.dependencies()), shard.dependencyDigest());
            committed.add(shard);
        }
        try (var workers = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < Math.min(requested, missing.size()) && System.nanoTime() < deadline; i += 2) {
                var job = new ArrayList<java.util.concurrent.Future<Shard>>();
                for (int j = i; j < Math.min(i + 2, Math.min(requested, missing.size())); j++) {
                    var item = missing.get(j);
                    job.add(workers.submit(() -> generate(root, item)));
                }
                for (var future : job) {
                    var shard = future.get();
                    committed.add(shard);
                    System.out.printf("%s %s roots=%d screened=%d native=%.2fs%n", shard.schedule().id(),
                        shard.schedule().environment(), shard.roots(), shard.duplicates(), shard.nativeNanos() / 1e9);
                }
                summarize(root, committed);
            }
        }
        summarize(root, committed);
    }

    private static Shard generate(Path root, Schedule schedule) throws Exception {
        long start = System.nanoTime();
        Path lineage = Files.createDirectories(root.resolve("lineages").resolve(schedule.id()));
        Path attempt = Files.createTempDirectory(lineage, "attempt-");
        var verifier = ObservationStudy.verifier();
        var world = basis(verifier, attempt, schedule);
        var bases = nativeContext(world.basis());
        var all = new ArrayList<Stage>();
        var seen = new HashSet<String>();
        var rng = new Random(schedule.seed());
        int duplicates = 0, rejected = 0, draws = 0;
        for (; draws < schedule.quota() * 24 && all.size() < schedule.quota(); draws++) {
            Stage row = draft(world, rng, draws);
            if (row == null) { rejected++; continue; }
            if (!seen.add(row.key())) { duplicates++; continue; }
            all.add(row);
        }
        var rows = new ArrayList<Row>();
        long nativeTime = 0;
        int batches = 0;
        for (int i = 0; i < all.size(); i += BATCH) {
            var part = all.subList(i, Math.min(i + BATCH, all.size()));
            nativeTime += verify(root, verifier, attempt.resolve("native-" + i), bases, part, i, rows, true);
            batches++;
        }
        var payload = attempt.resolve("payload.json");
        JSON.writeValue(payload.toFile(), rows);
        String digest = Curriculum.sha(payload);
        var finalRows = attempt.resolve(digest + ".json");
        Files.move(payload, finalRows, StandardCopyOption.ATOMIC_MOVE);
        var index = attempt.resolve("dependencies.json");
        var dependency = new TreeMap<String,List<String>>();
        for (var row : rows) dependency.put(row.id(), row.audit().dependencies());
        JSON.writeValue(index.toFile(), dependency);
        var basisFile = attempt.resolve("basis.json");
        var shard = new Shard(schedule, relative(root, finalRows), digest, relative(root, basisFile), Curriculum.sha(basisFile),
            relative(root, index), Curriculum.sha(index), rows.size(), rows.stream().mapToInt(Row::positions).sum(),
            rows.stream().mapToLong(r -> r.program().size() + 1).sum(), draws, duplicates, rejected,
            System.nanoTime() - start, nativeTime, batches);
        var pending = attempt.resolve("commit.json");
        JsonFiles.write(pending, shard);
        Files.move(pending, lineage.resolve("commit.json"), StandardCopyOption.ATOMIC_MOVE);
        return shard;
    }

    private static World basis(LeanVerifier verifier, Path attempt, Schedule schedule) throws Exception {
        boolean mixed = schedule.environment().equals("mixed");
        var second = mixed ? Mixed012.world(schedule.world()) : null;
        var folds = mixed ? null : foldWorld(schedule.world());
        var proposals = new ArrayList<Concept.Proposal>(mixed ? second.declarations() : folds.definitions());
        if (!mixed) {
            var lesson = folds.lemma();
            var cert = inspect(new ProofProgram09.Context(proposals), lesson.goal(), lesson.program(), false, false).proof();
            if (cert == null) throw new IOException("Fold induction did not compile");
            proposals.add(new Concept.Proposal(901002, new Theorem(lesson.goal(), cert), List.of()));
        }
        var input = proposals.stream().map(p -> lean(p, null)).toList();
        var nativeResult = verifier.checkExercises(attempt.resolve("basis-native"), input, List.of(), TIME);
        var audited = proposals.stream().map(p -> new TypedStudy.Admission(p, nativeResult.roots().get("Genesis." + p.name()))).toList();
        String key = Experiment.digest(proposals.stream().map(Concept::lean).toList().toString());
        var profile = mixed ? second.offsets() : List.of(folds.base(), folds.offset(), folds.increment());
        var basis = new Basis(audited, profile, schedule.environment(), key);
        JsonFiles.write(attempt.resolve("basis.json"), basis);
        JsonFiles.write(attempt.resolve("basis-native/audit.json"), nativeResult);
        return new World(folds, second, basis);
    }

    static ProofFirst09.World foldWorld(int index) {
        var seen = new HashSet<List<Integer>>();
        for (long seed = 120001; ; seed += 1_003) {
            var world = ProofFirst09.world(seed);
            if (seen.add(List.of(world.base(), world.offset(), world.increment())) && seen.size() == index + 1) return world;
        }
    }

    private static Stage draft(World world, Random random, int draw) {
        Proposition goal;
        List<String> program;
        String mechanism;
        Certificate proof;
        int level = 1 + draw % 4;
        var context = new ProofProgram09.Context(world.basis().entries().stream().map(TypedStudy.Admission::declaration).toList());
        if (world.mixed() != null) {
            var row = Mixed012.derive(world.mixed(), random, draw);
            goal = row.goal();
            program = row.program();
            mechanism = row.mechanism();
            proof = Mixed012.compile(world.mixed().declarations(), goal, program);
        } else {
            var row = draw % 4 == 0 ? composedFold(world.folds(), random) : ProofFirst09.generate(random, world.folds(), 3 + draw % 3);
            goal = row.derivation().goal();
            program = row.derivation().program().stream().map(t -> "F_" + t.name()).toList();
            mechanism = row.family();
            proof = inspect(context, goal, row.derivation().program(), false, false).proof();
        }
        if (proof == null) throw new IllegalStateException("Internal derivation failed " + mechanism);
        if (!nontrivial(goal, context.typed())) return null;
        var input = Words012.context(world.basis().environment(), world.basis().profile(), goal);
        if (input.size() + program.size() + 1 > Words012.LIMIT) return null;
        String key = world.basis().fingerprint() + "/" + canonical(goal);
        int positions = (int)program.stream().filter(t -> !List.of("F_ALL", "F_ASSUME", "M_UNFOLD").contains(t)).count();
        return new Stage(key, mechanism, level, goal, proof, input, program, positions);
    }

    private static ProofFirst09.Candidate composedFold(ProofFirst09.World world, Random rng) {
        Term term = new Variable(0);
        for (int i = 0, steps = 1 + rng.nextInt(4); i < steps; i++) {
            term = rng.nextBoolean() ? new Apply(901000, List.of(term)) :
                new Apply(901001, List.of(term, Grounded011.wrap(zero(), rng.nextInt(3))));
        }
        var lhs = new Apply(901000, List.of(term));
        var rhs = Grounded011.wrap(new Apply(901001, List.of(term, zero())), world.offset());
        var program = new ArrayList<Token>(List.of(ALL, CONGR, OP0, HOLE, THEOREM, I0));
        program.addAll(encode(term, List.of(901000, 901001), -1));
        return new ProofFirst09.Candidate(4, "fold-composed-instantiation",
            new ProofFirst09.Derivation(new All(U, atom(new Apply(901000, List.of(lhs)), new Apply(901000, List.of(rhs)))),
                List.copyOf(program)), null);
    }

    private static boolean nontrivial(Proposition p, Typed.Context context) {
        return switch (p) {
            case All q -> nontrivial(q.body(), context);
            case Implies i -> !i.premise().equals(i.conclusion()) && nontrivial(i.conclusion(), context);
            case Some q -> nontrivial(q.body(), context);
            case Both b -> !b.left().equals(b.right()) && (nontrivial(b.left(), context) || nontrivial(b.right(), context));
            case Atom a -> !normalize(context, a.equality().left(), 8).equals(normalize(context, a.equality().right(), 8));
            default -> true;
        };
    }

    static String canonical(Proposition goal) {
        var sorts = new ArrayList<Integer>();
        while (goal instanceof All a) { sorts.add(a.sort()); goal = a.body(); }
        var premises = new ArrayList<String>();
        while (goal instanceof Implies i) {
            premises.add(key(i.premise()));
            goal = i.conclusion();
        }
        premises.sort(String::compareTo);
        return sorts + "/" + premises + "/" + key(goal);
    }

    private static String key(Proposition proposition) {
        if (proposition instanceof Atom atom) {
            var l = atom.equality().left();
            var r = atom.equality().right();
            while (l instanceof Constructor a && r instanceof Constructor b &&
                a.sort() == U && b.sort() == U && a.ordinal() == 1 && b.ordinal() == 1) {
                l = a.args().getFirst(); r = b.args().getFirst();
            }
            String left = Typed.key(l, Integer::toString), right = Typed.key(r, Integer::toString);
            return left.compareTo(right) < 0 ? left + "=" + right : right + "=" + left;
        }
        if (proposition instanceof Both both) return "and(" + key(both.left()) + "," + key(both.right()) + ")";
        if (proposition instanceof Some some) return "exists" + some.sort() + "(" + key(some.body()) + ")";
        return Constructive.key(proposition, Integer::toString);
    }

    private static long verify(Path root, LeanVerifier verifier, Path path, List<LeanVerifier.Declaration> context,
                               List<Stage> stages, int first, List<Row> rows, boolean bisection) throws Exception {
        var declarations = new ArrayList<LeanVerifier.Declaration>();
        for (int i = 0; i < stages.size(); i++) {
            var s = stages.get(i);
            declarations.add(lean(new Concept.Proposal(1_240_000 + first + i, new Theorem(s.goal(), s.proof()), List.of()), null));
        }
        LeanVerifier.Checked checked;
        long start = System.nanoTime();
        try {
            checked = verifier.checkExercises(path, context, declarations, TIME);
        } catch (IOException error) {
            JsonFiles.write(path.resolveSibling(path.getFileName() + "-failure.json"), Map.of("message", error.getMessage(), "roots", stages.size()));
            if (!bisection || stages.size() < 2) throw error;
            int half = stages.size() / 2;
            return System.nanoTime() - start +
                verify(root, verifier, path.resolveSibling(path.getFileName() + "-a"), context, stages.subList(0, half), first, rows, false) +
                verify(root, verifier, path.resolveSibling(path.getFileName() + "-b"), context, stages.subList(half, stages.size()), first + half, rows, false);
        }
        JsonFiles.write(path.resolve("audit.json"), checked);
        for (int i = 0; i < stages.size(); i++) {
            var s = stages.get(i);
            var id = Experiment.digest(s.key() + "|" + s.program() + "|" + s.proof());
            var audit = checked.roots().get(declarations.get(i).name());
            rows.add(new Row(id, s.key(), s.mechanism(), s.level(), s.goal(), s.proof(), s.input(), s.program(),
                s.positions(), binders(s.goal()), primitive(s.proof()), audit,
                relative(root, path.resolve("Candidate.lean")), checked.batch().sourceSha256()));
        }
        return checked.batch().verifierNanos();
    }

    private static int primitive(Certificate proof) {
        return 1 + proof.children().stream().mapToInt(Factory012::primitive).sum();
    }

    private static int binders(Proposition goal) {
        return switch (goal) {
            case All q -> 1 + binders(q.body());
            case Some q -> 1 + binders(q.body());
            case Both b -> Math.max(binders(b.left()), binders(b.right()));
            case Implies i -> Math.max(binders(i.premise()), binders(i.conclusion()));
            default -> 0;
        };
    }

    static List<LeanVerifier.Declaration> nativeContext(Basis basis) {
        return basis.entries().stream().map(x -> lean(x.declaration(), x.audit())).toList();
    }

    static LeanVerifier.Declaration lean(Concept.Proposal p, LeanVerifier.Decision audit) {
        return new LeanVerifier.Declaration("Genesis." + p.name(), p.kind(), Concept.lean(p), audit);
    }

    private static String relative(Path root, Path path) { return root.relativize(path).toString(); }

    static void check(Path path, String hash) throws IOException {
        if (!Curriculum.sha(path).equals(hash)) throw new IOException("Changed artifact " + path);
    }

    private static void summarize(Path root, List<Shard> shards) throws IOException {
        var counters = new TreeMap<String,Map<String,Long>>();
        for (var shard : shards) {
            var c = counters.computeIfAbsent(shard.schedule().role(), ignored -> new TreeMap<>());
            c.merge("roots", (long)shard.roots(), Long::sum);
            c.merge("positions", (long)shard.informedPositions(), Long::sum);
            c.merge("tokens", shard.tokens(), Long::sum);
            c.merge("lineages", 1L, Long::sum);
            c.merge("workerNanos", shard.nanos(), Long::sum);
            c.merge("nativeNanos", shard.nativeNanos(), Long::sum);
        }
        var temporary = Files.createTempFile(root, "summary-", ".tmp");
        JsonFiles.write(temporary, Map.of("shards", shards, "roles", counters, "scheduled", 88,
            "completed", shards.size(), "evaluationOpened", false));
        Files.move(temporary, root.resolve("factory-summary.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private Factory012() {}
}
