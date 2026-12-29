package genesis;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Lossless content-addressed overlay for archived, independently certified mathematical data. */
public final class Storage015 {
    static final String PROTOCOL = "4049a5a437f3d101bff62d8c571549f4617be3ae3a04af540c6ec5c7d4377d14";
    static final String RECOVERY = "87adde49098456ac792929f2233e5507ac9170f813e4e9066a42ebecd13dfb03";
    record ObjectRef(String digest, long bytes, long compressedBytes) {}
    record Commit(String version, String site, String environment, ObjectRef rows, ObjectRef basis,
                  Map<String,ObjectRef> receipts, List<Integer> omitted, int roots, int eligible, long proofTokens,
                  Map<String,Integer> mechanisms) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || args.length == 2 && !args[1].equals("recover"))
            throw new IllegalArgumentException("Usage: Storage015 ARCHIVE_DIRECTORY [recover]");
        Factory012.check(Path.of("V015_RESEARCH_PROTOCOL.md"), PROTOCOL);
        boolean recovery = args.length == 2;
        if (recovery) Factory012.check(Path.of("V015_ARCHIVE_RECOVERY.md"), RECOVERY);
        var root = Files.createDirectories(Path.of(args[0])).toRealPath();
        try (var channel = FileChannel.open(root.resolve("lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock == null) throw new IOException("Archive is already being built");
            build(root, recovery);
        }
    }

    private static void build(Path root, boolean recovery) throws Exception {
        Files.createDirectories(root.resolve("objects"));
        Files.createDirectories(root.resolve("commits"));
        var heldOut = new HashSet<String>();
        for (String archive : recovery ? List.of("v014-cumulative") : List.of("v013-scale", "v014-cumulative")) {
            var directory = Path.of("runs", archive, "policy");
            var roster = JsonFiles.JSON.readTree(directory.resolve("registration.json").toFile()).required("panels");
            var fields = roster.fields();
            while (fields.hasNext()) {
                var field = fields.next();
                var input = directory.resolve(field.getKey() + ".json");
                Factory012.check(input, field.getValue().asText());
                for (var goal : JsonFiles.JSON.readTree(input.toFile())) heldOut.add(goal.required("key").asText());
            }
        }
        var commits = new ArrayList<Commit>();
        var archiveHashes = new TreeMap<String,String>();
        var seen = new HashSet<String>();
        var objects = new HashMap<String,ObjectRef>();
        if (recovery) recover(root, commits, objects, seen);
        for (String version : recovery ? List.of("v014-cumulative") : List.of("v012-scale", "v013-scale", "v014-cumulative")) {
            var archive = Path.of("runs", version).toRealPath();
            var summary = archive.resolve("factory-summary.json");
            archiveHashes.put(version, Curriculum.sha(summary));
            for (var item : JsonFiles.JSON.readTree(summary.toFile()).required("shards")) {
                var site = item.has("site") ? item.required("site") : item.required("schedule");
                if (!site.required("role").asText().equals("train")) continue;
                String name = site.required("id").asText();
                var existing = root.resolve("commits/" + version + "-" + name + ".json");
                var rowsFile = archive.resolve(item.required("rows").asText());
                var rowHash = item.required("digest").asText();
                var saved = Files.exists(existing) ? JsonFiles.JSON.readValue(existing.toFile(), Commit.class) : null;
                if (saved != null && !saved.rows().digest().equals(rowHash)) throw new IOException("Source shard drift");
                var packed = pack(root, rowsFile, rowHash, objects);
                var basis = pack(root, archive.resolve(item.required("basis").asText()), item.required("basisDigest").asText(), objects);
                var omitted = new ArrayList<Integer>();
                var mechanisms = new TreeMap<String,Integer>();
                var receipts = new TreeMap<String,ObjectRef>();
                long tokens = 0;
                int index = 0;
                try (var data = new GZIPInputStream(Files.newInputStream(object(root, packed.digest())))) {
                    for (var row : JsonFiles.JSON.readTree(data)) {
                        var audit = row.required("audit");
                        if (!audit.required("status").asText().equals("VERIFIED") || !audit.required("axioms").isEmpty() ||
                            !audit.required("forbidden").isEmpty()) throw new IOException("Invalid archived receipt");
                        String relative = row.required("source").asText();
                        String digest = row.required("sourceHash").asText();
                        var source = archive.resolve(relative).normalize();
                        if (!source.startsWith(archive)) throw new IOException("Invalid archive source path");
                        if (!receipts.containsKey(relative)) receipts.put(relative, pack(root, source, digest, objects));
                        if (!receipts.get(relative).digest().equals(digest)) throw new IOException("Conflicting proof source identity");
                        String key = row.required("key").asText();
                        if (heldOut.contains(key) || !seen.add(key)) omitted.add(index);
                        else {
                            tokens += row.required("program").size() + 1;
                            mechanisms.merge(row.required("mechanism").asText(), 1, Integer::sum);
                        }
                        index++;
                    }
                }
                if (index != item.required("roots").asInt()) throw new IOException("Wrong archive row count");
                var commit = new Commit(version, name, site.required("environment").asText(), packed, basis,
                    receipts, omitted, index, index - omitted.size(), tokens, mechanisms);
                if (saved != null && !saved.equals(commit)) throw new IOException("Committed archive shard changed");
                if (saved == null) commit(existing, commit);
                commits.add(commit);
                if (commits.size() % 32 == 0) System.out.printf("Authenticated %d archived training shards%n", commits.size());
            }
        }
        JsonFiles.write(root.resolve("vocabulary.json"), Words012.vocabulary());
        var manifest = Map.ofEntries(Map.entry("protocol", PROTOCOL), Map.entry("recovery", recovery),
            Map.entry("origin", archiveHashes), Map.entry("shards", commits),
            Map.entry("roots", commits.stream().mapToInt(Commit::roots).sum()), Map.entry("eligibleRoots", seen.size()),
            Map.entry("excludedKeys", heldOut.size()), Map.entry("proofTokens", commits.stream().mapToLong(Commit::proofTokens).sum()),
            Map.entry("objects", objects.size()), Map.entry("uncompressedBytes", objects.values().stream().mapToLong(ObjectRef::bytes).sum()),
            Map.entry("compressedBytes", objects.values().stream().mapToLong(ObjectRef::compressedBytes).sum()));
        commit(root.resolve("manifest.json"), manifest);
    }

    private static void recover(Path root, List<Commit> commits, Map<String,ObjectRef> objects, HashSet<String> seen) throws Exception {
        try (var files = Files.list(root.resolve("commits"))) {
            for (var marker : files.filter(p -> p.getFileName().toString().startsWith("v012-") ||
                p.getFileName().toString().startsWith("v013-")).sorted().toList()) {
                var previous = JsonFiles.JSON.readValue(marker.toFile(), Commit.class);
                var contents = new ArrayList<>(previous.receipts().values());
                contents.add(previous.rows());
                contents.add(previous.basis());
                for (var ref : contents) if (!objects.containsKey(ref.digest())) {
                    verify(object(root, ref.digest()), ref.digest());
                    objects.put(ref.digest(), ref);
                }
                var omitted = new HashSet<>(previous.omitted());
                int index = 0;
                try (var data = new GZIPInputStream(Files.newInputStream(object(root, previous.rows().digest())))) {
                    for (var row : JsonFiles.JSON.readTree(data)) {
                        if (!omitted.contains(index++) && !seen.add(row.required("key").asText()))
                            throw new IOException("Duplicate recovered training row");
                    }
                }
                if (index != previous.roots()) throw new IOException("Recovered shard count changed");
                commits.add(previous);
            }
        }
    }

    static ObjectRef pack(Path root, Path source, String expected, Map<String,ObjectRef> seen) throws Exception {
        if (!expected.matches("[0-9a-f]{64}")) throw new IOException("Malformed source digest");
        if (seen.containsKey(expected)) return seen.get(expected);
        var file = object(root, expected);
        if (!Files.exists(file)) {
            var tmp = Files.createTempFile(root.resolve("objects"), "payload-", ".tmp");
            var digest = MessageDigest.getInstance("SHA-256");
            try {
                try (var input = new DigestInputStream(Files.newInputStream(source), digest);
                     var destination = new GZIPOutputStream(Files.newOutputStream(tmp), 65536)) {
                    input.transferTo(destination);
                }
                if (!HexFormat.of().formatHex(digest.digest()).equals(expected)) throw new IOException("Source digest mismatch " + source);
                verify(tmp, expected);
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE);
            } finally { Files.deleteIfExists(tmp); }
        } else verify(file, expected);
        var ref = new ObjectRef(expected, Files.size(source), Files.size(file));
        seen.put(expected, ref);
        return ref;
    }

    static void verify(Path gzip, String expected) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        try (var input = new DigestInputStream(new GZIPInputStream(Files.newInputStream(gzip), 65536), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        if (!HexFormat.of().formatHex(digest.digest()).equals(expected)) throw new IOException("Archive payload mismatch " + gzip);
    }

    static Path object(Path root, String hash) { return root.resolve("objects/" + hash + ".gz"); }

    static void commit(Path path, Object value) throws Exception {
        Path tmp = Files.createTempFile(path.getParent(), "commit-", ".tmp");
        JsonFiles.write(tmp, value);
        Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private Storage015() {}
}
