package genesis;

import java.util.LinkedHashMap;
import java.util.Map;

final class ReadinessLabels {
    static Map<String,Object> labels(String phase, TypedStudy.Attempt outcome) {
        var labels = new LinkedHashMap<String,Object>();
        if (outcome == null) {
            labels.put("actionSelection", null);
            labels.put("proofGuidance", null);
            labels.put("abstraction", null);
            labels.put("downstream", null);
            return labels;
        }
        labels.put("actionSelection", Map.of("boundedStatus", outcome.outcome(), "achievement",
            outcome.achievement() == null ? "NONE" : outcome.achievement(), "cost", outcome.costs()));
        boolean proof = phase.startsWith("property") || phase.equals("abstraction-reuse");
        labels.put("proofGuidance", proof ? Map.of("goal", outcome.elaborated(), "retrievalTrace", outcome.retrieval(),
            "steps", outcome.costs().proofSteps(), "checked", outcome.receipt() != null
                && outcome.receipt().decision().status() == LeanVerifier.Status.VERIFIED) : null);
        labels.put("abstraction", phase.equals("generalization") || phase.equals("abstraction-reuse")
            ? Map.of("origin", "OBSERVED_STATEMENT_TEMPLATE", "status", outcome.outcome(),
                "withheld", outcome.ablation() == null ? "UNMEASURED" : outcome.ablation()) : null);
        labels.put("downstream", outcome.continuation());
        return labels;
    }

    private ReadinessLabels() {}
}
