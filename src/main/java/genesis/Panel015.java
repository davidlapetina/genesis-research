package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** Proof-level development panels separated from both storage eligibility and transfer. */
public final class Panel015 {
    public static void reserve(Path root) throws Exception {
        Factory012.check(Path.of("V015_RESEARCH_PROTOCOL.md"), Storage015.PROTOCOL);
        Factory012.check(Path.of("V015_NATIVE_RECOVERY.md"), "b9b233d209cfabd61bf46ddfc907d517bd24547b57e4716b00c23ce673d63a4f");
        Factory012.check(Path.of("V015_RESUMPTION_ADDENDUM.md"), Native015.REGISTRATION);
        var directory = root.resolve("policy");
        if (Files.exists(directory.resolve("registration.json"))) return;
        Files.createDirectories(directory);
        var manifest = JsonFiles.JSON.readTree(root.resolve("corpus/manifest.json").toFile());
        boolean recovered = manifest.required("recovery").asBoolean();
        if (recovered) Factory012.check(Path.of("V015_ARCHIVE_RECOVERY.md"), Storage015.RECOVERY);
        var seen = recovered ? new java.util.HashSet<String>() : Role014.exposure();
        if (recovered) for (var shard : manifest.required("shards")) {
            if (shard.required("version").asText().equals("v014-cumulative")) continue;
            var digest = shard.required("rows").required("digest").asText();
            try (var input = new java.util.zip.GZIPInputStream(Files.newInputStream(root.resolve("corpus/objects/" + digest + ".gz")))) {
                for (var row : JsonFiles.JSON.readTree(input)) seen.add(row.required("key").asText());
            }
        }
        var last = Path.of("runs/v014-cumulative");
        for (var shard : JsonFiles.JSON.readTree(last.resolve("factory-summary.json").toFile()).required("shards")) {
            var keys = last.resolve(shard.required("keys").asText());
            Factory012.check(keys, shard.required("keyDigest").asText());
            seen.addAll(Files.readAllLines(keys));
        }
        var panels = JsonFiles.JSON.readTree(last.resolve("policy/registration.json").toFile()).required("panels");
        for (var entry : panels.properties()) {
            var file = last.resolve("policy/" + entry.getKey() + ".json");
            Factory012.check(file, entry.getValue().asText());
            for (var goal : JsonFiles.JSON.readTree(file.toFile())) seen.add(goal.required("key").asText());
        }
        var hashes = new TreeMap<String,String>();
        for (String track : java.util.List.of("familiar", "composition")) {
            var goals = new ArrayList<Policy013.Goal>();
            long seed = switch (track) { case "familiar" -> 150373; case "composition" -> 150409; default -> 150431; };
            Policy013.teacherPanel(root, directory, track, seed, 4, seen, goals, null, 90_000);
            var file = directory.resolve(track + ".json");
            JsonFiles.write(file, goals);
            hashes.put(track, Curriculum.sha(file));
        }
        JsonFiles.write(directory.resolve("registration.json"), Map.of("panels", hashes, "finalSeed", 159901,
            "finalOpened", false, "protocol", Storage015.PROTOCOL));
    }

    public static void evaluate(Path root, String id, Function<int[],float[]> model) throws Exception {
        for (String panel : java.util.List.of("familiar", "composition"))
            Policy013.run(root, id + "-" + panel, panel, -1, 0, "TYPED", model, null, 90_000);
    }

    private Panel015() {}
}
