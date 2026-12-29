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
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executors;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.Typed.*;

/** Audited, resumable scaling campaign for the original two conservative environments. */
public final class Factory013 {
    private static final String PROTOCOL = "37b9520b551b2a3862b1985d8b4d4500c18794262f7cafe6b2816b3e07e0d141";
    private static final int TIME = 16_000;
    private static final int BATCH = 160;
    private static final com.fasterxml.jackson.databind.ObjectWriter JSON = JsonFiles.JSON.writer().without(SerializationFeature.INDENT_OUTPUT);
    record Site(String id, String role, String environment, int lineage, int world, long seed, int quota) {}
    record Commit(Site site, String rows, String digest, String keys, String keyDigest, String basis, String basisDigest,
                  String dependencies, String dependencyDigest, int roots, int draws, int duplicate, int rejected, int alternatives,
                  long programTokens, long contextTokens, long oracleNanos, long bytes, long elapsedNanos) {}
    record Draft(String key, Derive013.Candidate candidate, Certificate proof, Certificate alternative, List<String> context) {}
    record Basis(List<Concept.Proposal> declarations, List<Integer> profile, String environment, String fingerprint) {}
    record Prepared(Site site, Basis basis, List<Draft> roots, int draws, int duplicate, int rejected) {}
    private record Audited(List<Factory012.Row> rows, Map<String, String> alternateSources, long nanos) {}
    private record Environment(Basis basis, ProofFirst09.World folds, Mixed012.World mixed) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2) throw new IllegalArgumentException("Usage: Factory013 RUN [MAX_NEW_SHARDS]");
        Path root = Path.of(args[0]).toAbsolutePath().normalize();
        if (!Files.exists(root)) initialize(root);
        try (var channel = FileChannel.open(root.resolve("factory.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Scale factory already active");
            execute(root, args.length == 2 ? Integer.parseInt(args[1]) : 224);
        }
    }

    private static void initialize(Path root) throws Exception {
        var protocol = Path.of("V013_RESEARCH_PROTOCOL.md");
        Factory012.check(protocol, PROTOCOL);
        var stage = Files.createTempDirectory(root.getParent(), ".v013-init-");
        Files.createDirectory(stage.resolve("lineages"));
        Files.copy(protocol, stage.resolve("protocol.md"));
        var schedule = new ArrayList<Site>();
        add(schedule, "validation", 130329, 4);
        add(schedule, "train", 130217, 220);
        JsonFiles.write(stage.resolve("schedule.json"), schedule);
        JsonFiles.write(stage.resolve("vocabulary.json"), Words012.vocabulary());
        JsonFiles.write(stage.resolve("reserve.json"), Map.of("seed", 130793, "opened", false, "concreteTargetsGenerated", false,
            "tracks", List.of("familiar", "composition", "long-chain", "construction", "unplanted")));
        var verifier = ObservationStudy.verifier();
        var prior = Path.of("runs/v012-scale/factory-summary.json");
        JsonFiles.write(stage.resolve("registration.json"), Map.of("protocol", PROTOCOL,
            "schedule", Curriculum.sha(stage.resolve("schedule.json")), "vocabulary", Curriculum.sha(stage.resolve("vocabulary.json")),
            "reserve", Curriculum.sha(stage.resolve("reserve.json")), "lean", verifier.binaryHash(), "core", verifier.coreHash(),
            "oldCorpus", Curriculum.sha(prior), "target", 100_000, "workers", 4));
        Files.move(stage, root, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void add(List<Site> schedule, String role, long seed, int count) {
        var rng = new java.util.SplittableRandom(seed);
        for (int i = 0; i < count; i++) {
            boolean fold = i % 4 == 0;
            int world = Math.floorMod((role.equals("train") ? i * 19 : 601 + i * 27) + i / 4, fold ? 48 : 64);
            schedule.add(new Site(role + "-" + "%03d".formatted(i), role, fold ? "fold" : "mixed", i, world, rng.nextLong(), 512));
        }
    }

    private static void execute(Path root, int requested) throws Exception {
        if (requested < 0) throw new IllegalArgumentException("Negative shard limit");
        var gate = JsonFiles.JSON.readTree(root.resolve("registration.json").toFile());
        for (var entry : Map.of("schedule.json", "schedule", "protocol.md", "protocol", "vocabulary.json", "vocabulary",
            "reserve.json", "reserve").entrySet()) Factory012.check(root.resolve(entry.getKey()), gate.required(entry.getValue()).asText());
        var verifier = ObservationStudy.verifier();
        if (!verifier.binaryHash().equals(gate.required("lean").asText()) || !verifier.coreHash().equals(gate.required("core").asText()))
            throw new IOException("Pinned Lean changed");
        var seen = archivedExposure(gate.required("oldCorpus").asText());
        var schedule = JsonFiles.JSON.readValue(root.resolve("schedule.json").toFile(), Site[].class);
        var closed = new ArrayList<Commit>();
        var missing = new ArrayList<Site>();
        for (var site : schedule) {
            var mark = root.resolve("lineages").resolve(site.id()).resolve("commit.json");
            if (!Files.exists(mark)) { missing.add(site); continue; }
            var item = JsonFiles.JSON.readValue(mark.toFile(), Commit.class);
            if (!site.equals(item.site())) throw new IOException("Shard moved");
            Factory012.check(root.resolve(item.rows()), item.digest());
            Factory012.check(root.resolve(item.keys()), item.keyDigest());
            Factory012.check(root.resolve(item.basis()), item.basisDigest());
            Factory012.check(root.resolve(item.dependencies()), item.dependencyDigest());
            for (String key : Files.readAllLines(root.resolve(item.keys()))) {
                if (!seen.add(key)) throw new IOException("Duplicate admitted statement");
            }
            closed.add(item);
        }
        long deadline = System.nanoTime() + 45 * 60_000_000_000L;
        try (var workers = Executors.newFixedThreadPool(4)) {
            for (int i = 0; i < Math.min(requested, missing.size()) && System.nanoTime() < deadline; i += 4) {
                if (train(closed) >= 100_000 || closed.stream().mapToLong(Commit::bytes).sum() >= 12L * (1L << 30)) break;
                var requests = new ArrayList<java.util.concurrent.Future<Commit>>();
                for (int j = i; j < Math.min(i + 4, Math.min(requested, missing.size())); j++) {
                    var item = prepare(missing.get(j), seen);
                    requests.add(workers.submit(() -> verify(root, item)));
                }
                for (var result : requests) {
                    var shard = result.get();
                    closed.add(shard);
                    System.out.printf("%s %s roots=%d total=%d candidates=%d native=%.2fs%n", shard.site().id(), shard.site().environment(),
                        shard.roots(), train(closed), shard.draws(), shard.oracleNanos() / 1e9);
                }
                summary(root, closed);
            }
        }
        summary(root, closed);
    }

    private static Set<String> archivedExposure(String digest) throws Exception {
        var root = Path.of("runs/v012-scale");
        Factory012.check(root.resolve("factory-summary.json"), digest);
        var result = new HashSet<String>();
        for (var file : JsonFiles.JSON.readTree(root.resolve("factory-summary.json").toFile()).required("shards")) {
            var payload = root.resolve(file.required("rows").asText());
            Factory012.check(payload, file.required("digest").asText());
            for (var row : JsonFiles.JSON.readTree(payload.toFile())) result.add(row.required("key").asText());
        }
        return result;
    }

    static Basis basis(String name, int world) { return environment(name, world).basis(); }

    private static Environment environment(String environment, int index) {
        boolean mixed = environment.equals("mixed");
        var second = mixed ? Mixed012.world(index) : null;
        var folds = mixed ? null : Factory012.foldWorld(index);
        var proposals = new ArrayList<Concept.Proposal>(mixed ? second.declarations() : folds.definitions());
        if (!mixed) {
            var lesson = folds.lemma();
            var cert = inspect(new ProofProgram09.Context(proposals), lesson.goal(), lesson.program(), false, false).proof();
            if (cert == null) throw new IllegalArgumentException("Uncompiled fold declaration");
            proposals.add(new Concept.Proposal(901002, new Theorem(lesson.goal(), cert), List.of()));
        }
        var profile = mixed ? second.offsets() : List.of(folds.base(), folds.offset(), folds.increment());
        String key = Experiment.digest(proposals.stream().map(Concept::lean).toList().toString());
        return new Environment(new Basis(List.copyOf(proposals), profile, environment, key), folds, second);
    }

    static Draft draw(Basis basis, ProofFirst09.World fold, Random rng, int difficulty, int mode, boolean alternatives) {
        var candidate = fold == null ? Derive013.mixed(rng, difficulty, mode) : Derive013.fold(fold, rng, difficulty, mode);
        var input = Words012.context(basis.environment(), basis.profile(), candidate.goal());
        if (input.size() + candidate.program().size() + 1 > Words012.LIMIT) return null;
        var typing = new ProofProgram09.Context(basis.declarations());
        if (!nontrivial(candidate.goal(), typing.typed())) return null;
        Certificate proof = compile(basis, candidate.goal(), candidate.program());
        if (proof == null) return null;
        Certificate alternate = alternatives && !candidate.alternative().isEmpty() && !candidate.alternative().equals(candidate.program()) ?
            compile(basis, candidate.goal(), candidate.alternative()) : null;
        String key = basis.fingerprint() + "/" + Factory012.canonical(candidate.goal());
        return new Draft(key, candidate, proof, alternate, input);
    }

    static Certificate compile(Basis basis, Proposition goal, List<String> program) {
        if (basis.environment().equals("mixed")) return Mixed012.compile(basis.declarations(), goal, program);
        if (program.stream().anyMatch(t -> !t.startsWith("F_"))) return null;
        return inspect(new ProofProgram09.Context(basis.declarations()), goal,
            program.stream().map(t -> Token.valueOf(t.substring(2))).toList(), false, false).proof();
    }

    private static boolean nontrivial(Proposition goal, Typed.Context typed) {
        return switch (goal) {
            case All q -> nontrivial(q.body(), typed);
            case Implies i -> !i.premise().equals(i.conclusion()) && nontrivial(i.conclusion(), typed);
            case Some q -> nontrivial(q.body(), typed);
            case Both b -> !b.left().equals(b.right()) && nontrivial(b.left(), typed) && nontrivial(b.right(), typed);
            case Atom a -> !normalize(typed, a.equality().left(), 6).equals(normalize(typed, a.equality().right(), 6));
            default -> true;
        };
    }

    private static Prepared prepare(Site site, Set<String> seen) {
        return prepare(site, seen, false);
    }

    static Prepared prepare(Site site, Set<String> seen, boolean expanded) {
        var world = environment(site.environment(), site.world());
        var rng = new Random(site.seed());
        var accepted = new ArrayList<Draft>();
        int rejected = 0, duplicates = 0, draws = 0;
        for (; draws < site.quota() * 16 && accepted.size() < site.quota(); draws++) {
            int difficulty = site.role().equals("validation") ? 1 + draws % 5 : 1 + rng.nextInt(5);
            var row = draw(world.basis(), world.folds(), rng, difficulty,
                rng.nextInt(expanded && world.folds() == null ? 12 : 8), accepted.size() % 32 == 0);
            if (row == null) { rejected++; continue; }
            if (!seen.add(row.key())) { duplicates++; continue; }
            accepted.add(row);
        }
        return new Prepared(site, world.basis(), List.copyOf(accepted), draws, duplicates, rejected);
    }

    static Commit verify(Path root, Prepared current) throws Exception {
        return verify(root, current, TIME);
    }

    static Commit verify(Path root, Prepared current, long nativeMillis) throws Exception {
        long start = System.nanoTime();
        var lineage = Files.createDirectories(root.resolve("lineages").resolve(current.site().id()));
        var attempt = Files.createTempDirectory(lineage, "attempt-");
        var verifier = ObservationStudy.verifier();
        var context = current.basis().declarations().stream().map(p -> Factory012.lean(p, null)).toList();
        var roster = new ArrayList<Factory012.Row>();
        var alternatives = new TreeMap<String,String>();
        long nativeTime = 0;
        for (int i = 0; i < current.roots().size(); i += BATCH) {
            var part = current.roots().subList(i, Math.min(i + BATCH, current.roots().size()));
            var result = verifyPart(root, verifier, attempt.resolve("native-" + i), context, part, true, nativeMillis);
            roster.addAll(result.rows());
            alternatives.putAll(result.alternateSources());
            nativeTime += result.nanos();
        }
        var temp = attempt.resolve("rows.json");
        JSON.writeValue(temp.toFile(), roster);
        String digest = Curriculum.sha(temp);
        var payload = attempt.resolve(digest + ".json");
        Files.move(temp, payload, StandardCopyOption.ATOMIC_MOVE);
        var keys = attempt.resolve("keys.txt");
        Files.write(keys, roster.stream().map(Factory012.Row::key).toList());
        var basis = attempt.resolve("basis.json");
        JSON.writeValue(basis.toFile(), current.basis());
        var dependencies = attempt.resolve("dependencies.json");
        var index = new TreeMap<String, List<String>>();
        for (var row : roster) index.put(row.id(), row.audit().dependencies());
        JSON.writeValue(dependencies.toFile(), index);
        JSON.writeValue(attempt.resolve("alternatives.json").toFile(), alternatives);
        long bytes;
        try (var files = Files.walk(attempt)) {
            bytes = files.filter(Files::isRegularFile).mapToLong(file -> file.toFile().length()).sum();
        }
        var commit = new Commit(current.site(), relative(root, payload), digest, relative(root, keys), Curriculum.sha(keys), relative(root, basis),
            Curriculum.sha(basis), relative(root, dependencies), Curriculum.sha(dependencies), roster.size(), current.draws(), current.duplicate(),
            current.rejected(), alternatives.size(), roster.stream().mapToLong(r -> r.program().size() + 1).sum(),
            roster.stream().mapToLong(r -> r.context().size()).sum(), nativeTime, bytes, System.nanoTime() - start);
        var staging = attempt.resolve("commit.json");
        JsonFiles.write(staging, commit);
        Files.move(staging, lineage.resolve("commit.json"), StandardCopyOption.ATOMIC_MOVE);
        return commit;
    }

    private static Audited verifyPart(Path root, LeanVerifier verifier, Path directory, List<LeanVerifier.Declaration> context,
                                      List<Draft> rows, boolean bisection, long nativeMillis) throws Exception {
        var inputs = new ArrayList<LeanVerifier.Declaration>();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            inputs.add(Factory012.lean(new Concept.Proposal(1_340_000 + i,
                new Theorem(row.candidate().goal(), row.proof()), List.of()), null));
            if (row.alternative() != null) inputs.add(Factory012.lean(new Concept.Proposal(1_341_000 + i,
                new Theorem(row.candidate().goal(), row.alternative()), List.of()), null));
        }
        LeanVerifier.Checked checked;
        try {
            checked = verifier.checkExercises(directory, context, inputs, nativeMillis);
        } catch (IOException error) {
            JsonFiles.write(directory.resolveSibling(directory.getFileName() + "-failure.json"),
                Map.of("reason", error.getMessage(), "candidates", rows.size()));
            if (!bisection || rows.size() < 2) throw error;
            int half = rows.size() / 2;
            var a = verifyPart(root, verifier, directory.resolveSibling(directory.getFileName() + "-a"), context, rows.subList(0, half), false, nativeMillis);
            var b = verifyPart(root, verifier, directory.resolveSibling(directory.getFileName() + "-b"), context, rows.subList(half, rows.size()), false, nativeMillis);
            var result = new ArrayList<>(a.rows());
            result.addAll(b.rows());
            var alternate = new TreeMap<>(a.alternateSources());
            alternate.putAll(b.alternateSources());
            return new Audited(result, alternate, a.nanos() + b.nanos());
        }
        JSON.writeValue(directory.resolve("audit.json").toFile(), checked);
        var result = new ArrayList<Factory012.Row>();
        var alternatives = new TreeMap<String, String>();
        String source = relative(root, directory.resolve("Candidate.lean"));
        for (int i = 0; i < rows.size(); i++) {
            var draft = rows.get(i);
            var candidate = draft.candidate();
            String id = Experiment.digest(draft.key());
            var audit = checked.roots().get("Genesis.c" + (1_340_000 + i));
            int positions = (int)candidate.program().stream().filter(t -> !List.of("F_ALL", "F_ASSUME", "M_UNFOLD").contains(t)).count();
            result.add(new Factory012.Row(id, draft.key(), candidate.family(), candidate.difficulty(), candidate.goal(), draft.proof(),
                draft.context(), candidate.program(), positions, binders(candidate.goal()), primitive(draft.proof()), audit, source,
                checked.batch().sourceSha256()));
            if (draft.alternative() != null) alternatives.put(id, source + "#Genesis.c" + (1_341_000 + i));
        }
        return new Audited(List.copyOf(result), alternatives, checked.batch().verifierNanos());
    }

    private static int primitive(Certificate proof) { return 1 + proof.children().stream().mapToInt(Factory013::primitive).sum(); }
    private static int binders(Proposition goal) {
        return switch (goal) {
            case All q -> 1 + binders(q.body());
            case Some q -> 1 + binders(q.body());
            case Both b -> Math.max(binders(b.left()), binders(b.right()));
            case Implies i -> Math.max(binders(i.premise()), binders(i.conclusion()));
            default -> 0;
        };
    }
    private static long train(List<Commit> commits) {
        return commits.stream().filter(c -> c.site().role().equals("train")).mapToLong(Commit::roots).sum();
    }

    private static void summary(Path root, List<Commit> commits) throws IOException {
        var roles = new TreeMap<String,Map<String,Long>>();
        for (var c : commits) {
            var row = roles.computeIfAbsent(c.site().role(), ignored -> new TreeMap<>());
            for (var element : Map.of("roots",(long)c.roots(),"alternatives",(long)c.alternatives(),"lineages",1L,
                "draws",(long)c.draws(),"duplicates",(long)c.duplicate(),"rejected",(long)c.rejected(),
                "programTokens",c.programTokens(),"contextTokens",c.contextTokens(),"nativeNanos",c.oracleNanos(),"bytes",c.bytes()).entrySet())
                row.merge(element.getKey(), element.getValue(), Long::sum);
        }
        var temporary = Files.createTempFile(root, "summary-", ".tmp");
        JSON.writeValue(temporary.toFile(), Map.of("roles", roles, "shards", commits, "target", 100_000,
            "targetReached", train(commits) >= 100_000, "scienceOpened", false));
        Files.move(temporary, root.resolve("factory-summary.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static String relative(Path root, Path path) { return root.relativize(path).toString(); }

    private Factory013() {}
}
