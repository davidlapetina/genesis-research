package genesis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.ProofProgram09.Token.*;

/** Typed frontier recipes. Difficulty is calibrated from frozen outcomes, as motivated by Dong and Ma (2025). */
final class Curriculum092 {
    enum Family { SCOPED, REUSE, INDUCTION, LONG_CHAIN, THEOREM_REWRITE }
    private static final List<Integer> OP_IDS = List.of(901000, 901001);

    static ProofFirst09.Candidate generate(Random rng, ProofFirst09.World world, Family family) {
        return switch (family) {
            case SCOPED -> ProofFirst09.generate(rng, world, 2);
            case REUSE -> ProofFirst09.generate(rng, world, 3);
            case INDUCTION -> ProofFirst09.generate(rng, world, 5);
            case LONG_CHAIN -> chain(rng);
            case THEOREM_REWRITE -> rewrite(rng, world);
        };
    }

    private static ProofFirst09.Candidate chain(Random rng) {
        int count = 4;
        var order = new ArrayList<>(List.of(0, 1, 2, 3));
        Collections.shuffle(order, rng);
        var terms = order.stream().map(i -> (Typed.Term)ProofFirst09.wrap(new Typed.Variable(i), rng.nextInt(4))).toList();
        var assumptions = new ArrayList<Proposition>();
        var edges = new ArrayList<List<Token>>();
        for (int i = 0; i < count - 1; i++) {
            boolean reverse = rng.nextBoolean();
            assumptions.add(reverse ? atom(terms.get(i + 1), terms.get(i)) : atom(terms.get(i), terms.get(i + 1)));
            edges.add(reverse ? List.of(SYM, LOCAL, Token.index(i)) : List.of(LOCAL, Token.index(i)));
        }
        var body = new ArrayList<Token>();
        int depth = rng.nextInt(4);
        if (depth > 0) {
            body.add(CONGR);
            body.addAll(term(ProofFirst09.wrap(new Typed.Variable(count), depth), count));
        }
        for (int i = 0; i < edges.size() - 1; i++) {
            body.add(TRANS);
            body.addAll(term(terms.get(i + 1), -1));
            body.addAll(edges.get(i));
        }
        body.addAll(edges.getLast());
        return close(4, assumptions, atom(ProofFirst09.wrap(terms.getFirst(), depth),
            ProofFirst09.wrap(terms.getLast(), depth)), body, 4, "four-variable-chain");
    }

    private static ProofFirst09.Candidate rewrite(Random rng, ProofFirst09.World world) {
        var a = new Typed.Variable(0);
        var b = new Typed.Variable(1);
        int shift = rng.nextInt(4);
        var left = ProofFirst09.wrap(a, shift);
        var right = ProofFirst09.wrap(b, shift);
        var from = new Typed.Apply(OP_IDS.getFirst(), List.of(left));
        var template = ProofFirst09.wrap(new Typed.Apply(OP_IDS.getLast(), List.of(
            ProofFirst09.wrap(new Typed.Variable(2), shift), zero())), world.offset());
        var middle = Typed.substitute(template, Map.of(2, a));
        var destination = Typed.substitute(template, Map.of(2, b));
        boolean reverse = rng.nextBoolean();
        var proof = new ArrayList<Token>();
        proof.add(TRANS);
        proof.addAll(term(middle, -1));
        proof.addAll(List.of(THEOREM, I0));
        proof.addAll(term(left, -1));
        proof.add(CONGR);
        proof.addAll(term(template, 2));
        if (reverse) proof.add(SYM);
        proof.addAll(List.of(LOCAL, I0));
        return close(2, List.of(reverse ? atom(b, a) : atom(a, b)), atom(from, destination), proof,
            4, "instantiate-then-rewrite");
    }

    static Proposition unplanted(Random rng, Context context, int index) {
        if (index % 2 == 0) return ProofFirst09.unplanted(rng);
        var statement = (All)context.theorems().getFirst();
        var equality = ((Atom)statement.body()).equality();
        var left = equality.left();
        var right = equality.right();
        int slot = rng.nextBoolean() ? 0 : 1;
        var term = slot == 0 ? left : right;
        var replacement = mutate(term, rng, 0);
        return new All(statement.sort(), slot == 0 ? atom(replacement, right) : atom(left, replacement));
    }

    private static Typed.Term mutate(Typed.Term term, Random random, int depth) {
        var children = Typed.children(term);
        if (children.isEmpty() || depth >= 3 || random.nextInt(4) == 0) {
            return switch (random.nextInt(3)) {
                case 0 -> succ(term);
                case 1 -> children.isEmpty() ? zero() : children.getFirst();
                default -> new Typed.Apply(OP_IDS.getFirst(), List.of(term));
            };
        }
        int slot = random.nextInt(children.size());
        var edited = new ArrayList<>(children);
        edited.set(slot, mutate(children.get(slot), random, depth + 1));
        return Typed.withChildren(term, edited);
    }

    static TypedProofSearch.Finite finite(Proposition statement, Context context) {
        var vars = new ArrayList<Integer>();
        var assumptions = new ArrayList<Typed.Equality>();
        while (statement instanceof All all) {
            vars.add(all.sort());
            statement = all.body();
        }
        while (statement instanceof Implies implication && implication.premise() instanceof Atom atom) {
            assumptions.add(atom.equality());
            statement = implication.conclusion();
        }
        if (!(statement instanceof Atom atom)) return new TypedProofSearch.Finite(0, null);
        long deadline = System.nanoTime() + 100_000_000L;
        return TypedProofSearch.finite(new Typed.Statement(vars, atom.equality(), assumptions, 0), context.typed(),
            () -> System.nanoTime() > deadline);
    }

    private static ProofFirst09.Candidate close(int n, List<Proposition> assumptions, Proposition goal, List<Token> proof,
                                                int level, String family) {
        var program = new ArrayList<>(Collections.nCopies(n, ALL));
        program.addAll(Collections.nCopies(assumptions.size(), ASSUME));
        program.addAll(proof);
        for (int i = assumptions.size() - 1; i >= 0; i--) goal = new Implies(assumptions.get(i), goal);
        return new ProofFirst09.Candidate(level, family,
            new ProofFirst09.Derivation(Constructive.close(Collections.nCopies(n, Typed.U), goal), List.copyOf(program)), null);
    }

    private static List<Token> term(Typed.Term term, int hole) { return encode(term, OP_IDS, hole); }
    private Curriculum092() {}
}
