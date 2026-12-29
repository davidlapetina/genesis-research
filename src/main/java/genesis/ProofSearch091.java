package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Bounded OR continuations over AND proof obligations, inspired by Lample et al. (2022), §3. */
final class ProofSearch091 {
    enum Mode { DIRECT, SAMPLE, REPAIR, GUIDED, SYMBOLIC, HYBRID }
    record Policy(Function<int[],float[]> score, boolean legacy) {}
    record Counter(int states, int modelCalls, int forcedTokens, int invalid, int unclosed, int backtracks,
                   int duplicates, int symbolicWork, int submissions, long modelNanos, long auditNanos) {}
    record Event(String status, List<Token> prefix, String failure, String phase, int pending, double priority) {}
    record Submission(String origin, String status, List<Token> program, Certificate proof, LeanVerifier.Outcome audit,
                      String certificate, int modelTokens, int forcedTokens) {}
    record Result(String status, long nanos, Counter counters, List<Submission> submissions, List<Event> trace) {
        boolean proved() { return status.equals("VERIFIED"); }
    }

    private record Node(List<Token> prefix, Inspection state, double cost, int selected, int forced, long order) {}
    private record Alternative(Node from, Token token) {}

    private final Path run;
    private final Path output;
    private final Corpus basis;
    private final Context context;
    private final Proposition goal;
    private final Policy policy;
    private final long started = System.nanoTime();
    private final long deadline;
    private final int expansions;
    private final int submissionsLimit;
    private final Random random;
    private final List<Submission> submissions = new ArrayList<>();
    private final List<Event> trace = new ArrayList<>();
    private int states;
    private int modelCalls;
    private int forced;
    private int invalid;
    private int unclosed;
    private int backtracks;
    private int duplicates;
    private int symbolicWork;
    private long modelNanos;
    private long auditNanos;
    private long order;

    private ProofSearch091(Path run, Path output, Corpus basis, Proposition goal, Policy policy, int millis, int expansions,
                           int submissionsLimit, long seed) throws java.io.IOException {
        this.run = run;
        this.output = Files.createDirectory(output);
        this.basis = basis;
        this.context = new Context(basis.concepts());
        this.goal = goal;
        this.policy = policy;
        this.deadline = started + millis * 1_000_000L;
        this.expansions = expansions;
        this.submissionsLimit = submissionsLimit;
        random = new Random(seed);
    }

    static Result compare(Path run, Path out, Corpus corpus, Proposition goal, Mode mode, Policy policy,
                          List<Token> prefix, int millis, int expansions, int allowed, int restarts, long seed)
            throws Exception {
        var search = new ProofSearch091(run, out, corpus, goal, policy, millis, expansions, allowed, seed);
        boolean success = switch (mode) {
            case DIRECT -> search.direct(search.deadline, null, "direct");
            case SAMPLE -> search.sample(prefix, restarts, false);
            case REPAIR -> search.sample(prefix, restarts, true);
            case GUIDED, SYMBOLIC -> search.bestFirst(prefix);
            case HYBRID -> search.direct(search.started + millis * 400_000L, null, "hybrid-symbolic")
                || search.bestFirst(prefix);
        };
        return search.finish(success);
    }

    static Result fixedWitness(Path run, Path out, Corpus corpus, Proposition goal, Typed.Term witness, long seed)
            throws Exception {
        var search = new ProofSearch091(run, out, corpus, goal, null, 2000, 768, 4, seed);
        return search.finish(search.direct(search.deadline, witness, "model-witness-symbolic-closure"));
    }

    private Result finish(boolean success) {
        var counts = new Counter(states, modelCalls, forced, invalid, unclosed, backtracks, duplicates, symbolicWork,
            submissions.size(), modelNanos, auditNanos);
        boolean limited = System.nanoTime() >= deadline || states >= expansions || submissions.size() >= submissionsLimit;
        return new Result(success ? "VERIFIED" : limited ? "RESOURCE_CENSORED" : "UNRESOLVED",
            System.nanoTime() - started, counts, List.copyOf(submissions), List.copyOf(trace));
    }

    private boolean direct(long until, Typed.Term witness, String origin) throws Exception {
        var source = witness == null ? null : WitnessOracle081.explicit(witness);
        var candidate = new ConstructiveSearch(new Scope(basis.concepts()), 640,
            () -> System.nanoTime() >= until, List.of(), source, 128).prove(goal);
        symbolicWork += candidate.work();
        if (candidate.certificate() == null) {
            event("DIRECT_UNRESOLVED", List.of(), candidate.exhausted() ? "SEARCH_CENSORED" : "UNCLOSED_SUBGOAL", null, 0);
            return false;
        }
        return verify(origin, List.of(), candidate.certificate(), 0, 0, until);
    }

    private boolean sample(List<Token> initial, int restarts, boolean repair) throws Exception {
        String origin = repair ? "incremental-neural" : "complete-neural";
        for (int launch = 0; launch < restarts && available(); launch++) {
            var node = node(initial, 0, 0, 0);
            var alternatives = new ArrayList<Alternative>();
            int repairs = 0;
            while (available()) {
                var state = node.state();
                if (state.proof() != null) {
                    if (verify(origin, node.prefix(), state.proof(), node.selected(), node.forced(), deadline)) return true;
                    break;
                }
                if (state.failure() != null || state.legal().isEmpty() || node.prefix().size() == LIMIT) {
                    stopNode(node);
                    if (!repair || alternatives.isEmpty() || repairs == 2) break;
                    var alternative = alternatives.removeLast();
                    node = extend(alternative.from(), alternative.token(), 0);
                    backtracks++;
                    repairs++;
                    continue;
                }
                var scores = scores(node);
                var choices = ranked(state.legal(), scores, launch != 0);
                if (repair && choices.size() > 1 && available()) {
                    alternatives.add(new Alternative(node, choices.get(1)));
                }
                node = extend(node, choices.getFirst(), 0);
            }
        }
        return false;
    }

    private boolean bestFirst(List<Token> initial) throws Exception {
        String origin = policy == null ? "symbolic-prefix-search" : "neural-best-first";
        var queue = new PriorityQueue<Node>(Comparator.comparingDouble(this::priority).thenComparingLong(Node::order));
        var visited = new HashSet<List<Token>>();
        var first = node(initial, 0, 0, 0);
        queue.add(first);
        visited.add(first.prefix());
        List<Token> previous = List.of();
        while (!queue.isEmpty() && System.nanoTime() < deadline && submissions.size() < submissionsLimit) {
            var node = queue.remove();
            var state = node.state();
            if (!previous.isEmpty() && !startsWith(node.prefix(), previous)) backtracks++;
            previous = node.prefix();
            if (state.proof() != null) {
                if (verify(origin, node.prefix(), state.proof(), node.selected(), node.forced(), deadline)) return true;
                continue;
            }
            if (state.failure() != null || state.legal().isEmpty() || node.prefix().size() == LIMIT) {
                stopNode(node);
                continue;
            }
            if (states >= expansions) break;
            var scores = scores(node);
            var legal = ranked(state.legal(), scores, false);
            double best = scores[legal.getFirst().ordinal()];
            double total = 0;
            for (var option : legal) total += Math.exp(scores[option.ordinal()] - best);
            double normalizer = best + Math.log(total);
            event("EXPANDED", node.prefix(), "", state, priority(node));
            for (var option : legal) {
                if (!available()) break;
                if (option == Token.SYM && !node.prefix().isEmpty() && node.prefix().getLast() == Token.SYM) {
                    duplicates++;
                    continue;
                }
                var next = extend(node, option, node.cost() + normalizer - scores[option.ordinal()]);
                if (!visited.add(next.prefix())) {
                    duplicates++;
                    continue;
                }
                if (next.state().failure() == null) queue.add(next);
                else stopNode(next);
            }
        }
        return false;
    }

    private double priority(Node node) {
        if (node.state().proof() != null) return -1_000_000;
        return node.cost() / Math.sqrt(1 + node.selected()) + 0.06 * node.state().pending().size()
            - 0.022 * Math.min(42, node.prefix().size());
    }

    private static boolean startsWith(List<Token> tokens, List<Token> prefix) {
        return tokens.size() >= prefix.size() && tokens.subList(0, prefix.size()).equals(prefix);
    }

    private void stopNode(Node node) {
        var state = node.state();
        if (state.failure() != null) {
            invalid++;
            event("INVALID", node.prefix(), state.failure().kind(), state, priority(node));
        } else {
            unclosed++;
            event("INCOMPLETE", node.prefix(), "UNCLOSED_SUBGOAL", state, priority(node));
        }
    }

    private void event(String status, List<Token> prefix, String failure, Inspection state, double priority) {
        trace.add(new Event(status, prefix, failure, state == null ? "" : state.phase(),
            state == null ? 0 : state.pending().size(), priority));
    }

    private Node extend(Node node, Token token, double total) {
        boolean singleton = node.state().legal().size() == 1;
        if (singleton) forced++;
        return node(Constructive.extend(node.prefix(), token), total, node.selected() + (singleton ? 0 : 1),
            node.forced() + (singleton ? 1 : 0));
    }

    private Node node(List<Token> prefix, double cost, int selected, int forcedTokens) {
        states++;
        return new Node(prefix, inspect(context, goal, prefix, policy != null && policy.legacy(), false),
            cost, selected, forcedTokens, order++);
    }

    private float[] scores(Node node) {
        if (policy == null || node.state().legal().size() == 1) return new float[Token.values().length];
        long begin = System.nanoTime();
        modelCalls++;
        var features = policy.legacy() ? node.state().legacy() : ProofState091.encode(context, node.state(), node.prefix());
        var result = policy.score().apply(features);
        modelNanos += System.nanoTime() - begin;
        if (result.length != Token.values().length) throw new IllegalStateException("Incorrect vocabulary");
        for (float value : result) if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite decoder score");
        return result;
    }

    private List<Token> ranked(List<Token> legal, float[] logits, boolean sample) {
        var ranking = new java.util.EnumMap<Token,Double>(Token.class);
        for (var token : legal) {
            double value = logits[token.ordinal()];
            if (sample) value -= Math.log(-Math.log(1.0 - random.nextDouble()));
            ranking.put(token, value);
        }
        return legal.stream().sorted(Comparator.comparingDouble((Token t) -> ranking.get(t)).reversed()).toList();
    }

    private boolean verify(String origin, List<Token> program, Certificate proof, int selected, int forcedTokens, long until)
            throws Exception {
        long left = (Math.min(until, deadline) - System.nanoTime()) / 1_000_000L;
        if (left < 1 || submissions.size() >= submissionsLimit) {
            event("SUBMISSION_CENSORED", program, "RESOURCE_EXHAUSTION", null, 0);
            return false;
        }
        var dir = output.resolve("submission-" + submissions.size());
        long begin = System.nanoTime();
        var receipt = ProofCampaign09.verify(basis, goal, proof, dir, left);
        auditNanos += System.nanoTime() - begin;
        String status = receipt.decision().status().name();
        int modelTokens = origin.equals("symbolic-prefix-search") ? 0 : selected;
        submissions.add(new Submission(origin, status, program, proof, receipt,
            run.relativize(dir.resolve("Candidate.lean")).toString(), modelTokens, forcedTokens));
        return status.equals("VERIFIED");
    }

    private boolean available() {
        return states < expansions && submissions.size() < submissionsLimit && System.nanoTime() < deadline;
    }
}
