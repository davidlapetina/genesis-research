package genesis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static genesis.Typed.*;

final class CurriculumGeneration {
    record Exercise(CurriculumWorld.Task task, List<Term> witness, int generationIndex) {}
    record World(List<Concept.Proposal> declarations, Context context, int carrier, int transform, int lemma) {}

    static World world(int group) {
        int base = group * 100;
        var signature = new ArrayList<List<Integer>>();
        signature.add(List.of());
        signature.add(List.of(SELF));
        signature.add(List.of(SELF, SELF));
        if ((group & 1) != 0) signature.add(List.of(U, SELF));
        if ((group & 2) != 0) signature.add(List.of(SELF, SELF, SELF));
        var declarations = new ArrayList<Concept.Proposal>();
        declarations.add(new Concept.Proposal(base, new Data(signature), List.of()));
        var op = StructuralGrammar.fold(new Context(declarations), base, base, 0);
        declarations.add(new Concept.Proposal(base + 1, op, List.of()));
        var x = new Variable(0);
        var goal = new Statement(List.of(base), new Equality(Parametric.call(base + 1, x), x), List.of(), 0);
        var result = new TypedProofSearch(new Context(declarations), 1800, () -> false, false).prove(goal);
        if (result.proof() == null) throw new IllegalStateException("Could not construct a generated-context theorem");
        declarations.add(new Concept.Proposal(base + 2, new Claim(goal, result.proof()), List.of()));
        return new World(List.copyOf(declarations), new Context(declarations), base, base + 1, base + 2);
    }

    static Exercise exercise(long seed, int group, int index, World world, boolean test) {
        Random random = new Random(seed ^ Long.rotateLeft(group, 19) ^ (index * 0x9e3779b97f4a7c15L));
        int lane = Math.floorMod(group + index, 4);
        int middle = (test ? 4 : 3) + random.nextInt(3);
        int tail = 6 + random.nextInt(5);
        int variables = middle + tail + 3;
        var sorts = Collections.nCopies(variables, world.carrier());
        var positions = new ArrayList<Integer>();
        for (int i = 0; i < variables; i++) positions.add(i);
        Collections.shuffle(positions, random);
        var context = new ArrayList<Integer>();
        int depth = lane == 0 ? 0 : (lane == 1 ? 1 : 2 + random.nextInt(2));
        for (int i = 0; i < depth; i++) context.add(i % 2 == 0 ? 1 : 2);
        int shared = positions.getLast();
        var premises = new ArrayList<Equality>();
        var witness = new ArrayList<Term>();
        int knownLemmas = lane >= 2 ? 1 + (lane == 3 && test ? 1 : 0) : 0;
        for (int n = knownLemmas; n > 0; n--) {
            Term first = new Variable(positions.getFirst());
            for (int i = 0; i < n; i++) first = Parametric.call(world.transform(), first);
            witness.add(wrap(world, context, shared, first, 0));
        }
        for (int i = 0; i <= middle; i++) {
            witness.add(wrap(world, context, shared, new Variable(positions.get(i)), 0));
            if (i > 0) add(premises, world, context, shared, positions.get(i - 1), positions.get(i), random);
        }
        // Every embedded proof-state has a plausible dead-end or detour. Its location is randomized.
        for (int j = 0; j < tail; j++) {
            int leaf = middle + 1 + j;
            int parent = j < middle ? j : random.nextInt(leaf);
            add(premises, world, context, shared, positions.get(parent), positions.get(leaf), random);
            if (j >= middle && random.nextBoolean()) {
                int other = middle + 1 + random.nextInt(j);
                if (leaf != other) add(premises, world, context, shared, positions.get(leaf), positions.get(other), random);
            }
        }
        Collections.shuffle(premises, random);
        var task = new CurriculumWorld.Task(group + "-" + index, group, sorts, List.copyOf(premises),
            new Equality(witness.getFirst(), witness.getLast()), test ? 8 : 7);
        world.context().validate(new Claim(task.statement(), null));
        return new Exercise(task, List.copyOf(witness), index);
    }

    private static void add(List<Equality> premises, World world, List<Integer> context, int shared,
                            int left, int right, Random random) {
        int depth = random.nextInt(context.size() + 1);
        Term a = wrap(world, context, shared, new Variable(left), depth);
        Term b = wrap(world, context, shared, new Variable(right), depth);
        var equation = random.nextBoolean() ? new Equality(a,b) : new Equality(b,a);
        if (!premises.contains(equation) && !premises.contains(new Equality(equation.right(), equation.left()))) premises.add(equation);
    }

    private static Term wrap(World world, List<Integer> context, int shared, Term term, int count) {
        for (int i = context.size() - 1; i >= count; i--) {
            int ctor = context.get(i);
            term = ctor == 1 ? new Constructor(world.carrier(), 1, List.of(term))
                : new Constructor(world.carrier(), 2, List.of(new Variable(shared), term));
        }
        return term;
    }

    static List<CurriculumWorld.Action> reference(Exercise exercise, CurriculumWorld world) {
        var current = world.initial(exercise.task());
        var actions = new ArrayList<CurriculumWorld.Action>();
        for (Term expected : exercise.witness().subList(1, exercise.witness().size())) {
            var step = world.offer(exercise.task(), current).stream().filter(a -> a.next().equals(expected)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Constructed path is outside the proof environment"));
            actions.add(step);
            current = world.advance(current, step);
        }
        return List.copyOf(actions);
    }

    private CurriculumGeneration() {}
}
