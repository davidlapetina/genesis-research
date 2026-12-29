package genesis;

import com.fasterxml.jackson.databind.JsonNode;
import genesis.integrity.LeanTrust;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

final class LeanVerifier {
    static final String VERSION = LeanTrust.VERSION;
    private static final String PREFIX = "GENESIS_AUDIT ";
    private static final long LOG_LIMIT = 2L * 1024 * 1024;

    enum Status { VERIFIED, REJECTED, UNKNOWN }
    record Decision(Status status, String reason, List<String> dependencies, List<String> axioms, List<String> forbidden) {}
    record Outcome(Decision decision, long elapsedMillis, Integer exitCode, String sourceSha256) {}
    record Declaration(String name, String kind, String source, Decision recorded) {}
    record Batch(String sourceSha256, long sourceNanos, long verifierNanos, int declarations) {}

    private final Path binary;
    private final String audit;
    private final String foundation;
    private final String version;
    private final String coreHash;
    private final Config config;

    LeanVerifier(Path binary, String audit, String foundation, Config config) throws IOException, InterruptedException {
        LeanTrust.approveSources(foundation, audit);
        this.binary = LeanTrust.approve(binary);
        this.audit = audit;
        this.foundation = foundation;
        this.config = config;
        version = query("--version");
        if (!version.startsWith("Lean (version " + VERSION + ",") || !version.contains("commit " + LeanTrust.COMMIT + ",")) {
            throw new IOException("Unexpected Lean toolchain: " + version);
        }
        coreHash = LeanTrust.CORE;
    }

    static Path executable() {
        return LeanTrust.executable();
    }

    String version() {
        return version;
    }

    String coreHash() {
        return coreHash;
    }

    String binaryHash() throws IOException {
        return JsonFiles.sha256(Files.readAllBytes(binary));
    }

    private String query(String arg) throws IOException, InterruptedException {
        var process = builder(List.of(arg)).redirectErrorStream(true).start();
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS) || process.exitValue() != 0) {
                throw new IOException("Lean " + arg + " did not complete successfully");
            }
            return new String(process.getInputStream().readNBytes(4096), java.nio.charset.StandardCharsets.UTF_8).strip();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    Outcome verify(Path directory, List<String> priorSource, List<String> priorNames, String name,
                   String kind, String candidate, long remainingMillis) throws IOException, InterruptedException {
        var submission = submission(audit, foundation, config.leanHeartbeats(), priorSource, priorNames, name, kind, candidate);
        return invoke(directory, submission.source(), name, kind, submission.candidateLine(), submission.auditLine(), remainingMillis);
    }

    record Submission(String source, long candidateLine, long auditLine) {}

    static Submission submission(String audit, String foundation, long heartbeats, List<String> priorSource,
                                 List<String> priorNames, String name, String kind, String candidate) {
        String prefix = audit + "\nset_option maxHeartbeats " + heartbeats + "\n" + foundation
            + LeanEmitter.section(priorSource);
        String declaration = LeanEmitter.section(List.of(candidate));
        String source = prefix + declaration + "#genesis_audit 1 " + name + " expect \"" + kind + "\" ["
            + String.join(", ", priorNames) + "]\n";
        return new Submission(source, prefix.lines().count() + 1, source.lines().count());
    }

    record Checked(Batch batch, java.util.Map<String,Decision> roots) {}

    Batch recheck(Path directory, List<Declaration> declarations, long timeoutMillis) throws IOException, InterruptedException {
        if (declarations.stream().anyMatch(d -> d.recorded() == null)) throw new IOException("Missing saved native audit");
        return checkBatch(directory, declarations, Set.copyOf(declarations.stream().map(Declaration::name).toList()),
            timeoutMillis).batch();
    }

    Checked checkExercises(Path directory, List<Declaration> context, List<Declaration> exercises, long timeoutMillis)
            throws IOException, InterruptedException {
        var all = new ArrayList<>(context);
        all.addAll(exercises);
        return checkBatch(directory, all, Set.copyOf(context.stream().map(Declaration::name).toList()), timeoutMillis);
    }

    private Checked checkBatch(Path directory, List<Declaration> declarations, Set<String> context, long timeoutMillis)
            throws IOException, InterruptedException {
        long start = System.nanoTime();
        var source = new StringBuilder(audit).append("\nset_option maxHeartbeats ")
            .append(config.leanHeartbeats()).append('\n').append(foundation);
        long line = source.toString().lines().count();
        var auditLines = new java.util.HashMap<Long, Declaration>();
        var prior = new ArrayList<String>();
        for (var declaration : declarations) {
            String section = LeanEmitter.section(List.of(declaration.source()));
            source.append(section).append("#genesis_audit 1 ").append(declaration.name()).append(" expect \"")
                .append(declaration.kind()).append("\" [").append(String.join(", ", prior)).append("]\n");
            line += section.lines().count() + 1;
            auditLines.put(line, declaration);
            if (context.contains(declaration.name())) prior.add(declaration.name());
        }
        Files.createDirectory(directory);
        Path input = directory.resolve("Candidate.lean");
        Path log = directory.resolve("lean.jsonl");
        Path stderr = directory.resolve("stderr.log");
        Files.writeString(input, source);
        String hash = Experiment.digest(source.toString());
        long sourceNanos = System.nanoTime() - start;
        long verifyStart = System.nanoTime();
        var process = builder(List.of("--trust=0", "--json", "-j", "1", input.getFileName().toString()))
            .directory(directory.toFile()).redirectOutput(log.toFile()).redirectError(stderr.toFile()).start();
        try {
            if (!process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)) throw new IOException("Lean batch recheck timed out");
            if (process.exitValue() != 0 || Files.size(stderr) != 0 || Files.size(log) > LOG_LIMIT) {
                throw new IOException("Lean batch recheck failed. See " + directory);
            }
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        var checked = new java.util.TreeMap<String,Decision>();
        try (var diagnostics = Files.lines(log)) {
            for (var iterator = diagnostics.iterator(); iterator.hasNext();) {
                String row = iterator.next();
                JsonNode message = JsonFiles.JSON.readTree(row);
                JsonNode data = message.path("data");
                String severity = message.path("severity").asText();
                if (!data.isTextual() || !List.of("information", "warning").contains(severity)) {
                    throw new IOException("Unexpected Lean batch diagnostic");
                }
                if (!data.asText().startsWith(PREFIX)) continue;
                long position = message.path("pos").path("line").asLong(-1);
                var declaration = auditLines.remove(position);
                if (declaration == null) throw new IOException("Unexpected or duplicate batch audit record");
                var decision = interpret(List.of(row), 0, declaration.name(), declaration.kind(), position, position);
                if (decision.status() != Status.VERIFIED
                    || declaration.recorded() != null && !decision.equals(declaration.recorded())
                    || checked.putIfAbsent(declaration.name(), decision) != null) {
                    throw new IOException("Batch audit changed for " + declaration.name());
                }
            }
        }
        if (!auditLines.isEmpty()) throw new IOException("Lean did not audit every restored declaration");
        return new Checked(new Batch(hash, sourceNanos, System.nanoTime() - verifyStart, declarations.size()),
            java.util.Map.copyOf(checked));
    }

    private Outcome invoke(Path directory, String source, String name, String kind, long candidateLine,
                           long auditLine, long remainingMillis) throws IOException, InterruptedException {
        Files.createDirectory(directory);
        Path input = directory.resolve("Candidate.lean");
        Path log = directory.resolve("lean.jsonl");
        Path errors = directory.resolve("stderr.log");
        Files.writeString(input, source);
        String hash = JsonFiles.sha256(Files.readAllBytes(input));
        long start = System.nanoTime();
        Decision decision;
        Integer exit = null;
        Process process;
        try {
            process = builder(List.of("--trust=0", "--json", "-j", "1",
                    input.getFileName().toString()))
                .directory(directory.toFile()).redirectOutput(log.toFile()).redirectError(errors.toFile()).start();
        } catch (IOException e) {
            Files.writeString(errors, e.toString());
            return new Outcome(unknown("process could not start"), elapsed(start), null, hash);
        }
        try {
            if (process.waitFor(Math.min(config.verificationMillis(), remainingMillis), TimeUnit.MILLISECONDS)) {
                exit = process.exitValue();
                if (Files.size(errors) != 0 || Files.size(log) > LOG_LIMIT) decision = unknown("unexpected verifier output");
                else decision = interpret(Files.readAllLines(log), exit, name, kind, candidateLine, auditLine);
            } else {
                process.destroyForcibly();
                process.waitFor();
                decision = unknown("verifier wall-clock timeout");
            }
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        return new Outcome(decision, elapsed(start), exit, hash);
    }

    private ProcessBuilder builder(List<String> arguments) {
        var command = new ArrayList<String>();
        command.add(binary.toString());
        command.addAll(arguments);
        return LeanTrust.clean(new ProcessBuilder(command));
    }

    static Decision interpret(List<String> lines, int exit, String name, String kind, long candidateLine, long auditLine) {
        try {
            JsonNode report = null;
            boolean candidateRejected = false;
            for (String line : lines) {
                JsonNode message = JsonFiles.JSON.readTree(line);
                JsonNode data = message.path("data");
                String severity = message.path("severity").asText();
                long position = message.path("pos").path("line").asLong(-1);
                if (!data.isTextual() || !List.of("information", "warning", "error").contains(severity)) {
                    return unknown("malformed Lean diagnostic");
                }
                if (severity.equals("error")) {
                    if (position < candidateLine || position >= auditLine
                        || data.asText().contains("timeout") || data.asText().contains("memory")
                        || data.asText().contains("maximum recursion")) {
                        return unknown("Lean infrastructure, prefix, audit, or resource error");
                    }
                    candidateRejected = true;
                }
                if (data.asText().startsWith(PREFIX)) {
                    if (report != null || position != auditLine || !severity.equals("information")) {
                        return unknown("ambiguous audit output");
                    }
                    report = JsonFiles.JSON.readTree(data.asText().substring(PREFIX.length()));
                }
            }
            if (exit == 1 && candidateRejected) return new Decision(Status.REJECTED, "candidate elaboration failed",
                List.of(), List.of(), List.of());
            if (exit != 0 || candidateRejected || report == null || !report.isObject() || report.size() != 7
                || !report.path("protocol").isIntegralNumber() || report.path("protocol").asInt() != 1
                || !name.equals(report.path("declaration").asText()) || !kind.equals(report.path("kind").asText())
                || !report.path("accepted").isBoolean()) {
                return unknown("missing or inconsistent audit");
            }
            List<String> dependencies = strings(report.path("dependencies"));
            List<String> axioms = strings(report.path("axioms"));
            List<String> forbidden = strings(report.path("forbidden"));
            boolean accepted = report.path("accepted").asBoolean();
            if (accepted != (axioms.isEmpty() && forbidden.isEmpty())) return unknown("inconsistent audit decision");
            return new Decision(accepted ? Status.VERIFIED : Status.REJECTED,
                accepted ? "kernel and dependency audit passed" : "dependency or axiom rejected",
                dependencies, axioms, forbidden);
        } catch (IOException | IllegalArgumentException e) {
            return unknown("invalid audit data");
        }
    }

    private static List<String> strings(JsonNode array) {
        if (!array.isArray()) throw new IllegalArgumentException("Expected audit array");
        var strings = new ArrayList<String>();
        for (JsonNode node : array) {
            if (!node.isTextual() || node.asText().isBlank() || strings.contains(node.asText())) {
                throw new IllegalArgumentException("Invalid audit entry");
            }
            strings.add(node.asText());
        }
        return List.copyOf(strings);
    }

    private static Decision unknown(String reason) {
        return new Decision(Status.UNKNOWN, reason, List.of(), List.of(), List.of());
    }

    private static long elapsed(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
