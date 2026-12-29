package genesis;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Explicit typed proof programs. Constrained generation follows Poesia et al. (2024), §3. */
final class ProofProgram09 {
    static final int WIDTH = 512;
    static final int LIMIT = 96;

    enum Token {
        ALL, ASSUME, PAIR, EXISTS, LOCAL, APPLY, SPLIT, THEOREM, REFL, SYM, TRANS, CONGR, CONVERT, INDUCT,
        ZERO, SUCC, OP0, OP1, HOLE,
        I0, I1, I2, I3, I4, I5, I6, I7;

        static Token index(int index) { return values()[I0.ordinal() + index]; }
    }

    record Context(Typed.Context typed, List<Integer> operations, List<Integer> theoremIds,
                   List<Proposition> theorems) {
        Context(List<Concept.Proposal> prefix) {
            this(new Typed.Context(prefix),
                prefix.stream().filter(p -> p.shape() instanceof Operation).map(Concept.Proposal::id).toList(),
                prefix.stream().filter(p -> p.shape() instanceof Theorem).map(Concept.Proposal::id).toList(),
                prefix.stream().filter(p -> p.shape() instanceof Theorem)
                    .map(p -> ((Theorem)p.shape()).proposition()).toList());
        }
    }

    record State(List<Token> legal, int[] features, Certificate proof, boolean invalid) {}
    record Example(int[] features, int[] legal, int target) {}

    record Obligation(Proposition goal, int variables, List<Proposition> facts) {}
    record ScopedProof(Obligation scope, int start, int end, Certificate certificate) {}
    record InvalidAt(String kind, int offset, String phase, Obligation scope) {}
    record Inspection(List<Token> legal, Certificate proof, InvalidAt failure, Obligation focused,
                      List<Obligation> pending, String phase, int[] legacy, int legacyFeatures,
                      Term witness, int witnessEnd, List<ScopedProof> scopedProofs) {}

    static State inspect(Context context, Proposition goal, List<Token> tokens) {
        var result = inspect(context, goal, tokens, true, false);
        return new State(result.legal(), result.legacy(), result.proof(), result.failure() != null);
    }

    /** Replays a prefix through the same typing rules used by the v0.9 compiler. */
    static Inspection inspect(Context context, Proposition goal, List<Token> tokens, boolean legacy, boolean trace) {
        var parser = new Parser(context, tokens, trace, legacy);
        if (tokens.size() > LIMIT) return parser.result(null, parser.failure("EXCESSIVE_PROOF_LENGTH"), null, null, 0);
        try {
            var proof = parser.proof(goal, 0, List.of());
            if (parser.position != tokens.size()) return parser.result(null, parser.failure("TRAILING_TOKEN"), null, null, 0);
            return parser.result(proof, null, null, null, 0);
        } catch (Need need) {
            var fieldNames = legacy ? featureNames(context, goal, tokens, need.prompt) : List.<String>of();
            int[] hashed = legacy ? fieldNames.stream().mapToInt(value -> Math.floorMod(value.hashCode(), WIDTH))
                .distinct().sorted().toArray() : null;
            return parser.result(null, null, need, hashed, (int)fieldNames.stream().distinct().count());
        } catch (Invalid invalid) {
            return parser.result(null, invalid.at, null, null, 0);
        }
    }

    static List<Example> examples(Context context, Proposition goal, List<Token> program) {
        var rows = new ArrayList<Example>();
        for (int i = 0; i < program.size(); i++) {
            var state = inspect(context, goal, program.subList(0, i));
            var token = program.get(i);
            if (!state.legal().contains(token)) throw new IllegalArgumentException("Invalid demonstration at " + i);
            if (state.legal().size() > 1) rows.add(new Example(state.features(),
                state.legal().stream().mapToInt(Enum::ordinal).toArray(), token.ordinal()));
        }
        if (inspect(context, goal, program).proof() == null) throw new IllegalArgumentException("Incomplete demonstration");
        return rows;
    }

    static final class Need extends RuntimeException {
        final List<Token> legal;
        final List<String> prompt;
        Need(List<Token> legal, List<String> prompt) {
            super(null, null, false, false);
            this.legal = legal;
            this.prompt = prompt;
        }
    }

    private static final class Invalid extends RuntimeException {
        final InvalidAt at;
        Invalid(InvalidAt at) {
            super(null, null, false, false);
            this.at = at;
        }
    }

    private static final class Parser {
        private final Context context;
        private final List<Token> input;
        private final boolean trace;
        private final boolean legacy;
        private final List<Obligation> pending = new ArrayList<>();
        private final List<ScopedProof> closed = new ArrayList<>();
        private int position;
        private Obligation focused;
        private String phase = "rule";
        private Term witness;
        private int witnessEnd = -1;

        Parser(Context context, List<Token> input, boolean trace, boolean legacy) {
            this.context = context;
            this.input = input;
            this.trace = trace;
            this.legacy = legacy;
        }

        InvalidAt failure(String kind) {
            return new InvalidAt(kind, Math.max(0, position - 1), phase, focused);
        }

        Inspection result(Certificate proof, InvalidAt failure, Need need, int[] legacy, int legacyFeatures) {
            return new Inspection(need == null ? List.of() : need.legal, proof, failure, focused,
                List.copyOf(pending), phase, legacy, legacyFeatures, witness, witnessEnd, List.copyOf(closed));
        }

        Token read(List<Token> legal, List<String> prompt) {
            String last = prompt.getLast();
            if (last.startsWith("term-depth-")) {
                phase = prompt.get(prompt.size() - 2) + "/" + last;
            } else if (List.of("hypothesis", "apply", "split", "theorem").contains(last)) phase = last;
            else phase = "rule";
            if (legal.isEmpty()) throw new Invalid(failure("UNCLOSED_SUBGOAL"));
            if (position == input.size()) throw new Need(List.copyOf(legal), prompt);
            var token = input.get(position++);
            if (!legal.contains(token)) {
                String kind = switch (phase) {
                    case "hypothesis", "apply", "split" -> "INCORRECT_HYPOTHESIS_REFERENCE";
                    case "theorem" -> "INCORRECT_THEOREM_APPLICATION";
                    case "rule" -> "INVALID_PROOF_CONSTRUCTOR";
                    default -> token.ordinal() >= Token.I0.ordinal() ? "INCORRECT_VARIABLE_SELECTION" : "INVALID_TERM_CONSTRUCTION";
                };
                throw new Invalid(failure(kind));
            }
            return token;
        }

        int select(List<Integer> indices, List<String> prompt) {
            return read(indices.stream().map(Token::index).toList(), prompt).ordinal() - Token.I0.ordinal();
        }

        Certificate proof(Proposition goal, int variables, List<Proposition> facts) {
            focused = new Obligation(goal, variables, facts);
            int start = position;
            var proof = derive(goal, variables, facts);
            if (trace) closed.add(new ScopedProof(new Obligation(goal, variables, facts), start, position, proof));
            return proof;
        }

        private Certificate derive(Proposition goal, int variables, List<Proposition> facts) {
            if (facts.size() > 8 || variables > 5) throw new Invalid(failure("SCOPE_BOUND"));
            var prompt = legacy ? prompt(goal, facts, variables) : List.of("rule");
            var options = new ArrayList<Token>();
            if (goal instanceof All && variables < 5) options.add(Token.ALL);
            if (goal instanceof Implies && facts.size() < 8) options.add(Token.ASSUME);
            if (goal instanceof Both) options.add(Token.PAIR);
            if (goal instanceof Some && variables < 5) options.add(Token.EXISTS);
            var local = indices(facts, goal::equals);
            var application = indices(facts, p -> applicable(p, goal));
            var split = indices(facts, Both.class::isInstance);
            var theorems = indices(context.theorems(), p -> p.equals(goal) || applicable(p, goal));
            if (!local.isEmpty()) options.add(Token.LOCAL);
            if (!application.isEmpty()) options.add(Token.APPLY);
            if (!split.isEmpty() && facts.size() <= 6) options.add(Token.SPLIT);
            if (!theorems.isEmpty()) options.add(Token.THEOREM);
            if (goal instanceof Atom atom) {
                var eq = atom.equality();
                if (convertible(eq.left(), eq.right())) options.add(Token.REFL);
                options.addAll(List.of(Token.SYM, Token.TRANS, Token.CONGR, Token.CONVERT));
                if (variables > 0 && facts.size() < 8 && facts.stream().noneMatch(p -> mentions(p, variables - 1))) {
                    options.add(Token.INDUCT);
                }
            }
            return switch (read(options, prompt)) {
                case ALL -> Certificate.step(Rule.FORALL, variables, 0, 0,
                    proof(((All)goal).body(), variables + 1, weakenFacts(facts, variables)));
                case ASSUME -> Certificate.step(Rule.ASSUMPTION, facts.size(), 0, 0,
                    proof(((Implies)goal).conclusion(), variables, extend(facts, ((Implies)goal).premise())));
                case PAIR -> Certificate.step(Rule.CONJUNCTION, 0, 0, 0,
                    branches(new Obligation(((Both)goal).left(), variables, facts),
                        new Obligation(((Both)goal).right(), variables, facts)));
                case EXISTS -> {
                    var witness = term(variables, false, phase(prompt, "witness"), 0);
                    if (this.witness == null) {
                        this.witness = witness;
                        this.witnessEnd = position;
                    }
                    var body = instantiate(((Some)goal).body(), variables, witness);
                    yield node(Rule.WITNESS, 0, 0, List.of(witness), proof(body, variables, facts));
                }
                case LOCAL -> local(select(local, phase(prompt, "hypothesis")));
                case APPLY -> {
                    int i = select(application, phase(prompt, "apply"));
                    yield apply(facts.get(i), local(i), goal, variables, facts, prompt, "INCORRECT_HYPOTHESIS_REFERENCE");
                }
                case SPLIT -> {
                    int i = select(split, phase(prompt, "split"));
                    var pair = (Both)facts.get(i);
                    yield Certificate.step(Rule.SPLIT, facts.size(), facts.size() + 1, 0, local(i),
                        proof(goal, variables, extend(extend(facts, pair.left()), pair.right())));
                }
                case THEOREM -> {
                    int i = select(theorems, phase(prompt, "theorem"));
                    var statement = context.theorems().get(i);
                    for (int slot = 0; slot < variables; slot++) statement = weaken(statement, slot);
                    yield apply(statement,
                        Certificate.step(Rule.VERIFIED, context.theoremIds().get(i), 0, 0),
                        goal, variables, facts, prompt, "INCORRECT_THEOREM_APPLICATION");
                }
                default -> equality(((Atom)goal).equality(), input.get(position - 1), variables, facts, prompt);
            };
        }

        private Certificate apply(Proposition statement, Certificate function, Proposition goal, int variables,
                                  List<Proposition> facts, List<String> prompt, String failureKind) {
            var caller = new Obligation(goal, variables, facts);
            while (!statement.equals(goal)) {
                switch (statement) {
                    case All all -> {
                        var argument = term(variables, false, phase(prompt, "instantiate"), 0);
                        statement = instantiate(all.body(), variables, argument);
                        function = node(Rule.INSTANTIATE, 0, 0, List.of(argument), function);
                    }
                    case Implies implies -> {
                        function = Certificate.step(Rule.APPLICATION, 0, 0, 0, function,
                            branch(new Obligation(implies.premise(), variables, facts), caller));
                        statement = implies.conclusion();
                    }
                    default -> throw new Invalid(failure(failureKind));
                }
            }
            return function;
        }

        private Certificate equality(Equality eq, Token token, int variables, List<Proposition> facts, List<String> prompt) {
            return switch (token) {
                case REFL -> eqProof(new Convert(eq));
                case SYM -> eqProof(new Symmetry(new Hypothesis(0)), proof(atom(eq.right(), eq.left()), variables, facts));
                case TRANS -> {
                    var middle = term(variables, false, phase(prompt, "middle"), 0);
                    if (convertible(middle, eq.left()) || convertible(middle, eq.right()))
                        throw new Invalid(failure("DEGENERATE_TRANSITIVITY"));
                    yield eqProof(new Chain(new Hypothesis(0), new Hypothesis(1)),
                        branches(new Obligation(atom(eq.left(), middle), variables, facts),
                            new Obligation(atom(middle, eq.right()), variables, facts)));
                }
                case CONGR -> {
                    var shape = term(variables, true, phase(prompt, "congruence-context"), 0);
                    var left = hole(shape, eq.left(), variables);
                    var right = hole(shape, eq.right(), variables);
                    if (left == null || right == null || shape.equals(new Variable(variables)))
                        throw new Invalid(failure("INVALID_CONGRUENCE_CONTEXT"));
                    yield eqProof(new Congruence(U, variables, shape, new Hypothesis(0)),
                        proof(atom(left, right), variables, facts));
                }
                case CONVERT -> {
                    var left = term(variables, false, phase(prompt, "conversion-left"), 0);
                    var right = term(variables, false, phase(prompt, "conversion-right"), 0);
                    if (eq.equals(new Equality(left, right)) || !convertible(left, eq.left())
                        || !convertible(right, eq.right())) throw new Invalid(failure("INVALID_CONVERSION"));
                    yield node(Rule.CONVERT_EQUALITY, 0, 0, List.of(left, right),
                        proof(atom(left, right), variables, facts));
                }
                case INDUCT -> {
                    int slot = variables - 1;
                    var base = Constructive.rename(new Atom(eq), Map.of(slot, zero()));
                    var step = Constructive.rename(new Atom(eq), Map.of(slot, succ(new Variable(slot))));
                    yield node(Rule.INDUCT_U, slot, facts.size(), List.of(eq.left(), eq.right()),
                        branches(new Obligation(base, slot, facts), new Obligation(step, variables, extend(facts, new Atom(eq)))));
                }
                default -> throw new Invalid(failure("INVALID_PROOF_CONSTRUCTOR"));
            };
        }

        private Certificate branch(Obligation first, Obligation remaining) {
            pending.add(remaining);
            var result = proof(first.goal(), first.variables(), first.facts());
            pending.removeLast();
            return result;
        }

        private Certificate[] branches(Obligation first, Obligation second) {
            return new Certificate[] {branch(first, second), proof(second.goal(), second.variables(), second.facts())};
        }

        private Term term(int variables, boolean hole, List<String> prompt, int depth) {
            var legal = new ArrayList<>(List.of(Token.ZERO));
            for (int i = 0; i < variables; i++) legal.add(Token.index(i));
            if (hole) legal.add(Token.HOLE);
            if (depth < 20) {
                legal.add(Token.SUCC);
                if (!context.operations().isEmpty()) legal.add(Token.OP0);
                if (context.operations().size() > 1) legal.add(Token.OP1);
            }
            var token = read(legal, phase(prompt, "term-depth-" + depth));
            return switch (token) {
                case ZERO -> zero();
                case SUCC -> succ(term(variables, hole, prompt, depth + 1));
                case HOLE -> new Variable(variables);
                case OP0, OP1 -> {
                    int id = context.operations().get(token.ordinal() - Token.OP0.ordinal());
                    var args = new ArrayList<Term>();
                    for (int ignored : context.typed().operations.get(id).inputs()) {
                        args.add(term(variables, hole, prompt, depth + 1));
                    }
                    yield new Apply(id, args);
                }
                default -> new Variable(token.ordinal() - Token.I0.ordinal());
            };
        }

        private boolean convertible(Term left, Term right) {
            return normalize(context.typed(), left, 24).equals(normalize(context.typed(), right, 24));
        }
    }

    static Context empty() { return new Context(List.of()); }
    static Term zero() { return new Constructor(U, 0, List.of()); }
    static Term succ(Term term) { return new Constructor(U, 1, List.of(term)); }
    static Atom atom(Term a, Term b) { return new Atom(new Equality(a, b)); }

    static Term normalize(Typed.Context context, Term term, int fuel) {
        if (fuel == 0) return term;
        var args = Typed.children(term).stream().map(t -> normalize(context, t, fuel - 1)).toList();
        var built = Typed.withChildren(term, args);
        var reduced = context.reduce(built);
        return built.equals(reduced) ? built : normalize(context, reduced, fuel - 1);
    }

    static List<Token> encode(Term t, List<Integer> ops, int hole) {
        var result = new ArrayList<Token>();
        result.add(switch (t) {
            case Variable v -> v.index() == hole ? Token.HOLE : Token.index(v.index());
            case Constructor c -> c.ordinal() == 0 ? Token.ZERO : Token.SUCC;
            case Apply f -> ops.indexOf(f.function()) == 0 ? Token.OP0 : Token.OP1;
        });
        for (var child : Typed.children(t)) result.addAll(encode(child, ops, hole));
        return result;
    }

    private static Term hole(Term shape, Term target, int slot) {
        if (shape.equals(new Variable(slot))) return target;
        if (!Typed.withChildren(shape, List.of()).equals(Typed.withChildren(target, List.of()))) return null;
        Term found = null;
        var template = Typed.children(shape);
        var instance = Typed.children(target);
        if (template.size() != instance.size()) return null;
        for (int i = 0; i < template.size(); i++) {
            if (mentions(template.get(i), slot)) {
                var child = hole(template.get(i), instance.get(i), slot);
                if (child == null || found != null && !found.equals(child)) return null;
                found = child;
            } else if (!template.get(i).equals(instance.get(i))) return null;
        }
        return found;
    }

    private static boolean mentions(Term term, int slot) {
        return term.equals(new Variable(slot)) || Typed.children(term).stream().anyMatch(t -> mentions(t, slot));
    }

    private static boolean mentions(Proposition p, int slot) {
        return switch (p) {
            case Atom a -> mentions(a.equality().left(), slot) || mentions(a.equality().right(), slot);
            case Both b -> mentions(b.left(), slot) || mentions(b.right(), slot);
            case Implies i -> mentions(i.premise(), slot) || mentions(i.conclusion(), slot);
            case All a -> mentions(a.body(), slot);
            case Some s -> mentions(s.body(), slot);
            case Constructive.Relation r -> r.arguments().stream().anyMatch(t -> mentions(t, slot));
        };
    }

    private static boolean applicable(Proposition p, Proposition goal) {
        return switch (p) {
            case All a -> a.body().getClass() == goal.getClass() || applicable(a.body(), goal);
            case Implies i -> i.conclusion().getClass() == goal.getClass() || applicable(i.conclusion(), goal);
            default -> false;
        };
    }

    private static List<Proposition> weakenFacts(List<Proposition> facts, int slot) {
        return facts.stream().map(p -> weaken(p, slot)).toList();
    }

    private static List<Integer> indices(List<Proposition> facts, java.util.function.Predicate<Proposition> filter) {
        var indices = new ArrayList<Integer>();
        for (int i = 0; i < facts.size(); i++) if (filter.test(facts.get(i))) indices.add(i);
        return indices;
    }

    private static Certificate local(int idx) { return Certificate.step(Rule.LOCAL, idx, 0, 0); }
    private static Certificate eqProof(Proof p, Certificate... args) {
        return new Certificate(Rule.EQUALITY, 0, 0, 0, List.of(), p, List.of(args));
    }
    private static Certificate node(Rule rule, int first, int second, List<Term> terms, Certificate... children) {
        return new Certificate(rule, first, second, 0, terms, null, List.of(children));
    }

    private static List<String> phase(List<String> prompt, String phase) { return extend(prompt, phase); }

    private static List<String> prompt(Proposition goal, List<Proposition> facts, int variables) {
        var features = new ArrayList<>(List.of("scope=" + variables, "target=" + goal.getClass().getSimpleName()));
        describe(features, goal, "goal");
        for (int i = 0; i < facts.size(); i++) {
            describe(features, facts.get(i), "fact" + i);
            if (facts.get(i).equals(goal)) features.add("matching-fact=" + i);
        }
        return features;
    }

    private static void describe(List<String> features, Proposition p, String role) {
        var string = Constructive.lean(p, 0, 0).replaceAll("c[0-9]+", "operation");
        features.add(role + "=" + string);
        var parts = string.split("[ ()]+");
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i].isEmpty()) features.add(role + "-" + i + "=" + parts[i]);
        }
    }

    private static List<String> featureNames(Context context, Proposition goal, List<Token> prefix, List<String> prompt) {
        var values = new ArrayList<>(prompt);
        describe(values, goal, "root");
        for (int i = 0; i < context.theorems().size(); i++) describe(values, context.theorems().get(i), "theorem" + i);
        for (int i = 0; i < context.operations().size(); i++) {
            var operation = context.typed().operations.get(context.operations().get(i));
            values.add("definition" + i + "=" + operation);
        }
        values.add("position=" + prefix.size());
        for (int i = Math.max(0, prefix.size() - 12); i < prefix.size(); i++) {
            values.add("previous-" + (prefix.size() - i) + "=" + prefix.get(i));
        }
        return values;
    }

    private ProofProgram09() {}
}
