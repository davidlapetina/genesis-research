import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Local bounded researcher command supervisor. Use with the shell's individual file-size limit. */
class V055Supervise {
    record Metric(long pid, long parent, long rss, String name) {}
    static final long MIB = 1024L * 1024;

    public static void main(String[] args) throws Exception {
        Path receipts = Path.of(args[0]);
        Path run = Path.of(args[1]);
        long seconds = Integer.parseInt(args[2]);
        long leanLimit = Integer.parseInt(args[3]) * MIB;
        long diskLimit = Integer.parseInt(args[4]) * MIB;
        List<String> command = Arrays.asList(args).subList(5, args.length);
        scan(); // Fail before dispatch if monitoring is unavailable.
        Files.createDirectory(receipts);
        long now = System.nanoTime();
        long baseline = size(run), rss = 0, tree = 0, used = 0;
        var worker = new ProcessBuilder(command).redirectOutput(receipts.resolve("stdout.json").toFile())
            .redirectError(receipts.resolve("stderr.log").toFile()).start();
        String stop = "none";
        try {
            while (worker.isAlive()) {
                Set<Long> descendants = new HashSet<>();
                descendants.add(worker.pid());
                var rows = scan();
                int before;
                do {
                    before = descendants.size();
                    for (Metric m : rows) if (descendants.contains(m.parent())) descendants.add(m.pid());
                } while (before != descendants.size());
                long local = 0;
                for (Metric m : rows) if (descendants.contains(m.pid())) {
                    local += m.rss();
                    if (m.name().endsWith("/lean") || m.name().equals("lean")) rss = Math.max(rss,m.rss());
                }
                tree = Math.max(tree,local);
                used = Math.max(used,size(run)-baseline);
                if (rss > leanLimit) stop = "lean-rss";
                if (used > diskLimit) stop = "storage";
                if (System.nanoTime() - now > seconds * 1_000_000_000L) stop = "wall";
                if (!stop.equals("none")) break;
                worker.waitFor(200,TimeUnit.MILLISECONDS);
            }
        } finally {
            if (worker.isAlive()) {
                worker.descendants().forEach(ProcessHandle::destroyForcibly);
                worker.destroyForcibly();
                worker.waitFor();
            }
        }
        Files.writeString(receipts.resolve("resource.json"), """
            {"exit":%d,"wallSeconds":%.6f,"peakLeanRssBytes":%d,"peakProcessTreeBytes":%d,"sampledGrowthBytes":%d,"limit":"%s"}
            """.formatted(worker.exitValue(),(System.nanoTime()-now)/1e9,rss,tree,used,stop));
        if (worker.exitValue() != 0 || !stop.equals("none")) System.exit(1);
    }

    private static long size(Path root) throws Exception {
        class SizeVisitor extends SimpleFileVisitor<Path> {
            long total;

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                if (attributes.isRegularFile()) total += attributes.size();
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException error) throws IOException {
                // A journal can atomically replace a pending path between readdir and stat.
                if (!file.equals(root) && error instanceof NoSuchFileException) return FileVisitResult.CONTINUE;
                throw error;
            }
        }
        var visitor = new SizeVisitor();
        Files.walkFileTree(root, visitor);
        return visitor.total;
    }

    private static List<Metric> scan() throws Exception {
        var ps = new ProcessBuilder("ps","-ax","-o","pid=,ppid=,rss=,comm=").redirectErrorStream(true).start();
        var result = new ArrayList<Metric>();
        try (var lines = ps.inputReader()) {
            for (String line; (line = lines.readLine()) != null;) {
                var fields = line.strip().split("\\s+",4);
                if (fields.length == 4 && fields[0].matches("[0-9]+")) {
                    result.add(new Metric(Long.parseLong(fields[0]),Long.parseLong(fields[1]),
                        Long.parseLong(fields[2]) * 1024,fields[3]));
                }
            }
        }
        if (ps.waitFor() != 0 || result.isEmpty()) throw new IllegalStateException("macOS process monitor is unavailable");
        return result;
    }
}
