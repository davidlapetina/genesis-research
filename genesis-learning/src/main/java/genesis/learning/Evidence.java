package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class Evidence {
    static final String BOOTSTRAP = "3590420cf6d91256ae5aa2eb1c1c5f4fc33f1bea8446231178a2b2287c4658ef";

    record TrainingSet(Path directory, String manifest, int bootstrapStates, List<Data.Row> train, List<Data.Row> validation) {}

    static void approvedBootstrap(Path dataset) throws IOException {
        Data.require(BOOTSTRAP.equals(Data.sha(dataset.resolve("dataset.json"))), "Unapproved historical learning dataset");
        for (String part : Data.PARTS) Data.split(dataset, part);
    }

    static Data.Row verifiedBranch(Path branch) throws IOException {
        var row = Campaign.audited(branch);
        var receipt = Data.read(branch.resolveSibling("replay-receipt.json"));
        Data.require(receipt.path("version").asInt() == 1
            && receipt.required("request").asText().equals(row.id())
            && receipt.required("batch").asText().equals(Data.sha(branch))
            && receipt.required("replayed").asBoolean(), "Missing or inconsistent branch replay receipt");
        return row;
    }

    static TrainingSet training(Path dataset, Path bootstrap) throws IOException {
        approvedBootstrap(bootstrap);
        var manifest = Data.read(dataset.resolve("dataset.json"));
        Data.require(manifest.path("bootstrap").asText().equals(BOOTSTRAP), "Dataset bootstrap fingerprint changed");
        List<Data.Row> train = Data.split(dataset, "train"), validation = Data.split(dataset, "validation");
        var expected = new ArrayList<>(Data.split(bootstrap, "train"));
        Data.require(validation.equals(Data.split(bootstrap, "validation"))
            && Data.split(dataset, "test").equals(Data.split(bootstrap, "test")), "Reserved dataset membership changed");
        var sources = new HashMap<String, Data.Row>();
        for (var entry : manifest.required("sourceBranches").properties()) {
            Path source = Path.of(entry.getKey());
            Data.require(entry.getValue().asText().equals(Data.sha(source)), "Training source branch changed");
            var row = verifiedBranch(source);
            Data.require(sources.put(row.id(), row) == null, "Duplicate training provenance");
        }
        Data.require(train.size() == expected.size() + sources.size()
            && train.subList(0, expected.size()).equals(expected), "Training dataset does not match historical membership");
        for (var row : train.subList(expected.size(), train.size())) {
            Data.require(row.equals(sources.remove(row.id())), "Training observation differs from its replayed source");
        }
        Data.require(sources.isEmpty() && train.stream().map(Data.Row::snapshot).distinct().count() == train.size(),
            "Invalid distinct training states");
        return new TrainingSet(dataset, Data.sha(dataset.resolve("dataset.json")), expected.size(), train, validation);
    }

    static JsonNode trainingEligibility(TrainingSet dataset, List<TrainingSet> previous, Campaign.Locked locked,
                                        int minComponents, int minStarts, java.util.Set<Integer> families) {
        var seen = new HashSet<String>();
        previous.forEach(data -> data.train().forEach(row -> seen.add(row.snapshot())));
        var novel = dataset.train().stream().skip(dataset.bootstrapStates()).filter(row -> !seen.contains(row.snapshot())
            && !row.observed().isEmpty()).toList();
        var components = locked.cohorts().values().stream().map(cohort -> cohort.required("componentVariants").toString()).distinct().count();
        var starts = locked.rows().stream().map(Data.Row::snapshot).distinct().count();
        var variants = new HashSet<Integer>();
        locked.cohorts().values().forEach(c -> variants.add(c.required("variant").asInt()));
        long newFamilies = novel.stream().map(Data.Row::family).distinct().count();
        int independentNewFamilies = Campaign.components(novel.stream().collect(java.util.stream.Collectors.groupingBy(Data.Row::family))
            .values().stream().map(rows -> {
                var keys = new HashSet<String>();
                rows.forEach(row -> keys.addAll(row.keys()));
                return keys;
            }).toList());
        long newActions = novel.stream().flatMap(row -> row.observed().stream()
            .map(i -> row.actions().get(i).required("encoding").asText())).distinct().count();
        String reason = novel.isEmpty() ? "NO_NEW_ELIGIBLE_EXPERIENCE"
            : independentNewFamilies < 2 || newActions < 2 ? "INSUFFICIENT_NEW_DIVERSITY"
            : components < minComponents || starts < minStarts || !variants.equals(families) ? "NO_INDEPENDENT_EVALUATION"
            : "ELIGIBLE";
        return Data.JSON.valueToTree(Map.of("status", reason.equals("ELIGIBLE") ? "TRAINING_ELIGIBLE" : "TRAINING_SKIPPED",
            "reason", reason, "newStates", novel.size(), "newFamilyFingerprints", newFamilies,
            "newActionComponents", independentNewFamilies, "newActionEncodings", newActions,
            "evaluationComponents", components, "evaluationDistinctStarts", starts));
    }

    static Map<String,String> tree(Path root, String omitted) throws IOException {
        Data.require(Files.isDirectory(root) && !Files.isSymbolicLink(root), "Missing artifact directory " + root);
        var files = new TreeMap<String,String>();
        try (var walk = Files.walk(root)) {
            for (Path path : walk.sorted().toList()) {
                Data.require(!Files.isSymbolicLink(path), "Unexpected symbolic link in evidence: " + path);
                if (Files.isRegularFile(path) && !root.relativize(path).toString().equals(omitted)) {
                    files.put(root.relativize(path).toString(), Data.sha(path));
                }
            }
        }
        Data.require(!files.isEmpty(), "Empty evidence directory " + root);
        return files;
    }

    static void requireReceipt(Path root, String name) throws IOException {
        Data.require(Files.isRegularFile(root.resolve(name)), "Missing transaction receipt for " + root);
        Data.require(Data.read(root.resolve(name)).equals(Data.JSON.valueToTree(tree(root, name))),
            "Transaction artifact integrity error in " + root);
    }

    private Evidence() {}
}
