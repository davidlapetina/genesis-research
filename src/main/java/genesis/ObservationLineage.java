package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;

import static genesis.Typed.*;

/** Construction-only typed recipes. Operations enter the context only after native verification. */
final class ObservationLineage {
    static final int LOWER = 100;
    static final int UPPER = 101;
    static final int BASE_OPERATIONS = 6;

    static Data carrier(List<String> recipe, int parent) {
        return new Data(recipe.stream().map(form -> form.chars().mapToObj(field -> switch (field) {
            case 'S' -> SELF;
            case 'U' -> U;
            case 'P' -> parent;
            default -> throw new IllegalArgumentException("Unknown registered field");
        }).toList()).toList());
    }

    static Operation base(Context context, int index, long seed) {
        if (index < 4) {
            int carrier = index < 2 ? LOWER : UPPER;
            return StructuralGrammar.fold(context, carrier, carrier, index % 2);
        }
        int source = index == 4 ? LOWER : UPPER;
        int target = index == 4 ? UPPER : LOWER;
        var signature = context.data.get(source);
        var nullaries = java.util.stream.IntStream.range(0, context.data.get(target).size())
            .filter(i -> context.data.get(target).get(i).isEmpty()).boxed().toList();
        var branches = new ArrayList<Term>();
        for (int i = 0; i < signature.size(); i++) {
            var fields = signature.get(i);
            if (fields.contains(source)) branches.add(new Variable(1 + fields.size()));
            else if (fields.contains(target)) branches.add(new Variable(1 + fields.indexOf(target)));
            else branches.add(new Constructor(target, nullaries.get(Math.floorMod(seed + i, nullaries.size())), List.of()));
        }
        return new Operation(List.of(source), target, signature, branches, null);
    }

    static Operation compose(Context context, int index, long seed) {
        var rng = new Random(seed ^ ((long) index * 0x4ca592L));
        var inputs = switch (index) {
            case 0 -> List.of(LOWER, LOWER);
            case 1 -> List.of(UPPER, LOWER, UPPER);
            case 2 -> List.of(LOWER, UPPER);
            case 3 -> List.of(UPPER, LOWER);
            case 4 -> List.of(LOWER, UPPER, UPPER);
            default -> throw new IllegalArgumentException("Unregistered construction step");
        };
        int output = index == 0 || index == 3 ? LOWER : UPPER;
        if (index < 3) {
            return new Operation(inputs, output, List.of(), List.of(), choose(context, inputs, output, false, rng));
        }
        var signature = context.data.get(inputs.getFirst());
        var shell = new Operation(inputs, output, signature, List.of(new Variable(0)), null);
        var branches = signature.stream().map(fields -> choose(context, branchSorts(shell, fields), output, true, rng)).toList();
        return new Operation(inputs, output, signature, branches, null);
    }

    private static Term choose(Context context, List<Integer> locals, int output, boolean recursor, Random rng) {
        var space = ObservationalTerms.enumerate(context, locals, new ObservationalTerms.Limits(8, 4, 3, 1400, 15),
            new ObservationalTerms.Budget(55000, () -> false), true);
        var candidates = space.terms().stream().filter(e -> e.sort() == output && (!recursor || (e.variables() & 1) == 0))
            .filter(e -> e.calls() > 0).sorted(Comparator.comparingInt(ObservationLineage::value).reversed()).toList();
        if (candidates.isEmpty()) throw new IllegalStateException("No compositional body reached the registered codomain");
        int best = value(candidates.getFirst());
        var band = candidates.stream().takeWhile(e -> value(e) >= best - 1).limit(16).toList();
        return band.get(rng.nextInt(band.size())).term();
    }

    private static int value(ObservationalTerms.Entry e) {
        return Integer.bitCount(e.variables()) * 20 + ObservationalTerms.references(e.term()).size() * 5 + e.calls() * 2 - e.size();
    }

    static List<String> operationAncestors(Context context, Statement statement, ResearchIdentity identity) {
        var ids = new TreeSet<Integer>();
        append(statement.goal().left(), context, ids);
        append(statement.goal().right(), context, ids);
        return ids.stream().map(identity::symbol).sorted().distinct().toList();
    }

    private static void append(Term term, Context context, TreeSet<Integer> ids) {
        for (int symbol : ObservationalTerms.references(term)) {
            if (!ids.add(symbol)) continue;
            var op = context.operations.get(symbol);
            if (op.body() != null) append(op.body(), context, ids);
            else op.branches().forEach(branch -> append(branch, context, ids));
        }
    }

    private ObservationLineage() {}
}
