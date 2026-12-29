package genesis;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class CurriculumCampaign {
    static Map<String,Object> qualify(Path output, Path sealed, Path development) throws Exception {
        var original = JsonFiles.JSON.readTree(development.resolve("qualification.json").toFile());
        Curriculum.require(original.required("readiness").asText().equals("QUALIFIED_TRANSFER_RESEARCH")
            && original.required("seal").asText().equals(Curriculum.sha(sealed.resolve("seal.json"))), "Development is not qualified");
        Files.createDirectory(output);
        var replay = output.resolve("replay");
        var reproduced = JsonFiles.JSON.valueToTree(Curriculum.develop(replay, sealed));
        for (String key : List.of("readiness","seal","train","validation","plan","engine")) {
            Curriculum.require(reproduced.required(key).equals(original.required(key)), "Independent development replay changed " + key);
        }
        try (var files = Files.list(development)) {
            for (var entry : files.filter(p -> p.getFileName().toString().startsWith("exercises-")).toList()) {
                for (String artifact : List.of("Candidate.lean","lean.jsonl","stderr.log")) {
                    Curriculum.require(Files.mismatch(entry.resolve(artifact), replay.resolve(entry.getFileName()).resolve(artifact)) == -1,
                        "Native curriculum artifact changed during replay");
                }
            }
        }
        for (String role : List.of("train","validation")) {
            Curriculum.require(Curriculum.sha(development.resolve("training-data").resolve(role + ".jsonl"))
                .equals(original.required(role).asText()), "Typed examples changed");
        }
        var plan = Curriculum.read(sealed.resolve("plan.json"));
        var result = Map.<String,Object>of("protocol", "curriculum-transfer-research-1", "independentlyReplayed", true,
            "promotionAuthority", false, "seal", reproduced.required("seal"), "core", reproduced.required("engine"),
            "train", reproduced.required("train"), "validation", reproduced.required("validation"),
            "seed", plan.modelSeed(), "epochs", plan.epochs(), "qualification", Curriculum.sha(development.resolve("qualification.json")));
        JsonFiles.write(output.resolve("authorization.json"), result);
        return result;
    }

    static Map<String,Object> test(Path output, Path sealed, Path qualification, Path model, Path learner) throws Exception {
        var p = Curriculum.open(sealed);
        var auth = JsonFiles.JSON.readTree(qualification.toFile());
        var frozen = JsonFiles.JSON.readTree(model.resolve("frozen.json").toFile());
        Curriculum.require(auth.required("independentlyReplayed").asBoolean()
            && auth.required("seal").asText().equals(Curriculum.sha(sealed.resolve("seal.json")))
            && frozen.required("authorization").asText().equals(Curriculum.sha(qualification))
            && frozen.required("learner").asText().equals(Curriculum.sha(learner))
            && frozen.required("productionPromotion").asBoolean() == false, "Model has no matching frozen research lineage");
        for (String type : List.of("linear", "typed")) {
            Curriculum.require(frozen.required(type).asText().equals(Curriculum.sha(model.resolve(type + ".weights"))), "Frozen weights changed");
        }
        Files.createDirectory(output);
        // The spend marker lives beside the seal so another output path cannot reopen the final test.
        try (var marker = java.nio.channels.FileChannel.open(sealed.resolve("final-test.spent"),
                java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE)) {
            marker.write(java.nio.ByteBuffer.wrap(Curriculum.sha(model.resolve("frozen.json"))
                .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            marker.force(true);
        }
        var results = new ArrayList<Curriculum.Rollout>();
        var context = new ArrayList<Object>();
        var sealedTasks = new ArrayList<Object>();
        try (var policy = new ModelPipe(learner, model, output)) {
            for (int group : p.plan().groups().get("test")) {
                var world = CurriculumGeneration.world(group);
                var env = new CurriculumWorld(world.context());
                Curriculum.verifyContext(p, output, world, group);
                var exercises = new ArrayList<CurriculumGeneration.Exercise>();
                var references = new ArrayList<LeanVerifier.Declaration>();
                int[] ids = {8_000_000 + group * 120_000};
                for (var entry : p.seal().roles().get("test").stream().filter(r -> r.group() == group).toList()) {
                    var exercise = Curriculum.verifyTarget(p, "test", entry, world);
                    exercises.add(exercise);
                    var path = CurriculumGeneration.reference(exercise, env);
                    String witness = Curriculum.add(references, ids, exercise.task(), path);
                    sealedTasks.add(Map.of("task", exercise.task(), "reference", witness, "difficulty", path.size(),
                        "theoremUses", path.stream().filter(CurriculumWorld.Action::theorem).count()));
                }
                Curriculum.certify(p, output, world, references, group);
                for (String method : List.of("random","symbolic","linear","typed")) {
                    long start = System.nanoTime();
                    var claims = new ArrayList<LeanVerifier.Declaration>();
                    Path verification = Files.createDirectory(output.resolve(method + "-" + group));
                    for (var exercise : exercises) {
                        var result = Curriculum.run(exercise.task(), world, env, p.plan(), method, policy::choose, claims, ids);
                        int depth = exercise.witness().size() - 1;
                        results.add(new Curriculum.Rollout(result.method(), result.task(), result.group(), result.outcome(),
                            result.steps(), result.nativeSubmissions(), result.policyNanos(), result.proofRoot(), depth,
                            result.theoremUse(), result.congruenceDepth()));
                    }
                    var result = Curriculum.certify(p, verification, world, claims, group);
                    context.add(Map.of("group", group, "method", method, "totalNanos", System.nanoTime() - start,
                        "nativeNanos", result.batch().verifierNanos(), "rootAdmissions", claims.size(), "artifact", method + "-" + group));
                }
            }
        }
        var report = Map.<String,Object>of("track", "B_TRANSFER", "frozen", Curriculum.sha(model.resolve("frozen.json")),
            "runs", results, "timing", context, "tasks", sealedTasks, "promotionAuthority", false);
        JsonFiles.write(output.resolve("final.json"), report);
        return Map.of("track", "B_TRANSFER", "attempts", results.size(), "productionPromotion", false);
    }

    private static final class ModelPipe implements AutoCloseable {
        private final Process process;
        private final BufferedWriter send;
        private final BufferedReader receive;

        ModelPipe(Path jar, Path model, Path output) throws IOException {
            process = new ProcessBuilder("java", "-Xmx256m", "-jar", jar.toAbsolutePath().toString(),
                "curriculum-score", model.toAbsolutePath().toString()).redirectError(output.resolve("model-stderr.log").toFile()).start();
            send = process.outputWriter();
            receive = process.inputReader();
        }
        int choose(String method, CurriculumGraph.Graph graph) throws Exception {
            send.write(JsonFiles.JSON.writeValueAsString(Map.of("method", method, "input", graph)));
            send.newLine();
            send.flush();
            String reply = receive.readLine();
            if (reply == null) throw new IOException("Scorer exited before producing an admissible action");
            return JsonFiles.JSON.readTree(reply).required("action").asInt();
        }
        @Override public void close() throws Exception {
            send.close();
            try {
                if (!process.waitFor(10, TimeUnit.SECONDS) || process.exitValue() != 0) throw new IOException("Scorer did not close cleanly");
            } finally {
                if (process.isAlive()) process.destroyForcibly();
                receive.close();
            }
        }
    }

    private CurriculumCampaign() {}
}
