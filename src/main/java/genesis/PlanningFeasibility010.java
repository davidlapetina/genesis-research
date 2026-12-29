package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

import genesis.PlanningDiagnostic010.Record;

import static genesis.PlanningDiagnostic010.*;
import static genesis.ProofProgram09.*;

/** Test constraint-guided completion before enabling any learned planner. */
public final class PlanningFeasibility010 {
    record Reconstruction(String status, int resolved, int deterministic, int ambiguity, String missingPhase,
                          List<Token> program, LeanVerifier.Outcome audit) {}
    record Result(Task task, Reconstruction reconstruction, Record control, Record constrained, Record symbolic,
                  boolean novelClosure, int viableAmbiguities, int ambiguityAuditWork) {}
    record Gate(boolean qualified, boolean reconstructionGate, boolean invalidityGate, boolean newClosureGate,
                boolean decisionGate, int reconstructed, int reconstructedStrata, int prefixRawInvalid,
                int prefixResolvedInvalid, int prefixRawStates, int prefixResolvedStates, double invalidRateReduction,
                int rewriteGains, int otherGains, int ambiguousProofs, int ambiguousStrata) {}

    public static void feasibility(Path root, Path acquisition, Path witness, Path weights, Function<int[],float[]> score)
            throws Exception {
        var gate = JsonFiles.JSON.readValue(root.resolve("diagnostic-gate.json").toFile(), PlanningDiagnostic010.Gate.class);
        if (!gate.qualified()) throw new IOException("Registered diagnostic gate did not open");
        var registration = JsonFiles.JSON.readTree(root.resolve("registration.json").toFile());
        check(root.resolve("panel.json"), registration.required("panel").asText());
        check(root.resolve("protocol.md"), registration.required("protocol").asText());
        check(weights, registration.required("checkpoint").asText());
        check(acquisition.resolve("evidence.sha256"), registration.required("source094").asText());
        check(witness.resolve("evidence.sha256"), registration.required("source09").asText());
        var tasks = JsonFiles.JSON.readValue(root.resolve("panel.json").toFile(), Task[].class);
        var directory = Files.createDirectory(root.resolve("feasibility"));
        var bases = new HashMap<String,Corpus>();
        var results = new ArrayList<Result>();
        for (int i = 0; i < tasks.length; i++) {
            var task = tasks[i];
            var previous = JsonFiles.JSON.readValue(root.resolve("goal-" + i + "/diagnostic.json").toFile(), Diagnostic.class);
            if (!task.equals(previous.task())) throw new IOException("Panel differs from the original diagnosis");
            var out = Files.createDirectory(directory.resolve("goal-" + i));
            var corpus = basis(directory, task, bases);
            var context = new Context(corpus.concepts());
            var oracle = oracle(task, context);
            var reconstruction = reconstruct(corpus, context, task, out);
            var blind = new Task(task.group(), task.site(), task.index(), task.key(), task.statement(),
                List.of(), task.basis(), "", "");
            var control = run(root, out.resolve("prefix-control"), corpus, blind, score, null, "prefix-control", oracle.partial(), null);
            var constrained = run(root, out.resolve("prefix-constrained"), corpus, blind, score, null, "prefix-constrained", oracle.partial(),
                new OperandConstraints010());
            var symbolic = run(root, out.resolve("symbolic"), corpus, blind, null, null, "factorized-symbolic", List.of(),
                new OperandConstraints010());
            boolean novel = symbolic.status().equals("VERIFIED") && !previous.unrestricted().proved() && !previous.direct().proved();
            var ambiguity = checkedAmbiguity(context, blind, symbolic);
            var result = new Result(task, reconstruction, control, constrained, symbolic, novel, ambiguity[0], ambiguity[1]);
            JsonFiles.write(out.resolve("result.json"), result);
            results.add(result);
            System.out.printf("%s/%d %s reconstruction=%s prefix=%s/%s symbolic=%s%n", task.site(), task.index(), task.group(),
                reconstruction.status(), control.status(), constrained.status(), symbolic.status());
        }
        var result = summarize(results);
        JsonFiles.write(directory.resolve("summary.json"), result);
        System.out.println(result.get("gate"));
    }

    private static void check(Path path, String digest) throws IOException {
        if (!Curriculum.sha(path).equals(digest)) throw new IOException("Changed study input " + path);
    }

    private static Reconstruction reconstruct(Corpus corpus, Context context, Task task, Path out) throws Exception {
        var resolver = new OperandConstraints010();
        var prefix = new ArrayList<Token>();
        int resolved = 0, fixed = 0, ambiguity = 0;
        for (int i = 0; i < task.program().size();) {
            var state = inspect(context, task.statement(), prefix, false, false);
            if (!expression(state.phase())) {
                prefix.add(task.program().get(i++));
                continue;
            }
            int next = i + termLength(context, task.program(), i);
            var operand = task.program().subList(i, next);
            var options = resolver.resolve(context, prefix, state);
            var match = options.stream().filter(option -> option.tokens().equals(operand)).findFirst();
            if (match.isEmpty())
                return new Reconstruction("OPEN_EXPRESSION", resolved, fixed, ambiguity, state.phase(), List.copyOf(prefix), null);
            resolved++;
            if (match.get().origin().equals("deterministic-operand")) fixed++;
            else ambiguity++;
            prefix.addAll(operand);
            i = next;
        }
        var checked = inspect(context, task.statement(), prefix, false, false);
        if (checked.proof() == null) throw new IOException("Reconstructed program is incomplete");
        var audit = ProofCampaign09.verify(corpus, task.statement(), checked.proof(), out.resolve("teacher-reconstruction"), MILLIS);
        return new Reconstruction(audit.decision().status().name(), resolved, fixed, ambiguity, "", List.copyOf(prefix), audit);
    }

    private static int[] checkedAmbiguity(Context context, Task task, Record symbolic) {
        var prefix = new ArrayList<Token>();
        var resolver = new OperandConstraints010();
        int meaningful = 0, checked = 0;
        for (var edge : symbolic.path()) {
            if (edge.origin().equals("symbolic-operand") && edge.choices() > 1 && checked < STATES) {
                var state = inspect(context, task.statement(), prefix, false, false);
                checked++;
                var candidates = resolver.resolve(context, prefix, state);
                int viable = 0;
                for (var candidate : candidates) {
                    if (checked >= STATES || viable == 2) break;
                    var continuation = new ArrayList<>(prefix);
                    continuation.addAll(candidate.tokens());
                    var trial = inspect(context, task.statement(), continuation, false, false);
                    checked++;
                    if (trial.failure() == null) viable++;
                }
                if (viable >= 2) meaningful++;
            }
            prefix.addAll(edge.tokens());
        }
        return new int[]{meaningful, checked};
    }

    private static Map<String,Object> summarize(List<Result> results) {
        int rebuilt = 0, rawBad = 0, constrainedBad = 0, rawStates = 0, constrainedStates = 0;
        int rewrite = 0, other = 0, ambiguous = 0;
        var rebuiltGroups = new HashSet<String>();
        var ambiguousGroups = new HashSet<String>();
        var strata = new TreeMap<String,Map<String,Integer>>();
        var missing = new TreeMap<String,Integer>();
        for (var row : results) {
            var group = row.task().group();
            var stratum = strata.computeIfAbsent(group, ignored -> new TreeMap<>());
            stratum.merge("goals", 1, Integer::sum);
            stratum.merge("prefixControl", row.control().status().equals("VERIFIED") ? 1 : 0, Integer::sum);
            stratum.merge("prefixConstrained", row.constrained().status().equals("VERIFIED") ? 1 : 0, Integer::sum);
            stratum.merge("symbolic", row.symbolic().status().equals("VERIFIED") ? 1 : 0, Integer::sum);
            stratum.merge("symbolicStates", row.symbolic().inspected(), Integer::sum);
            stratum.merge("symbolicResolverWork", row.symbolic().resolverWork(), Integer::sum);
            rawBad += row.control().operandInvalid();
            rawStates += row.control().inspected();
            constrainedBad += row.constrained().operandInvalid();
            constrainedStates += row.constrained().inspected();
            var reco = row.reconstruction();
            if (reco.status().equals("VERIFIED") && reco.resolved() > 0) {
                rebuilt++;
                rebuiltGroups.add(group);
                stratum.merge("reconstructed", 1, Integer::sum);
            } else if (!reco.missingPhase().isEmpty()) missing.merge(reco.missingPhase(), 1, Integer::sum);
            if (row.novelClosure()) {
                stratum.merge("novelVerified", 1, Integer::sum);
                if (group.equals("THEOREM_REWRITE")) rewrite++; else other++;
            }
            if (row.viableAmbiguities() > 0) {
                ambiguous++;
                ambiguousGroups.add(group);
                stratum.merge("proofsWithAmbiguity", 1, Integer::sum);
            }
        }
        double reduction = rawBad == 0 ? 0 : 1 - ((double)constrainedBad / constrainedStates) / ((double)rawBad / rawStates);
        boolean a = rebuilt >= 18 && rebuiltGroups.size() >= 4;
        boolean b = reduction >= .25 && rawBad - constrainedBad >= 10;
        boolean c = rewrite >= 2 && other >= 1;
        boolean d = ambiguous >= 3 && ambiguousGroups.size() >= 2;
        return Map.of("gate", new Gate(a && b && c && d, a, b, c, d, rebuilt, rebuiltGroups.size(), rawBad, constrainedBad,
            rawStates, constrainedStates, reduction, rewrite, other, ambiguous, ambiguousGroups.size()), "strata", strata,
            "firstUnresolvedTeacherConstraint", missing);
    }

    private PlanningFeasibility010() {}
}
