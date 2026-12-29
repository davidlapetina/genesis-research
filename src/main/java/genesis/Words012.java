package genesis;

import java.util.ArrayList;
import java.util.List;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Versioned prefix notation for scoped ASTs and separate executable proof tokens. */
final class Words012 {
    static final int LIMIT = 192;

    static List<String> context(String environment, List<Integer> profile, Proposition goal) {
        var result = new ArrayList<String>(List.of("BOS", environment.equals("mixed") ? "MIXED" : "FOLD"));
        for (int value : profile) result.add("N" + value);
        result.add("CTX");
        proposition(goal, result);
        result.add("PROVE");
        return List.copyOf(result);
    }

    private static void proposition(Proposition goal, List<String> tokens) {
        switch (goal) {
            case Atom a -> { tokens.add("EQ"); term(a.equality().left(), tokens); term(a.equality().right(), tokens); }
            case Constructive.Relation r -> { tokens.add("REL"); r.arguments().forEach(x -> term(x, tokens)); }
            case Implies i -> { tokens.add("IMP"); proposition(i.premise(), tokens); proposition(i.conclusion(), tokens); }
            case Both b -> { tokens.add("AND"); proposition(b.left(), tokens); proposition(b.right(), tokens); }
            case All q -> { tokens.add(q.sort() == U ? "ALL_U" : "ALL_T"); proposition(q.body(), tokens); }
            case Some q -> { tokens.add(q.sort() == U ? "SOME_U" : "SOME_T"); proposition(q.body(), tokens); }
        }
    }

    private static void term(Term term, List<String> tokens) {
        tokens.add(switch (term) {
            case Variable v -> "V" + v.index();
            case Constructor c -> (c.sort() == U ? "U" : "T") + c.ordinal();
            case Apply f -> f.function() >= Mixed012.TYPE ? "MF" + (f.function() - Mixed012.UNARY) : "FF" + (f.function() - 901000);
        });
        children(term).forEach(t -> term(t, tokens));
    }

    static List<String> vocabulary() {
        var symbols = new ArrayList<>(List.of("PAD", "BOS", "MIXED", "FOLD", "CTX", "PROVE", "EOS", "EQ", "REL", "IMP",
            "AND", "ALL_U", "ALL_T", "SOME_U", "SOME_T", "U0", "U1", "T0", "T1", "MF0", "MF1", "MF2", "FF0", "FF1"));
        for (int i = 0; i < 10; i++) symbols.add("N" + i);
        for (int i = 0; i < 8; i++) symbols.add("V" + i);
        for (var token : Mixed012.Token.values()) symbols.add("M_" + token.name());
        for (var token : ProofProgram09.Token.values()) symbols.add("F_" + token.name());
        return List.copyOf(symbols);
    }

    static Proposition parse(List<String> words) {
        var parser = new Reader(words);
        try {
            var statement = parser.proposition(0);
            return parser.position == words.size() ? statement : null;
        } catch (IllegalArgumentException | IndexOutOfBoundsException error) {
            return null;
        }
    }

    private static final class Reader {
        final List<String> words;
        int position;

        Reader(List<String> words) { this.words = List.copyOf(words); }

        Proposition proposition(int depth) {
            if (depth > 12) throw new IllegalArgumentException("Excessive logical nesting");
            return switch (words.get(position++)) {
                case "EQ" -> new Atom(new Equality(term(0), term(0)));
                case "REL" -> new Constructive.Relation(Mixed012.PREDICATE, List.of(term(0), term(0)));
                case "IMP" -> new Implies(proposition(depth + 1), proposition(depth + 1));
                case "AND" -> new Both(proposition(depth + 1), proposition(depth + 1));
                case "ALL_U" -> new All(U, proposition(depth + 1));
                case "ALL_T" -> new All(Mixed012.TYPE, proposition(depth + 1));
                case "SOME_U" -> new Some(U, proposition(depth + 1));
                case "SOME_T" -> new Some(Mixed012.TYPE, proposition(depth + 1));
                default -> throw new IllegalArgumentException("Expected proposition token");
            };
        }

        Term term(int depth) {
            if (depth > 20) throw new IllegalArgumentException("Excessive term nesting");
            String next = words.get(position++);
            return switch (next) {
                case "U0" -> new Constructor(U, 0, List.of());
                case "U1" -> new Constructor(U, 1, List.of(term(depth + 1)));
                case "T0" -> new Constructor(Mixed012.TYPE, 0, List.of(term(depth + 1)));
                case "T1" -> new Constructor(Mixed012.TYPE, 1, List.of(term(depth + 1), term(depth + 1)));
                case "FF0" -> new Apply(901000, List.of(term(depth + 1)));
                case "FF1" -> new Apply(901001, List.of(term(depth + 1), term(depth + 1)));
                case "MF0" -> new Apply(Mixed012.UNARY, List.of(term(depth + 1)));
                case "MF1" -> new Apply(Mixed012.BINARY, List.of(term(depth + 1), term(depth + 1)));
                case "MF2" -> new Apply(Mixed012.TERNARY, List.of(term(depth + 1), term(depth + 1), term(depth + 1)));
                default -> {
                    if (!next.matches("V[0-7]")) throw new IllegalArgumentException("Expected term token");
                    yield new Variable(next.charAt(1) - '0');
                }
            };
        }
    }

    private Words012() {}
}
