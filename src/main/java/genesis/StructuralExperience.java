package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import static genesis.Syntax.*;

final class StructuralExperience {
    record Action(String kind, String encoding, DefinitionSearch.Proposal definition, ProofGuidance.Plan family) {}
    record Continuation(PolicyLab.Action action, PolicyLab.Trial trial) {}
    record Outcome(int index, String status, LeanVerifier.Decision audit, String checkedSource, String artifact,
                   long proofSteps, long finiteEvaluations, long elapsedNanos, String counterexample,
                   List<Continuation> continuations, boolean auditedReuse) {}
    record Record(int version, PolicyLab.Request state, List<Action> actions, List<Outcome> outcomes, long generationNanos,
                  String continuationPolicy) {}

    static void collect(PolicyLab.Request state, Corpus base, Universe.Manifest manifest, Path output,
                        List<UniverseLedger.Entry> prefix) throws IOException, InterruptedException {
        SearchProfile profile = manifest.profile();
        var originalSymbols = PolicyLab.symbols(prefix);
        IntFunction<String> encode = id -> originalSymbols.get("f" + id);
        long start = System.nanoTime();
        long deadline = deadline(state);
        var actions = new ArrayList<Action>();
        var candidates = DefinitionSearch.proposals(base.definitions(), profile.baseSize(), profile.stepSize(),
            profile.definitionProposals(), manifest.correction().familyPolicy(), state.seed(),
            manifest.family() == null ? -1 : manifest.family().structure().baseDepth(),
            manifest.family() != null && manifest.family().structure().variant() >= 48);
        var known = new HashSet<String>();
        for (var definition : base.definitions()) known.add(definitionKey(definition.base(), definition.step(), encode));
        for (var candidate : candidates) {
            String key = definitionKey(candidate.base(), candidate.step(), encode);
            if (known.add(key)) actions.add(new Action("DEFINITION", key, candidate, null));
            if (actions.size() == 4) break;
        }
        var evaluator = new BoundedEvaluation(profile.budget(), base.definitions());
        var queue = ConjectureSearch.generate(base.definitions(), base.theorems(), profile, Math.max(1, state.seed() & 0x7fffffff),
            evaluator, () -> System.nanoTime() >= deadline, Set.of()).ranked();
        var knowledge = new ProofSearch.Knowledge(base.definitions(), base.theorems());
        var families = ProofGuidance.plans(queue, base.theorems(), knowledge, profile, manifest.concepts().window(), false,
            () -> System.nanoTime() >= deadline);
        var existingFamilies = new HashSet<String>();
        for (var concept : base.concepts()) {
            if (concept.shape() instanceof Concept.ProvenFamily f) existingFamilies.add(f.statement().canonical(encode));
        }
        for (var family : families) {
            String key = family.statement().canonical(encode);
            if (existingFamilies.add(key)) actions.add(new Action("GENERALIZATION", key, null, family));
        }
        long generation = System.nanoTime() - start;
        var outcomes = new ArrayList<Outcome>();
        for (int i = 0; i < actions.size(); i++) {
            Path branch = Files.createDirectory(output.resolve("structural-" + i));
            outcomes.add(run(i, actions.get(i), state, base.forkVerifiedPrefix(), profile, originalSymbols,
                PolicyLab.levels(prefix), branch));
        }
        JsonFiles.write(output.resolve("structural-experience.json"),
            new Record(2, state, List.copyOf(actions), List.copyOf(outcomes), generation,
                "Two branch-local frontiers, up to three size-ranked equalities per frontier, advance after a verified proof"));
    }

    private static Outcome run(int index, Action action, PolicyLab.Request state, Corpus corpus,
                               SearchProfile profile, Map<String, String> symbols, Map<String, Integer> levels,
                               Path branch) throws IOException, InterruptedException {
        long start = System.nanoTime();
        long deadline = deadline(state);
        var evaluator = new BoundedEvaluation(profile.budget(), corpus.definitions());
        LeanVerifier.Outcome audit = null;
        String status;
        String name = null;
        String counterexample = null;
        long steps = 0;
        var updated = new HashMap<>(symbols);
        if (action.definition() != null) {
            try {
                var proposal = action.definition();
                var sample = DefinitionSearch.sample(proposal, evaluator);
                boolean duplicate = false;
                for (Definition known : corpus.definitions()) {
                    try {
                        var signature = DefinitionSearch.sample(new DefinitionSearch.Proposal(known.base(), known.step()), evaluator);
                        if (sample.signature().equals(signature.signature())) {
                            duplicate = true;
                            break;
                        }
                    } catch (BoundedEvaluation.Bound ignored) {
                        // An unfinished sample supplies no signature comparison.
                    }
                }
                if (System.nanoTime() >= deadline) status = "TIMEOUT";
                else if (!sample.varies() || duplicate) status = "EMPIRICALLY_FILTERED";
                else {
                    int id = corpus.definitions().stream().mapToInt(Definition::id).max().orElse(0) + 1;
                    audit = corpus.submit(new Definition(id, proposal.base(), proposal.step()), branch.resolve("primary"),
                        state.limits().verificationMillis());
                    name = "f" + id;
                    updated.put(name, Experiment.digest(action.encoding()));
                    status = PolicyLab.verificationStatus(audit);
                }
            } catch (BoundedEvaluation.Bound e) {
                status = "EVALUATION_BOUND";
            }
        } else {
            var family = action.family();
            var observed = ConjectureSearch.check(family.statement(), evaluator, () -> System.nanoTime() >= deadline);
            if (observed.counterexample() != null) {
                status = "COUNTEREXAMPLE";
                counterexample = JsonFiles.JSON.writeValueAsString(observed.counterexample());
            } else if (System.nanoTime() >= deadline) status = "TIMEOUT";
            else {
                var knowledge = new ProofSearch.Knowledge(corpus.definitions(), corpus.theorems());
                var proof = new ProofSearch(profile, knowledge, () -> System.nanoTime() >= deadline).prove(family.statement(), true);
                steps = proof.steps();
                if (System.nanoTime() >= deadline) status = "TIMEOUT";
                else if (proof.proof() == null) status = "UNPROVED";
                else {
                    int id = corpus.concepts().stream().mapToInt(Concept.Proposal::id).max().orElse(0) + 1;
                    var proposal = new Concept.Proposal(id, new Concept.ProvenFamily(family.statement(), proof.proof(),
                        family.instances(), null, proof.method()), family.instances().stream().map(Concept.Instance::source).toList());
                    audit = corpus.submit(proposal, branch.resolve("primary"), state.limits().verificationMillis());
                    name = proposal.name();
                    status = PolicyLab.verificationStatus(audit);
                }
            }
        }
        long elapsed = System.nanoTime() - start;
        if (status.equals("VERIFIED")) {
            int depth = audit.decision().dependencies().stream().mapToInt(d -> levels.getOrDefault(d, 0)).max().orElse(0) + 1;
            levels.put("Genesis." + name, depth);
        }
        var continuations = new ArrayList<Continuation>();
        var seen = new HashSet<String>();
        corpus.theorems().forEach(theorem -> seen.add(theorem.equation().canonical()));
        boolean reuse = false;
        long continuationEvaluations = 0;
        for (int step = 0; step < 2; step++) {
            long continuationDeadline = deadline(state);
            var successor = new BoundedEvaluation(profile.budget(), corpus.definitions());
            var frontier = ConjectureSearch.generate(corpus.definitions(), corpus.theorems(), profile,
                Math.max(1, state.seed() & 0x7fffffff), successor, () -> System.nanoTime() >= continuationDeadline, seen).ranked();
            continuationEvaluations += successor.evaluations();
            for (var candidate : frontier.stream().limit(3).toList()) {
                var next = PolicyLab.action(candidate, continuations.size(), id -> updated.get("f" + id));
                seen.add(next.equation().canonical());
                var trial = PolicyLab.trial(next, corpus, profile, state.limits(), branch,
                    "continuation-" + continuations.size(), levels);
                continuations.add(new Continuation(next, trial));
                if (trial.status().equals("VERIFIED")) {
                    reuse |= status.equals("VERIFIED") && trial.audit().dependencies().contains("Genesis." + name);
                    break;
                }
            }
        }
        return new Outcome(index, status, audit == null ? null : audit.decision(), audit == null ? null : audit.sourceSha256(),
            audit == null ? null : branch.getFileName() + "/primary", steps,
            evaluator.evaluations() + continuationEvaluations, elapsed, counterexample, continuations, reuse);
    }

    private static String definitionKey(Term base, Term step, IntFunction<String> encode) {
        var binders = new EnumMap<Variable, Integer>(Variable.class);
        binders.put(Variable.A, 0);
        binders.put(Variable.P, 1);
        binders.put(Variable.R, 2);
        return "definition:" + base.key(binders, encode) + "/" + step.key(binders, encode);
    }

    private static long deadline(PolicyLab.Request request) {
        return System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(request.limits().searchMillis());
    }
}
