package genesis;

import java.util.ArrayList;
import java.util.List;

import static genesis.Typed.*;

/** Prefix construction of quantified equalities. A menu contains productions, never complete targets. */
final class GenerativeGrammar {
    static final int FEATURES = 256;
    static final int ACTIONS = 64;
    private static final int EQUATION = 3;
    private static final int VARIABLE = 4;
    private static final int SYMBOL = 6;
    private record Root(int sort, List<Integer> fields, boolean function, int id, int ordinal) {
        Term make(List<Term> args) {
            if (function) return new Apply(id, args);
            return new Constructor(sort, ordinal, args);
        }
    }
    private record Hole(int sort, int depth) {}
    record Input(float[] features, int[] legal) {}
    record Row(Input input, int action, float weight) {}

    private final Context context;
    private final ObservationPlan.Generation limits;
    private final List<Integer> sorts;
    private final List<Root> roots = new ArrayList<>();
    private final List<Integer> binders = new ArrayList<>();
    private final List<Integer> prefix = new ArrayList<>();
    private final List<Hole> holes = new ArrayList<>();
    private final List<Integer> terms = new ArrayList<>();
    private final float[] base = new float[FEATURES];
    private int side;
    private int calls;
    private int equalitySort;
    private Term left;
    private Term right;

    GenerativeGrammar(Context context, ObservationPlan.Generation limits) {
        this.context = context;
        this.limits = limits;
        sorts = context.data.keySet().stream().sorted().toList();
        if (!sorts.equals(List.of(U, ObservationLineage.LOWER, ObservationLineage.UPPER))) {
            throw new IllegalArgumentException("Expected the three registered types");
        }
        for (int sort : sorts) {
            var constructors = context.data.get(sort);
            for (int ordinal = 0; ordinal < constructors.size(); ordinal++) {
                roots.add(new Root(sort, constructors.get(ordinal), false, sort, ordinal));
                add(base, 0, 40, "constructor/" + sort + "/" + ordinal + "/" + constructors.get(ordinal));
            }
        }
        for (int id : context.operations.keySet().stream().sorted().toList()) {
            var op = context.operations.get(id);
            roots.add(new Root(op.output(), op.inputs(), true, id, 0));
            add(base, 40, 48, "signature/" + id + "/" + op.inputs() + "/" + op.output());
            int branch = 0;
            for (var body : op.body() == null ? op.branches() : List.of(op.body())) {
                add(base, 40, 48, "body/" + id + "/" + branch++ + "/" + key(body, String::valueOf));
            }
        }
        for (var claim : context.claims.values()) {
            add(base, 88, 16, canonical(new Claim(claim.statement(), null), String::valueOf));
        }
        if (roots.size() + SYMBOL > ACTIONS) throw new IllegalArgumentException("Too many productions");
    }

    Input input() {
        var f = base.clone();
        f[104 + side] = 1;
        f[108] = prefix.size() / 16f;
        f[109] = terms.size() / 7f;
        f[110] = holes.size() / 7f;
        f[111] = calls / 3f;
        for (int i = 0; i < binders.size(); i++) f[112 + 3 * i + sorts.indexOf(binders.get(i))] = 1;
        if (!holes.isEmpty()) {
            var hole = holes.getFirst();
            f[118 + sorts.indexOf(hole.sort()) + 1] = 1;
            f[122] = hole.depth() / 4f;
        }
        for (int i = 0; i < prefix.size(); i++) {
            add(f, 128, 128, "position/" + i + "/" + prefix.get(i));
            if (i > 0) add(f, 128, 128, "pair/" + prefix.get(i - 1) + "/" + prefix.get(i));
        }
        return new Input(f, legal());
    }

    private static void add(float[] f, int offset, int width, String key) {
        f[offset + Math.floorMod(key.hashCode(), width)] += 0.25f;
    }

    private int[] legal() {
        if (side == 3) return new int[0];
        if (side == 0) {
            if (binders.isEmpty()) return new int[]{1, 2};
            if (binders.size() == 1) return new int[]{1, 2, EQUATION};
            return new int[]{EQUATION};
        }
        var result = new ArrayList<Integer>();
        var hole = holes.getFirst();
        for (int i = 0; i < binders.size(); i++) {
            if (fits(hole, binders.get(i))) result.add(VARIABLE + i);
        }
        int spare = limits.nodes() - terms.size() - holes.size();
        for (int i = 0; i < roots.size(); i++) {
            var root = roots.get(i);
            if (fits(hole, root.sort()) && root.fields().size() <= spare
                && (root.fields().isEmpty() || hole.depth() < limits.depth())
                && (!root.function() || calls < limits.calls())) result.add(SYMBOL + i);
        }
        return result.stream().mapToInt(Integer::intValue).toArray();
    }

    private static boolean fits(Hole hole, int sort) { return hole.sort() < 0 || hole.sort() == sort; }

    void advance(int action) {
        if (java.util.Arrays.stream(legal()).noneMatch(a -> a == action)) {
            throw new IllegalArgumentException("Illegal mathematical production " + action);
        }
        prefix.add(action);
        if (side == 0) {
            if (action == EQUATION) {
                side = 1;
                holes.add(new Hole(-1, 1));
            } else binders.add(sorts.get(action));
            return;
        }
        var hole = holes.removeFirst();
        terms.add(action);
        if (action >= SYMBOL) {
            var root = roots.get(action - SYMBOL);
            if (root.function()) calls++;
            holes.addAll(0, root.fields().stream().map(sort -> new Hole(sort, hole.depth() + 1)).toList());
        }
        if (!holes.isEmpty()) return;
        Term term = decode(new int[1]);
        if (side == 1) {
            left = term;
            equalitySort = context.type(left, binders);
            side = 2;
            holes.add(new Hole(equalitySort, 1));
            terms.clear();
            calls = 0;
        } else {
            right = term;
            side = 3;
        }
    }

    private Term decode(int[] position) {
        int action = terms.get(position[0]++);
        if (action < SYMBOL) return new Variable(action - VARIABLE);
        var root = roots.get(action - SYMBOL);
        var args = new ArrayList<Term>();
        for (int ignored : root.fields()) args.add(decode(position));
        return root.make(args);
    }

    boolean complete() { return side == 3; }
    List<Integer> trace() { return List.copyOf(prefix); }

    Statement statement() {
        if (!complete()) throw new IllegalStateException("Open typed holes");
        var st = new Statement(List.copyOf(binders), new Equality(left, right), List.of(), 0);
        context.validate(new Claim(st, null));
        return st;
    }

    List<Row> demonstration(Statement statement, float weight) {
        if (statement.relation() != 0 || !statement.premises().isEmpty()) throw new IllegalArgumentException("Unsupported conditional goal");
        var rows = new ArrayList<Row>();
        for (int sort : statement.sorts()) step(rows, sorts.indexOf(sort), weight);
        step(rows, EQUATION, weight);
        encode(statement.goal().left(), rows, weight);
        encode(statement.goal().right(), rows, weight);
        if (!statement().equals(statement)) throw new IllegalArgumentException("Trace round trip failed");
        return rows;
    }

    private void encode(Term term, List<Row> rows, float weight) {
        switch (term) {
            case Variable v -> step(rows, VARIABLE + v.index(), weight);
            case Constructor c -> {
                int i = 0;
                while (roots.get(i).function() || roots.get(i).sort() != c.sort() || roots.get(i).ordinal() != c.ordinal()) i++;
                step(rows, SYMBOL + i, weight);
            }
            case Apply a -> {
                int i = 0;
                while (!roots.get(i).function() || roots.get(i).id() != a.function()) i++;
                step(rows, SYMBOL + i, weight);
            }
        }
        children(term).forEach(arg -> encode(arg, rows, weight));
    }

    private void step(List<Row> rows, int action, float weight) {
        var input = input();
        advance(action);
        if (input.legal().length > 1) rows.add(new Row(input, action, weight));
    }
}
