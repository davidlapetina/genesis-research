package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Promotion {
    record PolicyState(String name, String checkpoint, String weights) {
        boolean learned() { return !checkpoint.isEmpty(); }
        static PolicyState symbolic() { return new PolicyState(Gate.SYMBOLIC, "", ""); }
    }

    record Protocol(String research, int cycle, String dataset, String lock, String selection,
                    String candidate, String candidateWeights, PolicyState previous, String priorDecision,
                    List<String> baselines, List<Integer> families, int width, int minimumComponents, int minimumStarts,
                    String budgets, String ancestry, String deduplication) {}

    static Map<String,String> provenance(Path registered, Protocol protocol) throws IOException {
        return Map.of("protocol", Data.sha(registered), "dataset", protocol.dataset(), "lock", protocol.lock(),
            "selection", protocol.selection(), "candidateWeights", protocol.candidateWeights(),
            "incumbent", protocol.previous().learned() ? protocol.previous().weights() : Gate.SYMBOLIC);
    }

    static Map<String,Object> replay(Protocol protocol, Path registered, Campaign.Locked locked, Path dataset,
                                     Path selection, Path results, Path candidate, Device device) throws IOException {
        Data.require(Data.read(registered).equals(Data.JSON.valueToTree(protocol)), "Promotion protocol changed");
        Data.require(Training.inspect(candidate).weights().equals(protocol.candidateWeights())
            && Training.inspect(candidate).dataset().equals(protocol.dataset())
            && Data.sha(selection).equals(protocol.selection())
            && Data.sha(dataset.resolve("dataset.json")).equals(protocol.dataset()), "Promotion candidate or training inputs changed");
        Path incumbent = protocol.previous().learned() ? Path.of(protocol.previous().checkpoint()) : null;
        if (incumbent != null) {
            Data.require(Training.inspect(incumbent).weights().equals(protocol.previous().weights()), "Authorized incumbent has changed");
        }
        var bound = provenance(registered, protocol);
        Path replay = Files.createTempFile(results.getParent(), ".evaluation-replay-", ".json");
        try {
            Evaluation.evaluate(locked.rows(), locked.cohorts(), dataset, null, selection, replay,
                List.of(candidate), device, bound, incumbent);
            var evaluated = Data.read(replay);
            verifyReport(Data.read(results), evaluated, bound);
            return fromObservations(protocol, locked, evaluated);
        } finally {
            Files.deleteIfExists(replay);
        }
    }

    static void verifyReport(JsonNode recorded, JsonNode reevaluated, Map<String,String> provenance) throws IOException {
        Data.require(recorded.path("provenance").equals(Data.JSON.valueToTree(provenance)),
            "Evaluation weights or protocol differ from registered evidence");
        Data.require(semantic(recorded).equals(semantic(reevaluated)),
            "Evaluation aggregate or per-start decisions contradict independent evaluation");
    }

    static void verifyDecision(JsonNode saved, Object derived) throws IOException {
        Data.require(Data.same(saved, derived), "Saved promotion decision differs from authorized evidence");
    }

    static Map<String,Object> fromObservations(Protocol protocol, Campaign.Locked locked, JsonNode evaluation) throws IOException {
        var decisions = new HashMap<String, Map<String,Integer>>();
        for (var entry : evaluation.required("decisions")) {
            var choices = new HashMap<String,Integer>();
            for (var choice : entry.required("choices")) {
                Data.require(choice.required("action").isIntegralNumber()
                    && choices.put(choice.required("policy").asText(), choice.required("action").asInt()) == null,
                    "Duplicate or invalid policy choice");
            }
            Data.require(decisions.put(entry.required("request").asText(), choices) == null, "Duplicate evaluated start");
        }
        var starts = new ArrayList<Gate.Start>();
        for (var row : locked.rows()) {
            var choices = decisions.remove(row.id());
            var cohort = locked.cohorts().get(row.universe());
            Data.require(choices != null && cohort != null && row.request().path("width").asInt() == protocol.width(),
                "Missing evaluated start, family, or registered budget");
            starts.add(new Gate.Start(row, cohort.required("componentVariants").toString(),
                cohort.required("variant").asInt(), choices));
        }
        Data.require(decisions.isEmpty(), "Unexpected evaluation start");
        return Gate.adjudicate(new Gate.Protocol(protocol.candidate(), protocol.baselines(), Set.copyOf(protocol.families()),
            protocol.minimumComponents(), protocol.minimumStarts()), starts);
    }

    private static JsonNode semantic(JsonNode value) {
        var copy = value.deepCopy();
        normalize(copy);
        return copy;
    }

    private static void normalize(JsonNode node) {
        if (node instanceof ObjectNode object) {
            object.remove(List.of("stateEncodingNanos", "actionEncodingNanos", "inferenceNanos", "rankingNanos"));
        }
        if (node.isContainerNode()) node.forEach(Promotion::normalize);
    }

    static Set<String> exposure(Evidence.TrainingSet dataset) {
        var keys = new HashSet<String>();
        dataset.train().forEach(row -> keys.addAll(row.keys()));
        dataset.validation().forEach(row -> keys.addAll(row.keys()));
        return keys;
    }

    static void disjoint(Campaign.Locked lock, Set<String> exposure) throws IOException {
        for (var row : lock.rows()) {
            Data.require(java.util.Collections.disjoint(row.keys(), exposure), "Training ancestry overlaps evaluation evidence");
        }
    }

    static void prior(JsonNode record, PolicyState authorized) throws IOException {
        Data.require(record.path("previous").equals(Data.JSON.valueToTree(authorized)),
            "Saved prior policy differs from the authorized policy history");
    }

    private Promotion() {}
}
