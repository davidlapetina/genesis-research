package genesis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class TypedStudyEvidence {
    private static final Set<String> MEASUREMENTS = Set.of("elapsedNanos", "elapsedMillis", "retrievalNanos",
        "redundancyNanos", "eligibilityNanos", "sourceNanos", "verifierNanos", "generationNanos", "branchNanos");

    static Map<String,Object> validate(Path source, Path plan, Path replay) throws IOException, InterruptedException {
        var saved = JsonFiles.JSON.readValue(source.resolve("study.json").toFile(), TypedStudy.Study.class);
        require(saved.schema() == 1 && saved.protocolSha256().equals(JsonFiles.sha256(Files.readAllBytes(plan)))
            && Files.mismatch(plan, source.resolve("protocol.json")) == -1, "Study protocol differs from registered bytes");
        require(saved.engine().equals(Experiment.engineHash()), "Study executable differs");
        Path pilotFile = source.resolve("pilot.json");
        boolean isPilot = JsonFiles.JSON.readTree(plan.toFile()).has("recipes");
        require(isPilot == Files.isRegularFile(pilotFile), "Missing or unexpected readiness mode");
        TypedStudy.Study reproduced;
        ReadinessPilot.Accounting accounting = null;
        if (isPilot) {
            var mode = JsonFiles.JSON.readValue(pilotFile.toFile(), ReadinessPilot.RunMode.class).mode();
            require(mode.equals("coverage"), "Resource-limited trials do not authorize typed learning output");
            reproduced = ReadinessPilot.run(replay, plan, saved.family(), saved.arm(), mode);
            accounting = JsonFiles.JSON.readValue(source.resolve("accounting.json").toFile(), ReadinessPilot.Accounting.class);
            require(!accounting.cutoff() && Files.mismatch(source.resolve("accounting.json"), replay.resolve("accounting.json")) == -1,
                "Coverage or resource accounting differs from replay");
        } else {
            reproduced = TypedStudy.run(replay, plan, saved.family(), saved.arm());
        }
        var first = JsonFiles.JSON.valueToTree(saved);
        var second = JsonFiles.JSON.valueToTree(reproduced);
        stripMeasurements(first);
        stripMeasurements(second);
        require(first.equals(second), "Independent structural replay disagrees");
        require(Files.mismatch(source.resolve("Corpus.lean"), replay.resolve("Corpus.lean")) == -1,
            "Exported corpus differs from checked replay");
        var artifactNames = new HashSet<String>();
        for (int i = 0; i < saved.states().size(); i++) {
            var state = saved.states().get(i);
            String name = "state-%03d.json".formatted(i);
            require(JsonFiles.JSON.readTree(JsonFiles.JSON.writeValueAsBytes(state)).equals(JsonFiles.JSON.readTree(source.resolve(name).toFile())),
                "State publication disagrees with final study");
            for (var attempt : state.attempts()) compareArtifact(source, replay, artifactNames, attempt);
        }
        try (var files = Files.list(source)) {
            var actual = files.filter(Files::isDirectory).map(p -> p.getFileName().toString()).collect(java.util.stream.Collectors.toSet());
            artifactNames.add("recheck");
            require(actual.equals(artifactNames), "Unexpected or missing mathematical evidence");
        }
        String studyHash = JsonFiles.sha256(Files.readAllBytes(source.resolve("study.json")));
        var context = new java.util.TreeMap<String,Object>();
        var decisions = new ArrayList<Map<String,Object>>();
        int stateIndex = 0;
        for (var state : saved.states()) {
            var probabilities = accounting == null ? null : accounting.coverage().get(stateIndex).probabilities();
            context.putIfAbsent(state.snapshot(), state.context());
            for (int i = 0; i < state.offers().size(); i++) {
                final int action = i;
                var offer = state.offers().get(i);
                var outcome = state.attempts().stream().filter(a -> a.action() == action).findFirst().orElse(null);
                var row = new java.util.LinkedHashMap<String,Object>();
                row.put("index", i);
                row.put("stage", state.stage());
                row.put("phase", state.phase());
                row.put("snapshot", state.snapshot());
                row.put("family", saved.family());
                row.put("action", offer.proposal());
                row.put("admissible", offer.admissible());
                row.put("inclusion", offer.inclusion());
                row.put("admissibilityReason", offer.reason());
                row.put("outcome", outcome);
                row.put("observationStatus", outcome == null ? "UNEXPLORED" : outcome.outcome());
                if (isPilot) {
                    row.put("stateIndex", stateIndex);
                    row.put("selection", probabilities.get(i));
                    row.put("objectives", ReadinessLabels.labels(state.phase(), outcome));
                }
                decisions.add(row);
            }
            stateIndex++;
        }
        JsonFiles.write(replay.resolve("encoded.json"), Map.of("encoding", isPilot ? "typed-counterfactual-2" : "typed-counterfactual-1", "studySha256", studyHash,
            "family", saved.family(), "contexts", context, "rows", decisions, "productionTrainingEligible", false));
        return Map.of("verified", true, "sourceSha256", studyHash, "family", saved.family(), "arm", saved.arm(),
            "states", saved.states().size(), "observations", decisions.size(), "receiptInputs", artifactNames.size());
    }

    private static void compareArtifact(Path source, Path replay, Set<String> names, TypedStudy.Attempt attempt) throws IOException {
        if (attempt.receipt() != null) {
            String name = attempt.artifact();
            require(name != null && name.matches("state-[0-9]+-action-[0-9]+(-continuation)*") && names.add(name),
                "Duplicate or malformed checked artifact path");
            Path input = source.resolve(name).resolve("Candidate.lean");
            require(JsonFiles.sha256(Files.readAllBytes(input)).equals(attempt.receipt().sourceSha256()),
                "Stored candidate bytes differ from receipt");
            for (String file : new String[] {"Candidate.lean", "lean.jsonl", "stderr.log"}) {
                require(Files.mismatch(source.resolve(name).resolve(file), replay.resolve(name).resolve(file)) == -1,
                    "Candidate evidence disagrees with the independent verifier");
            }
        }
        if (attempt.continuation() != null) compareArtifact(source, replay, names, attempt.continuation());
    }

    private static void stripMeasurements(JsonNode node) throws IOException {
        if (node instanceof ObjectNode object) {
            for (String field : MEASUREMENTS) {
                var value = object.remove(field);
                require(value == null || value.isIntegralNumber() && value.asLong() >= 0, "Invalid cost measurement");
            }
        }
        for (var child : node) stripMeasurements(child);
    }

    private static void require(boolean valid, String message) throws IOException {
        if (!valid) throw new IOException(message);
    }

    private TypedStudyEvidence() {}
}
