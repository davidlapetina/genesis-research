package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Function;

import static genesis.Constructive.extend;
import static genesis.ProofProgram09.*;

/** Development interventions on explicit proof states, following the rule/argument distinction in Bansal et al. (2019). */
public final class PlanningDiagnostic010 {
    static final int STATES = 768;
    static final int MILLIS = 4000;
    private static final String PROTOCOL = "2251337f95211df97ff4ff09cb41566c0d3bbcc8a94873a09f941119bb95bdcb";
    private static final String FROZEN = "1c588b450126802b098d6e58e1025b42cda47b4e07df8774f8146f6a1b262ccd";

    record Task(String group, String site, int index, String key, Constructive.Proposition statement,
                List<Token> program, String basis, String source, String archivedTrace) {}
    record Location(Obligation focus, List<Obligation> pending, String phase, Token rule, Token premise, List<Token> priorOperand) {}
    record Position(int offset, Location location, int[] features, List<Token> legal, Token expected,
                    Token preferred, int rank, String rejection) {}
    record Forced(List<Token> tokens, String origin) {}
    record Record(String status, int inspected, int modelCalls, int invalid, int operandInvalid, int oracleUses,
                  int deterministic, int alternatives, int resolverWork, int rejectedPlans, long nanos, List<Token> program,
                  List<Edge> path, List<ProofSearch091.Event> events, List<ProofSearch091.Submission> submissions) {}
    record Edge(String origin, String phase, List<Token> tokens, int choices) {}
    record Diagnostic(Task task, LeanVerifier.Outcome teacherAudit, List<Position> positions,
                      ProofSearch091.Result direct, ProofSearch091.Result unrestricted, Record strategy, Record operands) {}
    record Gate(boolean qualified, int strategyRescues, int operandRescues, int expressionPositions,
                int expressionDisagreements, int unrestrictedInvalid, int unrestrictedOperandInvalid) {}
    record Oracle(List<Token> strategy, Map<Location,List<Token>> operands, List<Token> partial) {}
    private record Node(List<Token> tokens, Inspection state, double cost, int decisions,
                        int strategy, List<Edge> path, long order) {}

    static boolean expression(String phase) { return phase.contains("/term-depth-"); }

    public static void diagnose(Path output, Path source094, Path source09, Path weights, Function<int[],float[]> score)
            throws Exception {
        var protocol = Path.of("V010_RESEARCH_PROTOCOL.md");
        if (!Curriculum.sha(protocol).equals(PROTOCOL) || !Curriculum.sha(weights).equals(FROZEN))
            throw new IOException("Registered protocol or starting checkpoint changed");
        Files.createDirectory(output);
        Files.copy(protocol, output.resolve("protocol.md"));
        var tasks = tasks(source094, source09);
        JsonFiles.write(output.resolve("panel.json"), tasks);
        JsonFiles.write(output.resolve("registration.json"), Map.of("protocol", PROTOCOL, "checkpoint", FROZEN,
            "panel", Curriculum.sha(output.resolve("panel.json")), "source094", Curriculum.sha(source094.resolve("evidence.sha256")),
            "source09", Curriculum.sha(source09.resolve("evidence.sha256")), "sealedOutcomesOpened", false));
        var diagnostic = new ArrayList<Diagnostic>();
        var bases = new HashMap<String,Corpus>();
        int i = 0;
        for (var task : tasks) {
            var dir = Files.createDirectory(output.resolve("goal-" + i++));
            var corpus = basis(output, task, bases);
            var context = new Context(corpus.concepts());
            var teacher = inspect(context, task.statement(), task.program(), false, true);
            if (teacher.proof() == null) throw new IOException("Teacher failed typed replay");
            var audit = ProofCampaign09.verify(corpus, task.statement(), teacher.proof(), dir.resolve("teacher"), MILLIS);
            if (audit.decision().status() != LeanVerifier.Status.VERIFIED) throw new IOException("Teacher failed independent replay");
            var positions = positions(task, context, score);
            var oracle = oracle(task, context);
            var direct = ProofSearch091.compare(output, dir.resolve("direct"), corpus, task.statement(),
                ProofSearch091.Mode.DIRECT, null, List.of(), MILLIS, STATES, 4, 4, 1010);
            var unrestricted = ProofSearch091.compare(output, dir.resolve("unrestricted"), corpus, task.statement(),
                ProofSearch091.Mode.GUIDED, new ProofSearch091.Policy(score, false), List.of(), MILLIS, STATES, 4, 4, 1010);
            var strategy = run(output, dir.resolve("strategy"), corpus, task, score, oracle, "strategy", List.of(), null);
            var operands = run(output, dir.resolve("operands"), corpus, task, score, oracle, "operands", List.of(), null);
            var result = new Diagnostic(task, audit, positions, direct, unrestricted, strategy, operands);
            diagnostic.add(result);
            JsonFiles.write(dir.resolve("diagnostic.json"), result);
            System.out.printf("%s/%d %s A=%s B=%s D=%s direct=%s%n", task.site(), task.index(), task.group(),
                strategy.status(), operands.status(), unrestricted.status(), direct.status());
        }
        var gate = gate(diagnostic);
        JsonFiles.write(output.resolve("diagnostic-gate.json"), gate);
        System.out.println(gate);
    }

    private static List<Task> tasks(Path acquisition, Path witnessRun) throws IOException {
        var tasks = new ArrayList<Task>();
        var seen = new HashSet<String>();
        var sites = new HashSet<String>();
        var witnesses = witnessRun.resolve("development");
        var acquiredSeal = archive(acquisition);
        var witnessSeal = archive(witnessRun);
        var frontier = acquisition.resolve("frontier.json");
        authenticate(frontier, acquiredSeal);
        var rows = JsonFiles.JSON.readTree(frontier.toFile());
        for (var group : List.of("LONG_CHAIN", "THEOREM_REWRITE", "SCOPED", "INDUCTION")) {
            int before = tasks.size();
            for (var row : rows) {
                var target = JsonFiles.JSON.treeToValue(row.required("target"), Distillation093.Target.class);
                if (!target.family().name().equals(group) || sites.contains(group + "/" + target.site()) ||
                    seen.contains(target.key())) continue;
                var basis = acquisition.resolve(target.site());
                var receipt = basis.resolve("teacher-only/candidate-" + target.index() + ".json");
                authenticate(receipt, acquiredSeal);
                var teacher = JsonFiles.JSON.readValue(receipt.toFile(), Distillation093.Teacher.class);
                if (!teacher.target().equals(target) || teacher.audit().decision().status() != LeanVerifier.Status.VERIFIED)
                    throw new IOException("Inconsistent archived teacher");
                var program = teacher.program();
                if (group.equals("SCOPED") && !program.contains(Token.CONGR) ||
                    group.equals("INDUCTION") && !program.containsAll(List.of(Token.INDUCT, Token.THEOREM, Token.CONVERT))) continue;
                var trace = acquisition.resolve(row.required("runs").findValuesAsText("trace").stream()
                    .filter(name -> name.endsWith("frozen-768.json")).findFirst().orElseThrow());
                authenticate(trace, acquiredSeal);
                authenticate(basis.resolve("basis.json"), acquiredSeal);
                var certificate = acquisition.resolve(teacher.receipt());
                authenticate(certificate, acquiredSeal);
                if (!Curriculum.sha(certificate).equals(teacher.audit().sourceSha256())) throw new IOException("Teacher source digest differs");
                sites.add(group + "/" + target.site());
                seen.add(target.key());
                tasks.add(new Task(group, target.site(), target.index(), target.key(), target.statement(), program,
                    basis.toString(), receipt.toString(), trace.toString()));
                if (tasks.size() == before + 6) break;
            }
            if (tasks.size() != before + 6) throw new IOException("Too few development targets for " + group);
        }
        authenticate(witnesses.resolve("basis.json"), witnessSeal);
        var witnessRows = witnesses.resolve("rows.json");
        authenticate(witnessRows, witnessSeal);
        for (var row : JsonFiles.JSON.readValue(witnessRows.toFile(), ProofCampaign09.Row[].class)) {
            if (!row.included() || !row.status().equals("VERIFIED") || !row.witnessClass().equals("CONSTRUCTED_SUBTERM") ||
                !seen.add(row.key())) continue;
            var certificate = witnessRun.resolve(row.certificate());
            authenticate(certificate, witnessSeal);
            if (!Curriculum.sha(certificate).equals(row.audit().sourceSha256())) throw new IOException("Witness teacher source digest differs");
            tasks.add(new Task("WITNESS", "witness-development", row.index(), row.key(), row.statement(), row.program(),
                witnesses.toString(), certificate.toString(), ""));
            if (tasks.size() == 30) return List.copyOf(tasks);
        }
        throw new IOException("Too few development witnesses");
    }

    private static Map<Path,String> archive(Path root) throws IOException {
        var files = new HashMap<Path,String>();
        for (String line : Files.readAllLines(root.resolve("evidence.sha256"))) {
            var columns = line.split("  ", 2);
            files.put(Path.of(columns[1]).toAbsolutePath().normalize(), columns[0]);
        }
        return files;
    }

    private static void authenticate(Path path, Map<Path,String> manifest) throws IOException {
        if (!Curriculum.sha(path).equals(manifest.get(path.toAbsolutePath().normalize())))
            throw new IOException("Missing or altered historical artifact " + path);
    }

    static Corpus basis(Path output, Task task, Map<String,Corpus> bases) throws Exception {
        if (!bases.containsKey(task.basis())) {
            var path = Files.createTempDirectory(output, "basis-");
            var stored = ProofCorpus091.storedBasis(Path.of(task.basis()));
            bases.put(task.basis(), LemmaFeasibility.restore(stored.entries(), ObservationStudy.verifier(), path.resolve("native")));
        }
        return bases.get(task.basis());
    }

    private static List<Position> positions(Task task, Context context, Function<int[], float[]> score) {
        var rows = new ArrayList<Position>();
        for (int i = 0; i < task.program().size(); i++) {
            var prefix = task.program().subList(0, i);
            var state = inspect(context, task.statement(), prefix, false, false);
            if (state.legal().size() <= 1) continue;
            var features = ProofState091.encode(context, state, prefix);
            var ordered = ranked(state, score.apply(features));
            var preferred = ordered.getFirst();
            var tried = inspect(context, task.statement(), extend(prefix, preferred), false, false);
            var expected = task.program().get(i);
            rows.add(new Position(i, location(prefix, state), features, state.legal(), expected, preferred,
                ordered.indexOf(expected) + 1, tried.failure() == null ? "" : tried.failure().kind()));
        }
        return List.copyOf(rows);
    }

    static Oracle oracle(Task task, Context context) {
        var strategy = new ArrayList<Token>();
        var operands = new LinkedHashMap<Location,List<Token>>();
        List<Token> partial = List.of();
        for (int i = 0; i < task.program().size(); i++) {
            var prefix = task.program().subList(0, i);
            var state = inspect(context, task.statement(), prefix, false, false);
            if (!expression(state.phase())) {
                strategy.add(task.program().get(i));
            } else if (state.phase().endsWith("/term-depth-0")) {
                if (partial.isEmpty()) partial = List.copyOf(prefix);
                int end = i + termLength(context, task.program(), i);
                operands.putIfAbsent(location(prefix, state), List.copyOf(task.program().subList(i, end)));
            }
        }
        return new Oracle(List.copyOf(strategy), Map.copyOf(operands), partial);
    }

    static int termLength(Context context, List<Token> tokens, int from) {
        var token = tokens.get(from);
        int arity = switch (token) {
            case SUCC -> 1;
            case OP0, OP1 -> context.typed().operations.get(context.operations().get(token.ordinal() - Token.OP0.ordinal())).inputs().size();
            default -> 0;
        };
        int end = from + 1;
        for (int i = 0; i < arity; i++) end += termLength(context, tokens, end);
        return end - from;
    }

    static Location location(List<Token> program, Inspection state) {
        int rule = program.size() - 1;
        while (rule >= 0 && program.get(rule).ordinal() > Token.INDUCT.ordinal()) rule--;
        var operation = rule < 0 ? null : program.get(rule);
        var premise = rule >= 0 && rule + 1 < program.size() && (operation == Token.THEOREM || operation == Token.APPLY)
            ? program.get(rule + 1) : null;
        int offset = rule + (premise == null ? 1 : 2);
        // Keep earlier operands in the identity. A second instantiation need not have the same residual constraints as the first.
        return new Location(state.focused(), state.pending(), state.phase(), operation, premise,
            expression(state.phase()) ? List.copyOf(program.subList(Math.min(program.size(), offset), program.size())) : List.of());
    }

    private static Gate gate(List<Diagnostic> rows) {
        int strategy = 0, operands = 0, expressions = 0, disagreements = 0, invalid = 0, operandInvalid = 0;
        for (var row : rows) {
            if (!row.unrestricted().proved() && row.strategy().status().equals("VERIFIED")) strategy++;
            if (!row.unrestricted().proved() && row.operands().status().equals("VERIFIED")) operands++;
            for (var position : row.positions()) {
                if (!expression(position.location().phase())) continue;
                expressions++;
                if (position.rank() != 1) disagreements++;
            }
            invalid += row.unrestricted().counters().invalid();
            operandInvalid += (int)row.unrestricted().trace().stream()
                .filter(event -> event.status().equals("INVALID") && expression(event.phase())).count();
        }
        boolean qualified = strategy >= 2 || operands >= 2 || expressions > 0 && invalid > 0 &&
            disagreements * 3 >= expressions && operandInvalid * 2 >= invalid;
        return new Gate(qualified, strategy, operands, expressions, disagreements, invalid, operandInvalid);
    }

    interface Resolver {
        List<Forced> resolve(Context context, List<Token> program, Inspection state);
        default int work() { return 0; }
    }

    static Record run(Path root, Path output, Corpus corpus, Task task, Function<int[],float[]> score,
                      Oracle oracle, String arm, List<Token> prefix, Resolver resolver) throws Exception {
        return new Search(root, output, corpus, task, score, oracle, arm, resolver).run(prefix);
    }

    private static List<Token> ranked(Inspection state, float[] logits) {
        return state.legal().stream().sorted(Comparator.comparingDouble((Token t) -> logits[t.ordinal()]).reversed()).toList();
    }

    private static final class Search {
        final Path root, output;
        final Corpus corpus;
        final Task task;
        final Context context;
        final Function<int[],float[]> score;
        final Oracle oracle;
        final String arm;
        final Resolver resolver;
        final long start = System.nanoTime(), deadline = start + MILLIS * 1_000_000L;
        final List<ProofSearch091.Event> events = new ArrayList<>();
        final List<ProofSearch091.Submission> submissions = new ArrayList<>();
        final PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingDouble(Search::priority).thenComparingLong(Node::order));
        final HashSet<List<Token>> seen = new HashSet<>();
        int inspected, calls, invalid, operandInvalid, rejectedPlans, oracleUses, deterministic, alternatives;

        Search(Path root, Path output, Corpus corpus, Task task, Function<int[],float[]> score,
               Oracle oracle, String arm, Resolver resolver) throws IOException {
            this.root = root;
            this.output = Files.createDirectory(output);
            this.corpus = corpus;
            this.task = task;
            context = new Context(corpus.concepts());
            this.score = score;
            this.oracle = oracle;
            this.arm = arm;
            this.resolver = resolver;
        }

        static double priority(Node node) {
            if (node.state().proof() != null) return -1_000_000;
            return node.cost() / Math.sqrt(1 + node.decisions()) + 0.06 * node.state().pending().size()
                - 0.022 * Math.min(42, node.tokens().size());
        }

        boolean available() { return inspected < STATES && System.nanoTime() < deadline; }

        Record run(List<Token> prefix) throws Exception {
            offer(prefix, 0, 0, 0, List.of());
            while (!queue.isEmpty() && System.nanoTime() < deadline && submissions.size() < 4) {
                var node = queue.remove();
                if (node.state().proof() != null) {
                    if (verify(node)) return result("VERIFIED", node);
                } else if (available()) {
                    expand(node);
                } else break;
            }
            return result(available() && submissions.size() < 4 ? "UNRESOLVED" : "RESOURCE_CENSORED", null);
        }

        void expand(Node node) {
            var state = node.state();
            if (arm.equals("strategy") && !expression(state.phase())) {
                if (node.strategy() >= oracle.strategy().size()) { rejectedPlans++; return; }
                var token = oracle.strategy().get(node.strategy());
                if (state.legal().contains(token)) add(node, new Forced(List.of(token), "teacher-strategy"), 0, 1, node.strategy()+1);
                else rejectedPlans++;
                return;
            }
            var options = arm.equals("operands") && expression(state.phase()) ? oracle.operands().get(location(node.tokens(), state)) : null;
            if (options != null && state.legal().contains(options.getFirst())) {
                add(node, new Forced(options, "teacher-operand"), 0, 1, node.strategy());
                return;
            }
            double rawPenalty = 0;
            if (resolver != null && state.phase().endsWith("/term-depth-0")) {
                var resolved = resolver.resolve(context, node.tokens(), state);
                for (var option : resolved) {
                    if (!available()) break;
                    add(node, option, resolved.size() == 1 ? 0 : Math.log(resolved.size()), resolved.size(), node.strategy());
                }
                if (resolved.size() == 1 && resolved.getFirst().origin().equals("deterministic-operand")) return;
                if (!resolved.isEmpty()) rawPenalty = 3;
            }
            if (state.legal().isEmpty()) return;
            float[] logits = new float[Token.values().length];
            if (score != null && state.legal().size() > 1) {
                calls++;
                logits = score.apply(ProofState091.encode(context, state, node.tokens()));
            } else if (resolver != null && score == null && state.phase().equals("rule")) {
                for (var token : state.legal()) logits[token.ordinal()] = switch (token) {
                    case ALL, ASSUME, PAIR, EXISTS, LOCAL, REFL -> 4;
                    case CONGR, THEOREM, APPLY, CONVERT -> 1;
                    default -> 0;
                };
            }
            var legal = ranked(state, logits);
            double best = logits[legal.getFirst().ordinal()];
            double total = 0;
            for (var token : legal) total += Math.exp(logits[token.ordinal()] - best);
            double normalizer = best + Math.log(total);
            for (var option : legal) {
                if (!available()) break;
                if (option == Token.SYM && !node.tokens().isEmpty() && node.tokens().getLast() == Token.SYM) continue;
                String origin = legal.size() == 1 ? "grammar" : score == null ? "symbolic" :
                    expression(state.phase()) ? "neural-expression" : "neural-strategy";
                add(node, new Forced(List.of(option), origin), rawPenalty + normalizer - logits[option.ordinal()], legal.size(), node.strategy());
            }
        }

        void add(Node from, Forced action, double cost, int choices, int strategy) {
            var tokens = from.tokens();
            var path = extend(from.path(), new Edge(action.origin(), from.state().phase(), action.tokens(), choices));
            for (var token : action.tokens()) {
                if (!available()) return;
                tokens = extend(tokens, token);
                if (tokens.size() < from.tokens().size() + action.tokens().size()) {
                    var partial = inspect(context, task.statement(), tokens, false, false);
                    inspected++;
                    if (partial.failure() != null) { reject(tokens, partial); return; }
                }
            }
            if (action.origin().startsWith("teacher")) oracleUses++;
            if (action.origin().equals("deterministic-operand")) deterministic++;
            if (action.origin().equals("symbolic-operand")) alternatives++;
            offer(tokens, from.cost() + cost, from.decisions() + (choices > 1 ? 1 : 0), strategy, path);
        }

        void offer(List<Token> tokens, double cost, int decisions, int strategy, List<Edge> path) {
            if (!available() || !seen.add(tokens)) return;
            var state = inspect(context, task.statement(), tokens, false, false);
            inspected++;
            if (state.failure() != null) reject(tokens, state);
            else queue.add(new Node(tokens, state, cost, decisions, strategy, path, inspected));
        }

        void reject(List<Token> tokens, Inspection state) {
            invalid++;
            if (expression(state.phase())) operandInvalid++;
            events.add(new ProofSearch091.Event("INVALID", tokens, state.failure().kind(), state.phase(), state.pending().size(), 0));
        }

        boolean verify(Node node) throws Exception {
            long left = (deadline - System.nanoTime()) / 1_000_000;
            if (left < 1) return false;
            var dir = output.resolve("submission-" + submissions.size());
            var audit = ProofCampaign09.verify(corpus, task.statement(), node.state().proof(), dir, left);
            submissions.add(new ProofSearch091.Submission(arm, audit.decision().status().name(), node.tokens(), node.state().proof(), audit,
                root.relativize(dir.resolve("Candidate.lean")).toString(), (int)node.path().stream().filter(e -> e.origin().startsWith("neural")).count(), 0));
            return audit.decision().status() == LeanVerifier.Status.VERIFIED;
        }

        Record result(String status, Node node) {
            return new Record(status, inspected, calls, invalid, operandInvalid, oracleUses, deterministic, alternatives,
                resolver == null ? 0 : resolver.work(), rejectedPlans, System.nanoTime() - start,
                node == null ? List.of() : node.tokens(), node == null ? List.of() : node.path(),
                List.copyOf(events), List.copyOf(submissions));
        }
    }

    private PlanningDiagnostic010() {}
}
