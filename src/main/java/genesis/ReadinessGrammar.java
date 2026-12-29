package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;

import static genesis.Typed.*;

final class ReadinessGrammar {
    static List<Concept.Shape> operations(Context context, int sort, int prior, ReadinessPilot.Recipe recipe, boolean auxiliary) {
        if (sort == 0) return List.of();
        if (!auxiliary) return List.of(StructuralGrammar.fold(context, sort, sort, 1),
            StructuralGrammar.fold(context, sort, sort, 0));
        if (prior == 0 && recipe != ReadinessPilot.Recipe.PAYLOAD && recipe != ReadinessPilot.Recipe.FINITE) return List.of();
        var result = new ArrayList<Concept.Shape>();
        int other = prior == 0 ? U : prior;
        if (prior != 0) {
            result.add(StructuralGrammar.fold(context, sort, prior, 0));
            result.add(StructuralGrammar.fold(context, sort, prior, 1));
        }
        // Build typed operations from visible argument slots and smaller terms.
        var shift = context.operations.entrySet().stream().filter(e -> e.getValue().inputs().equals(List.of(sort))
            && e.getValue().output() == sort).findFirst();
        if (shift.isPresent()) {
            Term x = new Variable(0), y = new Variable(1);
            int f = shift.get().getKey();
            var argumentTypes = List.of(sort, recipe == ReadinessPilot.Recipe.CROSS_PAIR ? other : sort);
            var constructors = context.data.get(sort);
            for (int tag = 0; tag < constructors.size(); tag++) {
                var fields = constructors.get(tag);
                if (fields.equals(argumentTypes)) {
                    result.addFirst(new Operation(argumentTypes, sort, List.of(), List.of(),
                        new Constructor(sort, tag, List.of(Parametric.call(f, x), y))));
                    break;
                }
            }
            if (argumentTypes.get(1) == sort) {
                result.add(new Operation(argumentTypes, sort, List.of(), List.of(), Parametric.call(f, y)));
                result.add(new Operation(argumentTypes, sort, List.of(), List.of(),
                    Parametric.call(f, Parametric.call(f, x))));
            }
        }
        if (recipe == ReadinessPilot.Recipe.BINARY || recipe == ReadinessPilot.Recipe.CROSS_PAIR) {
            var unary = StructuralGrammar.fold(context, sort, sort, 1);
            var branches = new ArrayList<Term>();
            for (int i = 0; i < unary.branches().size(); i++) {
                var fields = unary.signature().get(i);
                if (fields.isEmpty()) {
                    branches.add(new Variable(1));
                } else {
                    var substitutions = new HashMap<Integer,Term>();
                    for (int slot = 1; slot < branchSorts(unary, fields).size(); slot++) {
                        substitutions.put(slot, new Variable(slot + 1));
                    }
                    branches.add(substitute(unary.branches().get(i), substitutions));
                }
            }
            result.addFirst(new Operation(List.of(sort, sort), sort, unary.signature(), branches, null));
        }
        if (binaryFirst(recipe) && recipe != ReadinessPilot.Recipe.BINARY && recipe != ReadinessPilot.Recipe.CROSS_PAIR && result.size() >= 2 && result.getLast() instanceof Operation last) {
            result.removeLast();
            result.addFirst(last);
        }
        return List.copyOf(result);
    }

    static List<Statement> goals(Context context, int current, int prior, ReadinessPilot.Recipe recipe) {
        var result = new LinkedHashSet<>(StructuralGrammar.goals(context, current, prior));
        for (var entry : context.operations.entrySet()) {
            var op = entry.getValue();
            if (op.inputs().size() != 2 || op.inputs().getFirst() != current) continue;
            var x = new Variable(0);
            var y = new Variable(1);
            var term = new Apply(entry.getKey(), List.of(x, y));
            if (op.output() == current) result.addFirst(new Statement(op.inputs(), new Equality(term, x), List.of(), 0));
            if (op.output() == op.inputs().getLast()) result.addFirst(new Statement(op.inputs(), new Equality(term, y), List.of(), 0));
            if (op.inputs().getFirst().equals(op.inputs().getLast())) {
                result.add(new Statement(op.inputs(), new Equality(term, new Apply(entry.getKey(), List.of(y, x))), List.of(), 0));
                if (recipe == ReadinessPilot.Recipe.CONDITIONAL) {
                    result.addFirst(new Statement(op.inputs(), new Equality(term, new Apply(entry.getKey(), List.of(y, y))),
                        List.of(new Equality(x, y)), 0));
                }
            }
        }
        if (recipe == ReadinessPilot.Recipe.CONDITIONAL || recipe == ReadinessPilot.Recipe.PAYLOAD) {
            for (var relation : context.relations.values()) {
                for (var entry : context.operations.entrySet()) {
                    int output = context.type(relation.equation().left(), relation.sorts());
                    if (!entry.getValue().inputs().equals(List.of(output))) continue;
                    var premise = relation.equation();
                    result.addFirst(new Statement(relation.sorts(),
                        new Equality(Parametric.call(entry.getKey(), premise.left()),
                            Parametric.call(entry.getKey(), premise.right())), List.of(premise), 0));
                }
            }
        }
        return List.copyOf(result).stream().limit(12).toList();
    }

    private static boolean binaryFirst(ReadinessPilot.Recipe recipe) {
        return switch (recipe) {
            case FINITE, PAYLOAD, CONDITIONAL -> true;
            default -> false;
        };
    }
    private ReadinessGrammar() {}
}
