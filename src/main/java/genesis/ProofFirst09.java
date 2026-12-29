package genesis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.ProofProgram09.Token.*;
import static genesis.Typed.*;

/** Forward proof construction. Wang and Deng (2020), §4.1, and Trinh et al. (2024), Fig. 3,
 * motivate synthesizing supervision from premise-to-conclusion inference. */
final class ProofFirst09 {
    record Derivation(Proposition goal, List<Token> program) {}
    record Candidate(int level, String family, Derivation derivation, Term witness) {}
    record World(List<Concept.Proposal> definitions, Derivation lemma, int offset, int increment, int base) {}
    private record Fact(Atom result, List<Token> proof) {}

    static World world(long seed) {
        var random = new Random(seed);
        int base = random.nextInt(4);
        int offset = 1 + random.nextInt(4);
        int increment = 1 + random.nextInt(3);
        var ops = List.of(operation(901000, base + offset, increment, false), operation(901001, base, increment, true));
        var world = new World(ops, null, offset, increment, base);
        return new World(ops, induction(world, offset, new Variable(0)), offset, increment, base);
    }

    private static Concept.Proposal operation(int id, int base, int increment, boolean seeded) {
        var sorts = seeded ? List.of(U, U) : List.of(U);
        var seed = seeded ? new Variable(1) : zero();
        var recursiveResult = new Variable(sorts.size() + 1);
        return new Concept.Proposal(id, new Operation(sorts, U, List.of(List.of(), List.of(U)),
            List.of(wrap(seed, base), wrap(recursiveResult, increment)), null), List.of());
    }

    private static Derivation induction(World world, int offset, Term variable) {
        var left = call(0, variable);
        var right = wrap(call(1, variable), offset);
        var stepLeft = wrap(left, world.increment());
        var stepRight = wrap(right, world.increment());
        var proof = new ArrayList<>(List.of(INDUCT, REFL, CONVERT));
        proof.addAll(term(stepLeft, -1));
        proof.addAll(term(stepRight, -1));
        proof.addAll(tokens(CONGR, term(wrap(new Variable(1), world.increment()), 1), List.of(LOCAL, I0)));
        return new Derivation(new All(U, atom(left, right)), tokens(ALL, proof));
    }

    static Candidate generate(Random rng, World world, int level) {
        if (level == 3) return reuse(rng, world);
        if (level == 4) return constructWitness(rng, world);
        if (level == 5) return combine(rng, world);

        int variables = level == 1 ? 2 : 3;
        var positions = new ArrayList<>(List.of(0, 1, 2).subList(0, variables));
        Collections.shuffle(positions, rng);
        var a = wrap(new Variable(positions.get(0)), rng.nextInt(3));
        var b = wrap(new Variable(positions.get(1)), rng.nextInt(3));
        var assumptions = new ArrayList<Proposition>();
        Fact fact;
        String family;
        if (level == 1) {
            var equation = atom(a, b);
            assumptions.add(equation);
            var input = new Fact(equation, List.of(LOCAL, I0));
            boolean flip = rng.nextBoolean();
            fact = flip ? symmetric(input) : lift(input, rng.nextInt(1, 5), variables);
            family = flip ? "scoped-symmetry" : "scoped-congruence";
        } else {
            var c = wrap(new Variable(positions.get(2)), rng.nextInt(3));
            var first = atom(a, b);
            var second = atom(b, c);
            boolean reversible = rng.nextBoolean();
            boolean swap = rng.nextBoolean();
            var oriented = reversible ? atom(b, a) : first;
            int mode = rng.nextInt(3);
            List<Token> prefix = List.of();
            Fact lhs;
            Fact rhs;
            switch (mode) {
                case 0 -> {
                    assumptions.addAll(swap ? List.of(second, oriented) : List.of(oriented, second));
                    lhs = new Fact(oriented, List.of(LOCAL, Token.index(swap ? 1 : 0)));
                    rhs = new Fact(second, List.of(LOCAL, Token.index(swap ? 0 : 1)));
                    family = "equality-chain";
                }
                case 1 -> {
                    assumptions.add(swap ? new Both(second, oriented) : new Both(oriented, second));
                    lhs = new Fact(oriented, List.of(LOCAL, Token.index(swap ? 2 : 1)));
                    rhs = new Fact(second, List.of(LOCAL, Token.index(swap ? 1 : 2)));
                    prefix = List.of(SPLIT, I0);
                    family = "conjunction-chain";
                }
                default -> {
                    assumptions.addAll(List.of(oriented, new Implies(oriented, second)));
                    lhs = new Fact(oriented, List.of(LOCAL, I0));
                    rhs = new Fact(second, List.of(APPLY, I1, LOCAL, I0));
                    family = "application-chain";
                }
            }
            if (reversible) lhs = symmetric(lhs);
            fact = chain(lhs, rhs);
            if (rng.nextBoolean()) fact = lift(fact, rng.nextInt(1, 4), variables);
            return new Candidate(level, family, close(variables, assumptions, fact.result(),
                concat(prefix, fact.proof())), null);
        }
        return new Candidate(level, family, close(variables, assumptions, fact.result(), fact.proof()), null);
    }

    private static Candidate constructWitness(Random rng, World world) {
        boolean reverse = rng.nextBoolean();
        var left = new Variable(reverse ? 1 : 0);
        var right = new Variable(reverse ? 0 : 1);
        var premise = atom(left, right);
        int height = rng.nextInt(2, 5);
        var witness = wrap(zero(), height);
        int growth = world.base() + height * world.increment();
        int argumentShift = rng.nextInt(3);
        int seedShift = rng.nextInt(3);

        // First derive the equality over the two symbolic seeds by congruence, then
        // change its left side by definition and abstract the constructed fold input.
        var openSeed = wrap(new Variable(2), seedShift);
        var leftSeed = seeded(wrap(left, argumentShift), openSeed);
        var rightSeed = seeded(wrap(right, argumentShift), openSeed);
        var normalizedLeft = wrap(leftSeed, growth);
        var normalizedRight = wrap(rightSeed, growth);
        var congruence = wrap(seeded(wrap(new Variable(3), argumentShift), openSeed), growth);
        var proof = tokens(EXISTS, term(witness, -1), List.of(ALL, CONVERT),
            term(normalizedLeft, -1), term(normalizedRight, -1),
            tokens(CONGR, term(congruence, 3), List.of(LOCAL, I0)));

        var boundSeed = wrap(new Variable(3), seedShift);
        var payloadLeft = seeded(wrap(left, argumentShift), boundSeed);
        var payloadRight = seeded(wrap(right, argumentShift), boundSeed);
        var body = new All(U, atom(seeded(new Variable(2), payloadLeft), wrap(payloadRight, growth)));
        return new Candidate(4, "fold-witness-and-rewrite",
            close(2, List.of(premise), new Some(U, body), proof), witness);
    }

    private static Candidate reuse(Random rng, World world) {
        var variable = new Variable(0);
        var argument = wrap(variable, rng.nextInt(5));
        var fact = new Fact(atom(call(0, argument), wrap(call(1, argument), world.offset())),
            tokens(THEOREM, List.of(I0), term(argument, -1)));
        int lift = 1 + rng.nextInt(5);
        var derived = lift(fact, lift, 1);
        boolean reverse = rng.nextBoolean();
        if (reverse) derived = symmetric(derived);
        return new Candidate(3, "theorem-congruence", close(1, List.of(), derived.result(), derived.proof()), null);
    }

    private static Candidate combine(Random rng, World world) {
        // Construct a recursor certificate for a lifted equation over the lineage folds.
        // A separate branch composes with the previously verified lemma.
        var parameter = new Variable(0);
        var variable = new Variable(1);
        int shift = 1 + rng.nextInt(5);
        boolean reverse = rng.nextBoolean();
        var left = wrap(call(0, variable), shift);
        var right = wrap(call(1, variable), shift + world.offset());
        var equality = atom(left, right);
        var argument = wrap(parameter, rng.nextInt(5));
        var reused = new Fact(atom(call(0, argument), wrap(call(1, argument), world.offset())),
            tokens(THEOREM, List.of(I0), term(argument, -1)));
        if (reverse) reused = symmetric(reused);
        var stepLeft = wrap(left, world.increment());
        var stepRight = wrap(right, world.increment());
        var induction = tokens(INDUCT, List.of(REFL, CONVERT), term(stepLeft, -1), term(stepRight, -1),
            tokens(CONGR, term(wrap(new Variable(2), world.increment()), 2), List.of(LOCAL, I0)));
        var target = new Both(new All(U, equality), reused.result());
        var program = tokens(PAIR, tokens(ALL, induction), reused.proof());
        return new Candidate(5, "recursor-and-reuse", close(1, List.of(), target, program), null);
    }

    static Proposition unplanted(Random rng) {
        var vars = List.of(new Variable(0), new Variable(1), new Variable(2));
        var terms = new ArrayList<Term>();
        for (int i = 0; i < 6; i++) {
            var term = wrap(vars.get(rng.nextInt(vars.size())), rng.nextInt(4));
            if (rng.nextBoolean()) term = call(rng.nextInt(2), term);
            terms.add(term);
        }
        var goal = new Implies(atom(terms.get(0), terms.get(1)),
            new Implies(atom(terms.get(2), terms.get(3)), atom(terms.get(4), terms.get(5))));
        return Constructive.close(List.of(U, U, U), goal);
    }

    private static Fact symmetric(Fact input) {
        var eq = input.result().equality();
        return new Fact(atom(eq.right(), eq.left()), tokens(SYM, input.proof()));
    }

    private static Fact lift(Fact input, int distance, int variables) {
        var eq = input.result().equality();
        var shape = wrap(new Variable(variables), distance);
        return new Fact(atom(wrap(eq.left(), distance), wrap(eq.right(), distance)),
            tokens(CONGR, term(shape, variables), input.proof()));
    }

    private static Fact chain(Fact first, Fact second) {
        var a = first.result().equality();
        var b = second.result().equality();
        if (!a.right().equals(b.left())) throw new IllegalArgumentException("Unmatched inference premises");
        return new Fact(atom(a.left(), b.right()), tokens(TRANS, term(a.right(), -1), first.proof(), second.proof()));
    }

    private static Derivation close(int variables, List<Proposition> assumptions, Proposition conclusion, List<Token> body) {
        var proof = new ArrayList<Token>(Collections.nCopies(variables, ALL));
        proof.addAll(Collections.nCopies(assumptions.size(), ASSUME));
        proof.addAll(body);
        for (int i = assumptions.size() - 1; i >= 0; i--) conclusion = new Implies(assumptions.get(i), conclusion);
        return new Derivation(Constructive.close(Collections.nCopies(variables, U), conclusion), List.copyOf(proof));
    }

    private static Term call(int index, Term argument) {
        return index == 0 ? new Apply(901000, List.of(argument)) : seeded(argument, zero());
    }
    private static Term seeded(Term argument, Term seed) { return new Apply(901001, List.of(argument, seed)); }
    static Term wrap(Term term, int count) {
        for (int i = 0; i < count; i++) term = succ(term);
        return term;
    }
    private static List<Token> term(Term term, int hole) { return encode(term, List.of(901000, 901001), hole); }
    @SafeVarargs
    private static List<Token> tokens(Token head, List<Token>... rest) {
        var result = new ArrayList<Token>();
        result.add(head);
        for (var part : rest) result.addAll(part);
        return result;
    }
    @SafeVarargs
    private static List<Token> concat(List<Token>... parts) {
        var result = new ArrayList<Token>();
        for (var part : parts) result.addAll(part);
        return result;
    }

    private ProofFirst09() {}
}
