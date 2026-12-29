package genesis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static genesis.Typed.*;

/** Generation and two empirical panels, isolated from every formal investigation outcome. */
final class ObservationFrontier {
    record Panel(List<List<Term>> discovery, List<List<Term>> challenge) {}
    record Comparison(String panel, int index, Term left, Term right) {}
    record Candidate(Statement statement, String key, String risk, List<String> operations, String status, int nodes, int diversity,
                     List<Comparison> observations) {
        Candidate status(String newStatus) {
            return new Candidate(statement, key, risk, operations, newStatus, nodes, diversity, observations);
        }
        int band() { return Math.min(3, (nodes - 2) / 4); }
    }

    record Evidence(String arm, List<Integer> scope, Panel inputs, int terms, int classes, int representatives,
                    int generationWork, int evaluationWork, int conversionWork, int incompleteEvaluations,
                    boolean generationBound, boolean evaluationBound, long generationNanos, long evaluationNanos,
                    List<Candidate> candidates) {}
    private record Behavior(int sort, List<ObservationalEvaluator.Value> values) {}
    private record Draft(List<Statement> statements, int terms, int classes, int retained, boolean truncated) {}

    static Evidence generate(String arm, Context context, List<Integer> scope, long seed, ObservationPlan.Generation plan) {
        return generate(arm, context, scope, seed, plan, false);
    }

    static Evidence generate(String arm, Context context, List<Integer> scope, long seed, ObservationPlan.Generation plan,
                             boolean stratified) {
        long start = System.nanoTime();
        long deadline = start + plan.frontierMillis() * 1_000_000L;
        int panelAllowance = plan.generationWork() / 3;
        var panelWork = new ObservationalTerms.Budget(panelAllowance, () -> System.nanoTime() >= deadline);
        var generation = new ObservationalTerms.Budget(plan.generationWork() - panelAllowance, () -> System.nanoTime() >= deadline);
        int comparisonAllowance = plan.evaluationWork() / 3;
        var groupingWork = new ObservationalTerms.Budget(plan.evaluationWork() - comparisonAllowance, () -> System.nanoTime() >= deadline);
        var values = new ObservationalTerms.Budget(comparisonAllowance, () -> System.nanoTime() >= deadline);
        var grouping = new ObservationalEvaluator(context, plan.recursionDepth(), plan.valueNodes(), plan.cacheEntries(), groupingWork);
        var evaluator = new ObservationalEvaluator(context, plan.recursionDepth(), plan.valueNodes(), plan.cacheEntries(), values);
        var inputs = inputs(context, scope, seed, plan, panelWork, stratified);
        long panelNanos = System.nanoTime() - start;
        long expressionStart = System.nanoTime();
        ObservationalTerms.Result expressions = arm.equals("A") ? null : ObservationalTerms.enumerate(context, scope,
            new ObservationalTerms.Limits(plan.nodes(), plan.depth(), plan.calls(), plan.terms(), plan.perRootPerSize()), generation, true);
        long generationNanos = panelNanos + System.nanoTime() - expressionStart;
        long evaluationStart = System.nanoTime();
        Draft draft = expressions == null ? templates(context, scope, plan.pairs())
            : group(expressions, grouping, scope, inputs.discovery(), plan);
        var candidates = new ArrayList<Candidate>();
        var identity = new ResearchIdentity(context);
        var fingerprints = new HashSet<String>();
        var known = new HashSet<String>();
        context.claims.values().stream().filter(c -> c.statement().relation() == 0)
            .forEach(c -> known.add(Typed.canonical(c, String::valueOf)));
        int conversionWork = 0;
        for (var statement : draft.statements()) {
            context.validate(new Claim(statement, null));
            String key = identity.target(statement);
            String status = inputs.discovery().size() < plan.discoveryInputs() || inputs.challenge().size() < 4
                ? "INSUFFICIENT_INPUTS" : "PLAUSIBLE";
            var observations = new ArrayList<Comparison>();
            var distinctValues = new HashSet<Term>();
            if (status.equals("PLAUSIBLE")) {
                status = compare(statement, "discovery", inputs.discovery(), evaluator, observations, distinctValues);
                if (status.equals("PLAUSIBLE")) {
                    status = compare(statement, "challenge", inputs.challenge(), evaluator, observations, distinctValues);
                }
            }
            if (status.equals("PLAUSIBLE")) {
                if (known.contains(Typed.canonical(new Claim(statement, null), String::valueOf))) status = "CORPUS_REDUNDANT";
                else if (!fingerprints.add(key)) status = "STRUCTURAL_DUPLICATE";
                else {
                    var conversion = new TypedProofSearch(context, 96, () -> System.nanoTime() >= deadline, false);
                    if (conversion.convertible(statement)) status = "DEFINITIONAL";
                    conversionWork += conversion.consumedWork();
                }
            }
            var task = new CurriculumWorld.Task("", 0, statement.sorts(), statement.premises(), statement.goal(), 1);
            String risk = CurriculumGraph.riskFingerprint(task, context);
            candidates.add(new Candidate(statement, key, risk, ObservationLineage.operationAncestors(context, statement, identity),
                status, nodes(new Claim(statement, null)), distinctValues.size(), List.copyOf(observations)));
        }
        var bands = new TreeMap<Integer,List<Candidate>>();
        for (var item : candidates) {
            if (item.status().equals("PLAUSIBLE")) bands.computeIfAbsent(item.band(), unused -> new ArrayList<>()).add(item);
        }
        var approved = new HashSet<Candidate>();
        bands.values().forEach(band -> approved.addAll(band.subList(0, Math.min(plan.offers(), band.size()))));
        var finalCandidates = candidates.stream().map(c -> c.status().equals("PLAUSIBLE") && !approved.contains(c)
            ? c.status("PLAUSIBLE_OUTSIDE_MENU") : c).toList();
        return new Evidence(arm, scope, inputs, draft.terms(), draft.classes(), draft.retained(),
            panelWork.work() + generation.work(), groupingWork.work() + values.work(),
            conversionWork, grouping.incomplete() + evaluator.incomplete(),
            panelWork.stopped() || generation.stopped() || draft.truncated(), groupingWork.stopped() || values.stopped(), generationNanos,
            System.nanoTime() - evaluationStart, finalCandidates);
    }

    private static String compare(Statement statement, String panel, List<List<Term>> tuples, ObservationalEvaluator evaluator,
                                  List<Comparison> log, HashSet<Term> diversity) {
        for (int i = 0; i < tuples.size(); i++) {
            var input = tuples.get(i);
            var left = evaluator.evaluate(statement.goal().left(), input);
            var right = evaluator.evaluate(statement.goal().right(), input);
            log.add(new Comparison(panel, i, left == null ? null : left.term(), right == null ? null : right.term()));
            if (left == null || right == null) return "BOUNDED_EVALUATION";
            if (!left.equals(right)) return panel.equals("challenge") ? "CHALLENGE_COUNTEREXAMPLE" : "DISCOVERY_COUNTEREXAMPLE";
            diversity.add(left.term());
        }
        return "PLAUSIBLE";
    }

    private static Draft group(ObservationalTerms.Result expressions, ObservationalEvaluator evaluator,
                               List<Integer> scope, List<List<Term>> inputs, ObservationPlan.Generation plan) {
        if (inputs.size() < plan.discoveryInputs()) return new Draft(List.of(), expressions.terms().size(), 0, 0, expressions.truncated());
        var classes = new LinkedHashMap<Behavior,List<Term>>();
        int mask = (1 << scope.size()) - 1;
        for (var expression : expressions.terms()) {
            if (expression.variables() != mask) continue;
            var signature = new ArrayList<ObservationalEvaluator.Value>();
            for (var input : inputs) {
                var result = evaluator.evaluate(expression.term(), input);
                if (result == null) break;
                signature.add(result);
            }
            if (signature.size() != inputs.size()) continue;
            var reps = classes.computeIfAbsent(new Behavior(expression.sort(), List.copyOf(signature)), unused -> new ArrayList<>());
            if (reps.size() < plan.representatives()) reps.add(expression.term());
        }
        var candidates = new ArrayList<Statement>();
        // Walk equivalence classes in rounds to keep early large classes from monopolizing offers.
        for (int i = 1; i < plan.representatives() && candidates.size() < plan.pairs(); i++) {
            for (var members : classes.values()) {
                if (members.size() <= i) continue;
                var left = members.getFirst();
                var right = members.get(i);
                if (ObservationalTerms.references(left).isEmpty() && ObservationalTerms.references(right).isEmpty()) continue;
                candidates.add(new Statement(scope, new Equality(left, right), List.of(), 0));
                if (candidates.size() == plan.pairs()) break;
            }
        }
        return new Draft(List.copyOf(candidates), expressions.terms().size(), classes.size(),
            classes.values().stream().mapToInt(List::size).sum(), expressions.truncated());
    }

    private static Draft templates(Context context, List<Integer> scope, int cap) {
        var candidates = java.util.stream.Stream.concat(
            StructuralGrammar.goals(context, ObservationLineage.UPPER, ObservationLineage.LOWER).stream(),
            StructuralGrammar.goals(context, ObservationLineage.LOWER, ObservationLineage.UPPER).stream())
            .filter(st -> st.sorts().equals(scope)).distinct().limit(cap).toList();
        return new Draft(candidates, 0, 0, 0, false);
    }

    static Panel inputs(Context context, List<Integer> scope, long seed, ObservationPlan.Generation plan,
                        ObservationalTerms.Budget budget, boolean stratified) {
        var closed = ObservationalTerms.enumerate(context, List.of(),
            new ObservationalTerms.Limits(18, plan.valueDepth() + 1, 0, 1600, 24), budget, false);
        var pools = new HashMap<Integer,List<Term>>();
        for (int sort : scope) {
            if (pools.containsKey(sort)) continue;
            var strata = new TreeMap<Integer,List<Term>>();
            for (var entry : closed.terms()) {
                if (entry.sort() == sort) strata.computeIfAbsent(((Constructor) entry.term()).ordinal(),
                    unused -> new ArrayList<>()).add(entry.term());
            }
            var pool = new ArrayList<Term>();
            for (int i = 0; i < plan.valuesPerSort() && pool.size() < plan.valuesPerSort(); i++) {
                for (var values : strata.values()) {
                    if (i < values.size()) pool.add(values.get(i));
                    if (pool.size() == plan.valuesPerSort()) break;
                }
            }
            pools.put(sort, List.copyOf(pool));
        }
        var tuples = new ArrayList<List<Term>>();
        tuples.add(List.of());
        for (int sort : scope) {
            var extended = new ArrayList<List<Term>>();
            for (var prefix : tuples) for (Term term : pools.get(sort)) {
                var tuple = new ArrayList<>(prefix);
                tuple.add(term);
                extended.add(List.copyOf(tuple));
            }
            tuples = extended;
        }
        Collections.shuffle(tuples, new Random(seed ^ 0x112f17L));
        if (stratified) tuples = new ArrayList<>(stratify(tuples));
        int size = Math.min(plan.discoveryInputs(), tuples.size());
        var discovery = List.copyOf(tuples.subList(0, size));
        var remainder = new ArrayList<>(tuples.subList(size, tuples.size()));
        Collections.shuffle(remainder, new Random(seed ^ 0x5ba9cfL));
        var challenges = stratified ? stratify(remainder) : remainder;
        return new Panel(discovery, List.copyOf(challenges.subList(0, Math.min(plan.challengeInputs(), challenges.size()))));
    }

    private static List<List<Term>> stratify(List<List<Term>> tuples) {
        var strata = new LinkedHashMap<String,List<List<Term>>>();
        for (var tuple : tuples) {
            var signature = tuple.stream().map(t -> ((Constructor) t).ordinal() + "/" + depth(t)).toList();
            String key = signature + "/" + (new HashSet<>(tuple).size() == tuple.size());
            strata.computeIfAbsent(key, ignored -> new ArrayList<>()).add(tuple);
        }
        var ordered = new ArrayList<List<Term>>();
        for (int round = 0; ordered.size() < tuples.size(); round++) {
            for (var values : strata.values()) if (round < values.size()) ordered.add(values.get(round));
        }
        return ordered;
    }

    static int depth(Term term) {
        return 1 + children(term).stream().mapToInt(ObservationFrontier::depth).max().orElse(0);
    }

    private ObservationFrontier() {}
}
