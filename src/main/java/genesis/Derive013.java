package genesis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.Typed.*;

/** Forward proof construction with partitioned paths and dependency branches. */
final class Derive013 {
    private static final List<Integer> SORTS = List.of(U, U, U, Mixed012.TYPE, U);
    record Candidate(Proposition goal, List<String> program, List<String> alternative, String family, int difficulty) {}
    private record Edge(Proposition premise, boolean swapped, boolean predicate) {}
    private record Path(Term left, Term right, List<Mixed012.Token> proof) {}

    static Candidate mixed(Random random, int difficulty, int mode) {
        int length = 2 + Math.min(difficulty / 2, 2);
        var path = new ArrayList<Term>();
        var edges = new ArrayList<Edge>();
        var slots = new ArrayList<>(List.of(0, 1, 2, 4));
        for (int i = 0; i <= length; i++) path.add(term(random, new Variable(slots.get(i % 4)), 1 + random.nextInt(2)));
        for (int i = 0; i < length; i++) {
            boolean reverse = random.nextBoolean();
            boolean predicate = random.nextInt(3) == 0;
            Term a = path.get(i + (reverse ? 1 : 0));
            Term b = path.get(i + (reverse ? 0 : 1));
            edges.add(new Edge(predicate ? new Constructive.Relation(Mixed012.PREDICATE, List.of(a, b)) : atom(a, b),
                reverse, predicate));
        }
        var order = new ArrayList<>(java.util.stream.IntStream.range(0, length).boxed().toList());
        Collections.shuffle(order, random);
        var facts = order.stream().map(i -> edges.get(i).premise()).toList();
        var segments = new ArrayList<Path>();
        for (int i = 0; i < length; i++) {
            var edge = edges.get(i);
            var proof = new ArrayList<Mixed012.Token>(List.of(Mixed012.Token.values()[order.indexOf(i)]));
            if (edge.predicate()) proof.add(Mixed012.Token.UNFOLD);
            if (edge.swapped()) proof.add(Mixed012.Token.SYM);
            segments.add(new Path(path.get(i), path.get(i + 1), proof));
        }
        Term pattern = context(random, true);
        boolean distribute = mode % 2 == 0;
        var active = distribute ? segments.stream().map(e -> lift(e, pattern)).toList() : segments;
        Path main = chain(active, 0, length, random);
        if (!distribute) main = lift(main, pattern);
        var body = (Proposition)atom(main.left(), main.right());
        var proof = new ArrayList<>(main.proof());
        var alternative = new ArrayList<Mixed012.Token>();
        String family = distribute ? "distributed-congruence" : "branching-chain";
        if (mode >= 8) {
            int split = 1 + random.nextInt(length - 1);
            var first = lift(chain(segments, 0, split, random), context(random, true));
            var second = lift(chain(segments, split, length, random), context(random, false));
            body = new Both(body, new Both(atom(first.left(), first.right()), atom(second.left(), second.right())));
            proof.addAll(first.proof());
            proof.addAll(second.proof());
            proof.add(Mixed012.Token.PAIR);
            proof.add(Mixed012.Token.PAIR);
            return new Candidate(close(body, facts), words(proof), List.of(), "partitioned-branching", difficulty);
        }
        switch (mode % 8) {
            case 0, 1 -> {
                // Assemble an alternate AST using the other distribution or a different associativity.
                var other = distribute ? lift(chain(segments, 0, length, random), pattern) :
                    chain(segments.stream().map(e -> lift(e, pattern)).toList(), 0, length, random);
                alternative.addAll(other.proof());
            }
            case 2, 3, 4 -> {
                int split = 1 + random.nextInt(length - 1);
                var second = chain(segments, 0, split, random);
                if (mode % 8 != 2) second = lift(second, context(random, false));
                body = new Both(body, atom(second.left(), second.right()));
                proof.addAll(second.proof());
                proof.add(Mixed012.Token.PAIR);
                family = "branching-conjunction";
            }
            case 5, 6, 7 -> {
                int split = 1 + random.nextInt(length - 1);
                var first = lift(chain(segments, 0, split, random), pattern);
                var second = lift(chain(segments, split, length, random), pattern);
                var slot = new Variable(SORTS.size());
                body = new Some(pattern instanceof Apply a && a.function() == Mixed012.UNARY ? U : Mixed012.TYPE,
                    new Both(atom(first.left(), slot), atom(slot, second.right())));
                proof = new ArrayList<>(first.proof());
                proof.addAll(second.proof());
                proof.add(Mixed012.Token.PAIR);
                Mixed012.emit(first.right(), proof, -1);
                proof.add(Mixed012.Token.WITNESS);
                family = "interior-witness";
            }
        }
        return new Candidate(close(body, facts), words(proof), words(alternative), family, difficulty);
    }

    private static Term term(Random r, Term input, int depth) {
        Term result = input;
        for (int i = 0; i < depth; i++) result = switch (r.nextInt(8)) {
            case 0 -> succ(result);
            case 1 -> new Apply(Mixed012.UNARY, List.of(new Constructor(Mixed012.TYPE, 0, List.of(result))));
            case 2 -> new Apply(Mixed012.UNARY, List.of(new Apply(Mixed012.BINARY, List.of(new Variable(3), result))));
            case 3 -> new Apply(Mixed012.UNARY, List.of(new Apply(Mixed012.TERNARY, List.of(new Variable(3), result, new Variable(4)))));
            case 4 -> new Apply(Mixed012.UNARY, List.of(new Apply(Mixed012.TERNARY, List.of(new Variable(3), new Variable(4), result))));
            case 5 -> new Apply(Mixed012.UNARY, List.of(new Constructor(Mixed012.TYPE, 1, List.of(
                new Constructor(Mixed012.TYPE, 0, List.of(result)), new Variable(4)))));
            default -> result;
        };
        return result;
    }

    private static Term context(Random random, boolean includeAuxiliary) {
        var hole = new Variable(SORTS.size());
        var other = random.nextBoolean() ? new Variable(4) : zero();
        Term t = random.nextBoolean() ? new Apply(Mixed012.TERNARY, List.of(new Variable(3), hole, other)) :
            new Apply(Mixed012.TERNARY, List.of(new Variable(3), other, hole));
        if (includeAuxiliary && random.nextBoolean()) t = new Apply(Mixed012.BINARY, List.of(t, new Variable(4)));
        return random.nextBoolean() ? t : new Apply(Mixed012.UNARY, List.of(t));
    }

    private static Path lift(Path source, Term pattern) {
        var program = new ArrayList<>(source.proof());
        Mixed012.emit(pattern, program, SORTS.size());
        program.add(Mixed012.Token.CONGR);
        return new Path(substitute(pattern, Map.of(SORTS.size(), source.left())),
            substitute(pattern, Map.of(SORTS.size(), source.right())), program);
    }

    private static Path chain(List<Path> edges, int start, int end, Random random) {
        if (end == start + 1) return edges.get(start);
        int middle = start + 1 + random.nextInt(end - start - 1);
        var a = chain(edges, start, middle, random);
        var b = chain(edges, middle, end, random);
        var program = new ArrayList<>(a.proof());
        program.addAll(b.proof());
        program.add(Mixed012.Token.CHAIN);
        return new Path(a.left(), b.right(), program);
    }

    private static Proposition close(Proposition goal, List<Proposition> premises) {
        for (int i = premises.size() - 1; i >= 0; i--) goal = new Implies(premises.get(i), goal);
        return Constructive.close(SORTS, goal);
    }

    private static List<String> words(List<Mixed012.Token> program) {
        return program.stream().map(t -> "M_" + t.name()).toList();
    }

    static Candidate fold(ProofFirst09.World world, Random random, int difficulty, int mode) {
        if (mode % 8 == 3 || mode % 8 == 4) {
            var derivation = ProofFirst09.generate(random, world, mode % 8 == 3 ? 5 : 4);
            return new Candidate(derivation.derivation().goal(), derivation.derivation().program().stream().map(t -> "F_" + t.name()).toList(),
                List.of(), derivation.family(), difficulty);
        }
        var first = instance(world, random, difficulty, 0);
        if (mode % 8 == 0) return new Candidate(new All(U, first.goal()), tokens(ProofProgram09.Token.ALL, first.tokens()),
            List.of(), "recursive-instantiation", difficulty);
        var second = instance(world, random, difficulty, 1);
        var proof = new ArrayList<>(List.of(ProofProgram09.Token.ALL, ProofProgram09.Token.ALL, ProofProgram09.Token.PAIR));
        proof.addAll(first.tokens());
        proof.addAll(second.tokens());
        return new Candidate(new All(U, new All(U, new Both(first.goal(), second.goal()))),
            proof.stream().map(t -> "F_" + t.name()).toList(), List.of(), "branching-theorem-instances", difficulty);
    }

    private record Instance(Proposition goal, List<ProofProgram09.Token> tokens) {}

    private static Instance instance(ProofFirst09.World world, Random rng, int difficulty, int slot) {
        Term t = new Variable(slot);
        for (int i = 0, steps = 1 + rng.nextInt(2 + difficulty); i < steps; i++) {
            t = switch (rng.nextInt(4)) {
                case 0 -> succ(t);
                case 1 -> new Apply(901000, List.of(t));
                case 2 -> new Apply(901001, List.of(t, Grounded011.wrap(zero(), rng.nextInt(4))));
                default -> new Apply(901001, List.of(Grounded011.wrap(zero(), rng.nextInt(4)), t));
            };
        }
        var left = new Apply(901000, List.of(t));
        var right = Grounded011.wrap(new Apply(901001, List.of(t, zero())), world.offset());
        boolean reverse = rng.nextBoolean();
        var program = new ArrayList<ProofProgram09.Token>();
        if (reverse) program.add(ProofProgram09.Token.SYM);
        program.addAll(List.of(ProofProgram09.Token.THEOREM, ProofProgram09.Token.I0));
        program.addAll(encode(t, List.of(901000, 901001), -1));
        return new Instance(reverse ? atom(right, left) : atom(left, right), program);
    }

    private static List<String> tokens(ProofProgram09.Token head, List<ProofProgram09.Token> rest) {
        var result = new ArrayList<String>(List.of("F_" + head.name()));
        result.addAll(rest.stream().map(t -> "F_" + t.name()).toList());
        return List.copyOf(result);
    }

    private Derive013() {}
}
