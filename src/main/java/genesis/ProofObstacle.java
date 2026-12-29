package genesis;

import java.util.ArrayList;
import java.util.List;

import static genesis.Typed.*;

/** Scope-safe projection of an existing typed search trace. No successful proof terms enter this record. */
record ProofObstacle(Statement target, String status, int work, int remaining,
                     List<Frame> frames, List<String> failedStrategies,
                     List<Declaration> available, List<String> retrieval) {
    record Frame(int inductionVariable, Integer constructor, Statement goal, List<ScopedCases.Hyp> inductionHypotheses,
                 List<Equality> reachable, Equality residual, String disposition) {}
    record Declaration(int id, String kind) {}

    static ProofObstacle from(Context context, Statement target, TypedProofSearch.Result result,
                              List<TypedProofSearch.TraceEvent> events, int cap) {
        var frames = new ArrayList<Frame>();
        var equality = new ArrayList<Equality>();
        Equality residual = null;
        int variable = -1;
        Integer constructor = null;
        var strategies = new ArrayList<String>();
        for (var event : events) {
            switch (event.kind()) {
                case "constructor-open" -> {
                    variable = event.variable();
                    constructor = event.constructor();
                    equality.clear();
                    residual = null;
                }
                case "normalization-step" -> {
                    if (equality.size() < 32) equality.add(event.residual());
                }
                case "normal-forms" -> residual = event.residual();
                case "constructor-unresolved", "constructor-closed", "direct" -> {
                    var scoped = constructor == null ? List.<ScopedCases.Hyp>of()
                        : ScopedCases.at(context, target, variable, constructor, true).inductionHypotheses();
                    frames.add(new Frame(variable, constructor, event.statement(), scoped, List.copyOf(equality),
                        residual, event.proof() == null ? "UNRESOLVED" : "CLOSED"));
                    if (event.proof() == null) strategies.add(constructor == null ? "direct-normalization" : "induction-variable-" + variable);
                    equality.clear();
                    residual = null;
                    constructor = null;
                    variable = -1;
                }
                default -> { }
            }
        }
        String status = result.proof() != null ? "PROOF_TERM_FOUND"
            : !target.premises().isEmpty() ? "INDUCTION_WITH_PREMISES_UNSUPPORTED"
            : result.steps() >= cap ? "RESOURCE_EXHAUSTION"
            : frames.stream().anyMatch(f -> f.residual() != null && f.disposition().equals("UNRESOLVED"))
                ? "POTENTIALLY_RECOVERABLE" : "UNRESOLVED";
        var declarations = new ArrayList<Declaration>();
        context.data.keySet().forEach(id -> declarations.add(new Declaration(id, "type")));
        context.operations.keySet().forEach(id -> declarations.add(new Declaration(id, "operation")));
        context.claims.keySet().forEach(id -> declarations.add(new Declaration(id, "theorem")));
        return new ProofObstacle(target, status, result.steps(), Math.max(0, cap - result.steps()), List.copyOf(frames),
            strategies.stream().distinct().toList(), List.copyOf(declarations), result.retrieval());
    }
}
