package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Development proof closure and unplanted rollout evidence. Masks constrain syntax, while Lean judges proofs. */
public final class Evaluate012 {
    private static final long SEED = 120443;
    private static final long MILLIS = 4_000;
    private static final int PRIMITIVE = 256;
    record Goal(String id, String environment, String lineage, String basis, String basisDigest,
                Proposition statement, List<String> context, boolean unplanted) {}
    record Record(Goal goal, String arm, String status, int calls, int validSteps, int generated, int work, long elapsedNanos,
                  List<String> actions, Certificate candidate, LeanVerifier.Decision audit, String source, String digest,
                  List<String> acquiredDependencies) {}
    record StatementSample(String environment, String lineage, List<String> statementTokens, boolean wellTyped,
                           Proposition statement, String status) {}
    private record Search(Certificate proof, int work) {}
    private record Generated(List<String> actions, int calls, int validSteps, boolean invalid, Certificate certificate) {}

    public static void register(Path run) throws Exception {
        var summary = JsonFiles.JSON.readTree(run.resolve("factory-summary.json").toFile());
        var panel = new ArrayList<Goal>();
        for (var shard : summary.required("shards")) {
            var spec = shard.required("schedule");
            if (!spec.required("role").asText().equals("validation")) continue;
            var rowsFile = run.resolve(shard.required("rows").asText());
            Factory012.check(rowsFile, shard.required("digest").asText());
            var rows = new ArrayList<>(List.of(JsonFiles.JSON.readValue(rowsFile.toFile(), Factory012.Row[].class)));
            Collections.shuffle(rows, new Random(spec.required("seed").asLong() ^ SEED));
            for (var row : rows.stream().limit(4).toList())
                panel.add(new Goal(row.id(), spec.required("environment").asText(), spec.required("id").asText(),
                    shard.required("basis").asText(), shard.required("basisDigest").asText(), row.statement(), row.context(), false));
        }
        var training = new java.util.HashSet<String>();
        for (var shard : summary.required("shards")) {
            if (!shard.required("schedule").required("role").asText().equals("train")) continue;
            for (var row : JsonFiles.JSON.readTree(run.resolve(shard.required("rows").asText()).toFile()))
                training.add(Constructive.key(JsonFiles.JSON.treeToValue(row.required("statement"), Proposition.class), Integer::toString));
        }
        var exploratory = new ArrayList<Goal>();
        var random = new Random(SEED);
        var seen = new java.util.HashSet<>(training);
        panel.forEach(g -> seen.add(Constructive.key(g.statement(), Integer::toString)));
        for (var sample : panel.stream().collect(java.util.stream.Collectors.toMap(Goal::lineage, g -> g, (a,b) -> a,
            java.util.LinkedHashMap::new)).values()) {
            var basis = JsonFiles.JSON.readValue(run.resolve(sample.basis()).toFile(), Factory012.Basis.class);
            int size = exploratory.size();
            for (int i = 0; i < 64 && exploratory.size() < size + 8; i++) {
                Proposition statement = sample.environment().equals("mixed")
                    ? Mixed012.conjecture(new Mixed012.World(basis.entries().stream().map(TypedStudy.Admission::declaration).toList(),
                        basis.profile()), random, i)
                    : ProofFirst09.unplanted(random);
                String key = Constructive.key(statement, Integer::toString);
                if (!seen.add(key)) continue;
                try {
                    new Scope(basis.entries().stream().map(TypedStudy.Admission::declaration).toList()).validate(statement, List.of(), 0);
                } catch (IllegalArgumentException ex) { continue; }
                exploratory.add(new Goal(Experiment.digest(key), sample.environment(), sample.lineage(), sample.basis(), sample.basisDigest(),
                    statement, Words012.context(sample.environment(), basis.profile(), statement), true));
            }
        }
        JsonFiles.write(run.resolve("development-panel.json"), panel);
        JsonFiles.write(run.resolve("unplanted-training-panel.json"), exploratory);
        JsonFiles.write(run.resolve("development-registration.json"), Map.of("panel", Curriculum.sha(run.resolve("development-panel.json")),
            "unplanted", Curriculum.sha(run.resolve("unplanted-training-panel.json")), "seed", SEED, "millis", MILLIS,
            "primitiveWork", PRIMITIVE, "submissions", 1, "evaluationOpened", false));
    }

    public static void evaluate(Path run, String arm, Function<int[],float[]> model) throws Exception {
        var registration = JsonFiles.JSON.readTree(run.resolve("development-registration.json").toFile());
        if (arm.equals("sample-statements")) {
            declarations(run, registration, model);
            return;
        }
        boolean unplanted = arm.equals("unplanted-rollout");
        var panel = run.resolve(unplanted ? "unplanted-training-panel.json" : "development-panel.json");
        Factory012.check(panel, registration.required(unplanted ? "unplanted" : "panel").asText());
        var goals = JsonFiles.JSON.readValue(panel.toFile(), Goal[].class);
        var folder = Files.createDirectories(run.resolve("development-" + arm));
        var all = new ArrayList<Record>();
        int index = 0;
        for (var goal : goals) {
            var result = folder.resolve("trial-" + index + ".json");
            int id = index++;
            if (Files.exists(result)) {
                var old = JsonFiles.JSON.readValue(result.toFile(), Record.class);
                if (!old.goal().equals(goal) || !old.arm().equals(arm)) throw new IOException("Changed rollout");
                if (old.audit() != null) Factory012.check(run.resolve(old.source()), old.digest());
                all.add(old);
                continue;
            }
            var directory = Files.createTempDirectory(folder, "goal-" + id + "-");
            Factory012.check(run.resolve(goal.basis()), goal.basisDigest());
            var basis = JsonFiles.JSON.readValue(run.resolve(goal.basis()).toFile(), Factory012.Basis.class);
            var report = trial(run, directory, arm, model, goal, basis, id);
            var scratch = directory.resolve("result.json");
            JsonFiles.write(scratch, report);
            Files.move(scratch, result, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            all.add(report);
        }
        JsonFiles.write(folder.resolve("trials.json"), all);
        System.out.println(Map.of("arm", arm, "targets", all.size(), "verified",
            all.stream().filter(r -> r.status().equals("VERIFIED")).count()));
    }

    private static void declarations(Path run, com.fasterxml.jackson.databind.JsonNode registration, Function<int[],float[]> model)
            throws Exception {
        var panel = run.resolve("development-panel.json");
        Factory012.check(panel, registration.required("panel").asText());
        var goals = JsonFiles.JSON.readValue(panel.toFile(), Goal[].class);
        var vocabulary = Words012.vocabulary();
        var samples = new ArrayList<StatementSample>();
        var rng = new Random(SEED + 99);
        for (var goal : goals) {
            var basis = JsonFiles.JSON.readValue(run.resolve(goal.basis()).toFile(), Factory012.Basis.class);
            var known = basis.entries().stream().map(TypedStudy.Admission::declaration).toList();
            int start = goal.context().indexOf("CTX") + 1;
            var prefix = new ArrayList<>(goal.context().subList(0, start));
            var proposed = new ArrayList<String>();
            boolean ended = false;
            for (int step = 0; step < 100; step++) {
                var ids = prefix.stream().mapToInt(vocabulary::indexOf).toArray();
                float[] logits = model.apply(ids);
                int chosen = vocabulary.indexOf("PROVE");
                double best = Double.NEGATIVE_INFINITY;
                for (int i = vocabulary.indexOf("PROVE"); i < vocabulary.size(); i++) {
                    String option = vocabulary.get(i);
                    if (option.equals("EOS") || option.startsWith("N") || option.startsWith("M_") || option.startsWith("F_")) continue;
                    double score = logits[i] - .65 * Math.log(-Math.log(Math.max(1e-12, rng.nextDouble())));
                    if (score > best) { best = score; chosen = i; }
                }
                String word = vocabulary.get(chosen);
                if (word.equals("PROVE")) { ended = true; break; }
                proposed.add(word);
                prefix.add(word);
            }
            var structure = ended ? Words012.parse(proposed) : null;
            boolean valid = structure != null;
            if (valid) {
                try { new Scope(known).validate(structure, List.of(), 0); }
                catch (RuntimeException error) { valid = false; }
            }
            samples.add(new StatementSample(goal.environment(), goal.lineage(), List.copyOf(proposed), valid,
                valid ? structure : null, valid ? "UNPROVED_CANDIDATE" : "INVALID_OR_INCOMPLETE"));
        }
        JsonFiles.write(run.resolve("neural-statement-samples.json"), samples);
    }

    private static Record trial(Path run, Path dir, String arm, Function<int[],float[]> model, Goal goal,
                                Factory012.Basis basis, int ordinal) throws Exception {
        var vocabulary = Words012.vocabulary();
        var declarations = basis.entries().stream().map(TypedStudy.Admission::declaration).toList();
        var verifier = ObservationStudy.verifier();
        long start = System.nanoTime();
        long deadline = start + MILLIS * 1_000_000;
        boolean assisted = arm.equals("assisted");
        boolean retrieve = arm.equals("fallback-library");
        long inferenceDeadline = deadline - 600_000_000L;
        var generated = model == null ? new Generated(List.of(), 0, 0, false, null) :
            generation(goal, declarations, vocabulary, model, inferenceDeadline, arm.equals("unplanted-rollout"), ordinal);
        var candidate = generated.certificate();
        int work = 0;
        if (candidate == null && (assisted || model == null)) {
            var plain = declarations.stream().filter(p -> !p.theorem()).toList();
            int searchCap = (assisted ? PRIMITIVE - generated.calls() : PRIMITIVE);
            int first = Math.min(64, searchCap);
            var cheap = search(goal, plain, first, inferenceDeadline);
            work += cheap.work();
            candidate = cheap.proof();
            if (candidate == null && work < searchCap && System.nanoTime() < inferenceDeadline) {
                var later = search(goal, retrieve ? declarations : plain, searchCap - work, inferenceDeadline);
                work += later.work();
                candidate = later.proof();
            }
        }
        LeanVerifier.Decision audit = null;
        String source = "", digest = "";
        String status = generated.invalid() ? "INVALID_PROGRAM" : "UNRESOLVED";
        long left = (deadline - System.nanoTime()) / 1_000_000L;
        if (candidate != null && left > 0) {
            // Validate archived basis independently through the same submission. Context declarations do not
            // share the trainee's candidate or its terminal reward.
            var submission = new Concept.Proposal(1_250_000 + ordinal, new Theorem(goal.statement(), candidate), List.of());
            try {
                var checked = verifier.checkExercises(dir.resolve("native"), Factory012.nativeContext(basis),
                    List.of(Factory012.lean(submission, null)), left);
                audit = checked.roots().get("Genesis." + submission.name());
                source = run.relativize(dir.resolve("native/Candidate.lean")).toString();
                digest = checked.batch().sourceSha256();
                status = audit.status().name();
                JsonFiles.write(dir.resolve("native/audit.json"), checked);
            } catch (IOException ex) {
                status = "UNKNOWN_NATIVE";
                JsonFiles.write(dir.resolve("native-error.json"), Map.of("message", ex.getMessage()));
            }
        } else if (System.nanoTime() >= inferenceDeadline || work >= PRIMITIVE) status = "RESOURCE_CENSORED";
        List<String> used = audit == null ? List.of() : audit.dependencies().stream().filter(n -> n.equals("Genesis.c901002")).toList();
        return new Record(goal, arm, status, generated.calls(), generated.validSteps(), generated.actions().size(), work,
            System.nanoTime() - start, generated.actions(), candidate, audit, source, digest, used);
    }

    private static Search search(Goal goal, List<Concept.Proposal> declarations, int cap, long deadline) {
        try {
            var budget = new ConstructiveSearch(new Scope(declarations), cap, () -> System.nanoTime() >= deadline, List.of(),
                null, Math.min(128, cap)).prove(goal.statement());
            return new Search(budget.certificate(), budget.work());
        } catch (IllegalArgumentException unsupported) {
            return new Search(null, 0);
        }
    }

    private static Generated generation(Goal goal, List<Concept.Proposal> declarations, List<String> vocabulary,
                                        Function<int[],float[]> model, long deadline, boolean sample, int ordinal) {
        var context = new ProofProgram09.Context(declarations);
        var prefix = new ArrayList<Integer>();
        for (var token : goal.context()) prefix.add(vocabulary.indexOf(token));
        var actions = new ArrayList<String>();
        var old = new ArrayList<Token>();
        var rng = new Random(SEED + ordinal);
        var eligible = new ArrayList<Integer>();
        String tag = goal.environment().equals("mixed") ? "M_" : "F_";
        for (int j = 0; j < vocabulary.size(); j++)
            if (vocabulary.get(j).startsWith(tag) || vocabulary.get(j).equals("EOS")) eligible.add(j);
        int valid = 0, calls = 0;
        Certificate proof = null;
        while (prefix.size() < Words012.LIMIT && calls < 120 && System.nanoTime() < deadline) {
            float[] logits = model.apply(prefix.stream().mapToInt(Integer::intValue).toArray());
            calls++;
            int chosen = eligible.getFirst();
            double best = Double.NEGATIVE_INFINITY;
            for (var next : eligible) {
                double score = logits[next] - (sample ? .75 * Math.log(-Math.log(Math.max(1e-12, rng.nextDouble()))) : 0);
                if (score > best) { best = score; chosen = next; }
            }
            var token = vocabulary.get(chosen);
            actions.add(token);
            if (token.equals("EOS")) return new Generated(List.copyOf(actions), calls, valid, false, proof);
            if (proof != null) return new Generated(List.copyOf(actions), calls, valid, true, null);
            prefix.add(chosen);
            if (tag.equals("M_")) {
                var state = Mixed012.inspect(declarations, goal.statement(), actions);
                if (state.invalid()) return new Generated(List.copyOf(actions), calls, valid, true, null);
                proof = state.proof();
            } else {
                old.add(Token.valueOf(token.substring(2)));
                var state = inspect(context, goal.statement(), old, false, false);
                if (state.failure() != null) return new Generated(List.copyOf(actions), calls, valid, true, null);
                proof = state.proof();
            }
            valid++;
        }
        return new Generated(List.copyOf(actions), calls, valid, false, null);
    }

    private Evaluate012() {}
}
