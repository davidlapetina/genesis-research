package genesis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;

import static genesis.Typed.*;

/** Size-stratified typed enumeration with exact structural interning. */
final class ObservationalTerms {
    record Limits(int nodes, int depth, int calls, int terms, int perRoot) {}
    record Entry(Term term, int sort, int size, int depth, int calls, int variables) {}
    record Result(List<Entry> terms, int work, boolean truncated) {}
    private record Symbol(int id, int constructor, int output, List<Integer> inputs) {
        boolean operation() { return constructor < 0; }
        Term build(List<Term> parameters) {
            return operation() ? new Apply(id, parameters) : new Constructor(id, constructor, parameters);
        }
    }

    static final class Budget {
        private final int limit;
        private final BooleanSupplier expired;
        private int work;
        private boolean stopped;

        Budget(int limit, BooleanSupplier expired) {
            this.limit = limit;
            this.expired = expired;
        }

        boolean spend() {
            if (work >= limit || expired.getAsBoolean()) {
                stopped = true;
                return false;
            }
            work++;
            return true;
        }

        int work() { return work; }
        boolean stopped() { return stopped; }
    }

    private final Limits limits;
    private final Budget budget;
    private final Map<Term,Entry> interned = new LinkedHashMap<>();
    private final Map<Integer,List<List<Entry>>> buckets = new LinkedHashMap<>();

    private ObservationalTerms(Limits limits, Budget budget) {
        this.limits = limits;
        this.budget = budget;
    }

    static Result enumerate(Context context, List<Integer> variables, Limits limits, Budget budget, boolean operations) {
        var space = new ObservationalTerms(limits, budget);
        for (int i = 0; i < variables.size(); i++) {
            space.add(new Entry(new Variable(i), variables.get(i), 1, 1, 0, 1 << i));
        }
        var roots = new ArrayList<Symbol>();
        context.data.forEach((sort, constructors) -> {
            for (int i = 0; i < constructors.size(); i++) roots.add(new Symbol(sort, i, sort, constructors.get(i)));
        });
        if (operations) context.operations.forEach((id, op) -> roots.add(new Symbol(id, -1, op.output(), op.inputs())));
        boolean limited = false;
        for (int size = 1; size <= limits.nodes() && !space.full(); size++) {
            for (var root : roots) {
                if (space.full()) break;
                int[] remaining = {limits.perRoot()};
                space.combine(root, size - 1, new ArrayList<>(), 1, root.operation() ? 1 : 0, 0, remaining);
                limited |= remaining[0] == 0;
            }
        }
        return new Result(List.copyOf(space.interned.values()), budget.work(), space.full() || limited);
    }

    private void combine(Symbol root, int left, List<Term> arguments, int depth, int calls, int variables, int[] remaining) {
        if (remaining[0] == 0 || full() || !budget.spend() || depth > limits.depth() || calls > limits.calls()) return;
        int missing = root.inputs().size() - arguments.size();
        if (missing == 0) {
            if (left == 0) {
                int size = 1 + arguments.stream().mapToInt(Typed::nodes).sum();
                if (add(new Entry(root.build(arguments), root.output(), size, depth, calls, variables))) remaining[0]--;
            }
            return;
        }
        int input = root.inputs().get(arguments.size());
        var levels = buckets.get(input);
        if (levels == null) return;
        for (int size = 1; size <= left - missing + 1 && remaining[0] > 0 && !full(); size++) {
            for (var term : levels.get(size)) {
                arguments.add(term.term());
                combine(root, left - size, arguments, Math.max(depth, 1 + term.depth()), calls + term.calls(),
                    variables | term.variables(), remaining);
                arguments.removeLast();
                if (remaining[0] == 0 || full()) return;
            }
        }
    }

    private boolean add(Entry entry) {
        if (interned.putIfAbsent(entry.term(), entry) != null) return false;
        var levels = buckets.computeIfAbsent(entry.sort(), unused -> {
            var fresh = new ArrayList<List<Entry>>();
            for (int i = 0; i <= limits.nodes(); i++) fresh.add(new ArrayList<>());
            return fresh;
        });
        levels.get(entry.size()).add(entry);
        return true;
    }

    private boolean full() { return interned.size() >= limits.terms() || budget.stopped(); }

    static List<Integer> references(Term term) {
        var ids = new TreeSet<Integer>();
        references(term, ids);
        return List.copyOf(ids);
    }

    private static void references(Term term, TreeSet<Integer> ids) {
        if (term instanceof Apply operation) ids.add(operation.function());
        children(term).forEach(child -> references(child, ids));
    }
}
