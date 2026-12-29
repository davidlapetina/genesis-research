package genesis;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static genesis.Syntax.*;
import static genesis.Syntax.Variable.*;

final class ProofSearch {
    record Trace(List<Integer> considered, List<Integer> selected, List<Variable> inductionAttempts,
                 List<String> strategies, Integer redundancyWitness) {
        static final Trace EMPTY = new Trace(List.of(), List.of(), List.of(), List.of(), null);
    }
    record Result(String method, Proof proof, long steps, Trace trace, long retrievalNanos) {}
    private record Rewrite(Term term, Proof proof) {}
    private record Rule(Equation equation, List<Variable> binders, int theorem, boolean reverse) {}

    static final class Knowledge {
        private final Map<Integer, Definition> definitions = new HashMap<>();
        private final Map<String, List<Rule>> byHead = new HashMap<>();
        private final List<Theorem> theorems;

        private final List<CorpusRetrieval.Entry> corpus;

        Knowledge(List<Definition> definitions, List<Theorem> theorems) {
            this(definitions, theorems, List.of());
        }

        Knowledge(List<Definition> definitions, List<Theorem> theorems, List<CorpusRetrieval.Entry> corpus) {
            this.theorems = theorems;
            this.corpus = corpus;
            definitions.forEach(d -> this.definitions.put(d.id(), d));
            for (Theorem theorem : theorems) {
                add(orient(theorem.equation(), theorem.equation().binders(), theorem.id()));
            }
            for (var entry : corpus) add(orient(entry.equation(), entry.binders(), -entry.id()));
        }

        private void add(Rule rule) {
            if (rule == null) return;
            Term pattern = rule.equation().left();
            String key = pattern instanceof Var(var variable) && rule.binders().contains(variable) ? "*" : head(pattern);
            byHead.computeIfAbsent(key, ignored -> new ArrayList<>()).add(rule);
        }

        List<Rule> lookup(Term term) {
            var exact = byHead.getOrDefault(head(term), List.of());
            var wildcard = byHead.getOrDefault("*", List.of());
            if (wildcard.isEmpty()) return exact;
            var result = new ArrayList<>(exact);
            result.addAll(wildcard);
            result.sort(java.util.Comparator.comparingInt(Rule::theorem));
            return result;
        }
    }

    private final Knowledge knowledge;
    private final SearchProfile profile;
    private final Config config;
    private final BooleanSupplier expired;
    private final LinkedHashSet<Integer> considered = new LinkedHashSet<>();
    private final LinkedHashSet<Integer> selected = new LinkedHashSet<>();
    private final List<Variable> inductionAttempts = new ArrayList<>();
    private final List<String> strategies = new ArrayList<>();
    private final LinkedHashSet<String> corpusTrace = new LinkedHashSet<>();
    private final Map<String, List<Rule>> rankedHeads = new HashMap<>();
    private long steps;
    private long retrievalNanos;
    private Integer redundancyWitness;
    private boolean reverseChildren;
    private long strategyStop;
    private java.util.Set<Integer> goalSymbols = java.util.Set.of();

    ProofSearch(Config config, List<Definition> definitions, List<Theorem> theorems, BooleanSupplier expired) {
        this(SearchProfile.reference(config), new Knowledge(definitions, theorems), expired);
    }

    ProofSearch(SearchProfile profile, Knowledge knowledge, BooleanSupplier expired) {
        this.config = profile.budget();
        this.profile = profile;
        this.knowledge = knowledge;
        this.expired = expired;
    }

    boolean definitionallyEqual(Equation equation) {
        strategyStop = profile.proofWork();
        return equality(equation, false, null) != null;
    }

    Result deriveFromCorpus(Equation equation, List<CorpusRetrieval.Entry> entries) {
        long start = System.nanoTime();
        var instance = CorpusRetrieval.instantiate(entries, equation, expired);
        corpusTrace.addAll(instance.trace());
        if (instance.proof() != null) {
            retrievalNanos += System.nanoTime() - start;
            return result("certified-corpus-instance", instance.proof());
        }
        strategyStop = profile.proofWork();
        for (var entry : entries.stream().limit(16).toList()) {
            if (expired.getAsBoolean() || steps >= strategyStop) break;
            if (entry.binders().size() != equation.binders().size()) continue;
            var bindings = new EnumMap<Variable, Term>(Variable.class);
            for (int i = 0; i < entry.binders().size(); i++) {
                bindings.put(entry.binders().get(i), new Var(equation.binders().get(i)));
            }
            var left = entry.equation().left().substitute(bindings);
            var right = entry.equation().right().substitute(bindings);
            for (boolean reverse : List.of(false, true)) {
                Term first = reverse ? right : left, last = reverse ? left : right;
                var before = equality(new Equation(equation.left(), first), false, null);
                if (before == null) continue;
                var after = equality(new Equation(last, equation.right()), false, null);
                if (after == null) continue;
                var args = entry.binders().stream().map(bindings::get).toList();
                var called = new ConceptLemma(entry.id(), args);
                var proof = new Trans(before, new Trans(reverse ? new Symm(called) : called, after));
                corpusTrace.add("c" + entry.id() + ":definitional-alignment-confirmed:" + bindings);
                retrievalNanos += System.nanoTime() - start;
                return result("certified-corpus-definitional-instance", proof);
            }
        }
        retrievalNanos += System.nanoTime() - start;
        return result("no-certified-corpus-derivation", null);
    }

    Result prove(Equation equation) {
        return prove(equation, false);
    }

    Result prove(Equation equation, boolean keepCertificate) {
        boolean portfolio = profile.strategy() == SearchProfile.Strategy.PORTFOLIO;
        goalSymbols = Interest.concepts(equation);
        strategyStop = portfolio ? Math.max(1, profile.proofWork() * 2L / 3) : profile.proofWork();
        if (portfolio) {
            strategies.add("verified-instance");
            long start = System.nanoTime();
            try {
                int startIndex = Math.max(0, knowledge.theorems.size() - Math.min(64, profile.proofWork()));
                for (int i = knowledge.theorems.size() - 1; i >= startIndex && !expired.getAsBoolean(); i--) {
                    var theorem = knowledge.theorems.get(i);
                    considered.add(theorem.id());
                    steps++;
                    if (Interest.instance(theorem.equation(), equation)) {
                        selected.add(theorem.id());
                        redundancyWitness = theorem.id();
                        break;
                    }
                    if (steps >= strategyStop) break;
                }
            } finally {
                retrievalNanos += System.nanoTime() - start;
            }
            if (redundancyWitness != null) return result("verified-instance", null);
        }
        if (!knowledge.corpus.isEmpty()) {
            long start = System.nanoTime();
            var instance = CorpusRetrieval.instantiate(knowledge.corpus, equation, expired);
            retrievalNanos += System.nanoTime() - start;
            corpusTrace.addAll(instance.trace());
            if (instance.proof() != null) return result("certified-corpus-instance", instance.proof());
        }
        var first = attempt(equation, keepCertificate);
        if (!portfolio || !first.method().equals("unproved") || expired.getAsBoolean() || steps >= profile.proofWork()) {
            return first;
        }
        reverseChildren = true;
        strategyStop = profile.proofWork();
        return attempt(equation, keepCertificate);
    }

    private Result attempt(Equation equation, boolean keepCertificate) {
        strategies.add(reverseChildren ? "right-first-normalization" : "left-first-normalization");
        var direct = equality(equation, false, null);
        if (direct != null) return result("definitional", null);
        direct = equality(equation, true, null);
        if (direct != null) {
            if (!Experience.conceptLemmaReferences(direct).isEmpty()) return result("certified-corpus-rewrite", direct);
            return result("rewrite", keepCertificate ? direct : null);
        }

        for (Variable variable : equation.binders()) {
            if (steps >= strategyStop || expired.getAsBoolean()) break;
            inductionAttempts.add(variable);
            Proof base = equality(equation.substitute(variable, new Zero()), true, null);
            if (base == null) continue;
            Equation hypothesis = equation.substitute(variable, new Var(K));
            Rule oriented = orient(hypothesis, List.of(), 0);
            Equation successor = equation.substitute(variable, new Succ(new Var(K)));
            Proof step = equality(successor, true, oriented);
            if (step == null) {
                var reversed = new Rule(new Equation(oriented.equation().right(), oriented.equation().left()),
                    List.of(), 0, !oriented.reverse());
                step = equality(successor, true, reversed);
            }
            if (step != null) return result("induction", new Induction(equation, variable, base, step));
        }
        return result("unproved", null);
    }

    private Result result(String method, Proof proof) {
        var trace = new ArrayList<>(strategies);
        trace.addAll(corpusTrace);
        return new Result(method, proof, steps,
            new Trace(List.copyOf(considered), List.copyOf(selected), List.copyOf(inductionAttempts),
                List.copyOf(trace), redundancyWitness), retrievalNanos);
    }

    private static Rule orient(Equation equation, List<Variable> binders, int theorem) {
        Term left = equation.left();
        Term right = equation.right();
        int comparison = Integer.compare(left.size(), right.size());
        if (comparison == 0) comparison = Boolean.compare(right instanceof Succ, left instanceof Succ);
        if (comparison == 0 && theorem != 0) return null;
        boolean reverse = comparison < 0;
        var oriented = reverse ? new Equation(right, left) : equation;
        if (!oriented.left().variables().containsAll(binders)) return null;
        return new Rule(oriented, binders, theorem, reverse);
    }

    private Proof equality(Equation equation, boolean lemmas, Rule hypothesis) {
        Rewrite left = normalize(equation.left(), lemmas, hypothesis);
        Rewrite right = normalize(equation.right(), lemmas, hypothesis);
        return left.term().equals(right.term()) ? new Trans(left.proof(), new Symm(right.proof())) : null;
    }

    private Rewrite normalize(Term start, boolean lemmas, Rule hypothesis) {
        Term term = start;
        Proof proof = new Refl(start);
        var seen = new HashSet<Term>();
        seen.add(term);
        for (int i = 0; i < config.rewriteSteps() && steps < strategyStop && !expired.getAsBoolean(); i++) {
            steps++;
            Rewrite rewrite = next(term, lemmas, hypothesis);
            if (rewrite == null || rewrite.term().size() > config.rewriteSize() || !seen.add(rewrite.term())) break;
            proof = new Trans(proof, rewrite.proof());
            term = rewrite.term();
        }
        return new Rewrite(term, proof);
    }

    private Rewrite next(Term term, boolean lemmas, Rule hypothesis) {
        switch (term) {
            case Succ(var child) -> {
                Rewrite rewrite = next(child, lemmas, hypothesis);
                if (rewrite != null) return new Rewrite(new Succ(rewrite.term()), new Congr(new Succ(new Var(H)), rewrite.proof()));
            }
            case Call(var id, var left, var right) -> {
                Rewrite rewrite = child(id, left, right, !reverseChildren, lemmas, hypothesis);
                if (rewrite == null) rewrite = child(id, left, right, reverseChildren, lemmas, hypothesis);
                if (rewrite != null) return rewrite;
                var definition = knowledge.definitions.get(id);
                Term reduced = switch (right) {
                    case Zero ignored -> definition.base().substitute(Map.of(A, left));
                    case Succ(var predecessor) -> definition.step().substitute(
                        Map.of(A, left, P, predecessor, R, new Call(id, left, predecessor)));
                    default -> null;
                };
                if (reduced != null && !reduced.equals(term)) {
                    return new Rewrite(reduced, new Compute(new Equation(term, reduced)));
                }
            }
            default -> { }
        }
        if (hypothesis != null) {
            var local = apply(term, hypothesis);
            if (local != null) return local;
        }
        if (!lemmas) return null;
        long start = System.nanoTime();
        try {
            List<Rule> rules = rankedHeads.computeIfAbsent(head(term), ignored -> ranked(term));
            for (Rule rule : rules) {
                var rewritten = apply(term, rule);
                if (rewritten != null) return rewritten;
            }
        } finally {
            retrievalNanos += System.nanoTime() - start;
        }
        return null;
    }

    private List<Rule> ranked(Term term) {
        List<Rule> rules = knowledge.lookup(term);
        if (profile.strategy() != SearchProfile.Strategy.PORTFOLIO || rules.size() < 2) return rules;
        return rules.stream().sorted(java.util.Comparator
            .comparingInt(this::relevance).reversed().thenComparingInt(Rule::theorem)).toList();
    }

    private int relevance(Rule rule) {
        var symbols = Interest.concepts(rule.equation());
        symbols.retainAll(goalSymbols);
        return symbols.size();
    }

    private Rewrite child(int id, Term left, Term right, boolean onLeft, boolean lemmas, Rule hypothesis) {
        Rewrite rewrite = next(onLeft ? left : right, lemmas, hypothesis);
        if (rewrite == null) return null;
        return onLeft
            ? new Rewrite(new Call(id, rewrite.term(), right), new Congr(new Call(id, new Var(H), right), rewrite.proof()))
            : new Rewrite(new Call(id, left, rewrite.term()), new Congr(new Call(id, left, new Var(H)), rewrite.proof()));
    }

    private Rewrite apply(Term term, Rule rule) {
        Term pattern = rule.equation().left();
        if (!sameHead(pattern, term, rule.binders())) return null;
        if (rule.theorem() > 0) considered.add(rule.theorem());
        String source = "c" + -rule.theorem() + ":typed-head";
        var bindings = new EnumMap<Variable, Term>(Variable.class);
        if (!match(pattern, term, rule.binders(), bindings)) {
            if (rule.theorem() < 0 && corpusTrace.size() < 128) corpusTrace.add(source + ":substitution-rejected");
            return null;
        }
        Term reduced = rule.equation().right().substitute(bindings);
        if (reduced.equals(term)) return null;
        if (rule.theorem() > 0) selected.add(rule.theorem());
        var args = rule.binders().stream().map(bindings::get).toList();
        if (rule.theorem() < 0 && corpusTrace.size() < 128) corpusTrace.add(source + ":substitution-confirmed:" + bindings);
        Proof proof = rule.theorem() == 0 ? new Hypothesis() : rule.theorem() < 0
            ? new ConceptLemma(-rule.theorem(), args) : new Lemma(rule.theorem(), args);
        return new Rewrite(reduced, rule.reverse() ? new Symm(proof) : proof);
    }

    private static String head(Term term) {
        return term instanceof Call call ? "f" + call.id() : term.getClass().getName();
    }

    private static boolean sameHead(Term pattern, Term actual, List<Variable> binders) {
        return switch (pattern) {
            case Var(var variable) -> binders.contains(variable) || pattern.equals(actual);
            case Call(var id, var left, var right) -> actual instanceof Call call && call.id() == id;
            default -> pattern.getClass() == actual.getClass();
        };
    }

    static boolean match(Term pattern, Term actual, List<Variable> binders, Map<Variable, Term> bindings) {
        return switch (pattern) {
            case Var(var variable) when binders.contains(variable) -> {
                Term previous = bindings.putIfAbsent(variable, actual);
                yield previous == null || previous.equals(actual);
            }
            case Succ(var child) when actual instanceof Succ(var value) -> match(child, value, binders, bindings);
            case Call(var id, var left, var right) when actual instanceof Call(var other, var a, var b) ->
                id == other && match(left, a, binders, bindings) && match(right, b, binders, bindings);
            default -> pattern.equals(actual);
        };
    }
}
