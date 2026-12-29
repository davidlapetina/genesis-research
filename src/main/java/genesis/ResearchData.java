package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static genesis.JsonFiles.JSON;
import static genesis.UniverseLedger.require;

final class ResearchData {
    record Metrics(int schema, int definitions, int theorems, int decisions, Map<String, Integer> statuses,
                   Map<String, Integer> proofMethods, int proofAttempts, double proofSuccess,
                   long proofSteps, long proofNanos, long retrievalNanos, double proofSearchAttemptsPerSecond,
                   long verificationMillis, double actionMillisPerDiscovery, double meanVerifiedExpressionNodes,
                   int maxVerifiedExpressionNodes, int maxDependencyDepth, int reusedProofs, int crossEpochProofs,
                   int mixedConceptTheorems, int theoremShapes, int conceptCombinations, int trainingExamples,
                   long verifiedRewriteSizePotential, long downstreamLemmaEdges, long canonicalDuplicatesSuppressed,
                   long previouslySettledSuppressed, Map<String, Integer> verifiedConceptKinds, int abstractionUseEdges) {}
    record Dataset(int version, String universe, String policy, String snapshot, int rows, int verified,
                   String rowsSha256, String experienceSha256, SearchProfile profile) {}
    record Goal(String candidateId, Syntax.Definition definition, ConjectureSearch.Ranked conjecture, Concept.Proposal concept) {}
    record TrainingRow(int version, long decision, String stateBefore, String stateAfter, int round, int pass,
                       Goal goal, int options, List<Experiment.Alternative> offeredAlternatives,
                       ProofSearch.Trace selected, Experiment.EventStatus result, Syntax.Theorem proof,
                       ConjectureSearch.Check finiteCheck, LeanVerifier.Decision verifier,
                       Experience.Observations observations, Experience.Costs cost, int downstreamUses,
                       Integer interestScore, Integer retrospectiveInterest, ConjectureSearch.Generation frontier) {}
    record Comparison(int version, boolean matchedBudgets, SearchProfile firstProfile, SearchProfile secondProfile,
                      Metrics first, Metrics second, Map<String, Number> secondMinusFirst) {}

    static Metrics metrics(List<UniverseLedger.Entry> entries, KnowledgeGraph.Graph graph) {
        var statuses = new TreeMap<String, Integer>();
        var methods = new TreeMap<String, Integer>();
        var combinations = new HashSet<List<Integer>>();
        var shapes = new HashSet<String>();
        var epochs = new HashMap<Long, Integer>();
        var rounds = new HashSet<Integer>();
        var conceptKinds = new TreeMap<String, Integer>();
        int abstractionUses = 0;
        int definitions = 0, theorems = 0, attempts = 0, decisions = 0, size = 0, maxSize = 0;
        int reused = 0, crossEpoch = 0, mixed = 0;
        long work = 0, search = 0, retrieval = 0, verification = 0, action = 0, reduction = 0, uses = 0;
        long duplicates = 0, settled = 0;
        for (var entry : entries) {
            epochs.put(entry.sequence(), entry.epoch());
            var d = entry.decision();
            if (d == null) continue;
            if (d.generation() != null && rounds.add(d.action().round())) {
                duplicates += d.generation().duplicateEquations();
                settled += d.generation().previouslySettled();
            }
            decisions++;
            statuses.merge(d.action().status().name(), 1, Integer::sum);
            action += d.costs().decisionMillis();
            work += d.costs().proofSteps();
            search += d.costs().proofNanos();
            retrieval += d.costs().retrievalNanos();
            if (d.costs().verificationMillis() != null) verification += d.costs().verificationMillis();
            if (d.action().method() != null && (d.action().concept() == null || d.action().concept().theorem())) {
                attempts++;
                methods.merge(d.action().method(), 1, Integer::sum);
            }
            if (!d.outcomes().verified()) continue;
            size += d.outcomes().expressionNodes();
            maxSize = Math.max(maxSize, d.outcomes().expressionNodes());
            if (d.action().concept() != null) {
                var c = d.action().concept();
                conceptKinds.merge(c.shape().getClass().getSimpleName(), 1, Integer::sum);
                if (c.theorem()) {
                    theorems++;
                    if (!d.outcomes().usedLemmas().isEmpty()) reused++;
                    if (d.outcomes().usedLemmas().stream().anyMatch(dep -> epochs.get(dep.discoveredAt()) < entry.epoch())) crossEpoch++;
                    uses += d.outcomes().usedLemmas().size();
                    abstractionUses += (int) d.outcomes().usedLemmas().stream().filter(dep -> dep.leanName().startsWith("Genesis.c")).count();
                    shapes.add(d.candidateId());
                } else definitions++;
            } else if (d.action().definition() != null) definitions++;
            else {
                theorems++;
                var equation = d.action().theorem().equation();
                var signals = d.action().conjecture().observations();
                combinations.add(signals.concepts());
                shapes.add(equation.canonical(id -> "operator"));
                if (signals.mixedConcepts() > 0) mixed++;
                reduction += signals.sizeReduction();
                uses += d.outcomes().usedLemmas().size();
                if (!d.outcomes().usedLemmas().isEmpty()) reused++;
                if (d.outcomes().usedLemmas().stream().anyMatch(dep -> epochs.get(dep.discoveredAt()) < entry.epoch())) crossEpoch++;
            }
        }
        int admitted = definitions + theorems;
        int maxDepth = graph.dependencyDepth().values().stream().mapToInt(Integer::intValue).max().orElse(0);
        return new Metrics(1, definitions, theorems, decisions, statuses, methods, attempts, ratio(theorems, attempts),
            work, search, retrieval, ratio(attempts * 1.0e9, search), verification, ratio(action, admitted),
            ratio(size, admitted), maxSize, maxDepth, reused, crossEpoch, mixed, shapes.size(),
            combinations.size(), decisions, reduction, uses, duplicates, settled, conceptKinds, abstractionUses);
    }

    private static double ratio(double x, long y) {
        return y == 0 ? 0 : x / y;
    }

    static void export(Path directory, UniverseLedger.Checkpoint state, SearchProfile profile,
                       List<UniverseLedger.Entry> entries) throws IOException {
        var graph = KnowledgeGraph.build(state, entries);
        var metrics = metrics(entries, graph);
        JsonFiles.write(directory.resolve("graph.json"), graph);
        JsonFiles.write(directory.resolve("metrics.json"), metrics);
        Path path = directory.resolve("training.jsonl");
        try (var writer = Files.newBufferedWriter(path)) {
            for (var row : rows(entries, profile)) {
                writer.write(JSON.writeValueAsString(row));
                writer.newLine();
            }
        }
        JsonFiles.write(directory.resolve("dataset.json"), new Dataset(1, state.universe(), state.policy(), state.snapshot(),
            metrics.trainingExamples(), metrics.definitions() + metrics.theorems(), digest(path),
            digest(directory.resolve("experience.jsonl")), profile));
        validate(directory);
    }

    private static List<TrainingRow> rows(List<UniverseLedger.Entry> entries, SearchProfile profile) {
        var later = new HashMap<Long, Integer>();
        for (var entry : entries) {
            if (entry.decision() == null) continue;
            for (var dependency : entry.decision().outcomes().usedLemmas()) later.merge(dependency.discoveredAt(), 1, Integer::sum);
        }
        var rows = new ArrayList<TrainingRow>();
        for (var entry : entries) {
            var d = entry.decision();
            if (d == null) continue;
            var action = d.action();
            int reuse = later.getOrDefault(entry.sequence(), 0);
            Integer score = action.conjecture() == null ? null : action.conjecture().interestScore();
            Integer assessed = score == null ? null : score + profile.interest().downstream() * reuse
                - profile.interest().effort() * (int) Math.min(Integer.MAX_VALUE / 1000, d.costs().proofSteps());
            rows.add(new TrainingRow(1, entry.sequence(), entry.inputSnapshot(), entry.outputSnapshot(), action.round(), action.pass(),
                new Goal(d.candidateId(), action.definition(), action.conjecture(), action.concept()), d.optionCount(), d.alternatives(),
                d.retrieval(), action.status(), action.theorem(), action.finite(), action.verification(), d.outcomes(), d.costs(), reuse,
                score, assessed, d.generation()));
        }
        return rows;
    }

    static Dataset validate(Path directory) throws IOException {
        var dataset = JSON.readValue(directory.resolve("dataset.json").toFile(), Dataset.class);
        var manifest = JSON.readValue(directory.resolve("universe.json").toFile(), Universe.Manifest.class);
        var state = JSON.readValue(directory.resolve("checkpoint.json").toFile(), UniverseLedger.Checkpoint.class);
        require(dataset.version() == 1 && dataset.profile().equals(manifest.profile()) && dataset.universe().equals(manifest.id())
            && dataset.policy().equals(manifest.policy()) && dataset.snapshot().equals(state.snapshot()), "Dataset manifest changed");
        Path raw = directory.resolve("experience.jsonl");
        Path data = directory.resolve("training.jsonl");
        require(dataset.experienceSha256().equals(digest(raw)) && dataset.rowsSha256().equals(digest(data)),
            "Dataset file hash mismatch");
        var entries = new ArrayList<UniverseLedger.Entry>();
        String head = digest(directory.resolve("universe.json"));
        require(head.equals(state.manifest()), "Dataset universe file hash mismatch");
        String snapshot = Experiment.digest("foundation:" + manifest.setup().foundation());
        var artifacts = new HashSet<String>();
        try (var stream = Files.lines(raw)) {
            for (var iterator = stream.iterator(); iterator.hasNext();) {
                var entry = JSON.readValue(iterator.next(), UniverseLedger.Entry.class);
                Path ledger = directory.resolve("ledger").resolve(UniverseLedger.entryFileName(entry.sequence()));
                require(entry.schema() == Experience.SCHEMA && entry.sequence() == entries.size() + 1L
                    && entry.universe().equals(dataset.universe()) && entry.parent().equals(head)
                    && entry.inputSnapshot().equals(snapshot)
                    && entry.equals(JSON.readValue(ledger.toFile(), UniverseLedger.Entry.class)), "Invalid dataset lineage");
                head = digest(ledger);
                snapshot = entry.outputSnapshot();
                if (entry.decision() != null && entry.decision().artifacts() != null) {
                    var objects = entry.decision().artifacts();
                    for (String id : List.of(objects.declaration(), objects.input(), objects.diagnostics(), objects.stderr())) {
                        if (!artifacts.add(id)) continue;
                        require(id.matches("[a-f0-9]{64}") && id.equals(digest(directory.resolve("objects").resolve(id))),
                            "Dataset verification artifact hash mismatch");
                    }
                }
                entries.add(entry);
            }
        }
        require(entries.size() == state.lastEvent() && head.equals(state.journalHead()) && snapshot.equals(state.snapshot()),
            "Dataset checkpoint mismatch");
        var graph = KnowledgeGraph.build(state, entries);
        require(graph.equals(JSON.readValue(directory.resolve("graph.json").toFile(), KnowledgeGraph.Graph.class))
            && metrics(entries, graph).equals(JSON.readValue(directory.resolve("metrics.json").toFile(), Metrics.class)),
            "Dataset graph or metrics differ from the ledger");
        List<TrainingRow> expected = rows(entries, dataset.profile());
        require(expected.size() == dataset.rows()
            && expected.stream().filter(row -> row.observations().verified()).count() == dataset.verified(),
            "Invalid dataset cardinality");
        try (var stream = Files.lines(data)) {
            var iterator = stream.iterator();
            for (TrainingRow row : expected) {
                require(iterator.hasNext() && row.equals(JSON.readValue(iterator.next(), TrainingRow.class)),
                    "Dataset row differs from recorded experience");
            }
            require(!iterator.hasNext(), "Unexpected dataset rows");
        }
        return dataset;
    }

    static Comparison compare(Path first, Path second) throws IOException {
        var a = validate(first).profile();
        var b = validate(second).profile();
        var x = JSON.readValue(first.resolve("metrics.json").toFile(), Metrics.class);
        var y = JSON.readValue(second.resolve("metrics.json").toFile(), Metrics.class);
        var aBuild = JSON.readValue(first.resolve("universe.json").toFile(), Universe.Manifest.class).setup();
        var bBuild = JSON.readValue(second.resolve("universe.json").toFile(), Universe.Manifest.class).setup();
        var delta = new TreeMap<String, Number>();
        delta.put("theorems", y.theorems() - x.theorems());
        delta.put("proofSuccess", y.proofSuccess() - x.proofSuccess());
        delta.put("proofNanos", y.proofNanos() - x.proofNanos());
        delta.put("dependencyDepth", y.maxDependencyDepth() - x.maxDependencyDepth());
        delta.put("reusedProofs", y.reusedProofs() - x.reusedProofs());
        delta.put("conceptCombinations", y.conceptCombinations() - x.conceptCombinations());
        delta.put("theoremShapes", y.theoremShapes() - x.theoremShapes());
        delta.put("mixedConceptTheorems", y.mixedConceptTheorems() - x.mixedConceptTheorems());
        delta.put("downstreamLemmaEdges", y.downstreamLemmaEdges() - x.downstreamLemmaEdges());
        delta.put("meanExpressionNodes", y.meanVerifiedExpressionNodes() - x.meanVerifiedExpressionNodes());
        delta.put("redundant", y.statuses().getOrDefault("REDUNDANCY_FILTERED", 0) - x.statuses().getOrDefault("REDUNDANCY_FILTERED", 0));
        delta.put("canonicalDuplicatesSuppressed", y.canonicalDuplicatesSuppressed() - x.canonicalDuplicatesSuppressed());
        return new Comparison(1, aBuild.equals(bBuild) && a.proofWork() == b.proofWork() && a.baseSize() == b.baseSize()
            && a.stepSize() == b.stepSize() && a.initialExpressionSize() == b.initialExpressionSize()
            && a.growthEveryRounds() == b.growthEveryRounds() && a.definitionProposals() == b.definitionProposals()
            && x.decisions() == y.decisions(), a, b, x, y, delta);
    }

    private static String digest(Path path) throws IOException {
        // Stream large exports rather than loading their complete bytes into the JVM heap.
        try (var input = Files.newInputStream(path)) {
            var hash = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[32768];
            for (int count; (count = input.read(buffer)) != -1;) hash.update(buffer, 0, count);
            return java.util.HexFormat.of().formatHex(hash.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private ResearchData() {}
}
