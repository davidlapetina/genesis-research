package genesis;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static genesis.Syntax.*;

final class BoundedEvaluation {
    static final class Bound extends RuntimeException {
        Bound() {
            super(null, null, false, false);
        }
    }

    private record Invocation(int id, int left, int right) {}

    private final Config config;
    private final Map<Integer, Definition> definitions = new HashMap<>();
    private final Map<Invocation, Integer> memo = new HashMap<>();
    private long evaluations;

    BoundedEvaluation(Config config, List<Definition> verified) {
        this.config = config;
        verified.forEach(d -> definitions.put(d.id(), d));
    }

    long evaluations() {
        return evaluations;
    }

    int evaluate(Term term, Map<Variable, Integer> environment) {
        evaluations++;
        int value = switch (term) {
            case Zero ignored -> 0;
            case Var(var variable) -> environment.get(variable);
            case Succ(var child) -> 1 + evaluate(child, environment);
            case Call(var id, var left, var right) ->
                call(id, evaluate(left, environment), evaluate(right, environment));
        };
        if (value < 0 || value > config.valueLimit()) throw new Bound();
        return value;
    }

    private int call(int id, int a, int b) {
        var definition = definitions.get(id);
        if (definition == null) throw new IllegalArgumentException("Unknown definition " + id);
        if (b > config.recursionLimit()) throw new Bound();
        var key = new Invocation(id, a, b);
        Integer cached = memo.get(key);
        if (cached != null) return cached;
        int result = evaluate(definition.base(), Map.of(Variable.A, a));
        for (int p = 0; p < b; p++) {
            result = evaluate(definition.step(), Map.of(Variable.A, a, Variable.P, p, Variable.R, result));
        }
        if (memo.size() < 50000) memo.put(key, result);
        return result;
    }
}
