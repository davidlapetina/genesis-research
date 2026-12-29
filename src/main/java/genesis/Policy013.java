package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Withheld Level 1 tasks and independently audited interactive rollouts. */
public final class Policy013 {
    private static final String REGISTRATION = "fe6a0118d191bf2de6f35741efa7817df5ef932e53afc89f1815e0e8687f306f";
    private static final long MILLIS = 1800;
    record Goal(String id, String key, String lineage, int index, int round, int difficulty, String environment,
                String basisFile, String basisHash, Proposition proposition, List<String> context, boolean unplanted) {}
    record Teacher(Goal goal, List<String> program, String source, String digest, LeanVerifier.Decision audit) {}
    record Trial(Goal goal, String status, Interactive013.Trace trace, int symbolicWork, long symbolicNanos, boolean retrievalAttempt,
                 LeanVerifier.Decision audit, String source, String digest, long verificationGroupNanos,
                 Certificate certificate) {}
    private record Prepared(Goal goal, Certificate proof, List<String> program) {}
    private record Attempt(Goal goal, Interactive013.Trace trace, int symbolicWork, long symbolicNanos,
                           boolean retrievalAttempt, Certificate proof) {}

    public static void reserve(Path root) throws Exception {
        var protocol = Path.of("V013_POLICY_REGISTRATION.md");
        Factory012.check(protocol, REGISTRATION);
        var directory = Files.createDirectory(root.resolve("policy"));
        Files.copy(protocol, directory.resolve("protocol.md"));
        var recovery = Path.of("V013_POLICY_RECOVERY.md");
        Factory012.check(recovery, "d5c3b70db0b8646903fc824c573fd2a8083c4d6bfc70a18e5eb5b4b24bd61174");
        Files.copy(recovery, directory.resolve("recovery.md"));
        var secondRecovery = Path.of("V013_POLICY_RECOVERY_02.md");
        Factory012.check(secondRecovery, "aadf395f32dbb05955146cf1e84c8d11d4caa78b99fd3423d581695013912821");
        Files.copy(secondRecovery, directory.resolve("recovery-02.md"));
        var thirdRecovery = Path.of("V013_POLICY_RECOVERY_03.md");
        Factory012.check(thirdRecovery, "1b8666de184ff218bd22fb4d768b842bcd47e3e2352da8ca40658b8b14da16bb");
        Files.copy(thirdRecovery, directory.resolve("recovery-03.md"));
        var seen = exposure();
        var qualification = new ArrayList<Goal>();
        var courses = new ArrayList<Goal>();
        var assessment = new ArrayList<Goal>();
        var composed = new ArrayList<Goal>();
        var unplanted = new ArrayList<Goal>();
        teacherPanel(root, directory, "acquisition", 130557, 56, seen, qualification, courses);
        teacherPanel(root, directory, "assessment", 130679, 8, seen, assessment, null);
        teacherPanel(root, directory, "composition", 130443, 2, seen, composed, null);
        var rng = new Random(130793 ^ 119L);
        for (var item : assessment.stream().filter(g -> g.index() == 0).toList()) {
            var basis = JsonFiles.JSON.readValue(root.resolve(item.basisFile()).toFile(), Factory013.Basis.class);
            for (int index = 0; index < 2; index++) {
                Proposition statement = basis.environment().equals("mixed") ?
                    Mixed012.conjecture(new Mixed012.World(basis.declarations(), basis.profile()), rng, index) :
                    ProofFirst09.unplanted(rng);
                String key = basis.fingerprint() + "/" + Factory012.canonical(statement);
                if (!seen.add(key)) continue;
                unplanted.add(new Goal(Experiment.digest(key), key, item.lineage(), index, -1, 4, item.environment(), item.basisFile(),
                    item.basisHash(), statement, Words012.context(item.environment(), basis.profile(), statement), true));
            }
        }
        var seals = new TreeMap<String,String>();
        for (var panel : Map.of("qualification", qualification, "courses", courses, "assessment", assessment,
                                "composition", composed, "unplanted", unplanted).entrySet()) {
            var file = directory.resolve(panel.getKey() + ".json");
            JsonFiles.write(file, panel.getValue());
            seals.put(panel.getKey(), Curriculum.sha(file));
        }
        JsonFiles.write(directory.resolve("registration.json"), Map.of("protocol", REGISTRATION, "panels", seals, "seedFinalOpened", false));
    }

    private static HashSet<String> exposure() throws Exception {
        var path = Path.of("runs/v012-scale");
        var seen = new HashSet<String>();
        for (var shard : JsonFiles.JSON.readTree(path.resolve("factory-summary.json").toFile()).required("shards")) {
            var rows = path.resolve(shard.required("rows").asText());
            Factory012.check(rows, shard.required("digest").asText());
            for (var root : JsonFiles.JSON.readTree(rows.toFile())) seen.add(root.required("key").asText());
        }
        return seen;
    }

    static void teacherPanel(Path root, Path out, String role, long seed, int quota, HashSet<String> seen,
                                     List<Goal> base, List<Goal> extra) throws Exception {
        teacherPanel(root, out, role, seed, quota, seen, base, extra, 16_000);
    }

    static void teacherPanel(Path root, Path out, String role, long seed, int quota, HashSet<String> seen,
                             List<Goal> base, List<Goal> extra, long nativeMillis) throws Exception {
        var random = new java.util.SplittableRandom(seed);
        for (int site = 0; site < 8; site++) {
            var rng = new Random(random.nextLong());
            String environment = site % 4 == 0 ? "fold" : "mixed";
            String lineage = role + "-" + site;
            int index = Math.floorMod(site * 7 + (int)(seed % 100), environment.equals("mixed") ? 64 : 48);
            var basis = Factory013.basis(environment, index);
            var fold = environment.equals("fold") ? Factory012.foldWorld(index) : null;
            boolean resumable = nativeMillis > 16_000;
            var directory = resumable ? Files.createDirectories(out.resolve(lineage)) : Files.createDirectory(out.resolve(lineage));
            var basisFile = directory.resolve("basis.json");
            if (resumable && Files.exists(basisFile)) {
                if (!JsonFiles.JSON.readValue(basisFile.toFile(), Factory013.Basis.class).equals(basis))
                    throw new IOException("Teacher basis changed on resume");
            } else JsonFiles.write(basisFile, basis);
            String stamp = Curriculum.sha(basisFile);
            var proofs = new ArrayList<Prepared>();
            int streak = 0;
            for (int draw = 0; draw < quota * 80 && proofs.size() < quota; draw++) {
                int pos = proofs.size();
                boolean newComposition = role.equals("composition") || (role.equals("acquisition") && pos >= 8 && (pos - 8) % 4 == 3);
                int difficulty = streak >= 128 ? 1 + rng.nextInt(5) : newComposition ? 4 : 1 + (pos % 3);
                var draft = newComposition || streak >= 64 ? Factory013.draw(basis, fold, rng, difficulty, rng.nextInt(8), false) :
                    familiar(basis, fold, rng, draw, difficulty);
                if (draft == null || !seen.add(draft.key())) { streak++; continue; }
                streak = 0;
                var lesson = draft.candidate();
                var goal = new Goal(Experiment.digest(draft.key()), draft.key(), lineage, pos,
                    extra != null && pos >= 8 ? (pos - 8) / 4 : -1,
                    difficulty, environment, root.relativize(basisFile).toString(), stamp, lesson.goal(), draft.context(), false);
                proofs.add(new Prepared(goal, draft.proof(), lesson.program()));
            }
            if (proofs.size() != quota) throw new IOException("Teacher cohort has insufficient distinct roots: " + lineage +
                " (" + proofs.size() + "/" + quota + ", last screened streak " + streak + ")");
            var inputs = new ArrayList<LeanVerifier.Declaration>();
            for (int j = 0; j < proofs.size(); j++) {
                var proof = proofs.get(j);
                inputs.add(Factory012.lean(new Concept.Proposal(1_360_000 + j,
                    new Theorem(proof.goal().proposition(), proof.proof()), List.of()), null));
            }
            var context = basis.declarations().stream().map(p -> Factory012.lean(p, null)).toList();
            var verifier = ObservationStudy.verifier();
            var checked = resumable ? Native015.check(verifier, directory.resolve("teacher-only"), context, inputs, nativeMillis) :
                verifier.checkExercises(directory.resolve("teacher-only"), context, inputs, nativeMillis);
            var rows = new ArrayList<Teacher>();
            for (int j = 0; j < proofs.size(); j++) {
                var proof = proofs.get(j);
                var audit = checked.roots().get(inputs.get(j).name());
                if (audit == null || audit.status() != LeanVerifier.Status.VERIFIED || !audit.axioms().isEmpty() ||
                    !audit.forbidden().isEmpty()) throw new IOException("Unverified teacher root in " + lineage);
                rows.add(new Teacher(proof.goal(), proof.program(), root.relativize(directory.resolve("teacher-only/Candidate.lean")).toString(),
                    checked.batch().sourceSha256(), audit));
                (proof.goal().round() < 0 ? base : extra).add(proof.goal());
            }
            JsonFiles.write(directory.resolve("teachers.json"), rows);
            JsonFiles.write(directory.resolve("teacher-only/audit.json"), checked);
        }
    }

    private static Factory013.Draft familiar(Factory013.Basis basis, ProofFirst09.World folds, Random rng, int draw, int level) {
        Derive013.Candidate candidate;
        if (folds == null) {
            var example = Mixed012.derive(new Mixed012.World(basis.declarations(), basis.profile()), rng, draw);
            candidate = new Derive013.Candidate(example.goal(), example.program(), List.of(), example.mechanism(), level);
        } else {
            var lesson = ProofFirst09.generate(rng, folds, 3 + draw % 3);
            candidate = new Derive013.Candidate(lesson.derivation().goal(),
                lesson.derivation().program().stream().map(t -> "F_" + t.name()).toList(), List.of(), lesson.family(), level);
        }
        var context = Words012.context(basis.environment(), basis.profile(), candidate.goal());
        if (context.size() + candidate.program().size() > Words012.LIMIT - 1) return null;
        var proof = Factory013.compile(basis, candidate.goal(), candidate.program());
        if (proof == null) return null;
        return new Factory013.Draft(basis.fingerprint() + "/" + Factory012.canonical(candidate.goal()), candidate, proof, null, context);
    }

    public static String run(Path root, String tag, String panel, int round, double previousYield, String mode,
                             Function<int[],float[]> model) throws Exception {
        return run(root, tag, panel, round, previousYield, mode, model, null);
    }

    static String run(Path root, String tag, String panel, int round, double previousYield, String mode,
                      Function<int[],float[]> model, java.util.function.ToDoubleFunction<double[]> value) throws Exception {
        return run(root, tag, panel, round, previousYield, mode, model, value, 16_000);
    }

    static String run(Path root, String tag, String panel, int round, double previousYield, String mode,
                      Function<int[],float[]> model, java.util.function.ToDoubleFunction<double[]> value,
                      long nativeMillis) throws Exception {
        var out = root.resolve("policy");
        var registration = JsonFiles.JSON.readTree(out.resolve("registration.json").toFile());
        var file = out.resolve(panel + ".json");
        Factory012.check(file, registration.required("panels").required(panel).asText());
        var all = JsonFiles.JSON.readValue(file.toFile(), Goal[].class);
        var chosen = new java.util.LinkedHashMap<String,List<Goal>>();
        for (var goal : all) {
            if (panel.endsWith("courses") && goal.round() != round) continue;
            chosen.computeIfAbsent(goal.lineage(), ignored -> new ArrayList<>()).add(goal);
        }
        if (panel.endsWith("courses")) for (var site : chosen.values()) {
            // The final slot is a structurally composed hard-tail exercise. Prefer more challenging
            // familiar goals once the same policy has closed at least half the preceding round.
            site.remove(previousYield >= .5 ? 0 : 2);
        }
        var destination = Files.createDirectories(out.resolve(tag));
        var trials = destination.resolve("trials.json");
        if (Files.exists(trials)) {
            for (var trial : JsonFiles.JSON.readValue(trials.toFile(), Trial[].class))
                if (trial.audit() != null) Factory012.check(root.resolve(trial.source()), trial.digest());
            return trials.toString();
        }
        var records = new ArrayList<Trial>();
        for (var group : chosen.entrySet()) {
            var saved = destination.resolve(group.getKey() + ".json");
            if (Files.exists(saved)) {
                var read = JsonFiles.JSON.readValue(saved.toFile(), Trial[].class);
                if (!java.util.Arrays.stream(read).map(Trial::goal).toList().equals(group.getValue()))
                    throw new IOException("Adaptive cohort or order changed on resume");
                records.addAll(List.of(read));
                continue;
            }
            var directory = Files.createTempDirectory(destination, group.getKey() + "-");
            var first = group.getValue().getFirst();
            Factory012.check(root.resolve(first.basisFile()), first.basisHash());
            var basis = JsonFiles.JSON.readValue(root.resolve(first.basisFile()).toFile(), Factory013.Basis.class);
            var attempts = new ArrayList<Attempt>();
            for (var goal : group.getValue()) {
                if (mode.equals("symbolic") || mode.equals("retrieval") || mode.equals("hybrid")) {
                    boolean hybrid = mode.equals("hybrid");
                    long start = System.nanoTime();
                    var r = Symbolic013.compare(basis, goal.proposition(), hybrid ? 128 : 256,
                        hybrid ? MILLIS / 2 : MILLIS, !mode.equals("symbolic"));
                    long symbolTime = System.nanoTime() - start;
                    var learned = hybrid && r.proof() == null ? Interactive013.prove(basis, goal.proposition(), goal.context(),
                        Interactive013.Mode.TYPED, model, 130557L, MILLIS / 2) : null;
                    attempts.add(new Attempt(goal, learned, r.work(), symbolTime, r.retrievalAttempt(),
                        learned == null ? r.proof() : learned.proof()));
                } else {
                    var r = Interactive013.prove(basis, goal.proposition(), goal.context(), Interactive013.Mode.valueOf(mode), model,
                        Long.parseUnsignedLong(goal.id().substring(0, 15), 16) ^ (round + 130557L), MILLIS, value);
                    attempts.add(new Attempt(goal, r, 0, 0, false, r.proof()));
                }
            }
            var result = certify(root, directory, basis, attempts, nativeMillis);
            var stage = directory.resolve("trials.json");
            JsonFiles.write(stage, result);
            Files.move(stage, saved, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            records.addAll(result);
        }
        JsonFiles.write(trials, records);
        return trials.toString();
    }

    private static List<Trial> certify(Path root, Path folder, Factory013.Basis basis, List<Attempt> attempts,
                                      long nativeMillis) throws Exception {
        var declarations = new ArrayList<LeanVerifier.Declaration>();
        for (int i = 0; i < attempts.size(); i++) {
            var row = attempts.get(i);
            if (row.proof() != null) declarations.add(Factory012.lean(new Concept.Proposal(1_370_000 + i,
                new Theorem(row.goal().proposition(), row.proof()), List.of()), null));
        }
        LeanVerifier.Checked checked = null;
        if (!declarations.isEmpty()) {
            try {
                checked = ObservationStudy.verifier().checkExercises(folder.resolve("native"), basis.declarations().stream()
                    .map(p -> Factory012.lean(p, null)).toList(), declarations, nativeMillis);
                JsonFiles.write(folder.resolve("native/audit.json"), checked);
            } catch (IOException problem) {
                JsonFiles.write(folder.resolve("native-failure.json"), Map.of("reason", problem.getMessage()));
            }
        }
        var trials = new ArrayList<Trial>();
        for (int i = 0; i < attempts.size(); i++) {
            var row = attempts.get(i);
            var receipt = checked == null ? null : checked.roots().get("Genesis.c" + (1_370_000 + i));
            String status = receipt != null ? receipt.status().name() : row.proof() != null ? "NATIVE_UNKNOWN" :
                row.trace() == null ? "UNRESOLVED" : row.trace().status();
            trials.add(new Trial(row.goal(), status, row.trace(), row.symbolicWork(), row.symbolicNanos(), row.retrievalAttempt(), receipt,
                receipt == null ? "" : root.relativize(folder.resolve("native/Candidate.lean")).toString(),
                receipt == null ? "" : checked.batch().sourceSha256(),
                checked == null ? 0 : checked.batch().verifierNanos(), row.proof()));
        }
        return List.copyOf(trials);
    }

    private Policy013() {}
}
