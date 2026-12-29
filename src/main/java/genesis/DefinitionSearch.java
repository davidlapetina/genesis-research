package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static genesis.Syntax.*;
import static genesis.Syntax.Variable.*;

final class DefinitionSearch {
    record Proposal(Term base, Term step) {}
    record Sample(List<Integer> values, List<Integer> signature, boolean varies) {}

    static List<Proposal> proposals(List<Definition> verified) {
        return proposals(verified, 2, 3, 20000);
    }

    static List<Proposal> proposals(List<Definition> verified, int baseSize, int stepSize, int limit) {
        return proposals(verified, baseSize, stepSize, limit, 0, 0);
    }

    static List<Proposal> proposals(List<Definition> verified, int baseSize, int stepSize, int limit,
                                    int familyPolicy, long seed) {
        return proposals(verified, baseSize, stepSize, limit, familyPolicy, seed, -1);
    }

    static List<Proposal> proposals(List<Definition> verified, int baseSize, int stepSize, int limit,
                                    int familyPolicy, long seed, int baseDepth) {
        return proposals(verified, baseSize, stepSize, limit, familyPolicy, seed, baseDepth, false);
    }

    static List<Proposal> proposals(List<Definition> verified, int baseSize, int stepSize, int limit,
                                    int familyPolicy, long seed, int baseDepth, boolean retainBaseAnchor) {
        List<Term> bases;
        if (retainBaseAnchor) {
            // Reserve the generated constructor depth even when the breadth-first term pool fills early.
            Term anchor = new Var(A);
            for (int i = 0; i < baseDepth; i++) anchor = new Succ(anchor);
            bases = List.of(anchor);
        } else bases = Grammar.terms(List.of(new Zero(), new Var(A)), verified, baseSize, 100);
        var steps = Grammar.terms(List.of(new Zero(), new Var(A), new Var(P), new Var(R)), verified, stepSize, 256);
        var result = new ArrayList<Proposal>();
        for (Term base : bases) {
            for (Term step : steps) {
                if (step.variables().contains(R)) result.add(new Proposal(base, step));
            }
        }
        Comparator<Proposal> size = Comparator.comparingInt(p -> p.base().size() + p.step().size());
        if (familyPolicy != 0) {
            int target = Math.min(stepSize - 1, familyPolicy);
            result.sort(Comparator.comparingInt((Proposal p) -> Math.abs(recursiveDepth(p.step()) - target))
                .thenComparingInt(p -> baseDepth < 0 ? (p.base() instanceof Var ? 0 : 1)
                    : Math.abs(parameterDepth(p.base()) - baseDepth))
                .thenComparing(size)
                .thenComparingLong(p -> Integer.toUnsignedLong(p.toString().hashCode()) ^ seed));
        } else result.sort(size);
        return result.subList(0, Math.min(result.size(), limit));
    }

    private static int parameterDepth(Term term) {
        return switch (term) {
            case Var(var variable) -> variable == A ? 0 : 100;
            case Succ(var child) -> 1 + parameterDepth(child);
            default -> 100;
        };
    }

    private static int recursiveDepth(Term step) {
        return switch (step) {
            case Var(var v) -> v == R ? 0 : -100;
            case Succ(var child) -> 1 + recursiveDepth(child);
            case Call(var id, var left, var right) -> 1 + Math.max(recursiveDepth(left), recursiveDepth(right));
            case Zero ignored -> -100;
        };
    }

    static Sample sample(Proposal proposal, BoundedEvaluation evaluator) {
        var values = new ArrayList<Integer>();
        for (int a = 0; a < 5; a++) {
            int value = evaluator.evaluate(proposal.base(), Map.of(A, a));
            values.add(value);
            for (int p = 0; p < 4; p++) {
                value = evaluator.evaluate(proposal.step(), Map.of(A, a, P, p, R, value));
                values.add(value);
            }
        }
        boolean variesA = false;
        boolean variesB = false;
        for (int i = 0; i < values.size(); i++) {
            if (i >= 5 && !values.get(i).equals(values.get(i - 5))) variesA = true;
            if (i % 5 != 0 && !values.get(i).equals(values.get(i - 1))) variesB = true;
        }
        return new Sample(List.copyOf(values), values.stream().map(v -> v - values.getFirst()).toList(),
            variesA && variesB);
    }

    private DefinitionSearch() {}
}
