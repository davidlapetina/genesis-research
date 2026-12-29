package genesis;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.zip.GZIPInputStream;

/** Hash-pinned corpus inventory and out-of-exposure proof assessment. */
public final class Panel016 {
    public static final String PROTOCOL = "b13801e1f58e7c93a598f79530f2b02727811c719cce6c2f78642da35645ea19";
    static final Path PRIOR = Path.of("runs/v015-multiverse");
    record Shard(String source, String environment, String rows, String digest, List<Integer> omitted, int eligible) {}

    static void registration() throws Exception {
        Factory012.check(Path.of("V016_RESEARCH_PROTOCOL.md"), PROTOCOL);
        Factory012.check(PRIOR.resolve("corpus/manifest.json"),
            "3b71c62c2311d3b0bd433bab0bdb3ee0d92a8430be901f2483b1628f7bd3194f");
        Factory012.check(PRIOR.resolve("evidence.sha256"),
            "47bfb743e0febff5a821db9229409f07bf38e122a0832dfe714154fd3c7e14e0");
    }

    public static void reserve(Path root) throws Exception {
        registration();
        var directory = Files.createDirectories(root.resolve("policy"));
        var commitment = directory.resolve("registration.json");
        if (Files.exists(commitment)) return;
        var seen = new HashSet<String>();
        dataset(root, seen);
        historical(seen);
        var hashes = new TreeMap<String,String>();
        for (String track : List.of("familiar", "composition")) {
            var goals = new ArrayList<Policy013.Goal>();
            var seeds = track.equals("familiar") ? List.of(160373L, 160409L) : List.of(160443L, 160477L);
            for (long seed : seeds) {
                var block = Files.createDirectories(directory.resolve("block-" + seed));
                var local = new ArrayList<Policy013.Goal>();
                Policy013.teacherPanel(root, block, track, seed, 4, seen, local, null, 90_000);
                for (var g : local) goals.add(new Policy013.Goal(g.id(), g.key(), g.lineage() + "-" + seed, g.index(), g.round(),
                    g.difficulty(), g.environment(), g.basisFile(), g.basisHash(), g.proposition(), g.context(), g.unplanted()));
            }
            var file = directory.resolve(track + ".json");
            Storage015.commit(file, goals);
            hashes.put(track, Curriculum.sha(file));
        }
        Storage015.commit(commitment, Map.of("panels", hashes, "protocol", PROTOCOL,
            "dataset", Curriculum.sha(root.resolve("dataset.json")), "historicalReservesOpened", false));
    }

    static void historical(HashSet<String> seen) throws Exception {
        for (Path base : List.of(Path.of("runs/v014-cumulative"), PRIOR)) {
            var panel = JsonFiles.JSON.readTree(base.resolve("policy/registration.json").toFile()).required("panels");
            for (var entry : panel.properties()) {
                var file = base.resolve("policy/" + entry.getKey() + ".json");
                Factory012.check(file, entry.getValue().asText());
                for (var row : JsonFiles.JSON.readTree(file.toFile())) seen.add(row.required("key").asText());
            }
        }
    }

    static void dataset(Path run, HashSet<String> seen) throws Exception {
        var corpus = PRIOR.resolve("corpus");
        var shards = new ArrayList<Shard>();
        var archive = JsonFiles.JSON.readTree(corpus.resolve("manifest.json").toFile());
        int count = 0;
        for (var row : archive.required("shards")) {
            String digest = row.required("rows").required("digest").asText();
            var omitted = new ArrayList<Integer>();
            row.required("omitted").forEach(i -> omitted.add(i.asInt()));
            var file = Storage015.object(corpus, digest);
            var contents = rows(file, digest);
            var skip = new HashSet<>(omitted);
            int eligible = 0;
            for (int i = 0; i < contents.size(); i++) {
                String key = contents.get(i).required("key").asText();
                if (skip.contains(i)) continue;
                if (!seen.add(key)) throw new IllegalStateException("Duplicate eligible recovered root");
                eligible++;
            }
            if (eligible != row.required("eligible").asInt()) throw new IllegalStateException("Corrupted corpus inventory");
            shards.add(new Shard(row.required("version").asText(), row.required("environment").asText(), file.toString(), digest, omitted, eligible));
            count += eligible;
        }
        if (count != 335_218) throw new IllegalStateException("Unexpected original corpus extent");
        // Fresh evidence is identified by the original sealed commit bytes and decoded row digests.
        var seal = new TreeMap<String,String>();
        for (String line : Files.readAllLines(PRIOR.resolve("evidence.sha256"))) seal.put(line.substring(66), line.substring(0, 64));
        var fresh = PRIOR.resolve("fresh");
        for (int site = 0; site < 16; site++) {
            var marker = fresh.resolve("commits/fresh-%02d.json".formatted(site));
            Factory012.check(marker, seal.get(marker.toString()));
            var item = JsonFiles.JSON.readValue(marker.toFile(), Fresh015.Stored.class);
            var record = item.verification();
            var selected = item.files().get(record.rows());
            if (!selected.digest().equals(record.digest())) throw new IllegalStateException("Fresh row receipt mismatch");
            var file = Storage015.object(fresh, selected.digest());
            var contents = rows(file, selected.digest());
            if (contents.size() != record.roots()) throw new IllegalStateException("Fresh row count mismatch");
            for (var row : contents) {
                if (!seen.add(row.required("key").asText())) throw new IllegalStateException("Duplicate fresh root");
            }
            shards.add(new Shard("v015-fresh", record.site().environment(), file.toString(), selected.digest(), List.of(), contents.size()));
            count += contents.size();
        }
        if (count != 343_410) throw new IllegalStateException("Unexpected combined corpus extent");
        var vocabulary = corpus.resolve("vocabulary.json");
        Factory012.check(vocabulary, seal.get(vocabulary.toString()));
        var target = run.resolve("dataset.json");
        var specification = Map.of("protocol", PROTOCOL, "vocabulary", vocabulary.toString(),
            "vocabularyDigest", Curriculum.sha(vocabulary), "roots", count, "shards", shards);
        if (!Files.exists(target)) Storage015.commit(target, specification);
        else if (!JsonFiles.JSON.readTree(target.toFile()).equals(JsonFiles.JSON.valueToTree(specification)))
            throw new IllegalStateException("Frozen snapshot changed");
    }

    static JsonNode rows(Path file, String hex) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        JsonNode result;
        try (var input = new DigestInputStream(new GZIPInputStream(Files.newInputStream(file)), digest)) {
            result = JsonFiles.JSON.readTree(input.readAllBytes());
        }
        if (!HexFormat.of().formatHex(digest.digest()).equals(hex) || !result.isArray())
            throw new IllegalStateException("Bad compressed row object " + file);
        return result;
    }

    public static void evaluate(Path root, String id, Function<int[],float[]> model) throws Exception {
        registration();
        for (String panel : List.of("familiar", "composition"))
            Policy013.run(root, id + "-" + panel, panel, -1, 0, "TYPED", model, null, 90_000);
    }

    public static void recheck(Path root, String id, String track, Function<int[],float[]> model) throws Exception {
        registration();
        Factory012.check(Path.of("V016_BUDGET_RECHECK.md"),
            "d355bb50c4a2d8d246d093ce817b3f4b6a65fb52c79c0e9500e3dd203aad8b33");
        if (!List.of("familiar", "composition").contains(track)) throw new IllegalArgumentException("Unknown assessment track");
        Policy013.run(root, id + "-" + track, track, -1, 0, "TYPED", model, null, 90_000);
    }

    public static void main(String[] args) throws Exception {
        reserve(Files.createDirectories(Path.of(args[0])).toRealPath());
    }

    private Panel016() {}
}
