package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static genesis.Syntax.*;

final class Compression {
    record FoldMeasure(long event, int sourceTheorem, int function, int before, int after,
                       int sourceProofNodes, int referencingProofNodes) {}
    record Report(int version, int verifiedRefactorings, int independentlyGeneralized,
                  int distinctRefactoredStatements, int originalStatementNodes, int rewrittenStatementNodes,
                  int sharedDefinitionNodes, int netStatementSavings, Map<String, Integer> attemptedGeneralizations,
                  List<FoldMeasure> candidates) {}

    static Report analyze(List<UniverseLedger.Entry> events) {
        var functions = new HashMap<Integer, Concept.Function>();
        var theorems = new HashMap<Integer, Theorem>();
        var candidates = new ArrayList<FoldMeasure>();
        var best = new TreeMap<Integer, FoldMeasure>();
        var generalizations = new TreeMap<String, Integer>();
        int verifiedGeneralizations = 0;
        for (var e : events) {
            var decision = e.decision();
            if (decision == null) continue;
            var action = decision.action();
            if (action.concept() != null && action.concept().shape() instanceof Concept.Generalized) {
                generalizations.merge(action.status().name(), 1, Integer::sum);
                if (decision.outcomes().verified()) verifiedGeneralizations++;
            }
            if (!decision.outcomes().verified()) continue;
            if (action.theorem() != null) theorems.put(action.theorem().id(), action.theorem());
            if (action.concept() == null) continue;
            switch (action.concept().shape()) {
                case Concept.Function f -> functions.put(action.concept().id(), f);
                case Concept.Fold f -> {
                    int before = Concept.size(f.statement());
                    int callSize = 1 + f.arguments().stream().mapToInt(Term::size).sum();
                    int after = foldedSize(f.statement().left(), f.occurrence(), callSize)
                        + foldedSize(f.statement().right(), f.occurrence(), callSize);
                    var measure = new FoldMeasure(e.sequence(), f.lemma(), f.function(), before, after,
                        Experience.proofNodes(theorems.get(f.lemma()).proof()), 1);
                    candidates.add(measure);
                    best.merge(f.lemma(), measure, (a, b) -> a.after() <= b.after() ? a : b);
                }
                default -> { }
            }
        }
        int before = best.values().stream().mapToInt(FoldMeasure::before).sum();
        int after = best.values().stream().mapToInt(FoldMeasure::after).sum();
        int costs = best.values().stream().map(FoldMeasure::function).distinct()
            .mapToInt(id -> 1 + functions.get(id).parameters().size() + functions.get(id).body().size()).sum();
        return new Report(1, candidates.size(), verifiedGeneralizations, best.size(), before, after, costs,
            before - after - costs, generalizations, candidates);
    }

    private static int foldedSize(Term term, Term replaced, int size) {
        if (term.equals(replaced)) return size;
        return switch (term) {
            case Succ(var child) -> 1 + foldedSize(child, replaced, size);
            case Call(var id, var left, var right) -> 1 + foldedSize(left, replaced, size) + foldedSize(right, replaced, size);
            default -> 1;
        };
    }

    private Compression() {}
}
