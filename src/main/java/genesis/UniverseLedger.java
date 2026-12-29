package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static genesis.Experience.*;
import static genesis.Experiment.EventStatus.VERIFIED;
import static genesis.JsonFiles.JSON;
import static genesis.Syntax.Variable.*;

final class UniverseLedger {
    record Entry(int schema, String universe, int epoch, String session, long sequence, String parent,
                 int step, String inputSnapshot, String outputSnapshot, Decision decision) {}
    record Discovery(String canonicalId, String leanName, long event, String session, String snapshot,
                     String declarationArtifact, String verificationInput) {}
    record Frontier(int epoch, int committedSteps, int lastRound, int lastPass, int definitionId, int theoremId) {}
    record Work(long decisions, long proofSteps, long actionMillis, long verificationMillis) {}
    record Checkpoint(int schema, String universe, String manifest, String policy, long lastEvent, String journalHead,
                      String snapshot, List<Discovery> declarations, Frontier frontier, Work work,
                      String rng, long seed) {}

    private final Path directory;
    private final Universe.Manifest manifest;
    private final String manifestHash;
    private final String auditor;
    private final String foundation;
    private final List<String> verifiedSources = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Discovery> known = new LinkedHashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final Set<String> admitted = new HashSet<>();
    private String head;
    private String snapshot;
    private int epoch = 1;
    private int step;
    private int lastRound;
    private int lastPass;
    private int definitionId;
    private int theoremId;
    private long decisions;
    private long proofSteps;
    private long actionMillis;
    private long verificationMillis;
    private long checkpointValidationNanos;

    UniverseLedger(Path directory, Universe.Manifest manifest) throws IOException {
        this.directory = directory;
        this.manifest = manifest;
        auditor = Files.readString(directory.resolve("Audit.lean"));
        foundation = Files.readString(directory.resolve("Foundation.lean"));
        genesis.integrity.LeanTrust.approveSources(foundation, auditor);
        manifestHash = JsonFiles.sha256(Files.readAllBytes(directory.resolve("universe.json")));
        head = manifestHash;
        snapshot = Experiment.digest("foundation:" + manifest.setup().foundation());
    }

    void load() throws IOException {
        long start = System.nanoTime();
        var saved = JSON.readValue(directory.resolve("checkpoint.json").toFile(), Checkpoint.class);
        checkpointValidationNanos = System.nanoTime() - start;
        long anchor = saved.lastEvent();
        if (anchor < 0) throw new IOException("Invalid checkpoint position");
        if (anchor == 0) checkAnchor(saved);
        try (var files = Files.list(directory.resolve("ledger"))) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                if (!file.equals(entryPath(entries.size() + 1))) throw new IOException("Gap in universe journal");
                byte[] bytes = Files.readAllBytes(file);
                apply(JSON.readValue(bytes, Entry.class), JsonFiles.sha256(bytes));
                if (entries.size() == anchor) checkAnchor(saved);
            }
        }
        if (anchor > entries.size()) throw new IOException("Checkpoint is ahead of the committed ledger");
    }

    private void checkAnchor(Checkpoint saved) throws IOException {
        long start = System.nanoTime();
        if (!saved.equals(checkpoint())) throw new IOException("Checkpoint differs from its committed ledger prefix");
        checkpointValidationNanos += System.nanoTime() - start;
    }

    long checkpointValidationNanos() {
        return checkpointValidationNanos;
    }

    Checkpoint checkpoint() {
        return new Checkpoint(SCHEMA, manifest.id(), manifestHash, POLICY, entries.size(), head, snapshot,
            List.copyOf(known.values()), new Frontier(epoch, step, lastRound, lastPass, definitionId, theoremId),
            new Work(decisions, proofSteps, actionMillis, verificationMillis),
            "java.util.Random(seed xor round); regenerate epoch frontier from committed decisions", manifest.setup().config().seed());
    }

    void saveCheckpoint() throws IOException {
        JsonFiles.write(directory.resolve("checkpoint.json"), checkpoint());
    }

    List<Entry> entries() {
        return List.copyOf(entries);
    }

    int epoch() {
        return epoch;
    }

    int size() {
        return entries.size();
    }

    Decision decision(Experiment.Evidence evidence, ProofSearch.Trace trace, long evaluated, long elapsed,
                      Experiment.SearchWork work) throws IOException {
        var action = evidence.event();
        var outcome = evidence.outcome();
        Artifacts artifacts = null;
        if (outcome != null) {
            Path check = directory.resolve(evidence.checkDirectory());
            artifacts = new Artifacts(store(declaration(action).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                store(Files.readAllBytes(check.resolve("Candidate.lean"))), store(diagnostics(check.resolve("lean.jsonl"))),
                store(Files.readAllBytes(check.resolve("stderr.log"))));
        }
        String id = canonical(action);
        return new Decision(action, trace, observations(action, trace, id),
            new Costs(evaluated, elapsed, outcome == null ? null : outcome.elapsedMillis(), action.proofSteps(),
                work.proofNanos(), work.retrievalNanos()), id, outcome, artifacts, work.optionCount(), work.alternatives(),
            work.generation(), category(action));
    }

    void append(String session, Decision decision) throws IOException {
        String next = decision != null && decision.outcomes().verified()
            ? Experiment.digest(snapshot + ":" + decision.candidateId() + ":" + decision.artifacts().declaration()) : snapshot;
        var entry = new Entry(SCHEMA, manifest.id(), epoch, session, entries.size() + 1L, head,
            step + 1, snapshot, next, decision);
        byte[] bytes = JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(entry);
        Path path = entryPath(entries.size() + 1);
        if (Files.exists(path)) throw new IOException("Journal entry already exists");
        apply(entry, JsonFiles.sha256(bytes));
        JsonFiles.atomic(path, bytes);
    }

    private void apply(Entry entry, String nextHead) throws IOException {
        require(entry.schema() == SCHEMA && manifest.id().equals(entry.universe()) && entry.epoch() == epoch
            && entry.sequence() == entries.size() + 1L && entry.step() == step + 1 && head.equals(entry.parent())
            && snapshot.equals(entry.inputSnapshot()) && entry.session().matches("session-[0-9]+"), "invalid ledger link");
        var decision = entry.decision();
        if (decision == null) {
            require(step > 0, "cannot close an empty epoch");
            epoch++;
            step = 0;
            lastRound = 0;
            lastPass = 0;
        } else {
            var action = decision.action();
            require(decision.category() == category(action), "wrong research category");
            String id = canonical(action);
            require(id.equals(decision.candidateId()), "canonical candidate changed");
            require(observations(action, decision.retrieval(), id).equals(decision.outcomes()), "invalid dependency or reward evidence");
            validateArtifacts(decision);
            if (decision.outcomes().verified()) {
                if (action.concept() != null && action.concept().shape() instanceof Concept.ProvenFamily family) {
                    validateFamily(action.concept(), family);
                }
                require(admitted.add(id), "duplicate verified declaration");
                snapshot = Experiment.digest(snapshot + ":" + id + ":" + decision.artifacts().declaration());
                String name = "Genesis." + action.id();
                var discovered = new Discovery(id, name, entry.sequence(), entry.session(), snapshot,
                    decision.artifacts().declaration(), decision.artifacts().input());
                require(known.putIfAbsent(name, discovered) == null, "duplicate Lean name");
                verifiedSources.add(declaration(action));
            }
            seen.add(id);
            if (action.definition() != null) {
                require(action.definition().id() == definitionId + 1 && action.id().equals("f" + (definitionId + 1)),
                    "definition sequence changed");
                definitionId++;
            }
            if (action.theorem() != null) {
                require(action.theorem().id() == theoremId + 1 && action.id().equals("t" + (theoremId + 1)),
                    "theorem sequence changed");
                theoremId++;
            }
            lastRound = action.round();
            lastPass = action.pass();
            step++;
            decisions++;
            proofSteps += action.proofSteps();
            actionMillis += decision.costs().decisionMillis();
            if (decision.costs().verificationMillis() != null) verificationMillis += decision.costs().verificationMillis();
        }
        require(snapshot.equals(entry.outputSnapshot()), "invalid output snapshot");
        entries.add(entry);
        head = nextHead;
    }

    private void validateFamily(Concept.Proposal proposal, Concept.ProvenFamily family) throws IOException {
        require(family.proof() != null && family.instances().size() >= 2
            && family.instances().stream().map(Concept.Instance::source).distinct().count() == family.instances().size()
            && proposal.origins().equals(family.instances().stream().map(Concept.Instance::source).toList()),
            "generalization is missing distinct instance certificates");
        for (var instance : family.instances()) {
            var origin = known.get("Genesis.t" + instance.source());
            require(origin != null, "generalization source is not verified");
            var theorem = entries.get(Math.toIntExact(origin.event() - 1)).decision().action().theorem();
            require(theorem != null && theorem.equation().equals(instance.statement())
                && !theorem.equation().canonical().equals(family.statement().canonical())
                && instance.arguments().size() == family.statement().binders().size(), "incorrect generalization instance");
        }
    }

    private void validateArtifacts(Decision decision) throws IOException {
        var outcome = decision.verification();
        var artifacts = decision.artifacts();
        if (outcome == null) {
            require(artifacts == null && decision.action().verification() == null && !decision.outcomes().verified(),
                "missing verifier outcome");
            return;
        }
        require(artifacts != null && outcome.decision().equals(decision.action().verification())
            && outcome.decision().status().name().equals(decision.action().status().name())
            && outcome.sourceSha256().equals(artifacts.input()), "inconsistent verifier outcome");
        require(Experiment.digest(declaration(decision.action())).equals(artifacts.declaration()), "declaration artifact changed");
        readArtifact(artifacts.declaration());
        byte[] source = readArtifact(artifacts.input());
        byte[] diagnostics = readArtifact(artifacts.diagnostics());
        byte[] stderr = readArtifact(artifacts.stderr());
        if (decision.outcomes().verified()) {
            var action = decision.action();
            String name = "Genesis." + action.id();
            String kind = action.concept() != null ? action.concept().kind()
                : action.definition() != null ? "definition" : "theorem";
            var submitted = LeanVerifier.submission(auditor, foundation, manifest.setup().config().leanHeartbeats(),
                verifiedSources, List.copyOf(known.keySet()), name, kind, declaration(action));
            require(java.util.Arrays.equals(source, submitted.source().getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "Verifier receipt submitted a different proof or prefix");
            require(Integer.valueOf(0).equals(outcome.exitCode()) && stderr.length == 0,
                "Verified receipt lacks a successful verifier exit");
            var parsed = LeanVerifier.interpret(new String(diagnostics, java.nio.charset.StandardCharsets.UTF_8)
                .lines().toList(), 0, name, kind, submitted.candidateLine(), submitted.auditLine());
            require(parsed.equals(outcome.decision()), "Verifier receipt contradicts diagnostics");
        }
    }

    private Observations observations(Experiment.Event action, ProofSearch.Trace trace, String id) throws IOException {
        for (int lemma : trace.considered()) require(known.containsKey("Genesis.t" + lemma), "unverified lemma considered");
        require(trace.considered().containsAll(trace.selected()), "unretrieved lemma selected");
        boolean verified = action.status() == VERIFIED;
        var used = new ArrayList<Dependency>();
        var dependencies = new ArrayList<Dependency>();
        if (verified) {
            require(action.verification() != null && action.verification().axioms().isEmpty()
                && action.verification().forbidden().isEmpty(), "unclean verification");
            for (String name : action.verification().dependencies()) {
                if (known.containsKey(name)) dependencies.add(dependency(name));
            }
            if (action.theorem() != null) {
                for (int lemma : conceptLemmaReferences(action.theorem().proof())) {
                    String name = "Genesis.c" + lemma;
                    require(action.verification().dependencies().contains(name), "concept proof reference missing from audit");
                    used.add(dependency(name));
                }
                for (int lemma : lemmaReferences(action.theorem().proof())) {
                    String name = "Genesis.t" + lemma;
                    require(trace.selected().contains(lemma), "proof reference missing from trace");
                    if (action.verification().dependencies().contains(name)) used.add(dependency(name));
                }
            }
            if (action.concept() != null && action.concept().theorem()) {
                var references = action.concept().shape() instanceof Typed.Claim claim
                    ? Typed.proofReferences(claim.proof()) : action.concept().references();
                for (String name : references) {
                    if ((name.startsWith("Genesis.c") || name.startsWith("Genesis.t"))
                        && action.verification().dependencies().contains(name)) used.add(dependency(name));
                }
            }
        }
        int size = action.concept() != null ? action.concept().nodes() : action.definition() == null ? action.conjecture().total()
            : action.definition().base().size() + action.definition().step().size();
        int binders = action.conjecture() == null ? 0 : action.conjecture().binders();
        int proofNodes = action.theorem() == null ? 0 : proofNodes(action.theorem().proof());
        if (action.concept() != null && action.concept().shape() instanceof Typed.Claim claim) {
            binders = claim.statement().sorts().size();
            proofNodes = Typed.proofNodes(claim.proof());
        }
        return new Observations(!seen.contains(id), !admitted.contains(id), verified, size, binders, proofNodes,
            List.copyOf(used), List.copyOf(dependencies));
    }

    private Dependency dependency(String name) throws IOException {
        var prior = known.get(name);
        require(prior != null, "missing dependency provenance " + name);
        return new Dependency(prior.canonicalId(), name, prior.event(), prior.session());
    }

    private String canonical(Experiment.Event action) throws IOException {
        java.util.function.IntFunction<String> symbol = id -> {
            var definition = known.get("Genesis.f" + id);
            if (definition == null) throw new IllegalArgumentException("Uncommitted symbol f" + id);
            return definition.canonicalId();
        };
        try {
            if (action.concept() != null) {
                return Experiment.digest(manifest.setup().foundation() + ":" + action.concept().canonical(symbol,
                    id -> {
                        var prior = known.get("Genesis.c" + id);
                        if (prior == null) throw new IllegalArgumentException("Uncommitted concept c" + id);
                        return prior.canonicalId();
                    }));
            }
            String shape;
            if (action.definition() != null) {
                var binders = new EnumMap<Syntax.Variable, Integer>(Syntax.Variable.class);
                binders.put(A, 0);
                binders.put(P, 1);
                binders.put(R, 2);
                var def = action.definition();
                shape = "definition:" + def.base().key(binders, symbol) + "/" + def.step().key(binders, symbol);
            } else {
                shape = "equation:" + action.conjecture().equation().canonical(symbol);
            }
            return Experiment.digest(manifest.setup().foundation() + ":" + shape);
        } catch (IllegalArgumentException e) {
            throw new IOException("Cannot identify a candidate with an unknown symbol", e);
        }
    }

    private static String declaration(Experiment.Event action) {
        if (action.concept() != null) return Concept.lean(action.concept());
        return action.definition() != null ? LeanEmitter.definition(action.definition()) : LeanEmitter.theorem(action.theorem());
    }

    private Path entryPath(int number) {
        return directory.resolve("ledger").resolve(entryFileName(number));
    }

    static String entryFileName(long number) {
        return String.format(java.util.Locale.ROOT, "%012d.json", number);
    }

    private static byte[] diagnostics(Path file) throws IOException {
        return Files.exists(file) ? Files.readAllBytes(file) : new byte[0];
    }

    private String store(byte[] bytes) throws IOException {
        String hash = JsonFiles.sha256(bytes);
        Path path = directory.resolve("objects").resolve(hash);
        if (Files.exists(path)) readArtifact(hash);
        else JsonFiles.atomic(path, bytes);
        return hash;
    }

    byte[] readArtifact(String hash) throws IOException {
        require(hash != null && hash.matches("[a-f0-9]{64}"), "invalid artifact identifier");
        byte[] bytes = Files.readAllBytes(directory.resolve("objects").resolve(hash));
        require(hash.equals(JsonFiles.sha256(bytes)), "artifact hash mismatch " + hash);
        return bytes;
    }

    static void require(boolean valid, String reason) throws IOException {
        if (!valid) throw new IOException(reason);
    }
}
