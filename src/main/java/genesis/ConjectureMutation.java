package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static genesis.Typed.*;

/** One bounded typed AST edit of a randomly chosen verified statement. */
final class ConjectureMutation {
    record Proposal(int parent, Statement statement) {}

    static Proposal propose(Context context, Random random) {
        var pool = context.claims.entrySet().stream().filter(e -> {
            var st = e.getValue().statement();
            return st.relation() == 0 && st.premises().isEmpty() && !st.sorts().isEmpty();
        }).toList();
        if (pool.isEmpty()) return new Proposal(-1, null);
        var parent = pool.get(random.nextInt(pool.size()));
        var st = parent.getValue().statement();
        boolean left = random.nextBoolean();
        var original = left ? st.goal().left() : st.goal().right();
        var edited = replace(original, random.nextInt(nodes(original)), context, st.sorts(), random);
        if (original.equals(edited)) return new Proposal(parent.getKey(), null);
        var goal = left ? new Equality(edited, st.goal().right()) : new Equality(st.goal().left(), edited);
        var changed = new Statement(st.sorts(), goal, List.of(), 0);
        context.validate(new Claim(changed, null));
        return new Proposal(parent.getKey(), changed);
    }

    private static Term replace(Term term, int index, Context context, List<Integer> locals, Random random) {
        if (index == 0) return edit(term, context, locals, random);
        index--;
        var children = new ArrayList<>(children(term));
        for (int i = 0; i < children.size(); i++) {
            var child = children.get(i);
            if (index < nodes(child)) {
                children.set(i, replace(child, index, context, locals, random));
                return withChildren(term, children);
            }
            index -= nodes(child);
        }
        throw new IllegalArgumentException("Invalid AST position");
    }

    private static Term edit(Term term, Context context, List<Integer> locals, Random random) {
        int sort = context.type(term, locals);
        var options = new ArrayList<Term>();
        for (int i = 0; i < locals.size(); i++) if (locals.get(i) == sort) options.add(new Variable(i));
        var constructors = context.data.get(sort);
        for (int i = 0; i < constructors.size(); i++) {
            if (constructors.get(i).isEmpty()) options.add(new Constructor(sort, i, List.of()));
        }
        var children = children(term);
        for (Term child : children) if (context.type(child, locals) == sort) options.add(child);
        var inputTypes = children.stream().map(t -> context.type(t, locals)).toList();
        for (var entry : context.operations.entrySet()) {
            var op = entry.getValue();
            if (op.output() != sort) continue;
            if (op.inputs().equals(List.of(sort))) options.add(new Apply(entry.getKey(), List.of(term)));
            if (op.inputs().equals(inputTypes)) options.add(new Apply(entry.getKey(), children));
        }
        for (int i = 0; i < children.size(); i++) for (int j = i + 1; j < children.size(); j++) {
            if (inputTypes.get(i).equals(inputTypes.get(j))) {
                var swapped = new ArrayList<>(children);
                java.util.Collections.swap(swapped, i, j);
                options.add(withChildren(term, swapped));
            }
        }
        options.removeIf(term::equals);
        return options.isEmpty() ? term : options.get(random.nextInt(options.size()));
    }
}
