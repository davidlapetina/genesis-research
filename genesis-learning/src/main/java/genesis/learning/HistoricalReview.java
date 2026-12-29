package genesis.learning;

import ai.djl.Device;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Recomputes historical evidence without authorizing any state transition. */
final class HistoricalReview {
    static void review(Path dataset, Path lockPath, Path selection, Path output, String candidate,
                       List<Path> models, Device device) throws IOException {
        var lock = Data.read(lockPath);
        Data.require(lock.required("trainingDataset").asText().equals(Data.sha(dataset.resolve("dataset.json"))),
            "Historical lock dataset changed");
        var locked = Campaign.readLock(lockPath);
        var families = new HashSet<Integer>();
        for (var component : lock.required("candidates")) for (var family : component.required("variants")) families.add(family.asInt());
        var baselines = new ArrayList<>(List.of("v02-size", "interest"));
        if (models.stream().anyMatch(path -> path.getFileName().toString().equals("reference")) && !candidate.equals("java-reference")) {
            baselines.add("java-reference");
        }
        var protocol = new Gate.Protocol(candidate, baselines, families, 2, 8);
        Map<String,Object> gate;
        if (locked.rows().isEmpty()) gate = Gate.adjudicate(protocol, List.of());
        else {
            Path replay = Files.createTempFile(output.toAbsolutePath().getParent(), ".historical-scoring-", ".json");
            try {
                Evaluation.evaluate(locked.rows(), locked.cohorts(), dataset, null, selection, replay, models, device,
                    Map.of("lock", Data.sha(lockPath), "classification", "read-only-historical-review"));
                var evaluation = Data.read(replay);
                var binding = new Promotion.Protocol("", 0, Data.sha(dataset.resolve("dataset.json")), Data.sha(lockPath),
                    Data.sha(selection), candidate, "", Promotion.PolicyState.symbolic(), "", baselines,
                    families.stream().sorted().toList(), locked.rows().getFirst().request().required("width").asInt(),
                    2, 8, "", "", Gate.DEDUPLICATION);
                gate = Promotion.fromObservations(binding, locked, evaluation);
            } finally {
                Files.deleteIfExists(replay);
            }
        }
        Data.write(output, Map.of("classification", "historical-review", "authorizesPromotion", false,
            "lock", Data.sha(lockPath), "recomputedGate", gate));
    }

    private HistoricalReview() {}
}
