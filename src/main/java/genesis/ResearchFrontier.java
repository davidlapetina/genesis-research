package genesis;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;

import static genesis.Typed.*;

/** Separate counterfactual controller research. This class never updates the collector's corpus. */
final class ResearchFrontier {
    record Plan(int exhaustive, int sample, long salt, int proofWork, int finiteMillis, int nativeMillis,
                int states, int work, int path, int strategyExhaustive, int strategySample) {
        static Plan read(JsonNode json) throws IOException {
            if (json.required("version").asInt() != 1 || !json.required("track").asText().equals("B-mathematical-transfer")) {
                throw new IOException("Wrong controller study protocol");
            }
            var observations = json.required("observations");
            var a = json.required("objectiveA");
            var b = json.required("objectiveB");
            var plan = new Plan(observations.required("exhaustiveThrough").asInt(), observations.required("sampleAbove").asInt(),
                observations.required("salt").asLong(), a.required("symbolicWork").asInt(), a.required("finiteMillis").asInt(),
                a.required("nativeMillis").asInt(), b.required("states").asInt(), b.required("work").asInt(), b.required("path").asInt(),
                b.required("exhaustiveThrough").asInt(), b.required("sampleAbove").asInt());
            if (plan.exhaustive() != 5 || plan.sample() != 4 || plan.proofWork() != 384 || plan.finiteMillis() != 50
                || plan.nativeMillis() != 8000 || a.required("maxInvestigationsPerDecision").asInt() != 1
                || plan.states() != 32 || plan.work() != 4096 || plan.path() != 64 || plan.strategyExhaustive() != 4
                || plan.strategySample() != 4) throw new IOException("Unregistered budgets");
            return plan;
        }
    }
    record Chance(int numerator, int denominator, boolean observed) {}
    record StrategyInput(int slot, String kind, int variable, int obligations, int nodes, Chance probability) {}
    record PublicStrategy(int slot, String kind, int variable, int obligations, int nodes) {}
    record Inputs(boolean eligible, int nodes, int variables, int premises, int operations, int interest,
                  int workBudget, int strategyWork, int strategyStates, InductionGraph.Graph mathematics,
                  List<PublicStrategy> strategies) {}
    record Offer(int slot, Statement statement, String target, String risk, boolean legal, String preStatus, String relationship,
                 Chance probability, String inputFile, String inputSha256) {}
    record Investigation(String outcome, String utility, String method, int proofWork, long preVerificationNanos,
                         long elapsedNanos, int finiteChecked, TypedProofSearch.Counterexample counterexample,
                         String root, LeanVerifier.Outcome nativeReceipt, List<String> retrieval) {}
    record StrategyResult(int slot, String kind, int variable, Chance probability, int work, int expansions,
                          long searchNanos, InductionStudy.Check check) {
        StrategyResult verify(Map<String,LeanVerifier.Decision> decisions) {
            return new StrategyResult(slot, kind, variable, probability, work, expansions, searchNanos, check.verified(decisions));
        }
    }
    record Row(Offer offer, Investigation conjecture, List<StrategyResult> strategies, long strategyPreparationNanos) {}
    record Frontier(int index, String phase, String snapshot, int totalOffers, String decisionKey, List<Row> rows,
                    long elapsedNanos, LeanVerifier.Batch recheck, InductionStudy.Batch strategyNative) {}
    private record Prepared(Offer offer, MultiGoalProof world, MultiGoalProof.State state, MultiGoalProof.Menu menu,
                            List<StrategyInput> strategies, int preparationWork, long preparationNanos) {}

    static int run(Path output, Path source, Path registration, Path collector) throws IOException, InterruptedException {
        var study = JsonFiles.JSON.readValue(source.toFile(), TypedStudy.Study.class);
        Path recipePath = registration.resolve("collector.json");
        var protocol = ReadinessPilot.read(recipePath);
        var frozen = JsonFiles.JSON.readTree(registration.resolve("registration.json").toFile());
        var profile = registration.resolve("research.json");
        var plan = Plan.read(JsonFiles.JSON.readTree(profile.toFile()));
        if (!protocol.unlockedPilot().contains(study.family()) || !study.engine().equals(Curriculum.sha(collector))
            || !frozen.required("collector").asText().equals(study.engine())
            || !frozen.required("profile").asText().equals(Curriculum.sha(profile))
            || !study.protocolSha256().equals(Curriculum.sha(recipePath))
            || study.seed() != protocol.base().seeds().get(study.family()) || !study.arm().equals("I")) {
            throw new IOException("Unregistered controller development input");
        }
        var verifier = InductionStudy.verifier(study);
        Files.createDirectory(output);
        JsonFiles.write(output.resolve("manifest.json"), Map.ofEntries(Map.entry("version", 1), Map.entry("family", study.family()),
            Map.entry("role", protocol.base().familyReservations().get(study.family())), Map.entry("recipe", protocol.recipes().get(study.family())),
            Map.entry("seed", study.seed()), Map.entry("source", Curriculum.sha(source)), Map.entry("collector", study.engine()),
            Map.entry("protocol", study.protocolSha256()), Map.entry("profile", Curriculum.sha(profile)),
            Map.entry("engine", Experiment.engineHash()), Map.entry("foundation", study.foundation()),
            Map.entry("auditor", study.auditor()), Map.entry("lean", study.lean()), Map.entry("plan", plan)));
        var results = new ArrayList<Frontier>();
        for (var state : study.states()) {
            int index = results.size();
            var frontier = inspect(output, state, index, study.seed(), plan, verifier);
            JsonFiles.write(output.resolve("frontier-%03d.json".formatted(index)), frontier);
            results.add(frontier);
        }
        JsonFiles.write(output.resolve("results.json"), Map.of("frontiers", results, "family", study.family(), "productionPromotion", false));
        return results.stream().mapToInt(frontier -> frontier.rows().size()).sum();
    }

    private static Frontier inspect(Path output, TypedStudy.State state, int index, long seed, Plan plan, LeanVerifier verifier)
            throws IOException, InterruptedException {
        long start = System.nanoTime();
        if (!List.of("property", "property-followup").contains(state.phase()) || state.offers().isEmpty()) {
            return new Frontier(index, state.phase(), state.snapshot(), state.offers().size(), null, List.of(),
                System.nanoTime() - start, null, null);
        }
        var dir = Files.createDirectory(output.resolve("frontier-%03d".formatted(index)));
        var prefix = InductionStudy.declarations(state);
        var recheck = verifier.recheck(dir.resolve("context"), prefix, plan.nativeMillis());
        var context = new Context(state.context().stream().map(TypedStudy.Admission::declaration).toList());
        var identity = new ResearchIdentity(context);
        var known = new TreeSet<String>();
        context.claims.values().stream().filter(c -> c.statement().relation() == 0)
            .forEach(c -> known.add(Typed.canonical(c, String::valueOf)));
        var legal = state.offers().stream().map(offer -> eligible(offer, known)).toList();
        var selected = sample(legal, plan.exhaustive(), plan.sample(), plan.salt(), seed ^ ((long) index << 32));
        var candidates = new ArrayList<Prepared>();
        for (int i = 0; i < state.offers().size(); i++) {
            var offer = state.offers().get(i);
            if (!(offer.proposal().shape() instanceof Claim claim) || claim.statement().relation() != 0) continue;
            candidates.add(prepare(dir, i, claim.statement(), context, identity, legal.get(i), offer.admissible(), selected.get(i),
                plan, seed ^ ((long) index << 32) ^ i));
        }
        String decision = Experiment.digest(candidates.stream().filter(p -> p.offer().legal()).map(p -> p.offer().target()).sorted().distinct().toList().toString());
        JsonFiles.write(dir.resolve("seal.json"), Map.of("snapshot", state.snapshot(), "decision", decision,
            "offers", candidates.stream().map(Prepared::offer).toList()));

        var rows = new ArrayList<Row>();
        var certificates = new ArrayList<LeanVerifier.Declaration>();
        for (var prepared : candidates) {
            var offer = prepared.offer();
            var path = "offer-%02d".formatted(offer.slot());
            var a = offer.probability().observed() ? investigate(dir.resolve(path), prepared, context, prefix, plan, verifier)
                : new Investigation(offer.legal() ? "UNEXECUTED" : offer.preStatus(), "UNSCORED", null, 0, 0, 0, 0,
                    null, null, null, List.of());
            var b = offer.probability().observed() ? strategies(prepared, plan, certificates) : List.<StrategyResult>of();
            rows.add(new Row(offer, a, b, prepared.preparationNanos()));
        }
        var checks = new InductionStudy.Batch(null, Map.of(), null);
        if (!certificates.isEmpty()) {
            try {
                var result = verifier.checkExercises(dir.resolve("strategies"), prefix, certificates, plan.nativeMillis());
                checks = new InductionStudy.Batch(result.batch(), result.roots(), null);
            } catch (IOException e) {
                checks = new InductionStudy.Batch(null, Map.of(), e.getMessage());
            }
        }
        var decisions = checks.decisions();
        return new Frontier(index, state.phase(), state.snapshot(), state.offers().size(), decision,
            rows.stream().map(r -> new Row(r.offer(), r.conjecture(),
                r.strategies().stream().map(s -> s.verify(decisions)).toList(), r.strategyPreparationNanos())).toList(),
            System.nanoTime() - start, recheck, checks);
    }

    private static Prepared prepare(Path dir, int i, Statement statement, Context context, ResearchIdentity identity,
                                    boolean legal, boolean offered, Chance chance, Plan plan, long nonce) throws IOException {
        long start = System.nanoTime();
        var world = new MultiGoalProof(context, statement, plan.path());
        var initial = world.initial();
        var work = new ProofEnvironment.Work(plan.work());
        var menu = world.offer(initial, work);
        var representatives = InductionSearch.representatives(initial, menu);
        var observation = sample(java.util.Collections.nCopies(representatives.size(), legal),
            plan.strategyExhaustive(), plan.strategySample(), plan.salt() ^ 0x614492L, nonce);
        var strategies = new ArrayList<StrategyInput>();
        for (int j = 0; j < representatives.size(); j++) {
            int slot = representatives.get(j);
            var action = menu.actions().get(slot);
            strategies.add(new StrategyInput(slot, action.kind().name(), action.variable(), action.obligations().size(),
                action.obligations().stream().mapToInt(Typed::nodes).sum(), observation.get(j)));
        }
        int size = nodes(new Claim(statement, null));
        var ops = symbols(statement.goal(), Apply.class, t -> ((Apply) t).function());
        var novelty = new TreeSet<String>();
        motifs(statement.goal().left(), novelty);
        motifs(statement.goal().right(), novelty);
        var previous = new TreeSet<String>();
        int reuse = 0;
        for (var prior : context.claims.values()) {
            motifs(prior.statement().goal().left(), previous);
            motifs(prior.statement().goal().right(), previous);
            reuse += (int) symbols(prior.statement().goal(), Apply.class, t -> ((Apply) t).function()).stream().filter(ops::contains).count();
        }
        novelty.removeAll(previous);
        var left = symbols(statement.goal().left(), Variable.class, t -> ((Variable) t).index());
        left.retainAll(symbols(statement.goal().right(), Variable.class, t -> ((Variable) t).index()));
        var signals = new Interest.Signals(novelty.size(), Math.max(0, ops.size() - 1), statement.premises().isEmpty() ? 1 : 0,
            left.size(), Math.min(reuse, 4 * ops.size()), Math.abs(nodes(statement.goal().left()) - nodes(statement.goal().right())),
            size, List.copyOf(ops));
        int score = Interest.score(signals, Interest.Weights.defaults());
        var graph = InductionGraph.make(world, initial, menu, plan.work());
        var publicStrategies = strategies.stream().map(s -> new PublicStrategy(s.slot(), s.kind(), s.variable(), s.obligations(),
            s.nodes())).toList();
        var input = new Inputs(legal, size, statement.sorts().size(), statement.premises().size(), ops.size(),
            score, plan.proofWork(), plan.work(), plan.states(), graph, publicStrategies);
        // The row position is reconstructed by the caller. The file contains no task, family, or outcome identifiers.
        var inputFile = dir.resolve("offer-%02d-input.json".formatted(i));
        JsonFiles.write(inputFile, input);
        var task = new CurriculumWorld.Task("", 0, statement.sorts(), statement.premises(), statement.goal(), plan.path());
        String relationship = ops.size() > 1 ? "MULTI_OPERATION" : statement.premises().isEmpty() ? "ORDINARY" : "CONDITIONAL";
        String status = legal ? "ELIGIBLE" : offered ? "CERTIFIED_REDUNDANT" : "GENERATOR_MASKED";
        var offer = new Offer(i, statement, identity.target(statement), CurriculumGraph.riskFingerprint(task, context), legal,
            status, relationship, chance, inputFile.getFileName().toString(), Curriculum.sha(inputFile));
        return new Prepared(offer, world, initial, menu, List.copyOf(strategies), work.used(), System.nanoTime() - start);
    }

    private static Investigation investigate(Path path, Prepared prepared, Context context, List<LeanVerifier.Declaration> prefix,
                                              Plan plan, LeanVerifier verifier) throws IOException, InterruptedException {
        long start = System.nanoTime();
        var statement = prepared.offer().statement();
        var finite = TypedProofSearch.finite(statement, context,
            () -> System.nanoTime() - start > plan.finiteMillis() * 1_000_000L);
        if (finite.counterexample() != null) {
            return new Investigation("CHECKED_COUNTEREXAMPLE", "NONE", "typed-finite-constructor-witness", 0, 0,
                System.nanoTime() - start, finite.checked(), finite.counterexample(), null, null, List.of());
        }
        var conversion = new TypedProofSearch(context, 64, () -> false, false);
        boolean trivial = conversion.convertible(statement);
        var search = trivial ? null : new TypedProofSearch(context, plan.proofWork() - conversion.consumedWork(),
            () -> false, true).prove(statement);
        Proof proof = trivial ? new Convert(statement.goal()) : search.proof();
        int work = conversion.consumedWork() + (search == null ? 0 : search.steps());
        String method = trivial ? "definitional-conversion" : search.method();
        var retrieval = search == null ? List.<String>of() : search.retrieval();
        if (proof == null) return new Investigation("UNRESOLVED", "NONE", method, work, 0, System.nanoTime() - start,
            finite.checked(), null, null, null, retrieval);
        long nativeStart = System.nanoTime();
        var proposal = new Concept.Proposal(9_200_000 + prepared.offer().slot(), new Claim(statement, proof), List.of());
        String root = "Genesis." + proposal.name();
        var checked = verifier.verify(path, prefix.stream().map(LeanVerifier.Declaration::source).toList(),
            prefix.stream().map(LeanVerifier.Declaration::name).toList(), root, "theorem", Concept.lean(proposal), plan.nativeMillis());
        boolean verified = checked.decision().status() == LeanVerifier.Status.VERIFIED;
        String utility = verified ? trivial ? "DEFINITIONAL" : "USEFUL_CANDIDATE" : "UNSCORED";
        return new Investigation(checked.decision().status().name(), utility, method, work, nativeStart - start,
            System.nanoTime() - start, finite.checked(), null, root, checked, retrieval);
    }

    private static List<StrategyResult> strategies(Prepared prepared, Plan plan, List<LeanVerifier.Declaration> certificates) {
        var out = new ArrayList<StrategyResult>();
        var statement = prepared.offer().statement();
        var world = prepared.world();
        var initial = prepared.state();
        var portfolio = InductionSearch.search(world, initial, plan.states(), plan.work(), 0);
        var seen = new LinkedHashMap<Proof,InductionStudy.Check>();
        out.add(strategy(-1, "PORTFOLIO", -1, new Chance(1,1,true), portfolio, statement, 0, 0, certificates, seen));
        for (var action : prepared.strategies()) {
            if (!action.probability().observed()) {
                out.add(new StrategyResult(action.slot(), action.kind(), action.variable(), action.probability(), 0, 0, 0,
                    new InductionStudy.Check(null, "UNEXECUTED", List.of())));
                continue;
            }
            int prepaid = prepared.preparationWork() + 2;
            if (prepaid >= plan.work()) {
                out.add(new StrategyResult(action.slot(), action.kind(), action.variable(), action.probability(), plan.work(),
                    0, 0, new InductionStudy.Check(null, "CENSORED", List.of())));
                continue;
            }
            long start = System.nanoTime();
            var next = world.advance(initial, prepared.menu(), action.slot());
            long transition = System.nanoTime() - start;
            var result = InductionSearch.search(world, next, plan.states() - 1, plan.work() - prepaid, 0);
            out.add(strategy(action.slot(), action.kind(), action.variable(), action.probability(), result, statement,
                prepaid, transition, certificates, seen));
        }
        return List.copyOf(out);
    }

    private static StrategyResult strategy(int slot, String kind, int variable, Chance chance, InductionSearch.Result search,
                                           Statement statement, int prepaid, long transition, List<LeanVerifier.Declaration> certificates,
                                           Map<Proof,InductionStudy.Check> seen) {
        var check = seen.computeIfAbsent(search.proof(), proof -> InductionStudy.candidate(statement, proof, certificates));
        return new StrategyResult(slot, kind, variable, chance, prepaid + search.work(),
            search.expanded() + (prepaid == 0 ? 0 : 1), transition + search.nanos(), check);
    }

    static int historicalKeys(Path output, List<Path> studies) throws IOException {
        var keys = new TreeSet<String>();
        var sources = new java.util.TreeMap<String,String>();
        for (var path : studies) {
            var study = JsonFiles.JSON.readValue(path.toFile(), TypedStudy.Study.class);
            sources.put(path.toString(), Curriculum.sha(path));
            for (var state : study.states()) {
                var identity = new ResearchIdentity(new Context(state.context().stream().map(TypedStudy.Admission::declaration).toList()));
                for (var offer : state.offers()) {
                    if (offer.proposal().shape() instanceof Claim claim && claim.statement().relation() == 0) keys.add(identity.target(claim.statement()));
                }
            }
        }
        JsonFiles.write(output, Map.of("version", 1, "sources", sources, "targets", keys));
        return keys.size();
    }

    private static boolean eligible(TypedStudy.Offer offer, Set<String> known) {
        return offer.admissible() && offer.proposal().shape() instanceof Claim claim && claim.statement().relation() == 0
            && !known.contains(Typed.canonical(claim, String::valueOf));
    }

    static List<Chance> sample(List<Boolean> legal, int exhaustive, int sample, long salt, long seed) {
        return ReadinessPilot.sample(legal, new ReadinessPilot.Coverage(exhaustive, sample, salt, 0), legal.size(), seed).stream()
            .map(p -> new Chance(p.numerator(), p.denominator(), p.sampled())).toList();
    }

    private static Set<Integer> symbols(Equality eq, Class<? extends Term> type, java.util.function.ToIntFunction<Term> id) {
        var ids = symbols(eq.left(), type, id);
        ids.addAll(symbols(eq.right(), type, id));
        return ids;
    }

    private static Set<Integer> symbols(Term t, Class<? extends Term> type, java.util.function.ToIntFunction<Term> id) {
        var ids = new TreeSet<Integer>();
        if (type.isInstance(t)) ids.add(id.applyAsInt(t));
        for (var child : children(t)) ids.addAll(symbols(child, type, id));
        return ids;
    }

    private static void motifs(Term t, Set<String> motifs) {
        var args = children(t);
        if (!args.isEmpty()) {
            IntFunction<String> names = id -> "s" + id;
            motifs.add(key(withChildren(t, args.stream().map(a -> (Term) new Variable(0)).toList()), names)
                + ":" + args.stream().map(a -> a.getClass().getSimpleName()).toList());
        }
        args.forEach(a -> motifs(a, motifs));
    }

    private ResearchFrontier() {}
}
