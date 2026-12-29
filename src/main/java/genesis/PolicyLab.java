package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import static genesis.Syntax.*;
import static genesis.UniverseLedger.require;

final class PolicyLab {
    static final int VERSION = 1;
    static final int MAX_WIDTH = 32;

    record Limits(int proofWork, int rewriteSteps, int rewriteSize, int finiteDomain,
                  int verificationMillis, int leanHeartbeats, int searchMillis) {}
    record Action(String id, boolean valid, Equation equation, String encoding, int nodes, int binders, int concepts,
                  int legacyRank, int heuristic) {}
    record Request(int version, String id, String universe, String snapshot, int event, int seed, int width,
                   String foundation, String auditor, String lean, String family, Limits limits,
                   List<String> context, List<String> dependencies, int dependencyDepth, List<Action> actions, Action followup) {}
    record Choice(int version, String request, String action) {}
    record Probe(int proofWork, SearchProfile.Strategy strategy) {}
    record Trial(String status, boolean proofConstructed, LeanVerifier.Decision audit, String checkedSource,
                 String artifactDirectory, String counterexample, int candidateTheorem, List<Integer> lemmaIds,
                 long steps, long evaluated, long millis, int expressionNodes, int auditDepth, String canonical,
                 long symbolicNanos, long proofNanos, long verificationMillis, long submissionOverheadNanos) {}
    record Outcome(String action, boolean explored, Trial primary, Trial downstream, int reused, Double utility) {}
    record Batch(Request request, List<Outcome> outcomes) {}

    static void recheck(Path historical, Path replayRoot, Path receipt) throws IOException {
        var stored = JsonFiles.JSON.readTree(historical.toFile());
        int event = stored.required("request").required("event").asInt();
        var replay = JsonFiles.JSON.readTree(replayRoot.resolve("state-" + event).resolve("counterfactual.json").toFile());
        String originalDigest = JsonFiles.sha256(Files.readAllBytes(historical));
        require(semantic(stored).equals(semantic(replay)), "Recorded action evidence differs from independent replay");
        JsonFiles.write(receipt, Map.of("version", 1, "batch", originalDigest,
            "request", stored.required("request").required("id").asText(),
            "replayed", true));
    }

    private static com.fasterxml.jackson.databind.JsonNode semantic(com.fasterxml.jackson.databind.JsonNode batch) {
        var copy = batch.deepCopy();
        for (var outcome : copy.required("outcomes")) {
            for (String phase : List.of("primary", "downstream")) {
                if (outcome.path(phase) instanceof com.fasterxml.jackson.databind.node.ObjectNode trial) {
                    trial.remove(List.of("millis", "symbolicNanos", "proofNanos", "verificationMillis", "submissionOverheadNanos"));
                }
            }
        }
        return copy;
    }

    static Request request(Universe.Manifest manifest, String snapshot, int event, int seed, int width,
                           Corpus corpus, List<UniverseLedger.Entry> prefix) throws IOException {
        require(width >= 4 && width <= MAX_WIDTH, "Action width outside [4,32]");
        var config = manifest.profile().budget();
        var profile = proposalProfile(manifest.profile(), seed, width);
        var known = new HashSet<String>();
        corpus.theorems().forEach(theorem -> known.add(theorem.equation().canonical()));
        var evaluator = new BoundedEvaluation(profile.budget(), corpus.definitions());
        var queue = ConjectureSearch.generate(corpus.definitions(), corpus.theorems(), profile,
            Math.max(1, seed & 0x7fffffff), evaluator, () -> false, known).ranked();
        require(!queue.isEmpty(), "This verified state has no eligible equality actions");
        var symbols = symbols(prefix);
        IntFunction<String> encode = id -> symbol(symbols, "f" + id);
        var options = new ArrayList<Action>();
        int available = Math.min(width, queue.size());
        for (int i = 0; i < available; i++) options.add(action(queue.get(i), i, encode));
        // A protocol padding slot is included in every request so masking is observable.
        options.add(new Action("padding", false, null, "", 0, 0, 0, Integer.MAX_VALUE, Integer.MIN_VALUE));
        Action followup = queue.size() > available ? action(queue.get(available), available, encode) : null;
        var context = new ArrayList<String>();
        corpus.definitions().stream().skip(Math.max(0, corpus.definitions().size() - 10L)).forEach(d -> {
            var binder = new java.util.EnumMap<Variable, Integer>(Variable.class);
            binder.put(Variable.A, 0); binder.put(Variable.P, 1); binder.put(Variable.R, 2);
            context.add("def:" + d.base().key(binder, encode) + "/" + d.step().key(binder, encode));
        });
        corpus.theorems().stream().skip(Math.max(0, corpus.theorems().size() - 12L))
            .forEach(t -> context.add("eq:" + t.equation().canonical(encode)));
        corpus.concepts().stream().skip(Math.max(0, corpus.concepts().size() - 6L))
            .forEach(c -> context.add(c.canonical(encode, id -> symbol(symbols, "c" + id))));
        var dependencies = new java.util.TreeSet<String>();
        var levels = levels(prefix);
        for (var entry : prefix) {
            if (entry.decision() == null || !entry.decision().outcomes().verified()) continue;
            for (var dep : entry.decision().outcomes().usedLemmas()) {
                dependencies.add(entry.decision().candidateId() + ">" + dep.canonicalId());
            }
        }
        var limits = new Limits(manifest.profile().proofWork(), config.rewriteSteps(), config.rewriteSize(), 8,
            config.verificationMillis(), config.leanHeartbeats(), Math.min(20_000, config.runMillis()));
        String id = JsonFiles.sha256(JsonFiles.JSON.writeValueAsBytes(List.of(VERSION, manifest.id(), snapshot, event,
            seed, width, manifest.setup().foundation(), manifest.setup().auditor(), manifest.setup().lean(), limits,
            options, followup == null ? "" : followup)));
        return new Request(VERSION, id, manifest.id(), snapshot, event, seed, width, manifest.setup().foundation(),
            manifest.setup().auditor(), manifest.setup().lean(), manifest.family() == null ? null : manifest.family().fingerprint(),
            limits, List.copyOf(context), List.copyOf(dependencies),
            levels.values().stream().mapToInt(Integer::intValue).max().orElse(0), List.copyOf(options), followup);
    }

    private static SearchProfile proposalProfile(SearchProfile p, int seed, int width) {
        var c = p.budget();
        var budget = new Config(seed, c.rounds(), c.definitionsPerRound(), c.termSize(), c.terms(),
            Math.max(width + 1, c.candidatesPerRound()), c.proofsPerRound(), c.rewriteSteps(), c.rewriteSize(),
            c.recursionLimit(), c.valueLimit(), c.verificationMillis(), c.runMillis(), c.leanHeartbeats());
        return new SearchProfile(p.version(), budget, p.baseSize(), p.stepSize(), p.definitionProposals(),
            p.initialExpressionSize(), p.growthEveryRounds(), p.proofWork(), p.strategy(), SearchProfile.Ranking.SIZE,
            p.restoration(), p.interest());
    }

    static Action action(ConjectureSearch.Ranked ranked, int index, IntFunction<String> encode) {
        var equation = ranked.equation();
        String key = equation.canonical(encode);
        return new Action(Experiment.digest(key), true, equation, key, ranked.total(), ranked.binders(),
            ranked.observations().concepts().size(), index, ranked.interestScore());
    }

    static Action selected(Request actual, Request supplied, Choice choice) throws IOException {
        require(actual.equals(supplied), "Policy request does not match the live frozen state");
        require(choice.version() == VERSION && actual.id().equals(choice.request()), "Policy response bound to another request");
        return actual.actions().stream().filter(a -> a.valid() && a.id().equals(choice.action())).findFirst()
            .orElseThrow(() -> new IOException("Action is masked or not in the live frontier"));
    }

    static Request probe(Request base, Probe probe) throws IOException {
        var old = base.limits();
        var limits = new Limits(probe.proofWork(), old.rewriteSteps(), old.rewriteSize(), old.finiteDomain(),
            old.verificationMillis(), old.leanHeartbeats(), old.searchMillis());
        String id = JsonFiles.sha256(JsonFiles.JSON.writeValueAsBytes(List.of(base.id(), probe)));
        return new Request(base.version(), id, base.universe(), base.snapshot(), base.event(), base.seed(), base.width(),
            base.foundation(), base.auditor(), base.lean(), base.family(), limits, base.context(), base.dependencies(),
            base.dependencyDepth(), base.actions(), base.followup());
    }

    static Batch collect(Request request, List<Action> actions, Corpus base, SearchProfile profile,
                         Path output, List<UniverseLedger.Entry> prefix) throws IOException, InterruptedException {
        var run = new ArrayList<Outcome>();
        var levels = levels(prefix);
        for (Action option : request.actions()) {
            if (!option.valid() || !actions.contains(option)) {
                run.add(new Outcome(option.id(), false, null, null, 0, null));
                continue;
            }
            Path branchDir = Files.createDirectory(output.resolve("branch-" + option.legacyRank()));
            var branch = base.forkVerifiedPrefix();
            var primaryLevels = new HashMap<>(levels);
            var first = trial(option, branch, profile, request.limits(), branchDir, "primary", primaryLevels);
            var second = request.followup() == null ? null
                : trial(request.followup(), branch, profile, request.limits(), branchDir, "followup", primaryLevels);
            int reuse = first.status().equals("VERIFIED") && second != null && second.status().equals("VERIFIED")
                && second.audit().dependencies().contains("Genesis.t" + first.candidateTheorem()) ? 1 : 0;
            Double score = unresolved(first) || (second != null && unresolved(second))
                ? null : utility(option, first, second, reuse, request.limits().proofWork());
            run.add(new Outcome(option.id(), true, first, second, reuse, score));
        }
        var batch = new Batch(request, List.copyOf(run));
        long recordStart = System.nanoTime();
        JsonFiles.write(output.resolve("counterfactual.json"), batch);
        JsonFiles.write(output.resolve("profiling.json"), Map.of("branchRecordPersistenceNanos", System.nanoTime() - recordStart));
        return batch;
    }

    static Trial trial(Action action, Corpus corpus, SearchProfile profile, Limits limits,
                               Path dir, String phase, Map<String, Integer> depth) throws IOException, InterruptedException {
        long start = System.nanoTime();
        long stop = start + TimeUnit.MILLISECONDS.toNanos(limits.searchMillis());
        var evaluator = new BoundedEvaluation(profile.budget(), corpus.definitions());
        var finite = ConjectureSearch.check(action.equation(), evaluator, () -> System.nanoTime() >= stop);
        long symbolicNanos = System.nanoTime() - start;
        long proofNanos = 0;
        long submissionNanos = 0;
        var next = corpus.theorems().stream().mapToInt(Theorem::id).max().orElse(0) + 1;
        ProofSearch.Result result = null;
        LeanVerifier.Outcome verified = null;
        String status;
        if (finite.counterexample() != null) status = "COUNTEREXAMPLE";
        else if (System.nanoTime() >= stop) status = "TIMEOUT";
        else {
            long proofStart = System.nanoTime();
            result = new ProofSearch(profile, new ProofSearch.Knowledge(corpus.definitions(), corpus.theorems()),
                () -> System.nanoTime() >= stop).prove(action.equation());
            proofNanos = System.nanoTime() - proofStart;
            if (System.nanoTime() >= stop) status = "TIMEOUT";
            else if (result.proof() == null) status = result.method().equals("unproved") ? "UNPROVED" : "REDUNDANT";
            else {
                long submitted = System.nanoTime();
                verified = corpus.submit(new Theorem(next, action.equation(), result.proof()), dir.resolve(phase),
                    limits.verificationMillis());
                submissionNanos = System.nanoTime() - submitted;
                status = verificationStatus(verified);
            }
        }
        int proofDepth = 0;
        if (status.equals("VERIFIED")) {
            proofDepth = verified.decision().dependencies().stream().mapToInt(d -> depth.getOrDefault(d, 0)).max().orElse(0) + 1;
            depth.put("Genesis.t" + next, proofDepth);
        }
        String artifact = verified == null ? null : dir.getFileName() + "/" + phase;
        long verificationMillis = verified == null ? 0 : verified.elapsedMillis();
        return new Trial(status, result != null && result.proof() != null,
            verified == null ? null : verified.decision(), verified == null ? null : verified.sourceSha256(), artifact,
            finite.counterexample() == null ? null : JsonFiles.JSON.writeValueAsString(finite.counterexample()), next,
            result == null || result.proof() == null ? List.of() : Experience.lemmaReferences(result.proof()),
            result == null ? 0 : result.steps(), evaluator.evaluations(),
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), action.nodes(), proofDepth, action.encoding(),
            symbolicNanos, proofNanos, verificationMillis, Math.max(0, submissionNanos - verificationMillis * 1_000_000));
    }

    static String verificationStatus(LeanVerifier.Outcome outcome) {
        return outcome.decision().status() == LeanVerifier.Status.UNKNOWN
                && outcome.decision().reason().equals("verifier wall-clock timeout")
            ? "TIMEOUT" : outcome.decision().status().name();
    }

    private static boolean unresolved(Trial trial) {
        return trial.status().equals("UNKNOWN") || trial.status().equals("TIMEOUT");
    }

    private static double utility(Action action, Trial first, Trial second, int reuse, int cap) {
        double admission = first.status().equals("VERIFIED") ? 1.0 + 0.12 * Math.min(action.concepts(), 3) : 0;
        double continuation = second != null && second.status().equals("VERIFIED") ? 0.30 : 0;
        return admission + continuation + 0.65 * reuse
            - 0.10 * (first.steps() + (second == null ? 0 : second.steps())) / (double) cap;
    }

    private static String symbol(Map<String, String> symbols, String local) {
        String found = symbols.get(local);
        if (found == null) throw new IllegalStateException("Absent verified symbol " + local);
        return found;
    }

    static Map<String, String> symbols(List<UniverseLedger.Entry> prefix) {
        var symbols = new HashMap<String, String>();
        for (var entry : prefix) {
            var decision = entry.decision();
            if (decision != null && decision.outcomes().verified()) symbols.put(decision.action().id(), decision.candidateId());
        }
        return symbols;
    }

    static Map<String, Integer> levels(List<UniverseLedger.Entry> prefix) {
        var levels = new HashMap<String, Integer>();
        for (var entry : prefix) {
            var decision = entry.decision();
            if (decision == null || !decision.outcomes().verified()) continue;
            levels.put("Genesis." + decision.action().id(), decision.outcomes().auditedGeneratedDependencies().stream()
                .mapToInt(d -> levels.getOrDefault(d.leanName(), 0)).max().orElse(0) + 1);
        }
        return levels;
    }

    private PolicyLab() {}
}
