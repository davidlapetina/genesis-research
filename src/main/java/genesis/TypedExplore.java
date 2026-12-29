package genesis;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

import static genesis.Typed.*;

/** Bounded, seed-reproducible proposals from constructor and operation signatures. */
final class TypedExplore {
    static final int OFFER_CAP = 10;
    static final int PROOF_WORK = 384;
    private static final int TERM_CAP = 24;
    private final Context context;
    private final int level;
    private final int diversity;
    private final int round;
    private final Random random;

    TypedExplore(Context context, int level, int diversity, int round, long seed) {
        this.context = context;
        this.level = level;
        this.diversity = diversity;
        this.round = round;
        random = new Random(seed ^ Long.rotateLeft(round, 17));
    }

    List<Concept.Shape> types() {
        var constructors = new ArrayList<List<Integer>>();
        constructors.add(List.of());
        constructors.add(List.of());
        int count = 1 + (enabled(1) ? random.nextInt(2) : 0);
        for (int i = 0; i < count; i++) {
            var fields = new ArrayList<Integer>();
            fields.add(SELF);
            if (enabled(1) && random.nextBoolean()) fields.add(SELF);
            if (enabled(1) && random.nextBoolean()) fields.add(dataSort());
            constructors.add(fields);
        }
        if (!enabled(1) && round % 2 == 0) constructors.add(List.of(SELF, SELF));
        return List.of(new Data(constructors));
    }

    private int dataSort() {
        var available = List.copyOf(context.data.keySet());
        return available.get(random.nextInt(available.size()));
    }

    List<Concept.Shape> operations() {
        if (level < 2) return List.of();
        var sorts = context.data.keySet().stream().filter(id -> id > 0).toList();
        if (sorts.isEmpty()) return List.of();
        int last = sorts.getLast();
        var result = new ArrayList<Concept.Shape>();
        result.add(fold(last, last, 1));
        if (enabled(2)) result.add(fold(last, last, 1, true));
        if (enabled(4)) result.add(fold(last, last, 2 + random.nextInt(2)));
        if (level >= 3 && sorts.size() > 1 && (enabled(16) || round % 2 == 0)) {
            result.add(fold(last, sorts.get(sorts.size() - 2), 1));
        }
        if (level >= 4) {
            var earlier = context.operations.entrySet().stream().filter(entry -> entry.getValue().inputs().size() == 1
                && entry.getValue().inputs().getFirst() == entry.getValue().output()).findFirst();
            earlier.ifPresent(entry -> {
                var function = new Apply(entry.getKey(), List.of(new Variable(0)));
                int sort = entry.getValue().output();
                if (enabled(8)) {
                    result.add(new Operation(List.of(sort, sort), sort, List.of(), List.of(), new Apply(entry.getKey(),
                        List.of(new Apply(entry.getKey(), List.of(new Variable(1)))))));
                }
                result.add(new Operation(List.of(sort), sort, List.of(), List.of(), new Apply(entry.getKey(), List.of(function))));
            });
        }
        return result.stream().limit(4).toList();
    }

    private Operation fold(int input, int output, int arity) {
        return fold(input, output, arity, false);
    }

    private Operation fold(int input, int output, int arity, boolean vary) {
        var inputs = java.util.Collections.nCopies(arity, input);
        var signature = context.data.get(input);
        var target = context.data.get(output);
        var branches = new ArrayList<Term>();
        for (int i = 0; i < signature.size(); i++) {
            var fields = signature.get(i);
            var locals = new ArrayList<>(inputs);
            locals.addAll(fields);
            for (int field : fields) if (field == input) locals.add(output);
            int ordinal = i % target.size();
            if (vary) ordinal = (ordinal + 1 + random.nextInt(target.size() - 1)) % target.size();
            var args = new ArrayList<Term>();
            int nextField = arity;
            int nextResult = arity + fields.size();
            for (int field : target.get(ordinal)) {
                Term chosen = null;
                if (field == output && nextResult < locals.size()) chosen = new Variable(nextResult++);
                if (chosen == null && nextField < arity + fields.size() && locals.get(nextField) == field) {
                    chosen = new Variable(nextField++);
                }
                if (chosen == null) chosen = ground(field);
                args.add(chosen);
            }
            branches.add(new Constructor(output, ordinal, args));
        }
        return new Operation(inputs, output, signature, branches, null);
    }

    private Term ground(int sort) {
        var signatures = context.data.get(sort);
        for (int i = 0; i < signatures.size(); i++) {
            var fields = signatures.get(i);
            if (!fields.contains(sort)) return new Constructor(sort, i, fields.stream().map(this::ground).toList());
        }
        throw new IllegalStateException("Missing inhabited constructor");
    }

    List<Concept.Shape> relations() {
        if (level < 3) return List.of();
        var crossing = context.operations.entrySet().stream().filter(e -> e.getValue().inputs().size() == 1
            && e.getValue().inputs().getFirst() != e.getValue().output()).reduce((a, b) -> b);
        return crossing.<List<Concept.Shape>>map(entry -> List.of(new Relation(
            List.of(entry.getValue().inputs().getFirst(), entry.getValue().output()),
            new Equality(new Apply(entry.getKey(), List.of(new Variable(0))), new Variable(1))))).orElse(List.of());
    }

    List<Statement> goals() {
        if (level < 5) return List.of();
        var result = new LinkedHashSet<Statement>();
        // Each declared operation gets a distinct frontier before nested contexts.
        var entries = new ArrayList<>(context.operations.entrySet());
        java.util.Collections.reverse(entries);
        for (var entry : entries) {
            var operation = entry.getValue();
            var sorts = operation.inputs();
            var a = new Apply(entry.getKey(), variables(sorts.size()));
            for (int i = 0; i < sorts.size(); i++) {
                if (sorts.get(i) == operation.output()) {
                    result.add(new Statement(sorts, new Equality(a, new Variable(i)), List.of(), 0));
                }
            }
        }
        for (var entry : context.relations.entrySet()) {
            var relation = entry.getValue();
            if (level >= 6) {
                for (var operation : entries) {
                    if (!operation.getValue().inputs().equals(List.of(context.type(relation.equation().left(), relation.sorts())))) continue;
                    var premise = relation.equation();
                    var goal = new Equality(new Apply(operation.getKey(), List.of(premise.left())),
                        new Apply(operation.getKey(), List.of(premise.right())));
                    result.add(new Statement(relation.sorts(), goal, List.of(premise), 0));
                }
            }
            var body = relation.equation();
            if (body.left() instanceof Apply f && body.right() instanceof Variable v) {
                Term source = ground(relation.sorts().getFirst());
                var reduced = context.reduce(new Apply(f.function(), List.of(source)));
                var arguments = List.of(source, reduced);
                var closed = new Statement(List.of(), substitute(body, java.util.Map.of(0, source, v.index(), reduced)),
                    List.of(), entry.getKey(), arguments);
                if (enabled(32)) result.addFirst(closed);
                else result.add(closed);
            }
        }
        for (var entry : entries) {
            var op = entry.getValue();
            if (!op.inputs().equals(List.of(op.output()))) continue;
            var sorts = op.inputs();
            Term once = new Apply(entry.getKey(), variables(1));
            Term twice = new Apply(entry.getKey(), List.of(once));
            var nested = new Statement(sorts, new Equality(twice, once), List.of(), 0);
            if (enabled(64) && context.claims.values().stream().anyMatch(c ->
                children(c.statement().goal().left()).contains(new Variable(0))
                    && c.statement().goal().left().equals(once))) result.addFirst(nested);
            else result.add(nested);
            for (int i = 0; i < context.data.get(op.output()).size(); i++) {
                var fields = context.data.get(op.output()).get(i);
                if (fields.size() != 1 || fields.getFirst() != op.output()) continue;
                result.add(new Statement(sorts, new Equality(new Constructor(op.output(), i, List.of(once)),
                    new Constructor(op.output(), i, variables(1))), List.of(), 0));
            }
        }
        return result.stream().limit(TERM_CAP).toList();
    }

    private static List<Term> variables(int count) {
        return java.util.stream.IntStream.range(0, count).mapToObj(i -> (Term) new Variable(i)).toList();
    }
    private boolean enabled(int strategy) { return (diversity & strategy) != 0; }
}
