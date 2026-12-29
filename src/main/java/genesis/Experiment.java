package genesis;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static genesis.Syntax.*;

final class Experiment {
    record Manifest(int schema, String foundationVersion, String searchVersion, Config config, String java, long javaHeapBytes,
                    String operatingSystem, String lean, String leanBinary, String leanCore, String engine,
                    String auditor, String foundation) {}
    enum EventStatus {
        EMPIRICALLY_FILTERED, EVALUATION_BOUND, COUNTEREXAMPLE, UNPROVED, REDUNDANCY_FILTERED,
        VERIFIED, REJECTED, UNKNOWN
    }

    record Event(int round, int pass, String id, EventStatus status, String canonical,
                 Definition definition, DefinitionSearch.Sample sample, ConjectureSearch.Ranked conjecture,
                 ConjectureSearch.Check finite, Theorem theorem, String method, long proofSteps,
                 LeanVerifier.Decision verification, Concept.Proposal concept) {
        Event(int round, int pass, String id, EventStatus status, String canonical,
              Definition definition, DefinitionSearch.Sample sample, ConjectureSearch.Ranked conjecture,
              ConjectureSearch.Check finite, Theorem theorem, String method, long proofSteps,
              LeanVerifier.Decision verification) {
            this(round, pass, id, status, canonical, definition, sample, conjecture, finite, theorem, method,
                proofSteps, verification, null);
        }
    }
    record Evidence(Event event, String checkDirectory, LeanVerifier.Outcome outcome) {}
    record Export(int schema, List<Definition> definitions, List<Theorem> theorems, List<String> canonicalStatements) {}
    record Summary(String status, int eventCount, int definitions, int theorems, long finiteTermEvaluations,
                   long elapsedMillis, int replayedEvents, List<Integer> structuralLevels, long guidanceNanos) {}
    record Alternative(String canonical, int interestScore) {}
    record SearchWork(long proofNanos, long retrievalNanos, int optionCount, List<Alternative> alternatives,
                      ConjectureSearch.Generation generation) {}

    interface Journal {
        LeanVerifier.Outcome pastUnknown(int index, Object candidate) throws IOException;

        void record(int index, Evidence evidence, ProofSearch.Trace trace, long evaluations, long actionMillis, SearchWork work)
            throws IOException;
    }

    private static final class Paused extends RuntimeException {}

    private final Path run;
    private final Path session;
    private final Config config;
    private final SearchProfile profile;
    private final Concept.Options conceptOptions;
    private final Correction correction;
    private final ProceduralFamily.Plan family;
    private final Corpus corpus;
    private final List<JsonNode> prefix;
    private final int stopAfter;
    private final Journal journal;
    private final int roundOffset;
    private final long started = System.nanoTime();
    private final Set<String> settled = new HashSet<>();
    private final Set<List<Integer>> signatures = new HashSet<>();
    private int index;
    private int definitionId;
    private int theoremId;
    private long evaluations;
    private long guidanceElapsed;
    private final List<Integer> structuralLevels = new ArrayList<>();
    private ProofSearch.Knowledge knowledge;
    private int indexedTheorems = -1;
    private int indexedConcepts = -1;

    private Experiment(Path run, Path session, Config config, LeanVerifier verifier, List<JsonNode> prefix, int stopAfter) {
        this(run, session, SearchProfile.reference(config), Concept.Options.OFF, Correction.OFF, null, new Corpus(verifier), prefix,
            stopAfter, null, 0, 0, 0);
    }

    Experiment(Path run, Path session, SearchProfile profile, Concept.Options conceptOptions, Correction correction, Corpus corpus,
               List<JsonNode> prefix, int stopAfter, Journal journal, int roundOffset, int definitionId, int theoremId) {
        this(run, session, profile, conceptOptions, correction, null, corpus, prefix, stopAfter, journal, roundOffset,
            definitionId, theoremId);
    }

    Experiment(Path run, Path session, SearchProfile profile, Concept.Options conceptOptions, Correction correction,
               ProceduralFamily.Plan family, Corpus corpus,
               List<JsonNode> prefix, int stopAfter,
               Journal journal, int roundOffset, int definitionId, int theoremId) {
        this.run = run;
        this.session = session;
        this.profile = profile;
        this.conceptOptions = conceptOptions;
        this.correction = correction;
        this.family = family;
        this.config = profile.budget();
        this.corpus = corpus;
        this.prefix = prefix;
        this.stopAfter = stopAfter;
        this.journal = journal;
        this.roundOffset = roundOffset;
        this.definitionId = definitionId;
        this.theoremId = theoremId;
        corpus.theorems().forEach(theorem -> settled.add(theorem.equation().canonical()));
        var evaluator = new BoundedEvaluation(config, corpus.definitions());
        for (var definition : corpus.definitions()) {
            signatures.add(DefinitionSearch.sample(new DefinitionSearch.Proposal(definition.base(), definition.step()),
                evaluator).signature());
        }
    }

    static Summary execute(Path directory, Config config, boolean resume, int stopAfter)
            throws IOException, InterruptedException {
        Path run = directory.toAbsolutePath().normalize();
        if (!resume) {
            Files.createDirectories(run.getParent());
            Files.createDirectory(run);
        }
        try (FileChannel lockFile = FileChannel.open(run.resolve(".lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = lockFile.tryLock()) {
            if (lock == null) throw new IOException("Run is already open for writing");
            Path manifestPath = run.resolve("manifest.json");
            String audit;
            String foundation;
            if (resume) {
                Manifest saved = JsonFiles.JSON.readValue(manifestPath.toFile(), Manifest.class);
                config = saved.config();
                audit = Files.readString(run.resolve("Audit.lean"));
                foundation = Files.readString(run.resolve("Foundation.lean"));
                // Compare saved sources with the current trusted inputs before executing either.
                if (!audit.equals(Files.readString(Path.of("lean/Audit.lean")))
                    || !foundation.equals(Files.readString(Path.of("lean/Foundation.lean")))) {
                    throw new IOException("Saved verifier or foundation differs from the current input");
                }
            } else {
                audit = Files.readString(Path.of("lean/Audit.lean"));
                foundation = Files.readString(Path.of("lean/Foundation.lean"));
            }
            var verifier = new LeanVerifier(LeanVerifier.executable(), audit, foundation, config);
            var manifest = manifest(config, audit, foundation, verifier);
            Path events = run.resolve("events");
            if (resume) {
                if (!manifest.equals(JsonFiles.JSON.readValue(manifestPath.toFile(), Manifest.class))) {
                    throw new IOException("Saved manifest differs from the current configuration, engine, or toolchain");
                }
            } else {
                Files.createDirectory(events);
                Files.writeString(run.resolve("Audit.lean"), audit);
                Files.writeString(run.resolve("Foundation.lean"), foundation);
                JsonFiles.write(manifestPath, manifest);
            }
            var prefix = new ArrayList<JsonNode>();
            try (var files = Files.list(events)) {
                for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList()) {
                    if (!file.getFileName().toString().equals(numbered(prefix.size() + 1) + ".json")) {
                        throw new IOException("Gap or unexpected file in event journal");
                    }
                    JsonNode event = JsonFiles.JSON.readTree(file.toFile()).required("event");
                    prefix.add(event);
                }
            }
            Path session = Files.createTempDirectory(run, "session-");
            var experiment = new Experiment(run, session, config, verifier, prefix, stopAfter);
            Summary summary;
            try {
                summary = experiment.explore();
            } catch (IOException | InterruptedException | RuntimeException e) {
                Files.writeString(session.resolve("failure.txt"), e.toString() + "\n");
                throw e;
            }
            JsonFiles.write(session.resolve("summary.json"), summary);
            // During an incomplete replay, retain the previous materialized view.
            if (experiment.index >= prefix.size()) {
                exportCorpus(run, foundation, experiment.corpus);
                JsonFiles.write(run.resolve("summary.json"), summary);
            }
            return summary;
        }
    }

    static Manifest manifest(Config config, String audit, String foundation, LeanVerifier verifier) throws IOException {
        return new Manifest(1, "unary-1", "reference-port-2", config, Runtime.version().toString(),
            Runtime.getRuntime().maxMemory(),
            System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch"),
            verifier.version(), verifier.binaryHash(), verifier.coreHash(), engineHash(), digest(audit), digest(foundation));
    }

    Summary explore() throws IOException, InterruptedException {
        String status = "complete";
        try {
            search();
            if (index < prefix.size()) throw new IOException("Replay ended before the saved journal");
        } catch (Paused e) {
            status = "paused";
        }
        return new Summary(status, index, corpus.definitions().size(), corpus.theorems().size(),
            evaluations, elapsed(), Math.min(index, prefix.size()), List.copyOf(structuralLevels), guidanceElapsed);
    }

    static void exportCorpus(Path output, String foundation, Corpus corpus) throws IOException {
        var export = new Export(1, corpus.definitions(), corpus.theorems(),
            corpus.theorems().stream().map(t -> t.equation().canonical()).sorted().toList());
        JsonFiles.write(output.resolve("corpus.json"), export);
        JsonFiles.atomic(output.resolve("Corpus.lean"), ("import Init\n" + foundation
            + LeanEmitter.section(corpus.sources())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private void search() throws IOException, InterruptedException {
        for (int localRound = 1; localRound <= config.rounds(); localRound++) {
            int round = roundOffset + localRound;
            checkBudget();
            int level = correction.level(round, corpus.definitions().size(), corpus.theoremCount(),
                (int) corpus.concepts().stream().filter(c -> c.shape() instanceof Concept.ProvenFamily).count());
            structuralLevels.add(level);
            definitions(round);
            var evaluator = new BoundedEvaluation(config, corpus.definitions());
            try {
                var roundProfile = correction.curriculum() ? profile.withExpressionSize(Math.min(profile.expressionSize(round),
                    Math.max(3, 3 + level / 2))) : profile;
                var generated = ConjectureSearch.generate(corpus.definitions(), corpus.theorems(), roundProfile, round, evaluator, this::expired,
                    journal == null ? Set.of() : settled);
                var queue = generated.ranked();
                checkBudget();
                int target = corpus.theorems().size() + config.proofsPerRound();
                for (int pass = 1; pass <= 2 && corpus.theorems().size() < target; pass++) {
                    for (int position = 0; position < queue.size(); position++) {
                        var conjecture = queue.get(position);
                        if (corpus.theorems().size() >= target) break;
                        if (!settled.contains(conjecture.equation().canonical())) {
                            checkBudget();
                            var alternatives = queue.subList(position + 1, queue.size()).stream()
                                .filter(option -> !settled.contains(option.equation().canonical())).limit(3)
                                .map(option -> new Alternative(option.equation().canonical(), option.interestScore())).toList();
                            conjecture(round, pass, conjecture, evaluator, queue.size(), alternatives, generated.generation());
                        }
                    }
                }
                if (!conceptOptions.equals(Concept.Options.OFF)) concepts(round, evaluator);
                if (correction.guided() && level >= 2 && corpus.theoremCount() >= 2) {
                    guided(round, evaluator, roundProfile);
                }
                if (correction.structuralLevel() > 0) typed(round, evaluator);
            } finally {
                evaluations += evaluator.evaluations();
            }
        }
    }

    private void typed(int round, BoundedEvaluation evaluator) throws IOException, InterruptedException {
        var seen = new HashSet<String>();
        corpus.concepts().forEach(c -> seen.add(conceptKey(c)));
        var context = new Typed.Context(corpus.concepts());
        var planner = new TypedExplore(context, correction.structuralLevel(), correction.diversity(), round, config.seed());
        int serial = round * 1000 + 701;
        for (var shape : planner.types()) {
            serial = typedDeclaration(round, serial, shape, evaluator, seen);
        }
        // Build each stage from admitted declarations only, including after a verifier rejection.
        for (var shape : typedPlanner(round).operations()) {
            serial = typedDeclaration(round, serial, shape, evaluator, seen);
        }
        for (var shape : typedPlanner(round).relations()) {
            serial = typedDeclaration(round, serial, shape, evaluator, seen);
        }
        var goals = typedPlanner(round).goals();
        var attempted = new HashSet<String>();
        for (int i = 0; i < goals.size() && serial < round * 1000 + 701 + TypedExplore.OFFER_CAP; i++) {
            checkBudget();
            long start = elapsed();
            var statement = goals.get(i);
            var proposed = new Concept.Proposal(serial, new Typed.Claim(statement, null), List.of());
            String key = conceptKey(proposed);
            if (!attempted.add(key)) continue;
            serial++;
            var available = new Typed.Context(corpus.concepts());
            available.validate(proposed.shape());
            var details = new ArrayList<String>();
            var status = EventStatus.UNPROVED;
            var method = "typed-known";
            long steps = 0;
            long proofStart = System.nanoTime();
            long proofNanos = 0;
            LeanVerifier.Outcome outcome = null;
            boolean prior = seen.contains(key);
            if (correction.crossRedundancy() && !prior) {
                for (var entry : available.relations.entrySet()) {
                    var r = entry.getValue();
                    if (r.sorts().equals(statement.sorts()) && statement.premises().isEmpty()
                        && (r.equation().equals(statement.goal()) || new Typed.Equality(r.equation().right(), r.equation().left())
                            .equals(statement.goal()))) {
                        // A relation definition is not a proof of its body.
                        details.add("c" + entry.getKey() + ":relation-definition-only");
                    }
                }
            }
            if (prior) {
                status = EventStatus.REDUNDANCY_FILTERED;
            } else {
                var finite = TypedProofSearch.finite(statement, available, this::expired);
                details.add("closed-samples:" + finite.checked());
                if (finite.counterexample() != null) {
                    status = EventStatus.COUNTEREXAMPLE;
                    method = "typed-constructor-counterexample";
                    details.add("counterexample:" + finite.counterexample());
                } else {
                    var result = new TypedProofSearch(available, TypedExplore.PROOF_WORK, this::expired, true).prove(statement);
                    steps = result.steps();
                    method = result.method();
                    details.addAll(result.retrieval());
                    if (result.proof() != null) {
                        var used = Typed.proofReferences(result.proof());
                        if (!used.isEmpty()) {
                            var withheld = new Typed.Context(corpus.concepts().stream()
                                .filter(c -> !used.contains("Genesis." + c.name())).toList());
                            var ablation = new TypedProofSearch(withheld, TypedExplore.PROOF_WORK, this::expired, true).prove(statement);
                            details.add("ablation-without:" + used + ":" + ablation.method() + ":" + ablation.steps());
                        }
                        proposed = new Concept.Proposal(proposed.id(), new Typed.Claim(statement, result.proof()), List.of());
                        proofNanos = System.nanoTime() - proofStart;
                        outcome = submitTyped(proposed);
                        status = EventStatus.valueOf(outcome.decision().status().name());
                        if (status == EventStatus.VERIFIED) {
                            seen.add(key);
                            for (String name : used) {
                                details.add(name + ":in-final-checked-proof:" + outcome.decision().dependencies().contains(name));
                            }
                        }
                    }
                }
            }
            var alternatives = goals.subList(i + 1, goals.size()).stream().limit(3)
                .map(other -> new Alternative(Typed.canonical(new Typed.Claim(other, null), id -> "c" + id), 0)).toList();
            record(new Event(round, 5, proposed.name(), status, key, null, null, null, null, null, method, steps,
                decision(outcome), proposed), outcome, new ProofSearch.Trace(List.of(), List.of(), List.of(), details, null),
                evaluator, start, new SearchWork(outcome == null ? System.nanoTime() - proofStart : proofNanos,
                    0, goals.size(), alternatives, null));
        }
    }

    private TypedExplore typedPlanner(int round) {
        return new TypedExplore(new Typed.Context(corpus.concepts()), correction.structuralLevel(), correction.diversity(),
            round, config.seed());
    }

    private int typedDeclaration(int round, int serial, Concept.Shape shape, BoundedEvaluation evaluator, Set<String> seen)
            throws IOException, InterruptedException {
        checkBudget();
        var proposal = new Concept.Proposal(serial, shape, List.of());
        String key = conceptKey(proposal);
        if (!seen.add(key)) return serial;
        long start = elapsed();
        new Typed.Context(corpus.concepts()).validate(shape);
        var outcome = submitTyped(proposal);
        var status = EventStatus.valueOf(outcome.decision().status().name());
        if (status != EventStatus.VERIFIED) seen.remove(key);
        record(new Event(round, 5, proposal.name(), status, key, null, null, null, null, null,
            "typed-" + shape.getClass().getSimpleName(), 0, decision(outcome), proposal), outcome,
            ProofSearch.Trace.EMPTY, evaluator, start, new SearchWork(0, 0, 1, List.of(), null));
        return serial + 1;
    }

    private LeanVerifier.Outcome submitTyped(Concept.Proposal proposal) throws IOException, InterruptedException {
        checkBudget();
        pending(proposal);
        var previous = journal.pastUnknown(index, proposal);
        return previous == null ? corpus.submit(proposal, checkDirectory(), remaining()) : previous;
    }

    private void guided(int round, BoundedEvaluation evaluator, SearchProfile roundProfile) throws IOException, InterruptedException {
        var known = new HashSet<String>();
        corpus.concepts().forEach(c -> known.add(conceptKey(c)));
        var theorems = corpus.theorems();
        var knowledge = new ProofSearch.Knowledge(corpus.definitions(), theorems);
        var failures = new java.util.LinkedHashMap<String, ProofGuidance.Failure>();
        var covered = new HashSet<Integer>();
        for (var concept : corpus.concepts()) {
            if (concept.shape() instanceof Concept.ProvenFamily f) {
                f.instances().forEach(instance -> covered.add(instance.source()));
            }
        }
        int serial = round * 1000 + 500;
        if (correction.refine()) {
            for (int i = 1; i < Math.min(theorems.size(), 3); i++) {
                checkBudget();
                var first = theorems.get(i - 1);
                var second = theorems.get(i);
                var template = ConceptSearch.generalize(first.equation(), second.equation());
                if (template == null) continue;
                long start = elapsed();
                var finite = ConjectureSearch.check(template, evaluator, this::expired);
                checkBudget();
                var proposal = new Concept.Proposal(++serial, new Concept.Generalized(template, null),
                    List.of(first.id(), second.id()));
                String key = conceptKey(proposal);
                if (finite.counterexample() != null) {
                    failures.put(key, new ProofGuidance.Failure(template, proposal.origins(), finite.counterexample()));
                }
                record(new Event(round, 4, proposal.name(), finite.counterexample() == null ? EventStatus.UNPROVED
                    : EventStatus.COUNTEREXAMPLE, key, null, null, null, finite, null, "RefinementSource", 0, null,
                    proposal), null, ProofSearch.Trace.EMPTY, evaluator, start, new SearchWork(0, 0, 2, List.of(), null));
            }
        }
        checkBudget();
        long guidanceStart = System.nanoTime();
        long actionStart = elapsed();
        var frontier = ConjectureSearch.generate(corpus.definitions(), theorems, roundProfile, round, evaluator,
            this::expired, Set.of()).ranked();
        var plans = ProofGuidance.plans(frontier, theorems, knowledge, roundProfile, conceptOptions.window(),
            correction.compressionRanking(), this::expired);
        long guidanceNanos = System.nanoTime() - guidanceStart;
        guidanceElapsed += guidanceNanos;
        for (var plan : plans) {
            checkBudget();
            var origins = plan.instances().stream().map(Concept.Instance::source).toList();
            var refines = failures.entrySet().stream().filter(entry -> origins.containsAll(entry.getValue().sources()))
                .map(entry -> ProofGuidance.repair(entry.getKey(), entry.getValue(), plan, evaluator))
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
            var proposal = new Concept.Proposal(++serial, new Concept.ProvenFamily(plan.statement(), null,
                plan.instances(), refines, null), origins);
            String key = conceptKey(proposal);
            if (!known.add(key)) continue;
            if (covered.containsAll(origins)) {
                record(new Event(round, 4, proposal.name(), EventStatus.REDUNDANCY_FILTERED, key, null, null, null,
                    null, null, "CoveredFamily", plan.work(), null, proposal), null, ProofSearch.Trace.EMPTY, evaluator,
                    actionStart, new SearchWork(guidanceNanos, 0, plans.size(), List.of(), null));
                guidanceNanos = 0;
                actionStart = elapsed();
                continue;
            }
            var finite = ConjectureSearch.check(plan.statement(), evaluator, this::expired);
            checkBudget();
            long proofStart = System.nanoTime();
            var proof = finite.counterexample() == null
                ? new ProofSearch(roundProfile, knowledge, this::expired).prove(plan.statement(), true) : null;
            long proofTime = System.nanoTime() - proofStart;
            checkBudget();
            LeanVerifier.Outcome outcome = null;
            EventStatus status = finite.counterexample() != null ? EventStatus.COUNTEREXAMPLE : EventStatus.UNPROVED;
            if (proof != null && proof.proof() != null) {
                proposal = new Concept.Proposal(proposal.id(), new Concept.ProvenFamily(plan.statement(), proof.proof(),
                    plan.instances(), refines, proof.method()), origins);
                pending(proposal);
                outcome = journal.pastUnknown(index, proposal);
                if (outcome == null) outcome = corpus.submit(proposal, checkDirectory(), remaining());
                status = EventStatus.valueOf(outcome.decision().status().name());
                if (status == EventStatus.VERIFIED) covered.addAll(origins);
            }
            record(new Event(round, 4, proposal.name(), status, key, null, null, null, finite, null,
                refines == null ? "ProofGuided" : "CounterexampleRefinement", plan.work() + (proof == null ? 0 : proof.steps()),
                decision(outcome), proposal), outcome, proof == null ? ProofSearch.Trace.EMPTY : proof.trace(), evaluator,
                actionStart, new SearchWork(guidanceNanos + proofTime, proof == null ? 0 : proof.retrievalNanos(),
                    plans.size(), List.of(), null));
            guidanceNanos = 0;
            actionStart = elapsed();
        }
    }

    private void concepts(int round, BoundedEvaluation evaluator) throws IOException, InterruptedException {
        var known = new HashSet<String>();
        corpus.concepts().forEach(c -> known.add(conceptKey(c)));
        var earlier = corpus.concepts();
        var proposals = new ArrayList<>(ConceptSearch.plan(conceptOptions, corpus.theorems(), corpus.definitions(),
            earlier.subList(Math.max(0, earlier.size() - conceptOptions.window()), earlier.size())));
        if (family != null) {
            proposals.removeIf(candidate -> candidate.shape() instanceof Concept.Data);
            if (family.structure().variant() >= 48) {
                proposals.removeIf(candidate -> new Concept.Proposal(0, candidate.shape(), candidate.origins()).references().isEmpty());
            }
            proposals.addAll(ProceduralFamily.structures(family, earlier));
        }
        for (int i = 0; i < proposals.size(); i++) {
            checkBudget();
            long start = elapsed();
            var candidate = proposals.get(i);
            int id = Math.addExact(Math.multiplyExact(round, 1000), i + 1);
            var proposal = new Concept.Proposal(id, candidate.shape(), candidate.origins());
            String key = conceptKey(proposal);
            if (!known.add(key)) continue;
            ConjectureSearch.Check finite = null;
            LeanVerifier.Outcome outcome = null;
            EventStatus status = EventStatus.UNPROVED;
            var trace = ProofSearch.Trace.EMPTY;
            long steps = 0;
            long proofNanos = 0;
            long retrievalNanos = 0;
            boolean submit = true;
            if (proposal.shape() instanceof Concept.Generalized g) {
                finite = ConjectureSearch.check(g.statement(), evaluator, this::expired);
                checkBudget();
                if (finite.counterexample() != null) {
                    status = EventStatus.COUNTEREXAMPLE;
                    submit = false;
                } else {
                    long proofStart = System.nanoTime();
                    var result = new ProofSearch(profile, new ProofSearch.Knowledge(corpus.definitions(),
                        corpus.theorems()), this::expired).prove(g.statement());
                    proofNanos = System.nanoTime() - proofStart;
                    retrievalNanos = result.retrievalNanos();
                    trace = result.trace();
                    steps = result.steps();
                    checkBudget();
                    submit = result.proof() != null;
                    proposal = new Concept.Proposal(id, new Concept.Generalized(g.statement(), result.proof()), candidate.origins());
                }
            }
            if (submit) {
                pending(proposal);
                outcome = journal.pastUnknown(index, proposal);
                if (outcome == null) outcome = corpus.submit(proposal, checkDirectory(), remaining());
                status = EventStatus.valueOf(outcome.decision().status().name());
            }
            record(new Event(round, 3, proposal.name(), status, key, null, null, null, finite, null,
                proposal.shape().getClass().getSimpleName(), steps, decision(outcome), proposal), outcome, trace, evaluator,
                start, new SearchWork(proofNanos, retrievalNanos, proposals.size(), List.of(), null));
        }
    }

    private static String conceptKey(Concept.Proposal proposal) {
        return proposal.canonical(id -> "f" + id, id -> "c" + id);
    }

    private void definitions(int round) throws IOException, InterruptedException {
        var evaluator = new BoundedEvaluation(config, corpus.definitions());
        int accepted = 0;
        try {
            var proposals = DefinitionSearch.proposals(corpus.definitions(), profile.baseSize(), profile.stepSize(),
                profile.definitionProposals(), correction.definitionPolicy(), config.seed() ^ round,
                family == null ? -1 : family.structure().baseDepth(), family != null && family.structure().variant() >= 48);
            for (var proposal : proposals) {
                checkBudget();
                long actionStart = elapsed();
                var definition = new Definition(++definitionId, proposal.base(), proposal.step());
                String id = "f" + definition.id();
                DefinitionSearch.Sample sample = null;
                LeanVerifier.Outcome outcome = null;
                EventStatus status;
                try {
                    sample = DefinitionSearch.sample(proposal, evaluator);
                    if (!sample.varies() || signatures.contains(sample.signature())) {
                        status = EventStatus.EMPIRICALLY_FILTERED;
                    } else {
                        pending(definition);
                        outcome = journal == null ? null : journal.pastUnknown(index, definition);
                        if (outcome == null) outcome = corpus.submit(definition, checkDirectory(), remaining());
                        status = EventStatus.valueOf(outcome.decision().status().name());
                        if (outcome.decision().status() == LeanVerifier.Status.VERIFIED) {
                            knowledge = null;
                            signatures.add(sample.signature());
                            accepted++;
                        }
                    }
                } catch (BoundedEvaluation.Bound e) {
                    status = EventStatus.EVALUATION_BOUND;
                }
                record(new Event(round, 0, id, status, null, definition, sample, null, null, null,
                    null, 0, decision(outcome)), outcome, ProofSearch.Trace.EMPTY, evaluator, actionStart,
                    new SearchWork(0, 0, proposals.size(), List.of(), null));
                if (accepted >= config.definitionsPerRound()) break;
            }
        } finally {
            evaluations += evaluator.evaluations();
        }
    }

    private void conjecture(int round, int pass, ConjectureSearch.Ranked ranked, BoundedEvaluation evaluator,
                            int queueSize, List<Alternative> alternatives, ConjectureSearch.Generation generation)
            throws IOException, InterruptedException {
        var equation = ranked.equation();
        long actionStart = elapsed();
        String key = equation.canonical();
        var qualified = correction.fullRetrieval() || correction.crossRedundancy()
            ? CorpusRetrieval.equalities(corpus.concepts()) : List.<CorpusRetrieval.Entry>of();
        var duplicate = correction.crossRedundancy() ? CorpusRetrieval.duplicate(equation, qualified) : null;
        if (duplicate != null) {
            settled.add(key);
            var trace = new ProofSearch.Trace(List.of(), List.of(), List.of(),
                List.of("c" + duplicate.id() + ":alpha-or-symmetry"), null);
            record(new Event(round, pass, null, EventStatus.REDUNDANCY_FILTERED, key, null, null, ranked, null, null,
                "cross-category-duplicate", 0, null), null, trace, evaluator, actionStart,
                new SearchWork(0, 0, queueSize, alternatives, generation));
            return;
        }
        var finite = ConjectureSearch.check(equation, evaluator, this::expired);
        checkBudget();
        LeanVerifier.Outcome outcome = null;
        Theorem theorem = null;
        EventStatus status;
        String method = null;
        long steps = 0;
        long proofNanos = 0;
        long retrievalNanos = 0;
        ProofSearch.Trace trace = ProofSearch.Trace.EMPTY;
        if (finite.counterexample() != null) {
            status = EventStatus.COUNTEREXAMPLE;
            settled.add(key);
        } else {
            long proofStart = System.nanoTime();
            if (knowledge == null || indexedTheorems != corpus.theoremCount()
                || correction.fullRetrieval() && indexedConcepts != corpus.concepts().size()) {
                knowledge = new ProofSearch.Knowledge(corpus.definitions(), corpus.theorems(),
                    correction.fullRetrieval() ? qualified : List.of());
                indexedTheorems = corpus.theoremCount();
                indexedConcepts = corpus.concepts().size();
            }
            var derived = correction.crossRedundancy()
                ? new ProofSearch(profile, knowledge, this::expired).deriveFromCorpus(equation, qualified) : null;
            var result = derived != null && derived.proof() != null
                ? derived : new ProofSearch(profile, knowledge, this::expired).prove(equation);
            proofNanos = System.nanoTime() - proofStart;
            retrievalNanos = result.retrievalNanos()
                + (derived != null && derived != result ? derived.retrievalNanos() : 0);
            checkBudget();
            method = result.method();
            steps = result.steps() + (derived != null && derived != result ? derived.steps() : 0);
            trace = result.trace();
            if (derived != null && derived != result && !derived.trace().strategies().isEmpty()) {
                var combined = new ArrayList<>(derived.trace().strategies());
                combined.addAll(trace.strategies());
                trace = new ProofSearch.Trace(trace.considered(), trace.selected(), trace.inductionAttempts(),
                    combined, trace.redundancyWitness());
            }
            if (result.proof() == null) {
                status = method.equals("unproved") ? EventStatus.UNPROVED : EventStatus.REDUNDANCY_FILTERED;
                if (status == EventStatus.REDUNDANCY_FILTERED) settled.add(key);
            } else {
                theorem = new Theorem(++theoremId, equation, result.proof());
                pending(theorem);
                outcome = journal == null ? null : journal.pastUnknown(index, theorem);
                if (outcome == null) outcome = corpus.submit(theorem, checkDirectory(), remaining());
                status = EventStatus.valueOf(outcome.decision().status().name());
                if (outcome.decision().status() == LeanVerifier.Status.VERIFIED) settled.add(key);
            }
        }
        record(new Event(round, pass, theorem == null ? null : "t" + theorem.id(), status, key, null, null,
            ranked, finite, theorem, method, steps, decision(outcome)), outcome, trace, evaluator, actionStart,
            new SearchWork(proofNanos, retrievalNanos, queueSize, alternatives, generation));
    }

    private void pending(Object candidate) throws IOException {
        if (journal != null) {
            JsonFiles.write(session.resolve("pending-" + numbered(index + 1) + ".json"), candidate);
        }
    }

    private void record(Event event, LeanVerifier.Outcome outcome, ProofSearch.Trace trace,
                        BoundedEvaluation evaluator, long actionStart, SearchWork work) throws IOException {
        String check = outcome == null ? null : run.relativize(checkDirectory()).toString();
        int next = index + 1;
        var evidence = new Evidence(event, check, outcome);
        if (outcome != null && Files.isDirectory(checkDirectory())) {
            JsonFiles.write(checkDirectory().resolve("outcome.json"), evidence);
            if (journal == null && expired() && outcome.decision().reason().equals("verifier wall-clock timeout")) {
                throw new Paused();
            }
        }
        if (index < prefix.size()) {
            // Compare serialized JSON to normalize small long values to the same numeric node type.
            JsonNode reconstructed = JsonFiles.JSON.readTree(JsonFiles.JSON.writeValueAsBytes(event));
            if (!reconstructed.equals(prefix.get(index))) throw new IOException("Replay diverged at event " + next);
        } else if (journal == null) {
            JsonFiles.write(run.resolve("events").resolve(numbered(next) + ".json"), evidence);
        }
        if (journal != null) journal.record(index, evidence, trace, evaluations + evaluator.evaluations(),
            elapsed() - actionStart, work);
        index = next;
    }

    private Path checkDirectory() {
        return session.resolve("check-" + numbered(index + 1));
    }

    static String numbered(int number) {
        return String.format(java.util.Locale.ROOT, "%06d", number);
    }

    void policyStep(int round, PolicyLab.Action action, List<PolicyLab.Action> offered)
            throws IOException, InterruptedException {
        var goal = action.equation();
        var observations = new Interest.Context(corpus.definitions(), corpus.theorems()).observe(goal);
        var ranked = new ConjectureSearch.Ranked(goal, Math.max(goal.left().size(), goal.right().size()),
            action.nodes(), observations.sharedBinders(), action.binders(), action.legacyRank(), observations, action.heuristic());
        var alternatives = offered.stream().filter(PolicyLab.Action::valid)
            .map(choice -> new Alternative(choice.equation().canonical(), choice.heuristic())).toList();
        var evaluation = new BoundedEvaluation(config, corpus.definitions());
        conjecture(round, 1, ranked, evaluation, alternatives.size(), alternatives, null);
    }

    private void checkBudget() {
        if (expired() || index >= prefix.size() + (long) stopAfter) throw new Paused();
    }

    private boolean expired() {
        return elapsed() >= config.runMillis();
    }

    private long remaining() {
        return Math.max(1, config.runMillis() - elapsed());
    }

    private long elapsed() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }

    private static LeanVerifier.Decision decision(LeanVerifier.Outcome outcome) {
        return outcome == null ? null : outcome.decision();
    }

    static String digest(String value) {
        return JsonFiles.sha256(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    static String engineHash() throws IOException {
        try {
            Path source = Path.of(Experiment.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (Files.isRegularFile(source)) return JsonFiles.sha256(Files.readAllBytes(source));
            var hash = new StringBuilder();
            try (var paths = Files.walk(source)) {
                for (Path path : paths.filter(p -> p.toString().endsWith(".class")).sorted().toList()) {
                    hash.append(source.relativize(path)).append(' ').append(JsonFiles.sha256(Files.readAllBytes(path))).append('\n');
                }
            }
            return digest(hash.toString());
        } catch (java.net.URISyntaxException e) {
            throw new IOException(e);
        }
    }
}
