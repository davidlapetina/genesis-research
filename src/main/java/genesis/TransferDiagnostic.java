package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

/** Replays fresh symbolic frontiers without changing their knowledge or using their recorded answers. */
final class TransferDiagnostic {
    private static final int SYMBOLIC_WORK = 192;
    private static final int ORACLE_WORK = 1536;
    private static final int ACTION_WORK = 1536;
    private static final int DEPTH = 5;
    private static final int BRANCH_LIMIT = 8;
    private static final int NATIVE_MILLIS = 8000;

    record Trial(String condition, String method, int work, Integer expansions, long elapsedNanos,
                 List<String> retrieval, long retrievalNanos, String root, String outcome, List<String> dependencies) {
        Trial checked(Map<String, LeanVerifier.Decision> decisions) {
            if (root == null) return this;
            var decision = decisions.get(root);
            return new Trial(condition, method, work, expansions, elapsedNanos, retrieval, retrievalNanos, root,
                decision == null ? "UNKNOWN" : decision.status().name(),
                decision == null ? List.of() : decision.dependencies());
        }
    }

    record Branch(String interfaceName, int index, String kind, String side, int rule, List<Integer> path,
                  boolean reverse, List<Term> substitution, Equality residual, String residualFingerprint, Trial trial) {
        Branch checked(Map<String, LeanVerifier.Decision> decisions) {
            return new Branch(interfaceName, index, kind, side, rule, path, reverse, substitution, residual,
                residualFingerprint, trial.checked(decisions));
        }
    }

    record Goal(int offer, Statement statement, String fingerprint, int legacyActions, int expandedActions,
                boolean expandedOfferCutoff, int expandedOfferWork, long legacyOfferNanos, long expandedOfferNanos,
                List<Trial> trials, List<Branch> branches) {
        Goal checked(Map<String, LeanVerifier.Decision> decisions) {
            return new Goal(offer, statement, fingerprint, legacyActions, expandedActions, expandedOfferCutoff,
                expandedOfferWork, legacyOfferNanos, expandedOfferNanos, trials.stream().map(t -> t.checked(decisions)).toList(),
                branches.stream().map(b -> b.checked(decisions)).toList());
        }
    }

    record Frontier(int index, int stage, String phase, String snapshot, int offers, int admissible,
                    LeanVerifier.Batch recheck, LeanVerifier.Batch certificateBatch, String verificationError, List<Goal> goals) {}

    static Map<String,?> run(Path output, Path source, Path protocol, Path collector) throws IOException, InterruptedException {
        byte[] sourceBytes = Files.readAllBytes(source);
        var study = JsonFiles.JSON.readValue(sourceBytes, TypedStudy.Study.class);
        var plan = JsonFiles.JSON.readValue(protocol.toFile(), TypedStudy.Protocol.class);
        var foundation = Files.readString(Path.of("lean/Foundation.lean"));
        var auditor = Files.readString(Path.of("lean/StructuralAuditV2.lean"));
        var verifier = new LeanVerifier(LeanVerifier.executable(), auditor, foundation, Config.defaults(study.seed()));
        if (study.schema() != 1 || !plan.activeFamilies().contains(study.family()) || plan.seeds().get(study.family()) != study.seed()
            || !study.protocolSha256().equals(Curriculum.sha(protocol)) || !study.engine().equals(Curriculum.sha(collector))
            || !study.foundation().equals(Experiment.digest(foundation)) || !study.auditor().equals(Experiment.digest(auditor))
            || !study.lean().equals(verifier.binaryHash())) {
            throw new IOException("Discovery input or toolchain differs from the registered collection");
        }
        Files.createDirectory(output);
        JsonFiles.write(output.resolve("manifest.json"), Map.ofEntries(
            Map.entry("version", 1), Map.entry("role", "development-diagnostic"), Map.entry("family", study.family()),
            Map.entry("seed", study.seed()), Map.entry("arm", study.arm()), Map.entry("source", JsonFiles.sha256(sourceBytes)),
            Map.entry("protocol", study.protocolSha256()), Map.entry("collector", study.engine()),
            Map.entry("engine", Experiment.engineHash()), Map.entry("foundation", study.foundation()),
            Map.entry("auditor", study.auditor()), Map.entry("lean", study.lean()), Map.entry("java", System.getProperty("java.runtime.version")),
            Map.entry("symbolicWork", SYMBOLIC_WORK), Map.entry("oracleWork", ORACLE_WORK), Map.entry("actionWork", ACTION_WORK),
            Map.entry("depth", DEPTH), Map.entry("branchLimitPerInterface", BRANCH_LIMIT), Map.entry("nativeMillisPerBatch", NATIVE_MILLIS)));

        var completed = new ArrayList<Frontier>();
        for (var state : study.states()) {
            int index = completed.size();
            var frontier = inspect(output.resolve("frontier-%03d".formatted(index)), study.family(), index, state, verifier);
            JsonFiles.write(output.resolve("frontier-%03d.json".formatted(index)), frontier);
            completed.add(frontier);
        }
        var result = Map.of("family", study.family(), "frontiers", List.copyOf(completed), "productionPromotion", false);
        JsonFiles.write(output.resolve("results.json"), result);
        return result;
    }

    private static Frontier inspect(Path directory, int family, int index, TypedStudy.State state, LeanVerifier verifier)
            throws IOException, InterruptedException {
        int admissible = (int) state.offers().stream().filter(TypedStudy.Offer::admissible).count();
        var goals = new ArrayList<Goal>();
        LeanVerifier.Batch recheck = null;
        LeanVerifier.Checked checked = null;
        String error = null;
        if (admissible > 0 && List.of("property", "property-followup").contains(state.phase())) {
            if (!state.snapshot().equals(JsonFiles.sha256(JsonFiles.JSON.writeValueAsBytes(state.context())))) {
                throw new IOException("Frontier context digest mismatch at " + index);
            }
            Files.createDirectory(directory);
            var declarations = state.context().stream().map(a -> {
                var p = a.declaration();
                return new LeanVerifier.Declaration("Genesis." + p.name(), p.kind(), Concept.lean(p), a.audit());
            }).toList();
            recheck = verifier.recheck(directory.resolve("context"), declarations, NATIVE_MILLIS);
            var context = new Context(state.context().stream().map(TypedStudy.Admission::declaration).toList());
            var certificates = new ArrayList<LeanVerifier.Declaration>();
            for (int i = 0; i < state.offers().size(); i++) {
                var offer = state.offers().get(i);
                if (offer.admissible() && offer.proposal().shape() instanceof Claim claim && claim.statement().relation() == 0) {
                    goals.add(goal(family, i, claim.statement(), context, certificates));
                }
            }
            if (!certificates.isEmpty()) {
                try {
                    checked = verifier.checkExercises(directory.resolve("certificates"), declarations, certificates, NATIVE_MILLIS);
                } catch (IOException e) {
                    error = e.getMessage();
                }
            }
        }
        var decisions = checked == null ? Map.<String, LeanVerifier.Decision>of() : checked.roots();
        return new Frontier(index, state.stage(), state.phase(), state.snapshot(), state.offers().size(), admissible,
            recheck, checked == null ? null : checked.batch(), error, goals.stream().map(g -> g.checked(decisions)).toList());
    }

    private static Goal goal(int family, int index, Statement statement, Context context, List<LeanVerifier.Declaration> certificates) {
        var environment = new ProofEnvironment(context, statement, DEPTH);
        var world = new CurriculumWorld(context);
        var task = new CurriculumWorld.Task("", family, statement.sorts(), statement.premises(), statement.goal(), DEPTH);
        long start = System.nanoTime();
        var legacy = world.offer(task, world.initial(task));
        long legacyNanos = System.nanoTime() - start;
        start = System.nanoTime();
        var work = new ProofEnvironment.Work(ACTION_WORK);
        var expanded = environment.offer(environment.initial(), work);
        long expandedNanos = System.nanoTime() - start;
        var trials = new ArrayList<Trial>();
        trials.add(symbolic("symbolic", statement, context, SYMBOLIC_WORK, true, null, statement, certificates));
        trials.add(symbolic("oracle", statement, context, ORACLE_WORK, true, null, statement, certificates));
        trials.add(symbolic("oracle-without-corpus", statement, context, ORACLE_WORK, false, null, statement, certificates));
        start = System.nanoTime();
        var conversion = new TypedProofSearch(context, ORACLE_WORK, () -> false, false);
        boolean convertible = conversion.convertible(statement);
        trials.add(trial("conversion-only", "definitional-conversion", conversion.consumedWork(), null,
            System.nanoTime() - start, List.of(), 0, statement, convertible ? new Convert(statement.goal()) : null, certificates));
        start = System.nanoTime();
        var bfs = environment.breadthFirst(ACTION_WORK);
        trials.add(trial("primitive-breadth-first", bfs.cutoff() ? "work-bound" : "bounded-breadth-first", bfs.work(),
            bfs.expansions(), System.nanoTime() - start, List.of(), 0, statement, bfs.proof(), certificates));
        var branches = new ArrayList<Branch>();
        for (int i = 0; i < Math.min(legacy.size(), BRANCH_LIMIT); i++) {
            var action = legacy.get(i);
            var residual = new Equality(action.next(), statement.goal().right());
            branches.add(branch("legacy", i, action.theorem() ? "LEMMA" : "ASSUMPTION", "LEFT", action, residual,
                environment, statement, context, certificates));
        }
        for (int i = 0; i < Math.min(expanded.size(), BRANCH_LIMIT); i++) {
            var move = expanded.get(i);
            branches.add(branch("expanded", i, move.kind().name(), move.side().name(), move.step(), move.residual(),
                environment, statement, context, certificates));
        }
        return new Goal(index, statement, CurriculumGraph.riskFingerprint(task, context), legacy.size(), expanded.size(),
            work.cutoff(), work.used(), legacyNanos, expandedNanos, List.copyOf(trials), List.copyOf(branches));
    }

    private static Branch branch(String interfaceName, int index, String kind, String side, CurriculumWorld.Action step,
                                 Equality residual, ProofEnvironment environment, Statement original, Context context,
                                 List<LeanVerifier.Declaration> certificates) {
        var move = new ProofEnvironment.Move(ProofEnvironment.Side.valueOf(side), ProofEnvironment.Kind.valueOf(kind), step, residual);
        var trial = symbolic("forced-first-action", environment.residual(residual), context, ORACLE_WORK, true, move, original, certificates);
        var task = new CurriculumWorld.Task("", 0, original.sorts(), original.premises(), residual, DEPTH);
        return new Branch(interfaceName, index, kind, side, step.rule(), step.path(), step.reverse(), step.substitution(), residual,
            CurriculumGraph.riskFingerprint(task, context), trial);
    }

    private static Trial symbolic(String condition, Statement residual, Context context, int budget, boolean corpus,
                                  ProofEnvironment.Move prefix, Statement original, List<LeanVerifier.Declaration> certificates) {
        long start = System.nanoTime();
        var result = new TypedProofSearch(context, budget, () -> false, corpus).prove(residual);
        var proof = result.proof();
        if (proof != null && prefix != null) proof = prefix.complete(proof);
        return trial(condition, result.method(), result.steps(), null, System.nanoTime() - start, result.retrieval(),
            result.retrievalNanos(), original, proof, certificates);
    }

    private static Trial trial(String condition, String method, int work, Integer expansions, long elapsed, List<String> retrieval,
                               long retrievalNanos, Statement statement, Proof proof, List<LeanVerifier.Declaration> certificates) {
        String root = null;
        if (proof != null) {
            var candidate = new Concept.Proposal(9_000_000 + certificates.size(), new Claim(statement, proof), List.of());
            root = "Genesis." + candidate.name();
            certificates.add(new LeanVerifier.Declaration(root, "theorem", Concept.lean(candidate), null));
        }
        return new Trial(condition, method, work, expansions, elapsed, retrieval, retrievalNanos, root,
            root == null ? "UNRESOLVED" : "PENDING", List.of());
    }

    private TransferDiagnostic() {}
}
