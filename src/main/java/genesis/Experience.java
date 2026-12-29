package genesis;

import java.util.List;
import java.util.TreeSet;

import static genesis.Syntax.*;

final class Experience {
    enum Category { GENERATED_DEFINITION, THEOREM, GENERALIZATION_CANDIDATE, GENERALIZATION, ABSTRACTION_USE, DERIVED_PROPOSITION }
    static final int SCHEMA = 2;
    static final String POLICY = "structural-symbolic-2";
    static final String REWARD = "verified-progress-1";

    record Artifacts(String declaration, String input, String diagnostics, String stderr) {}
    record Dependency(String canonicalId, String leanName, long discoveredAt, String session) {}
    record Observations(boolean firstOccurrence, boolean novelToCorpus, boolean verified,
                        int expressionNodes, int quantifiedVariables, int proofNodes, List<Dependency> usedLemmas,
                        List<Dependency> auditedGeneratedDependencies) {}
    record Costs(long evaluationWorkInEpoch, long decisionMillis, Long verificationMillis, long proofSteps,
                 long proofNanos, long retrievalNanos) {}
    record Decision(Experiment.Event action, ProofSearch.Trace retrieval, Observations outcomes, Costs costs,
                    String candidateId, LeanVerifier.Outcome verification, Artifacts artifacts,
                    int optionCount, List<Experiment.Alternative> alternatives, ConjectureSearch.Generation generation,
                    Category category) {}

    static Category category(Experiment.Event action) {
        if (action.definition() != null || (action.concept() != null && !action.concept().theorem())) {
            return Category.GENERATED_DEFINITION;
        }
        if (action.concept() == null) return Category.THEOREM;
        return switch (action.concept().shape()) {
            case Concept.ProvenFamily ignored -> action.status() == Experiment.EventStatus.VERIFIED
                ? Category.GENERALIZATION : Category.GENERALIZATION_CANDIDATE;
            case Concept.Generalized ignored -> Category.GENERALIZATION_CANDIDATE;
            case Concept.Fold ignored -> Category.ABSTRACTION_USE;
            case Concept.Lift ignored -> Category.ABSTRACTION_USE;
            default -> Category.DERIVED_PROPOSITION;
        };
    }

    static List<Integer> lemmaReferences(Proof proof) {
        var ids = new TreeSet<Integer>();
        collect(proof, ids, false);
        return List.copyOf(ids);
    }

    static List<Integer> conceptLemmaReferences(Proof proof) {
        var ids = new TreeSet<Integer>();
        collect(proof, ids, true);
        return List.copyOf(ids);
    }

    static int proofNodes(Proof proof) {
        return switch (proof) {
            case Trans(var first, var second) -> 1 + proofNodes(first) + proofNodes(second);
            case Symm(var inner) -> 1 + proofNodes(inner);
            case Congr(var context, var inner) -> 1 + proofNodes(inner);
            case Induction(var equation, var variable, var base, var step) -> 1 + proofNodes(base) + proofNodes(step);
            default -> 1;
        };
    }

    private static void collect(Proof proof, TreeSet<Integer> ids, boolean concepts) {
        switch (proof) {
            case Lemma(var id, var arguments) -> { if (!concepts) ids.add(id); }
            case ConceptLemma(var id, var arguments) -> { if (concepts) ids.add(id); }
            case Trans(var first, var second) -> {
                collect(first, ids, concepts);
                collect(second, ids, concepts);
            }
            case Symm(var inner) -> collect(inner, ids, concepts);
            case Congr(var context, var inner) -> collect(inner, ids, concepts);
            case Induction(var equation, var variable, var base, var step) -> {
                collect(base, ids, concepts);
                collect(step, ids, concepts);
            }
            default -> { }
        }
    }

    static int reward(Observations evidence) {
        return evidence.verified() ? 1 + evidence.usedLemmas().size() : 0;
    }

    private Experience() {}
}
