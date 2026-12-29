package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

/** Snapshot-independent keys for exact structural exposure screening. */
final class ResearchIdentity {
    private final Context context;
    private final Map<Integer,String> keys = new HashMap<>();

    ResearchIdentity(Context context) { this.context = context; }

    String target(Statement statement) {
        int size = statement.sorts().size();
        if (size > 4) return Experiment.digest(encode(statement, java.util.stream.IntStream.range(0, size).boxed().toList()));
        var candidates = new ArrayList<String>();
        permute(statement, new ArrayList<>(), candidates);
        return Experiment.digest(candidates.stream().min(String::compareTo).orElseThrow());
    }

    private void permute(Statement statement, List<Integer> order, List<String> candidates) {
        if (order.size() == statement.sorts().size()) {
            candidates.add(encode(statement, order));
            return;
        }
        for (int i = 0; i < statement.sorts().size(); i++) {
            if (order.contains(i)) continue;
            order.add(i);
            permute(statement, order, candidates);
            order.removeLast();
        }
    }

    private String encode(Statement st, List<Integer> order) {
        var binders = new HashMap<Integer,Term>();
        for (int i = 0; i < order.size(); i++) binders.put(order.get(i), new Variable(i));
        var premises = st.premises().stream().map(eq -> equation(substitute(eq, binders))).sorted().toList();
        return order.stream().map(i -> symbol(st.sorts().get(i))).toList() + "/" + premises
            + "/" + equation(substitute(st.goal(), binders));
    }

    private String equation(Equality eq) {
        var left = key(eq.left(), this::symbol);
        var right = key(eq.right(), this::symbol);
        return left.compareTo(right) <= 0 ? left + "=" + right : right + "=" + left;
    }

    String symbol(int id) {
        if (id == U) return "U";
        String old = keys.get(id);
        if (old != null) return old;
        var type = context.data.get(id);
        String description;
        if (type != null) {
            description = "data/" + type.stream().map(fields -> fields.stream()
                .map(field -> field == id ? "self" : symbol(field)).toList()).toList();
        } else {
            var op = context.operations.get(id);
            if (op == null) throw new IllegalArgumentException("Unbound symbol in structural identity");
            description = "operation/" + op.inputs().stream().map(this::symbol).toList() + "/" + symbol(op.output()) + "/"
                + (op.body() == null ? op.branches().stream().map(term -> key(term, this::symbol)).toList() : key(op.body(), this::symbol));
        }
        String result = Experiment.digest(description);
        keys.put(id, result);
        return result;
    }
}
