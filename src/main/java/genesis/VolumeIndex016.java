package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Independently reconciles the complete compressed archive into a streaming training inventory. */
public final class VolumeIndex016 {
    public static void main(String[] args) throws Exception {
        Panel016.registration();
        var run = Path.of(args[0]).toRealPath();
        var seen = new HashSet<String>();
        Panel016.dataset(run, seen);
        Panel016.historical(seen);
        for (String track : List.of("familiar", "composition")) {
            var file = run.resolve("policy/" + track + ".json");
            var reserved = JsonFiles.JSON.readTree(run.resolve("policy/registration.json").toFile());
            Factory012.check(file, reserved.required("panels").required(track).asText());
            for (var goal : JsonFiles.JSON.readTree(file.toFile())) seen.add(goal.required("key").asText());
        }
        var original = run.resolve("dataset.json");
        var snapshot = JsonFiles.JSON.readTree(original.toFile());
        var shards = new ArrayList<Panel016.Shard>();
        for (var shard : snapshot.required("shards"))
            shards.add(JsonFiles.JSON.treeToValue(shard, Panel016.Shard.class));
        var sources = new TreeMap<String,Integer>();
        shards.forEach(s -> sources.merge(s.source(), s.eligible(), Integer::sum));
        var mechanisms = new TreeMap<String,Integer>();
        var status = new TreeMap<String,String>();
        var audit = JsonFiles.JSON.readTree(run.resolve("epoch-audit.json").toFile());
        Factory012.check(original, audit.required("dataset").asText());
        long proofTokens = audit.required("proofTokens").asLong();
        long targetTokens = audit.required("targetTokens").asLong();
        var checked = new HashSet<String>();
        for (String stage : List.of("scaling", "scaling-million")) {
            var archive = run.resolve(stage);
            var summary = archive.resolve("summary.json");
            var tally = JsonFiles.JSON.readTree(summary.toFile());
            if (tally.required("status").asText().equals("RUNNING")) throw new IllegalStateException("Stage is still writing: " + stage);
            status.put(stage, Curriculum.sha(summary));
            int roots = 0;
            try (var files = Files.list(archive.resolve("commits"))) {
                for (var receipt : files.sorted().toList()) {
                    var item = JsonFiles.JSON.readValue(receipt.toFile(), Fresh015.Stored.class);
                    var proof = item.verification();
                    String source = "v016-" + stage;
                    Path rows = Storage015.object(archive, proof.digest());
                    if (!proof.digest().equals(item.files().get(proof.rows()).digest()) ||
                        !proof.basisDigest().equals(item.files().get(proof.basis()).digest()) ||
                        !proof.dependencyDigest().equals(item.files().get(proof.dependencies()).digest()))
                        throw new IllegalStateException("Rejected row, basis or dependency receipt");
                    for (var identity : item.files().values()) {
                        Path object = Storage015.object(archive, identity.digest());
                        if (checked.add(object.toString())) Storage015.verify(object, identity.digest());
                    }
                    var content = Panel016.rows(rows, proof.digest());
                    long shardProofTokens = 0;
                    for (var row : content) {
                        String key = row.required("key").asText();
                        var nativeReceipt = row.required("audit");
                        var leanPath = item.files().get(row.required("source").asText());
                        if (!seen.add(key) || !nativeReceipt.required("status").asText().equals("VERIFIED") ||
                            !nativeReceipt.required("axioms").isEmpty() || !nativeReceipt.required("forbidden").isEmpty() ||
                            leanPath == null || !leanPath.digest().equals(row.required("sourceHash").asText()))
                            throw new IllegalStateException("Duplicate, exposed or unauthenticated root " + key);
                        int program = row.required("program").size();
                        shardProofTokens += program + 1;
                        targetTokens += row.required("context").size() + program;
                        mechanisms.merge(proof.site().environment() + "/" + row.required("mechanism").asText(), 1, Integer::sum);
                    }
                    if (content.size() != proof.roots() || shardProofTokens != proof.programTokens())
                        throw new IllegalStateException("Unexpected committed shard extent " + receipt);
                    proofTokens += shardProofTokens;
                    roots += content.size();
                    shards.add(new Panel016.Shard(source, proof.site().environment(), rows.toString(), proof.digest(), List.of(), content.size()));
                    sources.merge(source, content.size(), Integer::sum);
                }
            }
            if (roots != tally.required("roots").asInt()) throw new IllegalStateException("Archive summary differed from decoded roots");
        }
        int total = sources.values().stream().mapToInt(Integer::intValue).sum();
        Storage015.commit(run.resolve("million-dataset.json"), Map.of("protocol", Panel016.PROTOCOL, "primaryDataset",
            Curriculum.sha(original), "roots", total, "proofTokens", proofTokens, "targetTokens", targetTokens,
            "vocabulary", snapshot.required("vocabulary").asText(), "vocabularyDigest", snapshot.required("vocabularyDigest").asText(),
            "shards", shards, "sources", sources));
        Storage015.commit(run.resolve("million-index-audit.json"), Map.of("rootCount", total, "sources", sources,
            "newMechanisms", mechanisms, "shards", shards.size(), "authenticatedNewObjects", checked.size(),
            "sealedSummaries", status, "completeMillion", total == 1_000_000,
            "manifest", Curriculum.sha(run.resolve("million-dataset.json"))));
    }

    private VolumeIndex016() {}
}
