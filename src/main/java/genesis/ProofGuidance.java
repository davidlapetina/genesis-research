package genesis;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.HashSet;
import java.util.function.BooleanSupplier;

import static genesis.Syntax.*;

final class ProofGuidance {
    record Plan(Equation statement, List<Concept.Instance> instances, long work) {}
    record Failure(Equation template, List<Integer> sources, ConjectureSearch.Observation witness) {}

    static Concept.Refinement repair(String key, Failure failure, Plan plan, BoundedEvaluation evaluator) {
        var binding = new EnumMap<Variable, Term>(Variable.class);
        var template = failure.template();
        if (!ProofSearch.match(template.left(), plan.statement().left(), template.binders(), binding)
            || !ProofSearch.match(template.right(), plan.statement().right(), template.binders(), binding)) {
            binding.clear();
            if (!ProofSearch.match(template.left(), plan.statement().right(), template.binders(), binding)
                || !ProofSearch.match(template.right(), plan.statement().left(), template.binders(), binding)) return null;
        }
        var detached = template.right().variables();
        detached.removeAll(template.left().variables());
        var assignment = new EnumMap<Variable, Integer>(Variable.class);
        for (var pair : binding.entrySet()) {
            if (pair.getValue() instanceof Var v && !detached.contains(pair.getKey())) {
                int value = failure.witness().input().get(pair.getKey());
                Integer previous = assignment.putIfAbsent(v.variable(), value);
                if (previous != null && previous != value) return null;
            }
        }
        if (!assignment.keySet().containsAll(plan.statement().binders())) return null;
        try {
            for (Variable variable : detached) {
                Term replacement = binding.get(variable);
                if (replacement == null || replacement.variables().isEmpty()) continue;
                int old = failure.witness().input().get(variable);
                int refined = evaluator.evaluate(replacement, assignment);
                if (old != refined && evaluator.evaluate(plan.statement().left(), assignment)
                    == evaluator.evaluate(plan.statement().right(), assignment)) {
                    return new Concept.Refinement(key, variable, replacement, old, refined);
                }
            }
        } catch (BoundedEvaluation.Bound ignored) {
            // An out-of-bound sample does not establish a repair.
        }
        return null;
    }

    static List<Plan> plans(List<ConjectureSearch.Ranked> frontier, List<Theorem> theorems,
                            ProofSearch.Knowledge knowledge, SearchProfile profile, int window,
                            boolean compression, BooleanSupplier expired) {
        var known = new HashSet<String>();
        theorems.forEach(t -> known.add(t.equation().canonical()));
        var recent = theorems.subList(Math.max(0, theorems.size() - window), theorems.size());
        var result = new ArrayList<Plan>();
        long work = 0;
        for (var candidate : frontier) {
            if (expired.getAsBoolean()) break;
            var goal = candidate.equation();
            if (known.contains(goal.canonical())) continue;
            if (goal.left() instanceof Var || goal.right() instanceof Var) continue;
            if (Math.max(goal.left().size(), goal.right().size()) < 3) continue;
            var instances = new ArrayList<Concept.Instance>();
            for (var origin : recent) {
                if (expired.getAsBoolean()) break;
                work++;
                var instance = instance(goal, origin, knowledge, profile, expired);
                if (instance != null) instances.add(instance);
            }
            if (instances.size() >= 2) result.add(new Plan(goal, List.copyOf(instances), work));
        }
        if (compression) {
            result.sort(java.util.Comparator.comparingInt((Plan p) -> p.instances().stream()
                .mapToInt(i -> recent.stream().filter(t -> t.id() == i.source()).findFirst()
                    .map(t -> Experience.proofNodes(t.proof()) - i.arguments().stream().mapToInt(Term::size).sum() - 1)
                    .orElse(0)).sum() - Concept.size(p.statement())).reversed()
                .thenComparing(p -> p.statement().canonical()));
        }
        if (!result.isEmpty()) {
            var first = result.getFirst();
            result.set(0, new Plan(first.statement(), first.instances(), work));
            for (int i = 1; i < result.size(); i++) {
                var next = result.get(i);
                result.set(i, new Plan(next.statement(), next.instances(), 0));
            }
        }
        return result.subList(0, Math.min(4, result.size()));
    }

    private static Concept.Instance instance(Equation pattern, Theorem theorem, ProofSearch.Knowledge knowledge,
                                             SearchProfile profile, BooleanSupplier expired) {
        for (boolean reverse : List.of(false, true)) {
            var target = reverse ? new Equation(theorem.equation().right(), theorem.equation().left()) : theorem.equation();
            for (boolean anchorLeft : List.of(true, false)) {
                var binding = new EnumMap<Variable, Term>(Variable.class);
                if (!ProofSearch.match(anchorLeft ? pattern.left() : pattern.right(),
                    anchorLeft ? target.left() : target.right(), pattern.binders(), binding)
                    || !binding.keySet().containsAll(pattern.binders())) continue;
                var side = anchorLeft ? pattern.right() : pattern.left();
                var expected = anchorLeft ? target.right() : target.left();
                if (new ProofSearch(profile, knowledge, expired).definitionallyEqual(
                    new Equation(side.substitute(binding), expected))) {
                    return new Concept.Instance(theorem.id(), theorem.equation(),
                        pattern.binders().stream().map(binding::get).toList(), reverse);
                }
            }
        }
        return null;
    }

    private ProofGuidance() {}
}
