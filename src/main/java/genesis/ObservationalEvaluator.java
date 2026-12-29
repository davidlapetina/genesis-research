package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

/** Bounded concrete interpretation of the existing Lean-erased typed operation syntax. */
final class ObservationalEvaluator {
    record Value(int sort, int constructor, List<Value> fields, int nodes) {
        Value {
            fields = List.copyOf(fields);
        }

        Term term() { return new Constructor(sort, constructor, fields.stream().map(Value::term).toList()); }
    }
    private record Call(int operation, List<Value> arguments) {}
    private static final class Bound extends RuntimeException {
        Bound() { super(null, null, false, false); }
    }

    private final Context context;
    private final int maxDepth;
    private final int maxNodes;
    private final int maxCache;
    private final ObservationalTerms.Budget budget;
    private final Map<Call,Value> cache = new HashMap<>();
    private int incomplete;

    ObservationalEvaluator(Context context, int maxDepth, int maxNodes, int maxCache, ObservationalTerms.Budget budget) {
        this.context = context;
        this.maxDepth = maxDepth;
        this.maxNodes = maxNodes;
        this.maxCache = maxCache;
        this.budget = budget;
    }

    Value evaluate(Term term, List<Term> inputs) {
        try {
            var environment = new ArrayList<Value>();
            for (var input : inputs) environment.add(eval(input, List.of(), 0));
            return eval(term, environment, 0);
        } catch (Bound bounded) {
            incomplete++;
            return null;
        }
    }

    int incomplete() { return incomplete; }

    private Value eval(Term term, List<Value> locals, int depth) {
        charge(depth);
        return switch (term) {
            case Variable v -> locals.get(v.index());
            case Constructor c -> {
                var args = arguments(c.args(), locals, depth);
                long nodes = 1 + args.stream().mapToLong(Value::nodes).sum();
                if (nodes > maxNodes) throw new Bound();
                yield new Value(c.sort(), c.ordinal(), args, (int) nodes);
            }
            case Apply a -> call(a.function(), arguments(a.args(), locals, depth), depth + 1);
        };
    }

    private List<Value> arguments(List<Term> terms, List<Value> locals, int depth) {
        var values = new ArrayList<Value>();
        for (var term : terms) values.add(eval(term, locals, depth + 1));
        return List.copyOf(values);
    }

    private Value call(int id, List<Value> args, int depth) {
        charge(depth);
        var invocation = new Call(id, args);
        Value stored = cache.get(invocation);
        if (stored != null) return stored;
        var operation = context.operations.get(id);
        Value result = operation.body() == null ? fold(operation, args, args.getFirst(), depth + 1)
            : eval(operation.body(), args, depth + 1);
        if (cache.size() < maxCache) cache.put(invocation, result);
        return result;
    }

    private Value fold(Operation operation, List<Value> original, Value scrutinee, int depth) {
        charge(depth);
        // Lean's recursor branches capture the original function parameters.
        var locals = new ArrayList<>(original);
        locals.addAll(scrutinee.fields());
        for (var field : scrutinee.fields()) {
            if (field.sort() == scrutinee.sort()) locals.add(fold(operation, original, field, depth + 1));
        }
        return eval(operation.branches().get(scrutinee.constructor()), locals, depth + 1);
    }

    private void charge(int depth) {
        if (depth > maxDepth || !budget.spend()) throw new Bound();
    }
}
