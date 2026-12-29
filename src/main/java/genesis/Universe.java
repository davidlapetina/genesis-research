package genesis;

import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static genesis.Experience.*;
import static genesis.JsonFiles.JSON;
import static genesis.UniverseLedger.require;

final class Universe {
    record Manifest(int schema, String id, String policy, String reward, int checkpointEvery,
                    Experiment.Manifest setup, SearchProfile profile, Concept.Options concepts, Correction correction,
                    ProceduralFamily.Plan family) {}
    record Report(String universe, String session, int epoch, Experiment.Summary sessionWork,
                  int restoredDeclarations, UniverseLedger.Checkpoint checkpoint, RestoreTiming restoration,
                  long ledgerLoadNanos, long heapUsedBytes) {}
    record RewardRow(long event, String policy, int score, List<Dependency> credit) {}
    record RestoreTiming(String method, int declarations, long totalNanos, Long leanSourceNanos,
                         Long leanVerifierNanos, long heapBeforeBytes, long heapAfterBytes, String batchSource) {}
    record Benchmark(int schema, String universe, String snapshot, long ledgerLoadNanos, long checkpointValidationNanos,
                     long loadedHeapBytes, List<RestoreTiming> samples) {}
    private record Restored(Corpus corpus, RestoreTiming timing) {}

    record PolicyRun(int version, String universe, List<Integer> sourceEvents, List<String> batches) {}
    record LearningChoice(String request, String action, String model) {}

    private final Path directory;
    private final String foundation;
    private final Manifest manifest;
    private final LeanVerifier verifier;
    private final UniverseLedger ledger;
    private final long ledgerLoadNanos;

    static Object policy(Path path, String operation, Path output, int seed, int width, int states,
                         Path requestPath, Path responsePath) throws IOException, InterruptedException {
        return policy(path, operation, output, seed, width, states, requestPath, responsePath, null);
    }

    static UniverseLedger.Checkpoint commitChoice(Path path, Path requestFile, Path choiceFile, String model)
            throws IOException, InterruptedException {
        Path root = path.toAbsolutePath().normalize();
        require(model.matches("[0-9a-f]{64}"), "Invalid model digest");
        var request = JSON.readValue(requestFile.toFile(), PolicyLab.Request.class);
        var choice = JSON.readValue(choiceFile.toFile(), PolicyLab.Choice.class);
        require(request != null && choice != null, "Missing learned decision");
        try (var channel = FileChannel.open(root.resolve(".lock"), StandardOpenOption.WRITE); var lock = channel.tryLock()) {
            require(lock != null, "Universe is already open for writing");
            var universe = new Universe(root, false, null, Concept.Options.OFF, Correction.OFF, null);
            return universe.commitChoice(request, choice, model);
        }
    }

    private UniverseLedger.Checkpoint commitChoice(PolicyLab.Request supplied, PolicyLab.Choice choice, String model)
            throws IOException, InterruptedException {
        require(manifest.correction().version() == 1, "Experimental discovery profiles use the symbolic policy");
        require(manifest.id().equals(supplied.universe()), "Policy request belongs to another universe");
        var history = ledger.entries();
        var proposal = new LearningChoice(supplied.id(), choice.action(), model);
        for (var entry : history.reversed()) {
            if (entry.sequence() <= supplied.event()) break;
            Path receipt = directory.resolve("sessions").resolve(entry.session()).resolve("learning-choice.json");
            if (entry.decision() == null || !Files.isRegularFile(receipt)) continue;
            var previous = JSON.readValue(receipt.toFile(), LearningChoice.class);
            if (!previous.request().equals(supplied.id())) continue;
            require(previous.equals(proposal), "Frozen request already used with a different choice");
            if (entry.equals(history.getLast())) ledger.append(entry.session(), null);
            ledger.saveCheckpoint();
            return ledger.checkpoint();
        }
        var state = ledger.checkpoint();
        require(state.frontier().committedSteps() == 0, "Learned decisions require an epoch boundary");
        var tip = history.stream().filter(entry -> entry.decision() != null && entry.decision().outcomes().verified())
            .reduce((first, second) -> second).orElseThrow(() -> new IOException("No verified starting point"));
        require(supplied.event() == tip.sequence() && state.snapshot().equals(supplied.snapshot()),
            "Policy request is stale for the active corpus");
        Path session = Files.createTempDirectory(directory.resolve("sessions"), "session-");
        String id = session.getFileName().toString();
        var corpus = restore(history, session, manifest.profile().restoration()).corpus();
        var actual = PolicyLab.request(manifest, tip.outputSnapshot(), supplied.event(), supplied.seed(), supplied.width(), corpus,
            history.subList(0, supplied.event()));
        var selected = PolicyLab.selected(actual, supplied, choice);
        JsonFiles.write(session.resolve("learning-choice.json"), proposal);
        var experiment = new Experiment(directory, session, manifest.profile(), manifest.concepts(), manifest.correction(),
            manifest.family(), corpus, List.of(), 1, journal(List.of(), id), 0,
            state.frontier().definitionId(), state.frontier().theoremId());
        experiment.policyStep(Math.multiplyExact(ledger.epoch() - 1, manifest.profile().budget().rounds()) + 1,
            selected, actual.actions());
        ledger.append(id, null);
        ledger.saveCheckpoint();
        return ledger.checkpoint();
    }

    static Object policy(Path path, String operation, Path output, int seed, int width, int states,
                         Path requestPath, Path responsePath, PolicyLab.Probe probe) throws IOException, InterruptedException {
        Path root = path.toAbsolutePath().normalize();
        try (var channel = FileChannel.open(root.resolve(".lock"), StandardOpenOption.WRITE); var lock = channel.tryLock()) {
            require(lock != null, "Universe is already open for writing");
            return new Universe(root, false, null, Concept.Options.OFF, Correction.OFF, null)
                .policy(operation, output, seed, width, states, requestPath, responsePath, probe);
        }
    }

    private Object policy(String operation, Path output, int seed, int width, int states, Path requestPath, Path responsePath,
                          PolicyLab.Probe probe)
            throws IOException, InterruptedException {
        require(states >= 1 && states <= 12, "Invalid number of states");
        var saved = requestPath == null ? null : JSON.readValue(requestPath.toFile(), PolicyLab.Request.class);
        var choice = responsePath == null ? null : JSON.readValue(responsePath.toFile(), PolicyLab.Choice.class);
        require(requestPath == null || saved != null, "Missing saved policy request");
        require(responsePath == null || choice != null, "Missing policy choice");
        if (saved != null) {
            require(manifest.id().equals(saved.universe()), "Policy request belongs to another universe");
            seed = saved.seed();
            width = saved.width();
        }
        var entries = ledger.entries();
        var reachable = entries.stream().filter(e -> e.decision() != null && e.decision().outcomes().verified()).toList();
        require(!reachable.isEmpty(), "Policy evaluation needs a verified starting corpus");
        var events = new java.util.LinkedHashSet<Integer>();
        if (saved != null) events.add(saved.event());
        else {
            for (int i = 0; i < states; i++) {
                int index = states == 1 ? reachable.size() - 1 : i * (reachable.size() - 1) / (states - 1);
                events.add(Math.toIntExact(reachable.get(Math.max(0, index)).sequence()));
            }
        }
        Files.createDirectory(output);
        var batches = new ArrayList<String>();
        for (int event : events) {
            require(event > 0 && event <= entries.size(), "Policy state is outside the committed ledger");
            var prefix = entries.subList(0, event);
            var tip = prefix.getLast();
            require(tip.decision() != null && tip.decision().outcomes().verified(), "Policy state is not a verified prefix");
            Path branchRoot = Files.createDirectory(output.resolve("state-" + event));
            var restored = restore(prefix, branchRoot, SearchProfile.Restoration.BATCH);
            var corpus = restored.corpus();
            long restoration = restored.timing().totalNanos();
            long frontierStart = System.nanoTime();
            var request = PolicyLab.request(manifest, tip.outputSnapshot(), event, seed, width, corpus, prefix);
            if (operation.equals("policy-recheck")) {
                require(request.equals(saved), "Recorded frontier differs from its verified ledger state");
            }
            long frontier = System.nanoTime() - frontierStart;
            SearchProfile profile = manifest.profile();
            if (probe != null) {
                require(request.equals(saved), "Probe request does not match the live frozen state");
                JsonFiles.write(branchRoot.resolve("probe.json"), Map.of("profile", probe, "originalRequest", request.id()));
                request = PolicyLab.probe(request, probe);
                profile = profile.withProofSearch(probe.proofWork(), probe.strategy());
            }
            long serializeStart = System.nanoTime();
            JsonFiles.write(branchRoot.resolve("frontier.json"), request);
            JsonFiles.write(branchRoot.resolve("setup-profile.json"), Map.of("restorationNanos", restoration,
                "frontierNanos", frontier, "frontierPersistenceNanos", System.nanoTime() - serializeStart));
            if (operation.equals("policy-request")) return request;
            if (operation.equals("policy-structural")) {
                StructuralExperience.collect(request, corpus, manifest, branchRoot, prefix);
                batches.add("state-" + event + "/structural-experience.json");
                continue;
            }
            List<PolicyLab.Action> actions = choice == null ? request.actions().stream().filter(PolicyLab.Action::valid).toList()
                : List.of(PolicyLab.selected(request, saved, choice));
            PolicyLab.collect(request, actions, corpus, profile, branchRoot, prefix);
            batches.add("state-" + event + "/counterfactual.json");
        }
        var result = new PolicyRun(PolicyLab.VERSION, manifest.id(), List.copyOf(events), List.copyOf(batches));
        JsonFiles.write(output.resolve("policy-run.json"), result);
        return result;
    }

    private Universe(Path directory, boolean create, SearchProfile profile, Concept.Options concepts, Correction correction,
                     ProceduralFamily.Plan family)
            throws IOException, InterruptedException {
        this.directory = directory;
        var savedManifest = create ? null : JSON.readValue(directory.resolve("universe.json").toFile(), Manifest.class);
        if (!create) {
            concepts = savedManifest.concepts();
            correction = savedManifest.correction();
        }
        String audit = Files.readString(Path.of(correction.structuralLevel() >= 1 ? "lean/StructuralAuditV2.lean"
            : concepts.inductive() ? "lean/ConceptAudit.lean" : "lean/Audit.lean"));
        foundation = Files.readString(Path.of("lean/Foundation.lean"));
        if (create) {
            Config config = profile.budget();
            verifier = new LeanVerifier(LeanVerifier.executable(), audit, foundation, config);
            manifest = new Manifest(SCHEMA, UUID.randomUUID().toString(), POLICY, REWARD, 16,
                Experiment.manifest(config, audit, foundation, verifier), profile, concepts, correction, family);
            Files.createDirectory(directory.resolve("ledger"));
            Files.createDirectory(directory.resolve("objects"));
            Files.createDirectory(directory.resolve("sessions"));
            Files.writeString(directory.resolve("Audit.lean"), audit);
            Files.writeString(directory.resolve("Foundation.lean"), foundation);
            JsonFiles.write(directory.resolve("universe.json"), manifest);
            ledger = new UniverseLedger(directory, manifest);
            ledger.saveCheckpoint();
            ledgerLoadNanos = 0;
        } else {
            manifest = savedManifest;
            if (manifest.family() != null) {
                var f = manifest.family();
                require(f.equals(ProceduralFamily.generate(f.seed(), f.structure().variant(), Experiment.digest(foundation))),
                    "Procedural family manifest differs from its grammar seed");
            }
            require(manifest.schema() == SCHEMA && POLICY.equals(manifest.policy()) && REWARD.equals(manifest.reward())
                && manifest.checkpointEvery() == 16, "Incompatible universe protocol, policy, or checkpoint configuration");
            require(audit.equals(Files.readString(directory.resolve("Audit.lean")))
                && foundation.equals(Files.readString(directory.resolve("Foundation.lean"))), "Universe foundation or auditor changed");
            Config config = manifest.setup().config();
            require(config.equals(manifest.profile().budget()), "Universe profile budget changed");
            verifier = new LeanVerifier(LeanVerifier.executable(), audit, foundation, config);
            require(manifest.setup().equals(Experiment.manifest(config, audit, foundation, verifier)),
                "Incompatible universe engine, foundation, configuration, or toolchain");
            ledger = new UniverseLedger(directory, manifest);
            long start = System.nanoTime();
            ledger.load();
            ledgerLoadNanos = System.nanoTime() - start;
        }
    }

    static Object execute(Path path, String operation, SearchProfile profile, int limit, Path export)
            throws IOException, InterruptedException {
        return execute(path, operation, profile, Concept.Options.OFF, limit, export);
    }

    static Object execute(Path path, String operation, SearchProfile profile, Concept.Options concepts, int limit, Path export)
            throws IOException, InterruptedException {
        return execute(path, operation, profile, concepts, Correction.OFF, limit, export);
    }

    static Object execute(Path path, String operation, SearchProfile profile, Concept.Options concepts,
                          Correction correction, int limit, Path export) throws IOException, InterruptedException {
        return execute(path, operation, profile, concepts, correction, limit, export, null);
    }

    static Object family(Path path, long seed, int variant) throws IOException, InterruptedException {
        var plan = ProceduralFamily.generate(seed, variant, Experiment.digest(Files.readString(Path.of("lean/Foundation.lean"))));
        return execute(path, "family-create", plan.profile(), plan.concepts(), plan.correction(), 0, null, plan);
    }

    private static Object execute(Path path, String operation, SearchProfile profile, Concept.Options concepts,
                                  Correction correction, int limit, Path export, ProceduralFamily.Plan family)
            throws IOException, InterruptedException {
        Path directory = path.toAbsolutePath().normalize();
        boolean create = operation.endsWith("-create");
        if (create) {
            Files.createDirectories(directory.getParent());
            Files.createDirectory(directory);
        }
        var options = create ? new StandardOpenOption[] {StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE}
            : new StandardOpenOption[] {StandardOpenOption.WRITE};
        try (var channel = FileChannel.open(directory.resolve(".lock"), options); var lock = channel.tryLock()) {
            require(lock != null, "Universe is already open for writing");
            var universe = new Universe(directory, create, profile, concepts, correction, family);
            return switch (operation) {
                case "universe-run" -> universe.explore(limit);
                case "universe-resume" -> {
                    var entries = universe.ledger.entries();
                    if (!entries.isEmpty() && entries.getLast().decision() == null) yield universe.ledger.checkpoint();
                    yield universe.explore(limit);
                }
                case "universe-export" -> universe.export(export);
                case "universe-lineage" -> KnowledgeGraph.lineage(
                    KnowledgeGraph.build(universe.ledger.checkpoint(), universe.ledger.entries()), export.toString());
                case "universe-benchmark" -> universe.benchmark(export);
                case "universe-checkpoint" -> {
                    universe.ledger.saveCheckpoint();
                    yield universe.ledger.checkpoint();
                }
                default -> universe.ledger.checkpoint();
            };
        }
    }

    private Report explore(int limit) throws IOException, InterruptedException {
        Path session = Files.createTempDirectory(directory.resolve("sessions"), "session-");
        String sessionId = session.getFileName().toString();
        int epoch = ledger.epoch();
        var history = ledger.entries();
        var inEpoch = history.stream().filter(entry -> entry.epoch() == epoch).toList();
        var earlier = history.stream().filter(entry -> entry.epoch() < epoch && entry.decision() != null).toList();
        var restored = restore(earlier, session, manifest.profile().restoration());
        var corpus = restored.corpus();
        int inherited = corpus.definitions().size() + corpus.theorems().size() + corpus.concepts().size();
        int definitionId = 0;
        int theoremId = 0;
        for (var entry : earlier) {
            var action = entry.decision().action();
            if (action.definition() != null) definitionId = action.definition().id();
            if (action.theorem() != null) theoremId = action.theorem().id();
        }
        var prefix = new ArrayList<JsonNode>();
        for (var entry : inEpoch) {
            prefix.add(JSON.readTree(JSON.writeValueAsBytes(entry.decision().action())));
        }
        var experiment = new Experiment(directory, session, manifest.profile(), manifest.concepts(), manifest.correction(),
            manifest.family(),
            corpus, prefix, limit,
            journal(inEpoch, sessionId), Math.multiplyExact(epoch - 1, manifest.setup().config().rounds()),
            definitionId, theoremId);
        Experiment.Summary summary;
        try {
            summary = experiment.explore();
        } catch (IOException | InterruptedException | RuntimeException e) {
            Files.writeString(session.resolve("failure.txt"), e.toString() + "\n");
            throw e;
        }
        if (summary.status().equals("complete")) ledger.append(sessionId, null);
        ledger.saveCheckpoint();
        int replayed = (int) inEpoch.subList(0, summary.replayedEvents()).stream()
            .filter(entry -> entry.decision().outcomes().verified()).count();
        var report = new Report(manifest.id(), sessionId, epoch, summary, inherited + replayed, ledger.checkpoint(),
            restored.timing(), ledgerLoadNanos, heapUsed());
        JsonFiles.write(session.resolve("summary.json"), report);
        return report;
    }

    private Experiment.Journal journal(List<UniverseLedger.Entry> prefix, String sessionId) {
        return new Experiment.Journal() {
            @Override
            public LeanVerifier.Outcome pastUnknown(int index, Object candidate) throws IOException {
                if (index >= prefix.size()) return null;
                var previous = prefix.get(index).decision();
                if (previous.action().status() != Experiment.EventStatus.UNKNOWN) return null;
                Object saved = previous.action().concept() != null ? previous.action().concept()
                    : previous.action().definition() != null ? previous.action().definition() : previous.action().theorem();
                require(candidate.equals(saved), "Inconclusive candidate changed during replay");
                return previous.verification();
            }

            @Override
            public void record(int index, Experiment.Evidence evidence, ProofSearch.Trace trace, long evaluations,
                               long elapsed, Experiment.SearchWork work) throws IOException {
                if (index < prefix.size()) {
                    var prior = prefix.get(index).decision();
                    require(prior.retrieval().equals(trace) && prior.costs().evaluationWorkInEpoch() == evaluations
                        && prior.optionCount() == work.optionCount() && prior.alternatives().equals(work.alternatives())
                        && java.util.Objects.equals(prior.generation(), work.generation()),
                        "Proof retrieval or evaluation diverged at epoch step " + (index + 1));
                    if (evidence.outcome() != null) {
                        require(prior.artifacts().input().equals(evidence.outcome().sourceSha256()),
                            "Lean replay input diverged at epoch step " + (index + 1));
                    }
                } else {
                    ledger.append(sessionId, ledger.decision(evidence, trace, evaluations, elapsed, work));
                    if (ledger.size() % manifest.checkpointEvery() == 0) ledger.saveCheckpoint();
                }
            }
        };
    }

    private Restored restore(List<UniverseLedger.Entry> entries, Path session, SearchProfile.Restoration mode)
            throws IOException, InterruptedException {
        var corpus = new Corpus(verifier);
        long start = System.nanoTime();
        long heapBefore = heapUsed();
        var verified = entries.stream().filter(entry -> entry.decision() != null && entry.decision().outcomes().verified()).toList();
        if (mode == SearchProfile.Restoration.BATCH && !verified.isEmpty()) {
            var saved = verified.stream().map(entry -> {
                var action = entry.decision().action();
                return new Corpus.Saved(action.definition(), action.theorem(), action.concept(), action.verification());
            }).toList();
            var result = corpus.recheck(saved, session.resolve("batch"), manifest.setup().config().runMillis());
            return new Restored(corpus, new RestoreTiming(mode.name(), result.declarations(), System.nanoTime() - start,
                result.sourceNanos(), result.verifierNanos(), heapBefore, heapUsed(), result.sourceSha256()));
        }
        long leanMillis = 0;
        for (var entry : verified) {
            var decision = entry.decision();
            var action = decision.action();
            long remaining = manifest.setup().config().runMillis() - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            require(remaining > 0, "Restoration budget exhausted before the corpus could be rechecked");
            Path check = session.resolve("restore-" + entry.sequence());
            var outcome = action.concept() != null ? corpus.submit(action.concept(), check, remaining)
                : action.definition() != null ? corpus.submit(action.definition(), check, remaining)
                : corpus.submit(action.theorem(), check, remaining);
            leanMillis += outcome.elapsedMillis();
            require(outcome.decision().status() == LeanVerifier.Status.VERIFIED
                && decision.verification().decision().equals(outcome.decision())
                && decision.artifacts().input().equals(outcome.sourceSha256()),
                "Lean could not re-establish discovery at event " + entry.sequence());
        }
        return new Restored(corpus, new RestoreTiming(mode.name(), verified.size(), System.nanoTime() - start, null,
            TimeUnit.MILLISECONDS.toNanos(leanMillis), heapBefore, heapUsed(), null));
    }

    private Benchmark benchmark(Path output) throws IOException, InterruptedException {
        var directory = Files.createDirectory(output);
        var verified = ledger.entries().stream().filter(entry -> entry.decision() != null
            && entry.decision().outcomes().verified()).toList();
        var samples = new ArrayList<RestoreTiming>();
        long loadedHeap = heapUsed();
        for (int size : java.util.stream.IntStream.of(verified.size() / 2, verified.size()).distinct().toArray()) {
            var prefix = verified.subList(0, size);
            var serial = restore(prefix, Files.createDirectory(directory.resolve("serial-" + size)), SearchProfile.Restoration.SERIAL);
            var batch = restore(prefix, Files.createDirectory(directory.resolve("batch-" + size)), SearchProfile.Restoration.BATCH);
            require(serial.corpus().sources().equals(batch.corpus().sources()), "Restoration modes produced different declarations");
            samples.add(serial.timing());
            samples.add(batch.timing());
        }
        var result = new Benchmark(1, manifest.id(), ledger.checkpoint().snapshot(), ledgerLoadNanos, ledger.checkpointValidationNanos(),
            loadedHeap, List.copyOf(samples));
        JsonFiles.write(directory.resolve("benchmark.json"), result);
        return result;
    }

    private static long heapUsed() {
        return java.lang.management.ManagementFactory.getMemoryMXBean().getHeapMemoryUsage().getUsed();
    }

    private UniverseLedger.Checkpoint export(Path output) throws IOException, InterruptedException {
        Path session = Files.createTempDirectory(directory.resolve("sessions"), "session-");
        List<UniverseLedger.Entry> entries = ledger.entries();
        var restored = restore(entries, session, manifest.profile().restoration());
        Files.createDirectory(output);
        Experiment.exportCorpus(output, foundation, restored.corpus());
        JsonFiles.write(output.resolve("restoration.json"), restored.timing());
        Files.copy(directory.resolve("universe.json"), output.resolve("universe.json"));
        Files.copy(directory.resolve("Audit.lean"), output.resolve("Audit.lean"));
        Files.copy(directory.resolve("Foundation.lean"), output.resolve("Foundation.lean"));
        JsonFiles.write(output.resolve("checkpoint.json"), ledger.checkpoint());
        Path objects = Files.createDirectory(output.resolve("objects"));
        Path journal = Files.createDirectory(output.resolve("ledger"));
        var chronology = new java.util.TreeMap<Long, String>();
        var policies = new java.util.TreeMap<Long, LearningChoice>();
        try (var experience = Files.newBufferedWriter(output.resolve("experience.jsonl"));
             var rewards = Files.newBufferedWriter(output.resolve("rewards.jsonl"))) {
            for (var entry : entries) {
                var file = UniverseLedger.entryFileName(entry.sequence());
                Path source = directory.resolve("ledger").resolve(file);
                Files.copy(source, journal.resolve(file));
                chronology.put(entry.sequence(), Files.getLastModifiedTime(source).toInstant().toString());
                Path receipt = directory.resolve("sessions").resolve(entry.session()).resolve("learning-choice.json");
                if (entry.decision() != null && Files.isRegularFile(receipt))
                    policies.put(entry.sequence(), JSON.readValue(receipt.toFile(), LearningChoice.class));
                experience.write(JSON.writeValueAsString(entry));
                experience.newLine();
                if (entry.decision() == null) continue;
                var observations = entry.decision().outcomes();
                rewards.write(JSON.writeValueAsString(new RewardRow(entry.sequence(), REWARD,
                    reward(observations), observations.usedLemmas())));
                rewards.newLine();
                var artifacts = entry.decision().artifacts();
                if (artifacts == null) continue;
                for (String id : List.of(artifacts.declaration(), artifacts.input(), artifacts.diagnostics(), artifacts.stderr())) {
                    Path target = objects.resolve(id);
                    if (!Files.exists(target)) Files.write(target, ledger.readArtifact(id));
                }
            }
        }
        JsonFiles.write(output.resolve("chronology.json"), chronology);
        JsonFiles.write(output.resolve("policy-decisions.json"), policies);
        ResearchData.export(output, ledger.checkpoint(), manifest.profile(), entries);
        JsonFiles.write(output.resolve("concepts.json"), restored.corpus().concepts());
        JsonFiles.write(output.resolve("compression.json"), Compression.analyze(entries));
        JsonFiles.write(output.resolve("corpus-cost.json"), CorpusCost.export(output, foundation, entries));
        return ledger.checkpoint();
    }

    static Map<String,Object> auditExport(Path root, Path replay) throws IOException, InterruptedException {
        var saved = JSON.readValue(root.resolve("universe.json").toFile(), Manifest.class);
        String foundation = Files.readString(root.resolve("Foundation.lean"));
        String auditor = Files.readString(root.resolve("Audit.lean"));
        var verifier = new LeanVerifier(LeanVerifier.executable(), auditor, foundation, saved.setup().config());
        require(saved.setup().foundation().equals(Experiment.digest(foundation))
            && saved.setup().auditor().equals(Experiment.digest(auditor))
            && saved.setup().leanCore().equals(verifier.coreHash())
            && saved.setup().leanBinary().equals(verifier.binaryHash()), "Exported verifier configuration is unapproved");
        var restored = new UniverseLedger(root, saved);
        restored.load();
        var checkpoint = restored.checkpoint();
        require(checkpoint.equals(JSON.readValue(root.resolve("checkpoint.json").toFile(), UniverseLedger.Checkpoint.class)),
            "Export checkpoint must attest the complete exported journal");
        var entries = restored.entries();
        try (var lines = Files.lines(root.resolve("experience.jsonl"))) {
            var experience = lines.iterator();
            for (var entry : entries) {
                require(experience.hasNext() && entry.equals(JSON.readValue(experience.next(), UniverseLedger.Entry.class)),
                    "Export experience does not match the checked journal");
            }
            require(!experience.hasNext(), "Export contains unattested experience");
        }
        var declarations = entries.stream().filter(entry -> entry.decision() != null && entry.decision().outcomes().verified())
            .map(entry -> {
                var action = entry.decision().action();
                return new Corpus.Saved(action.definition(), action.theorem(), action.concept(), action.verification());
            }).toList();
        var corpus = new Corpus(verifier);
        corpus.recheck(declarations, replay, saved.setup().config().runMillis());
        String expected = "import Init\n" + foundation + LeanEmitter.section(corpus.sources());
        require(expected.equals(Files.readString(root.resolve("Corpus.lean"))), "Exported corpus differs from checked declarations");
        return Map.of("snapshot", checkpoint.snapshot(), "journalHead", checkpoint.journalHead(),
            "corpus", Experiment.digest(expected), "declarations", declarations.size(), "verified", true);
    }
}
