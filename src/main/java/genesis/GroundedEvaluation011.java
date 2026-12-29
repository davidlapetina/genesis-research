package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.fasterxml.jackson.databind.JsonNode;

/** Development-side proof-completion controls. The sealed evaluation reservation is never scored here. */
public final class GroundedEvaluation011 {
    record Trial(Discovery011.Target target, String arm, String status, int work, long nanos, int modelCalls,
                 long inferenceNanos, int invalidOperands, LeanVerifier.Outcome audit, String source,
                 ProofSearch091.Result archivedMethod) {}

    public static void evaluate(Path root, String arm, Function<int[],float[]> frozen,
                                Function<JsonNode,float[][]> learned) throws Exception {
        var registered = JsonFiles.JSON.readTree(root.resolve("guidance-registration.json").toFile());
        var panel = root.resolve("development-targets.json");
        if (!Curriculum.sha(panel).equals(registered.required("panel").asText()) ||
            !List.of("frozen", "historical-symbolic", "grounded", "learned").contains(arm))
            throw new IllegalArgumentException("Unregistered development comparison");
        var directory = Files.createDirectory(root.resolve("guidance-" + arm));
        var goals = JsonFiles.JSON.readValue(panel.toFile(), Discovery011.Target[].class);
        var results = new ArrayList<Trial>();
        var basis = new Corpus(ObservationStudy.verifier());
        int count = 0;
        for (var target : goals) {
            if (target.lineage() < 6) continue;
            var out = directory.resolve("trial-" + count++);
            if (arm.equals("frozen") || arm.equals("historical-symbolic")) {
                var policy = arm.equals("frozen") ? new ProofSearch091.Policy(frozen, false) : null;
                var mode = policy == null ? ProofSearch091.Mode.DIRECT : ProofSearch091.Mode.GUIDED;
                var result = ProofSearch091.compare(root, out, basis, target.statement(), mode, policy,
                    List.of(), 4000, 96, 4, 4, 110329);
                var stats = result.counters();
                results.add(new Trial(target, arm, result.status(), stats.states() + stats.symbolicWork(),
                    result.nanos(), stats.modelCalls(), stats.modelNanos(), stats.invalid(), null, "", result));
            } else {
                int[] modelCalls = {0};
                long[] inference = {0};
                Grounded011.Advisor advisor = learned == null ? null : (focus, pending, library) -> {
                    long start = System.nanoTime();
                    var input = new Grounded011.Step(focus, pending, Grounded011.Action.CHAIN,
                        Grounded011.Choice.AMBIGUOUS, -1, null, library.stream().map(Grounded011.Lemma::id).toList(), null);
                    var logits = learned.apply(JsonFiles.JSON.valueToTree(input));
                    modelCalls[0]++;
                    inference[0] += System.nanoTime() - start;
                    return new Grounded011.Ranking(logits[1], logits[2]);
                };
                long start = System.nanoTime();
                var result = Grounded011.prove(target.statement(), List.of(), 96, 4000, 0, advisor);
                long remaining = 4000 - (System.nanoTime() - start) / 1_000_000L;
                LeanVerifier.Outcome audit = null;
                String source = "";
                if (result.certificate() != null && remaining > 0) {
                    audit = ProofCampaign09.verify(basis, target.statement(), result.certificate(), out, remaining);
                    source = root.relativize(out.resolve("Candidate.lean")).toString();
                }
                results.add(new Trial(target, arm, audit == null ? (result.exhausted() || remaining <= 0 ?
                    "RESOURCE_CENSORED" : "UNRESOLVED") : audit.decision().status().name(), result.work(),
                    System.nanoTime() - start, modelCalls[0], inference[0], result.invalidOperands(), audit, source, null));
            }
        }
        JsonFiles.write(directory.resolve("trials.json"), results);
        System.out.println(Map.of("arm", arm, "goals", results.size(), "verified",
            results.stream().filter(r -> r.status().equals("VERIFIED")).count()));
    }

    private GroundedEvaluation011() {}
}
