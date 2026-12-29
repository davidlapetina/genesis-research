package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static genesis.Typed.*;

/** The recursor's field and hypothesis binders, shared with the existing symbolic prover. */
final class ScopedCases {
    record Hyp(int index, int field, Equality equality) {}
    record Case(int ordinal, Statement statement, List<Integer> fields, List<Hyp> inductionHypotheses) {
        Branch close(Proof proof) {
            if (proof == null) throw new IllegalArgumentException("Unresolved constructor case");
            return new Branch(fields, inductionHypotheses.stream().map(Hyp::index).toList(), proof);
        }
    }

    static Case at(Context context, Statement statement, int variable, int ordinal, boolean exposeHypotheses) {
        int sort = statement.sorts().get(variable);
        var fields = context.data.get(sort).get(ordinal);
        int base = statement.sorts().size();
        var sorts = new ArrayList<>(statement.sorts());
        sorts.addAll(fields);
        var arguments = new ArrayList<Term>();
        var premises = new ArrayList<>(statement.premises());
        var hypotheses = new ArrayList<Hyp>();
        int nextHypothesis = premises.size();
        for (int i = 0; i < fields.size(); i++) {
            var field = new Variable(base + i);
            arguments.add(field);
            if (fields.get(i) == sort) {
                var equation = substitute(statement.goal(), Map.of(variable, field));
                hypotheses.add(new Hyp(nextHypothesis++, field.index(), equation));
                if (exposeHypotheses) premises.add(equation);
            }
        }
        var value = new Constructor(sort, ordinal, arguments);
        var goal = substitute(statement.goal(), Map.of(variable, value));
        return new Case(ordinal, new Statement(sorts, goal, premises, 0),
            IntStream.range(base, sorts.size()).boxed().toList(), List.copyOf(hypotheses));
    }

    private ScopedCases() {}
}
