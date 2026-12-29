package genesis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Constructive.*;
import static genesis.Grounded011.chain;
import static genesis.Grounded011.equality;
import static genesis.Grounded011.local;
import static genesis.Grounded011.symmetric;
import static genesis.Grounded011.witness;
import static genesis.Grounded011.wrap;
import static genesis.ProofProgram09.atom;
import static genesis.ProofProgram09.succ;
import static genesis.ProofProgram09.zero;
import static genesis.Typed.*;

/** Certificate-producing mixed-sort stack programs over conservative declarations. */
final class Mixed012 {
    static final int TYPE = 1_220_000, UNARY = TYPE + 1, BINARY = TYPE + 2, TERNARY = TYPE + 3,
        PREDICATE = TYPE + 4, COMBINE = TYPE + 5;
    private static final List<Integer> SORTS = List.of(U, U, U, TYPE, U);
    enum Token { H0, H1, H2, H3, V0, V1, V2, V3, V4, Z, S, C0, C1, F0, F1, F2, HOLE_U, HOLE_T,
        UNFOLD, SYM, CHAIN, CONGR, REFL, PAIR, WITNESS }
    record World(List<Concept.Proposal> declarations, List<Integer> offsets) {}
    record Example(String mechanism, Proposition goal, List<String> program) {}
    record Inspection(boolean invalid, Certificate proof, List<Proposition> established, List<Integer> operandSorts) {}
    private record Fact(Proposition goal, Certificate proof) {}
    private record Expression(Term term, int sort, int hole) {}
    private record Open(List<Integer> sorts, List<Proposition> premises, Proposition goal) {}

    static World world(int index) {
        int base = index % 4;
        int growth = index / 4 % 4;
        int partner = index / 16 % 4;
        var data = new Concept.Proposal(TYPE, new Typed.Data(List.of(List.of(U), List.of(SELF, U))), List.of());
        var combination = new Concept.Proposal(COMBINE, new Operation(List.of(U, U), U,
            List.of(List.of(), List.of(U)), List.of(new Variable(1), succ(new Variable(3))), null), List.of());
        var unary = new Concept.Proposal(UNARY, new Operation(List.of(TYPE), U,
            List.of(List.of(U), List.of(TYPE, U)), List.of(wrap(new Variable(1), base),
                wrap(new Apply(COMBINE, List.of(new Variable(3), new Variable(2))), growth + 1)), null), List.of());
        var binary = new Concept.Proposal(BINARY, new Operation(List.of(TYPE, U), TYPE, List.of(), List.of(),
            node(new Variable(0), wrap(new Variable(1), partner))), List.of());
        var ternary = new Concept.Proposal(TERNARY, new Operation(List.of(TYPE, U, U), TYPE, List.of(), List.of(),
            new Apply(BINARY, List.of(node(new Variable(0), new Variable(1)), new Variable(2)))), List.of());
        var predicate = new Concept.Proposal(PREDICATE, new Constructive.Definition(List.of(U, U),
            atom(new Variable(0), new Variable(1))), List.of());
        return new World(List.of(data, combination, unary, binary, ternary, predicate), List.of(base, growth, partner));
    }

    private static Term node(Term t, Term u) { return new Constructor(TYPE, 1, List.of(t, u)); }

    static Example derive(World world, Random rng, int draw) {
        var path = new ArrayList<Term>();
        for (int i = 0; i < 3; i++) path.add(sampleU(rng, i, 1 + rng.nextInt(3)));
        var premises = new ArrayList<Proposition>();
        var recipes = new ArrayList<List<Token>>();
        for (int i = 0; i < 2; i++) {
            var a = path.get(i);
            var b = path.get(i + 1);
            boolean reverse = rng.nextBoolean();
            boolean predicate = (draw + i) % 4 == 0;
            var first = reverse ? b : a;
            var second = reverse ? a : b;
            premises.add(predicate ? new Constructive.Relation(PREDICATE, List.of(first, second)) : atom(first, second));
            var proof = new ArrayList<>(List.of(Token.values()[i]));
            if (predicate) proof.add(Token.UNFOLD);
            if (reverse) proof.add(Token.SYM);
            recipes.add(proof);
        }
        // Predicate unfolding supplies an equality by conversion to its unwrapped arguments.
        boolean swap = rng.nextBoolean();
        if (swap) {
            Collections.swap(premises, 0, 1);
            recipes.get(0).set(0, Token.H1);
            recipes.get(1).set(0, Token.H0);
        }
        var chain = new ArrayList<Token>(recipes.getFirst());
        chain.addAll(recipes.getLast());
        chain.add(Token.CHAIN);
        Term hole = new Variable(SORTS.size());
        var ctx = context(rng, hole, draw);
        Term a = substitute(ctx, Map.of(SORTS.size(), path.getFirst()));
        Term b = substitute(ctx, Map.of(SORTS.size(), path.getLast()));
        var lifted = new ArrayList<>(chain);
        emit(ctx, lifted, SORTS.size());
        lifted.add(Token.CONGR);
        Proposition conclusion = atom(a, b);
        var program = new ArrayList<Token>();
        String mechanism;
        if (draw % 5 == 0) {
            int sort = new Scope(world.declarations()).typed.type(a, SORTS);
            var w = new Variable(SORTS.size());
            conclusion = new Some(sort, new Both(atom(w, a), atom(w, b)));
            emit(a, program, -1);
            program.add(Token.REFL);
            program.addAll(lifted);
            program.add(Token.PAIR);
            emit(a, program, -1);
            program.add(Token.WITNESS);
            mechanism = "mixed-witness";
        } else if (draw % 5 == 1) {
            conclusion = new Both(conclusion, atom(path.getFirst(), path.getLast()));
            program.addAll(lifted);
            program.addAll(chain);
            program.add(Token.PAIR);
            mechanism = "mixed-pair";
        } else {
            program.addAll(lifted);
            mechanism = premises.stream().anyMatch(Constructive.Relation.class::isInstance) ? "mixed-predicate" : "mixed-congruence";
        }
        Proposition goal = conclusion;
        for (int i = premises.size() - 1; i >= 0; i--) goal = new Implies(premises.get(i), goal);
        return new Example(mechanism, Constructive.close(SORTS, goal), program.stream().map(t -> "M_" + t.name()).toList());
    }

    private static Term sampleU(Random rng, int slot, int choices) {
        Term result = new Variable(slot);
        for (int i = 0; i < choices; i++) {
            result = switch (rng.nextInt(5)) {
                case 0 -> succ(result);
                case 1 -> new Apply(UNARY, List.of(new Constructor(TYPE, 0, List.of(result))));
                case 2 -> new Apply(UNARY, List.of(node(new Variable(3), result)));
                case 3 -> new Apply(UNARY, List.of(new Apply(BINARY, List.of(new Constructor(TYPE, 0, List.of(result)), new Variable(4)))));
                default -> result;
            };
        }
        return result;
    }

    private static Term context(Random rng, Term hole, int draw) {
        Term t = draw % 2 == 0 ? new Apply(TERNARY, List.of(new Variable(3), hole, new Variable(4))) :
            new Apply(TERNARY, List.of(new Variable(3), new Variable(4), hole));
        if (rng.nextBoolean()) t = new Apply(BINARY, List.of(t, rng.nextBoolean() ? new Variable(4) : hole));
        return draw % 3 == 0 ? new Apply(UNARY, List.of(t)) : t;
    }

    static Proposition conjecture(World world, Random random, int index) {
        var premises = List.of(atom(sampleU(random, random.nextInt(3), 2), sampleU(random, random.nextInt(3), 2)),
            atom(sampleU(random, random.nextInt(3), 2), sampleU(random, random.nextInt(3), 2)));
        var body = atom(context(random, sampleU(random, random.nextInt(3), 2), index),
            context(random, sampleU(random, random.nextInt(3), 2), index));
        return Constructive.close(SORTS, new Implies(premises.get(0), new Implies(premises.get(1), body)));
    }

    static void emit(Term term, List<Token> tokens, int hole) {
        for (var child : children(term)) emit(child, tokens, hole);
        tokens.add(switch (term) {
            case Variable v -> v.index() == hole ? Token.HOLE_U : Token.values()[Token.V0.ordinal() + v.index()];
            case Constructor c -> c.sort() == U ? (c.ordinal() == 0 ? Token.Z : Token.S) : (c.ordinal() == 0 ? Token.C0 : Token.C1);
            case Apply f -> Token.values()[Token.F0.ordinal() + f.function() - UNARY];
        });
    }

    static Certificate compile(List<Concept.Proposal> declarations, Proposition goal, List<String> tokens) {
        return inspect(declarations, goal, tokens).proof();
    }

    static Inspection inspect(List<Concept.Proposal> declarations, Proposition goal, List<String> tokens) {
        var opened = open(goal);
        var typed = new Scope(declarations).typed;
        var expressions = new ArrayList<Expression>();
        var facts = new ArrayList<Fact>();
        int holeSlot = opened.sorts().size();
        if (tokens.size() > 150) return new Inspection(true, null, List.of(), List.of());
        try {
            for (String value : tokens) {
                if (!value.startsWith("M_")) return new Inspection(true, null, List.of(), List.of());
                var token = Token.valueOf(value.substring(2));
                switch (token) {
                    case H0, H1, H2, H3 -> {
                        int index = token.ordinal() - Token.H0.ordinal();
                        facts.add(new Fact(opened.premises().get(index), local(index)));
                    }
                    case V0, V1, V2, V3, V4 -> {
                        int index = token.ordinal() - Token.V0.ordinal();
                        expressions.add(new Expression(new Variable(index), opened.sorts().get(index), -1));
                    }
                    case Z -> expressions.add(new Expression(zero(), U, -1));
                    case HOLE_U, HOLE_T -> {
                        int sort = token == Token.HOLE_U ? U : TYPE;
                        expressions.add(new Expression(new Variable(holeSlot), sort, sort));
                    }
                    case S -> build(expressions, List.of(U), U, a -> succ(a.getFirst()));
                    case C0 -> build(expressions, List.of(U), TYPE, a -> new Constructor(TYPE, 0, a));
                    case C1 -> build(expressions, List.of(TYPE, U), TYPE, a -> new Constructor(TYPE, 1, a));
                    case F0, F1, F2 -> {
                        int id = UNARY + token.ordinal() - Token.F0.ordinal();
                        var op = typed.operations.get(id);
                        build(expressions, op.inputs(), op.output(), a -> new Apply(id, a));
                    }
                    case UNFOLD -> {
                        var fact = facts.removeLast();
                        var rel = (Constructive.Relation)fact.goal();
                        require(rel.id() == PREDICATE);
                        var eq = atom(rel.arguments().get(0), rel.arguments().get(1));
                        var definition = (Constructive.Definition)declarations.stream().filter(d -> d.id() == rel.id()).findFirst().orElseThrow().shape();
                        require(definition.body().equals(atom(new Variable(0), new Variable(1))));
                        facts.add(new Fact(eq, fact.proof()));
                    }
                    case SYM -> {
                        var fact = facts.removeLast();
                        var eq = ((Atom)fact.goal()).equality();
                        facts.add(new Fact(atom(eq.right(), eq.left()), symmetric(fact.proof())));
                    }
                    case CHAIN -> {
                        var right = facts.removeLast();
                        var left = facts.removeLast();
                        var a = ((Atom)left.goal()).equality();
                        var b = ((Atom)right.goal()).equality();
                        require(a.right().equals(b.left()));
                        facts.add(new Fact(atom(a.left(), b.right()), chain(left.proof(), right.proof())));
                    }
                    case CONGR -> {
                        var template = expressions.removeLast();
                        var inner = facts.removeLast();
                        var eq = ((Atom)inner.goal()).equality();
                        int sort = typed.type(eq.left(), opened.sorts());
                        require(template.hole() == sort);
                        var proof = equality(new Congruence(sort, holeSlot, template.term(), new Hypothesis(0)), inner.proof());
                        facts.add(new Fact(atom(substitute(template.term(), Map.of(holeSlot, eq.left())),
                            substitute(template.term(), Map.of(holeSlot, eq.right()))), proof));
                    }
                    case REFL -> {
                        var t = expressions.removeLast();
                        require(t.hole() == -1);
                        facts.add(new Fact(atom(t.term(), t.term()), equality(new Convert(new Equality(t.term(), t.term())))));
                    }
                    case PAIR -> {
                        var b = facts.removeLast();
                        var a = facts.removeLast();
                        facts.add(new Fact(new Both(a.goal(), b.goal()), Certificate.step(Rule.CONJUNCTION, 0, 0, 0, a.proof(), b.proof())));
                    }
                    case WITNESS -> {
                        var term = expressions.removeLast();
                        var inner = facts.removeLast();
                        var some = (Some)opened.goal();
                        require(term.hole() == -1 && term.sort() == some.sort() &&
                            instantiate(some.body(), holeSlot, term.term()).equals(inner.goal()));
                        facts.add(new Fact(some, witness(term.term(), inner.proof())));
                    }
                }
            }
            Certificate done = facts.size() == 1 && expressions.isEmpty() && facts.getFirst().goal().equals(opened.goal()) ?
                Grounded011.close(facts.getFirst().proof(), opened.sorts().size(), opened.premises().size()) : null;
            return new Inspection(false, done, facts.stream().map(Fact::goal).toList(),
                expressions.stream().map(Expression::sort).toList());
        } catch (IllegalArgumentException | ClassCastException | java.util.NoSuchElementException | IndexOutOfBoundsException error) {
            return new Inspection(true, null, List.of(), List.of());
        }
    }

    private static Open open(Proposition goal) {
        var sorts = new ArrayList<Integer>();
        var assumptions = new ArrayList<Proposition>();
        while (goal instanceof All all) { sorts.add(all.sort()); goal = all.body(); }
        while (goal instanceof Implies assumption) { assumptions.add(assumption.premise()); goal = assumption.conclusion(); }
        return new Open(sorts, assumptions, goal);
    }

    private static void build(List<Expression> stack, List<Integer> sorts, int output,
                              java.util.function.Function<List<Term>,Term> build) {
        int hole = -1;
        var args = new ArrayList<Term>();
        for (int i = sorts.size() - 1; i >= 0; i--) {
            var item = stack.removeLast();
            require(item.sort() == sorts.get(i));
            if (item.hole() >= 0) {
                require(hole == -1 || hole == item.hole());
                hole = item.hole();
            }
            args.addFirst(item.term());
        }
        stack.add(new Expression(build.apply(args), output, hole));
    }

    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid scoped proof operand");
    }

    private Mixed012() {}
}
