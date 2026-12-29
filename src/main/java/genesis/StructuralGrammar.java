package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;

import static genesis.Typed.*;
import static genesis.Parametric.call;

final class StructuralGrammar {
    static Data signature(int family, int stage, boolean alternate) {
        int code = Math.floorMod(family * 4 + stage, 27);
        var constructors = new ArrayList<List<Integer>>();
        constructors.add(List.of());
        constructors.add(List.of());
        for (int i = 0; i < 3; i++) {
            int arity = code % 3 + 1;
            constructors.add(java.util.Collections.nCopies(arity, SELF));
            code /= 3;
        }
        if (alternate) constructors.addFirst(List.of(U));
        // Reserve two nullary tags and at most five constructors.
        if (alternate) constructors.removeLast();
        return new Data(constructors);
    }

    static Operation fold(Context context, int input, int output, int shift) {
        var signature = context.data.get(input);
        var target = context.data.get(output);
        var bases = java.util.stream.IntStream.range(0, target.size()).filter(i -> target.get(i).isEmpty()).boxed().toList();
        var branches = new ArrayList<Term>();
        int nullary = 0;
        for (int i = 0; i < signature.size(); i++) {
            var fields = signature.get(i);
            if (fields.isEmpty()) {
                branches.add(new Constructor(output, bases.get(Math.floorMod(nullary++ + shift, bases.size())), List.of()));
                continue;
            }
            int ordinal = i;
            if (ordinal >= target.size() || target.get(ordinal).size() != fields.size()
                || !target.get(ordinal).stream().allMatch(field -> field == output)) {
                if (input == output) {
                    var arguments = new ArrayList<Term>();
                    int recur = 1 + fields.size();
                    for (int field = 0; field < fields.size(); field++) {
                        arguments.add(new Variable(fields.get(field) == input ? recur++ : field + 1));
                    }
                    branches.add(new Constructor(output, i, arguments));
                } else if (fields.contains(input)) {
                    branches.add(new Variable(1 + fields.size()));
                } else {
                    branches.add(new Constructor(output, bases.getFirst(), List.of()));
                }
                continue;
            }
            var arguments = new ArrayList<Term>();
            for (int j = 0; j < fields.size(); j++) arguments.add(new Variable(1 + fields.size() + j));
            branches.add(new Constructor(output, ordinal, arguments));
        }
        return new Operation(List.of(input), output, signature, branches, null);
    }

    static List<Statement> goals(Context context, int current, int prior) {
        var result = new LinkedHashSet<Statement>();
        Term x = new Variable(0);
        var fromCurrent = unary(context, current);
        var fromPrior = unary(context, prior);
        // Enumerate parallel, typed length-two paths beginning at the same carrier.
        for (var first : fromCurrent) for (var second : unary(context, first.getValue().output())) {
            for (var other : fromCurrent) for (var last : unary(context, other.getValue().output())) {
                if (first.getKey().equals(other.getKey()) || second.getValue().output() != last.getValue().output()) continue;
                if (first.getValue().output() == current && other.getValue().output() != current) {
                    var goal = new Equality(call(second.getKey(), call(first.getKey(), x)),
                        call(last.getKey(), call(other.getKey(), x)));
                    result.add(new Statement(List.of(current), goal, List.of(), 0));
                }
            }
        }
        for (var op : fromCurrent) {
            if (op.getValue().output() != current) continue;
            var once = call(op.getKey(), x);
            result.add(new Statement(List.of(current), new Equality(call(op.getKey(), once), x), List.of(), 0));
            result.add(new Statement(List.of(current), new Equality(once, x), List.of(), 0));
        }
        for (var op : fromPrior) {
            if (op.getValue().output() != prior) continue;
            var once = call(op.getKey(), x);
            result.add(new Statement(List.of(prior), new Equality(call(op.getKey(), once), x), List.of(), 0));
        }
        return result.stream().limit(12).toList();
    }

    private static List<Map.Entry<Integer,Operation>> unary(Context context, int input) {
        return context.operations.entrySet().stream().filter(e -> e.getValue().inputs().equals(List.of(input))).toList();
    }

    private StructuralGrammar() {}
}
