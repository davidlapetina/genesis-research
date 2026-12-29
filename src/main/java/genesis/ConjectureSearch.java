package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static genesis.Syntax.*;
import static genesis.Syntax.Variable.*;

final class ConjectureSearch {
    record Ranked(Equation equation, int largest, int total, int shared, int binders, long tieBreaker,
                  Interest.Signals observations, int interestScore) {}
    record Observation(Map<Variable, Integer> input, int left, int right) {}
    record Check(int evaluated, int skipped, Observation counterexample) {}
    record Generation(int terms, int pairs, int constantPairs, int duplicateEquations, int previouslySettled,
                      int queued) {}
    record Queue(List<Ranked> ranked, Generation generation) {
        private static final Queue EMPTY = new Queue(List.of(), new Generation(0, 0, 0, 0, 0, 0));
    }

    static Queue generate(List<Definition> definitions, List<Theorem> theorems, SearchProfile profile, int round,
                                 BoundedEvaluation evaluator, BooleanSupplier expired, Set<String> settled) {
        var config = profile.budget();
        var context = new Interest.Context(definitions, theorems);
        var random = new Random(config.seed() ^ round);
        var samples = new ArrayList<Map<Variable, Integer>>();
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                for (int z = 0; z < 4; z++) samples.add(Map.of(X, x, Y, y, Z, z));
            }
        }
        for (int i = 0; i < 3; i++) {
            samples.add(Map.of(X, random.nextInt(6), Y, random.nextInt(6), Z, random.nextInt(6)));
        }
        var groups = new LinkedHashMap<List<Integer>, List<Term>>();
        var terms = Grammar.terms(List.of(new Zero(), new Var(X), new Var(Y), new Var(Z)),
            definitions, profile.expressionSize(round), config.terms());
        for (Term term : terms) {
            if (expired.getAsBoolean()) return Queue.EMPTY;
            try {
                var values = samples.stream().map(e -> evaluator.evaluate(term, e)).toList();
                groups.computeIfAbsent(values, ignored -> new ArrayList<>()).add(term);
            } catch (BoundedEvaluation.Bound ignored) {
                // Incomplete signatures cannot support empirical grouping.
            }
        }
        var ranked = new ArrayList<Ranked>();
        var seen = new HashSet<String>();
        int pairs = 0, constant = 0, duplicates = 0, known = 0;
        for (var group : groups.values()) {
            for (int j = 1; j < group.size(); j++) {
                if (expired.getAsBoolean()) return Queue.EMPTY;
                Term left = group.get(j);
                for (int i = 0; i < Math.min(j, 3); i++) {
                    Term right = group.get(i);
                    var equation = new Equation(left, right);
                    int binders = equation.binders().size();
                    pairs++;
                    if (binders == 0) {
                        constant++;
                        continue;
                    }
                    String canonical = equation.canonical();
                    if (settled.contains(canonical)) {
                        known++;
                        continue;
                    }
                    if (!seen.add(canonical)) {
                        duplicates++;
                        continue;
                    }
                    var shared = left.variables();
                    shared.retainAll(right.variables());
                    var observations = context.observe(equation);
                    ranked.add(new Ranked(equation, Math.max(left.size(), right.size()), left.size() + right.size(),
                        shared.size(), binders, config.seed() == 0 ? 0 : random.nextLong(),
                        observations, Interest.score(observations, profile.interest())));
                }
            }
        }
        Comparator<Ranked> bySize = Comparator.comparingInt(Ranked::largest).thenComparingInt(Ranked::total)
            .thenComparing(Comparator.comparingInt(Ranked::shared).reversed())
            .thenComparing(Comparator.comparingInt(Ranked::binders).reversed())
            .thenComparingLong(Ranked::tieBreaker).thenComparing(r -> r.equation().canonical());
        ranked.sort(profile.ranking() == SearchProfile.Ranking.INTEREST
            ? Comparator.comparingInt(Ranked::interestScore).reversed().thenComparing(bySize) : bySize);
        int queued = Math.min(ranked.size(), config.candidatesPerRound());
        return new Queue(ranked.subList(0, queued), new Generation(terms.size(), pairs, constant, duplicates, known, queued));
    }

    static Check check(Equation equation, BoundedEvaluation evaluator, BooleanSupplier expired) {
        int finite = 0;
        int skipped = 0;
        for (int x = 0; x <= 7; x++) {
            for (int y = 0; y <= 7; y++) {
                for (int z = 0; z <= 7; z++) {
                    if (expired.getAsBoolean()) return new Check(finite, skipped, null);
                    var input = Map.of(X, x, Y, y, Z, z);
                    try {
                        int left = evaluator.evaluate(equation.left(), input);
                        int right = evaluator.evaluate(equation.right(), input);
                        finite++;
                        if (left != right) return new Check(finite, skipped, new Observation(input, left, right));
                    } catch (BoundedEvaluation.Bound ignored) {
                        skipped++;
                    }
                }
            }
        }
        return new Check(finite, skipped, null);
    }

    private ConjectureSearch() {}
}
