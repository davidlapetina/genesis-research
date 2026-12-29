package genesis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Scope-aware incremental decoding over the same executable proof grammar used in pretraining. */
final class Interactive013 {
    enum Mode { LEXICAL, TYPED, SAMPLE, BEAM, WIDTH_LIMITED, VALUE }
    record State(Proposition focus, List<Integer> sorts, List<Proposition> hypotheses, List<Proposition> pending,
                 List<Proposition> established, List<Integer> operandSorts, List<Integer> theoremIds,
                 List<Integer> allowed, boolean invalid, Certificate proof) {}
    record Move(int action, List<Integer> mask) {}
    record Trace(String status, List<Move> moves, Certificate proof, int calls, int inspections, int validSteps, long nanos,
                 State finalState) {}
    private record Node(List<Move> history, double score, double priority, State state) {}
    private static final List<String> WORDS = Words012.vocabulary();
    private static final int EOS = WORDS.indexOf("EOS");
    private static final int MAX_CALLS = 104;
    private static final int MAX_INSPECTIONS = 2600;

    static Trace prove(Factory013.Basis basis, Proposition goal, List<String> prompt, Mode mode,
                       Function<int[],float[]> score, long seed, long millis) {
        return new Run(basis, goal, prompt, mode, score, seed, millis).attempt();
    }

    static Trace prove(Factory013.Basis basis, Proposition goal, List<String> prompt, Mode mode,
                       Function<int[],float[]> score, long seed, long millis, java.util.function.ToDoubleFunction<double[]> value) {
        var run = new Run(basis, goal, prompt, mode, score, seed, millis);
        run.value = value;
        return run.attempt();
    }

    static double[] features(Factory013.Basis basis, Proposition goal, List<String> prompt, List<Move> moves) {
        var run = new Run(basis, goal, prompt, Mode.TYPED, null, 0, 0);
        return run.features(moves, run.inspect(moves));
    }

    private static final class Run {
        final Factory013.Basis basis;
        final Proposition goal;
        final ProofProgram09.Context context;
        final int[] prompt;
        final Mode mode;
        final Function<int[],float[]> score;
        final List<Integer> lexical;
        final Random random;
        final long start = System.nanoTime();
        final long limit;
        int calls, inspections;
        boolean censored;
        java.util.function.ToDoubleFunction<double[]> value;

        Run(Factory013.Basis basis, Proposition goal, List<String> prompt, Mode mode, Function<int[],float[]> score,
            long seed, long millis) {
            this.basis = basis;
            this.goal = goal;
            this.context = new ProofProgram09.Context(basis.declarations());
            this.prompt = prompt.stream().mapToInt(WORDS::indexOf).toArray();
            this.mode = mode;
            this.score = score;
            this.random = new Random(seed);
            this.limit = start + millis * 1_000_000L;
            var options = new ArrayList<Integer>();
            for (int i = 0; i < WORDS.size(); i++)
                if (WORDS.get(i).startsWith(basis.environment().equals("mixed") ? "M_" : "F_") || i == EOS) options.add(i);
            this.lexical = List.copyOf(options);
        }

        Trace attempt() {
            if (mode == Mode.BEAM || mode == Mode.WIDTH_LIMITED || mode == Mode.VALUE) return beam();
            var actions = new ArrayList<Move>();
            State state = inspect(actions);
            while (available(actions.size())) {
                if (state.invalid()) return result("INVALID", actions, state, null);
                List<Integer> choices = allowed(actions, state);
                if (choices.isEmpty()) return result(censored ? "RESOURCE_CENSORED" : "UNRESOLVED", actions, state, null);
                int action = choices.size() == 1 ? choices.getFirst() : choose(logits(actions), choices);
                actions.add(new Move(action, choices));
                if (action == EOS) return result(state.proof() == null ? "UNRESOLVED" : "CANDIDATE", actions, state, state.proof());
                state = inspect(actions);
            }
            return result("RESOURCE_CENSORED", actions, state, null);
        }

        Trace beam() {
            var queue = new java.util.PriorityQueue<Node>(Comparator.comparingDouble(Node::priority).reversed());
            queue.add(new Node(List.of(), 0, 0, null));
            Node last = queue.peek();
            State state = inspect(last.history());
            int expansions = 0;
            while (!queue.isEmpty() && available(0) && expansions < 120) {
                var node = queue.remove();
                last = node;
                if (prompt.length + node.history().size() >= Words012.LIMIT) continue;
                state = node.state() == null ? inspect(node.history()) : node.state();
                if (state.invalid()) continue;
                var choices = allowed(node.history(), state);
                if (state.proof() != null && choices.equals(List.of(EOS)))
                    return result("CANDIDATE", extend(node.history(), new Move(EOS, choices)), state, state.proof());
                if (choices.isEmpty()) continue;
                expansions++;
                var logits = choices.size() == 1 ? new float[WORDS.size()] : logits(node.history());
                double max = choices.stream().mapToDouble(i -> logits[i]).max().orElse(0);
                double denominator = max + Math.log(choices.stream().mapToDouble(i -> Math.exp(logits[i] - max)).sum());
                for (int token : choices.stream().sorted(Comparator.comparingDouble((Integer i) -> logits[i]).reversed()).limit(3).toList()) {
                    var history = extend(node.history(), new Move(token, choices));
                    double prior = node.score() + logits[token] - denominator + .035;
                    State child = null;
                    double priority = prior;
                    if (mode == Mode.VALUE && available(history.size())) {
                        child = inspect(history);
                        priority += 2 * value.applyAsDouble(features(history, child));
                    }
                    queue.add(new Node(history, prior, priority, child));
                }
                while (mode == Mode.WIDTH_LIMITED && queue.size() > 5)
                    queue.remove(queue.stream().min(Comparator.comparingDouble(Node::priority)).orElseThrow());
            }
            return result(available(0) && queue.isEmpty() ? "UNRESOLVED" : "RESOURCE_CENSORED", last.history(), state, null);
        }

        private double[] features(List<Move> moves, State state) {
            double branching = moves.isEmpty() ? state.allowed().size() : moves.getLast().mask().size();
            return new double[]{1, basis.environment().equals("mixed") ? 1 : 0, prompt.length / 100.0,
                moves.size() / 100.0, state.pending().size() / 4.0, state.established().size() / 4.0,
                state.operandSorts().size() / 4.0, state.hypotheses().size() / 4.0, branching / 30.0};
        }

        private boolean available(int size) {
            return !censored && calls < MAX_CALLS && inspections < MAX_INSPECTIONS &&
                prompt.length + size < Words012.LIMIT && System.nanoTime() < limit;
        }

        private float[] logits(List<Move> moves) {
            var input = Arrays.copyOf(prompt, prompt.length + moves.size());
            for (int i = 0; i < moves.size(); i++) input[prompt.length + i] = moves.get(i).action();
            calls++;
            return score.apply(input);
        }

        private int choose(float[] logits, List<Integer> choices) {
            int chosen = choices.getFirst();
            double best = Double.NEGATIVE_INFINITY;
            for (int value : choices) {
                double rank = logits[value] - (mode == Mode.SAMPLE ?
                    .55 * Math.log(-Math.log(Math.max(1e-12, random.nextDouble()))) : 0);
                if (rank > best) { best = rank; chosen = value; }
            }
            return chosen;
        }

        private List<Integer> allowed(List<Move> moves, State state) {
            if (mode == Mode.LEXICAL) return lexical;
            if (state.proof() != null) return List.of(EOS);
            var result = new ArrayList<Integer>();
            for (int action : state.allowed()) {
                if (action == EOS) continue;
                if (inspections >= MAX_INSPECTIONS || System.nanoTime() >= limit) {
                    censored = true;
                    return List.of();
                }
                if (!inspect(extend(moves, new Move(action, List.of()))).invalid()) result.add(action);
            }
            return List.copyOf(result);
        }

        private State inspect(List<Move> moves) {
            inspections++;
            List<String> program = moves.stream().map(m -> WORDS.get(m.action())).toList();
            var scopes = new ArrayList<Integer>();
            var premises = new ArrayList<Proposition>();
            var body = goal;
            while (body instanceof All all) { scopes.add(all.sort()); body = all.body(); }
            while (body instanceof Implies assumption) { premises.add(assumption.premise()); body = assumption.conclusion(); }
            if (basis.environment().equals("mixed")) {
                var parsed = Mixed012.inspect(basis.declarations(), goal, program);
                List<Proposition> obligations = parsed.proof() != null ? List.of() : body instanceof Both both ?
                    java.util.stream.Stream.of(both.left(), both.right()).filter(p -> !parsed.established().contains(p)).toList() :
                    List.of(body);
                return new State(body, List.copyOf(scopes), List.copyOf(premises), obligations, parsed.established(),
                    parsed.operandSorts(), context.theoremIds(), lexical, parsed.invalid(), parsed.proof());
            }
            if (program.stream().anyMatch(x -> !x.startsWith("F_")))
                return new State(body, scopes, premises, List.of(body), List.of(), List.of(), context.theoremIds(), List.of(), true, null);
            var parsed = ProofProgram09.inspect(context, goal, program.stream().map(t -> Token.valueOf(t.substring(2))).toList(),
                false, false);
            var focus = parsed.focused();
            return new State(focus == null ? body : focus.goal(),
                focus == null ? scopes : java.util.Collections.nCopies(focus.variables(), Typed.U),
                focus == null ? premises : focus.facts(), parsed.pending().stream().map(Obligation::goal).toList(),
                List.of(), List.of(), context.theoremIds(),
                parsed.legal().stream().map(t -> WORDS.indexOf("F_" + t.name())).toList(),
                parsed.failure() != null, parsed.proof());
        }

        private Trace result(String status, List<Move> program, State state, Certificate proof) {
            int valid = program.size() - (status.equals("INVALID") ? 1 : 0);
            return new Trace(status, List.copyOf(program), proof, calls, inspections, Math.max(valid, 0), System.nanoTime() - start, state);
        }
    }

    private Interactive013() {}
}
