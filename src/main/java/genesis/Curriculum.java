package genesis;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static genesis.Typed.*;

final class Curriculum {
    record Plan(int version, String track, long seed, Map<String,List<Integer>> groups, Map<String,Integer> tasksPerGroup,
                Map<String,Integer> minimumInformative, int actionWindow, int continuationNodes, long selectionSeed,
                int modelSeed, int epochs, int lockedTestRuns, int trialSeconds, int heapMiB, int leanRssMiB, int storageMiB) {
        Plan {
            if (version != 1 || !track.equals("B_TRANSFER") || lockedTestRuns != 1 || groups.get("test").size() < 6
                || actionWindow < 3 || actionWindow > 12 || continuationNodes < 1 || continuationNodes > 256
                || epochs < 1 || epochs > 20 || minimumInformative.get("train") < 150
                || minimumInformative.get("validation") < 30) throw new IllegalArgumentException("Invalid curriculum registration");
            var included = groups.values().stream().flatMap(List::stream).toList();
            if (included.stream().distinct().count() != included.size()) throw new IllegalArgumentException("Group crosses partitions");
        }
    }
    record Reserved(int group, int index, String targetDigest, String mathematicalCommitment) {}
    record Seal(String encoding, String plan, String engine, String foundation, String auditor,
                String exposureDigest, Map<String,List<Reserved>> roles, int rejectedCollisions) {}
    record Labels(List<String> outcomes, List<Integer> work, List<String> nativeRoots, int demonstration, boolean informative) {}
    record Example(String task, int group, int step, CurriculumGraph.Graph input, Labels labels) {}
    record NativeDifficulty(String task, int length, int proofDepth, int premiseCount, int maximumFrontier, int nodes,
                            int theoremSteps, List<String> mechanisms, String referenceRoot) {}
    record Rollout(String method, String task, int group, String outcome, int steps, int nativeSubmissions,
                   long policyNanos, String proofRoot, int difficulty, int theoremUse, int congruenceDepth) {}

    static Seal seal(Path directory, Path planPath, Path exposure) throws IOException {
        var plan = read(planPath);
        var roles = new TreeMap<String,List<Reserved>>();
        var seen = new HashSet<String>();
        int rejected = 0;
        for (String role : List.of("train","validation","test")) {
            var tasks = new ArrayList<Reserved>();
            for (int group : plan.groups().get(role)) {
                var world = CurriculumGeneration.world(group);
                int added = 0;
                for (int i = 0; i < 10_000 && added < plan.tasksPerGroup().get(role); i++) {
                    var exercise = CurriculumGeneration.exercise(plan.seed(), group, i, world, role.equals("test"));
                    String risk = CurriculumGraph.riskFingerprint(exercise.task(), world.context());
                    var proof = CurriculumGeneration.reference(exercise, new CurriculumWorld(world.context()));
                    if (!seen.add(risk)) {
                        rejected++;
                        continue;
                    }
                    if (exercise.task().premises().size() < 4 || new TypedProofSearch(world.context(), 192, () -> false, false)
                        .convertible(exercise.task().statement())) throw new IOException("Trivial exercise outside registered design");
                    // The statement is committed without releasing the reference path.
                    tasks.add(new Reserved(group, i, risk, hash(exercise.task())));
                    added++;
                }
                if (added != plan.tasksPerGroup().get(role)) throw new IOException("Could not fill registered group " + group);
            }
            roles.put(role, List.copyOf(tasks));
        }
        var env = sources();
        var seal = new Seal("curriculum-seal-1", sha(planPath), Experiment.engineHash(), Experiment.digest(env.foundation()),
            Experiment.digest(env.auditor()), sha(exposure), roles, rejected);
        Files.createDirectory(directory);
        Files.copy(planPath, directory.resolve("plan.json"));
        Files.copy(exposure, directory.resolve("exposure.json"));
        JsonFiles.write(directory.resolve("seal.json"), seal);
        return seal;
    }

    static Map<String,Object> develop(Path directory, Path sealed) throws Exception {
        var prep = open(sealed);
        Files.createDirectory(directory);
        Path data = Files.createDirectory(directory.resolve("training-data"));
        var summary = new TreeMap<String,Object>();
        for (String role : List.of("train","validation")) {
            var list = new ArrayList<NativeDifficulty>();
            var baselines = new ArrayList<Rollout>();
            int informative = 0;
            int states = 0;
            int allActions = 0;
            int checkedPaths = 0;
            long verifierNanos = 0;
            try (var rows = Files.newBufferedWriter(data.resolve(role + ".jsonl"))) {
                for (int group : prep.plan().groups().get(role)) {
                    var world = CurriculumGeneration.world(group);
                    verifyContext(prep, directory, world, group);
                    var environment = new CurriculumWorld(world.context());
                    var mathematical = new ArrayList<LeanVerifier.Declaration>();
                    var dataset = new ArrayList<Example>();
                    int[] counter = {2_000_000 + group * 120_000};
                    for (var entry : prep.seal().roles().get(role).stream().filter(r -> r.group() == group).toList()) {
                        var exercise = verifyTarget(prep, role, entry, world);
                        var task = exercise.task();
                        var reference = CurriculumGeneration.reference(exercise, environment);
                        String ref = add(mathematical, counter, task, reference);
                        list.add(difficulty(task, reference, environment, ref));
                        var state = environment.initial(task);
                        for (int step = 0; step < Math.min(reference.size(), 3); step++) {
                            var actions = environment.offer(task, state);
                            if (actions.size() > prep.plan().actionWindow()) throw new IOException("Registered action width exceeded");
                            if (actions.size() >= 2) {
                                var observed = new ArrayList<String>();
                                var work = new ArrayList<Integer>();
                                var roots = new ArrayList<String>();
                                for (var first : actions) {
                                    var continuation = environment.find(task, environment.advance(state, first),
                                        prep.plan().continuationNodes());
                                    work.add(continuation.expanded());
                                    if (continuation.actions() == null) {
                                        observed.add("UNRESOLVED");
                                        roots.add("");
                                    } else {
                                        var path = new ArrayList<>(reference.subList(0, step));
                                        path.add(first);
                                        path.addAll(continuation.actions());
                                        observed.add("VERIFIED");
                                        roots.add(add(mathematical, counter, task, path));
                                    }
                                }
                                boolean contrast = observed.contains("VERIFIED") && observed.contains("UNRESOLVED");
                                var labels = new Labels(observed, work, roots, actions.indexOf(reference.get(step)), contrast);
                                dataset.add(new Example(task.id(), group, step, CurriculumGraph.make(task, world.context(), state, actions), labels));
                                if (contrast) informative++;
                                states++;
                                allActions += actions.size();
                            }
                            state = environment.advance(state, reference.get(step));
                        }
                        for (String method : List.of("random", "symbolic")) {
                            baselines.add(run(task, world, environment, prep.plan(), method, null, mathematical, counter));
                        }
                    }
                    var result = certify(prep, directory, world, mathematical, group);
                    verifierNanos += result.batch().verifierNanos();
                    checkedPaths += mathematical.size();
                    for (var row : dataset) line(rows, row);
                }
            }
            JsonFiles.write(directory.resolve(role + "-difficulty.json"), list);
            JsonFiles.write(directory.resolve(role + "-baselines.json"), baselines);
            int symbolicSolves = (int) baselines.stream().filter(r -> r.method().equals("symbolic") && r.outcome().equals("VERIFIED")).count();
            int randomSolves = (int) baselines.stream().filter(r -> r.method().equals("random") && r.outcome().equals("VERIFIED")).count();
            summary.put(role, Map.of("tasks", list.size(), "states", states, "actions", allActions, "informative", informative,
                "symbolicSolves", symbolicSolves, "randomSolves", randomSolves, "checkedRoots", checkedPaths,
                "nativeVerifierNanos", verifierNanos, "groups", prep.plan().groups().get(role).size()));
        }
        verifyExposure(sealed.resolve("exposure.json"), prep.seal());
        boolean ready = true;
        for (String role : List.of("train","validation")) {
            var fields = JsonFiles.JSON.valueToTree(summary.get(role));
            int solved = fields.required("symbolicSolves").asInt(), tasks = fields.required("tasks").asInt();
            ready &= fields.required("informative").asInt() >= prep.plan().minimumInformative().get(role) && solved > 0 && solved < tasks;
        }
        var summaryResult = Map.<String,Object>of("version", 1, "readiness", ready ? "QUALIFIED_TRANSFER_RESEARCH" : "BLOCKED",
            "seal", sha(sealed.resolve("seal.json")), "plan", prep.seal().plan(), "engine", prep.seal().engine(),
            "train", sha(data.resolve("train.jsonl")), "validation", sha(data.resolve("validation.jsonl")), "metrics", summary,
            "productionPromotion", false);
        JsonFiles.write(directory.resolve("qualification.json"), summaryResult);
        return summaryResult;
    }

    private static void verifyExposure(Path path, Seal seal) throws IOException {
        var report = JsonFiles.JSON.readTree(path.toFile());
        int max = report.required("maxPremiseCount").asInt();
        require(sha(path).equals(seal.exposureDigest()) && max < 4 && report.required("auditedCorpora").asInt() >= 20
            && !report.required("historicalWeightsInherited").asBoolean()
            && report.required("unresolvedRelevantArtifacts").asInt() == 0, "Historical exposure screen did not pass");
    }

    static Rollout run(CurriculumWorld.Task task, CurriculumGeneration.World world, CurriculumWorld environment, Plan plan,
                       String method, LinePolicy policy, List<LeanVerifier.Declaration> nativeClaims, int[] counter) throws Exception {
        var state = environment.initial(task);
        var route = new ArrayList<CurriculumWorld.Action>();
        var random = new java.util.Random(plan.selectionSeed() ^ task.id().hashCode());
        long start = System.nanoTime();
        while (state.remaining() > 0 && !state.current().equals(task.goal().right())) {
            var actions = environment.offer(task, state);
            if (actions.isEmpty()) break;
            if (actions.size() > plan.actionWindow()) throw new IOException("Registered action width exceeded");
            int choice;
            if (method.equals("random")) choice = random.nextInt(actions.size());
            else {
                var graph = CurriculumGraph.make(task, world.context(), state, actions);
                if (method.equals("symbolic")) {
                    choice = 0;
                    for (int i = 1; i < actions.size(); i++) {
                        if (priority(graph, i) < priority(graph, choice)) choice = i;
                    }
                } else {
                    choice = policy.choose(method, graph);
                }
            }
            if (choice < 0 || choice >= actions.size()) throw new IOException("Masked or invalid policy action");
            var action = actions.get(choice);
            route.add(action);
            state = environment.advance(state, action);
        }
        boolean complete = state.current().equals(task.goal().right());
        long work = System.nanoTime() - start;
        String root = complete ? add(nativeClaims, counter, task, route) : "";
        return new Rollout(method, task.id(), task.group(), complete ? "VERIFIED" : "UNRESOLVED", route.size(),
            complete ? 1 : 0, work, root, 0,
            (int) route.stream().filter(CurriculumWorld.Action::theorem).count(),
            route.stream().mapToInt(a -> a.path().size()).max().orElse(0));
    }

    private static double priority(CurriculumGraph.Graph graph, int index) {
        var f = graph.actionFeatures().get(index);
        return f.getFirst() - 0.06 * f.get(3) + 0.01 * f.get(1);
    }

    private static NativeDifficulty difficulty(CurriculumWorld.Task task, List<CurriculumWorld.Action> reference,
                                               CurriculumWorld environment, String root) {
        var state = environment.initial(task);
        int width = 0;
        int maximumDepth = 0;
        var mechanisms = new java.util.TreeSet<String>();
        for (var step : reference) {
            width = Math.max(width, environment.offer(task, state).size());
            state = environment.advance(state, step);
            maximumDepth = Math.max(maximumDepth, step.path().size());
            mechanisms.add(step.theorem() ? "VERIFIED_LEMMA" : "LOCAL_PREMISE");
            if (step.reverse()) mechanisms.add("SYMMETRY");
            if (!step.path().isEmpty()) mechanisms.add("CONGRUENCE");
        }
        if (reference.size() > 1) mechanisms.add("TRANSITIVITY");
        return new NativeDifficulty(task.id(), reference.size(), proofDepth(CurriculumWorld.proof(reference)),
            task.premises().size(), width, nodes(task.goal()) + maximumDepth,
            (int) reference.stream().filter(CurriculumWorld.Action::theorem).count(), List.copyOf(mechanisms), root);
    }

    private static int proofDepth(Proof proof) {
        return switch (proof) {
            case Chain p -> 1 + Math.max(proofDepth(p.first()), proofDepth(p.second()));
            case Symmetry p -> 1 + proofDepth(p.inner());
            case Congruence p -> 1 + proofDepth(p.inner());
            default -> 1;
        };
    }

    static String add(List<LeanVerifier.Declaration> roots, int[] number, CurriculumWorld.Task task,
                      List<CurriculumWorld.Action> path) {
        var candidate = new Concept.Proposal(number[0]++, new Claim(task.statement(), CurriculumWorld.proof(path)), List.of());
        String name = "Genesis." + candidate.name();
        roots.add(new LeanVerifier.Declaration(name, "theorem", Concept.lean(candidate), null));
        return name;
    }

    static Prep open(Path directory) throws Exception {
        var plan = read(directory.resolve("plan.json"));
        var seal = JsonFiles.JSON.readValue(directory.resolve("seal.json").toFile(), Seal.class);
        var environment = sources();
        require(seal.plan().equals(sha(directory.resolve("plan.json"))) && seal.engine().equals(Experiment.engineHash())
            && seal.foundation().equals(Experiment.digest(environment.foundation()))
            && seal.auditor().equals(Experiment.digest(environment.auditor())), "Incompatible frozen curriculum environment");
        verifyExposure(directory.resolve("exposure.json"), seal);
        var risks = new HashSet<String>();
        for (var role : plan.groups().keySet()) {
            require(seal.roles().get(role).size() == plan.groups().get(role).size() * plan.tasksPerGroup().get(role),
                "Incomplete sealed group");
            for (var entry : seal.roles().get(role)) {
                require(plan.groups().get(role).contains(entry.group()) && risks.add(entry.targetDigest()), "Target collision or role violation");
            }
        }
        var verifier = new LeanVerifier(LeanVerifier.executable(), environment.auditor(), environment.foundation(), Config.defaults(plan.seed()));
        return new Prep(plan, seal, verifier);
    }

    static void verifyContext(Prep p, Path output, CurriculumGeneration.World world, int group) throws Exception {
        p.verifier().checkExercises(output.resolve("context-" + group), declarations(world), List.of(), 25_000);
    }

    static LeanVerifier.Checked certify(Prep p, Path output, CurriculumGeneration.World world,
                                       List<LeanVerifier.Declaration> claims, int group) throws Exception {
        var result = p.verifier().checkExercises(output.resolve("exercises-" + group), declarations(world), claims, 35_000);
        JsonFiles.write(output.resolve("receipts-" + group + ".json"), result);
        return result;
    }

    private static List<LeanVerifier.Declaration> declarations(CurriculumGeneration.World world) {
        return world.declarations().stream().map(c -> new LeanVerifier.Declaration("Genesis." + c.name(), c.kind(),
            Concept.lean(c), null)).toList();
    }

    static CurriculumGeneration.Exercise verifyTarget(Prep p, String role, Reserved entry, CurriculumGeneration.World world)
            throws IOException {
        var ex = CurriculumGeneration.exercise(p.plan().seed(), entry.group(), entry.index(), world, role.equals("test"));
        require(entry.mathematicalCommitment().equals(hash(ex.task()))
            && entry.targetDigest().equals(CurriculumGraph.riskFingerprint(ex.task(), world.context())), "Target commitment changed");
        return ex;
    }

    record Prep(Plan plan, Seal seal, LeanVerifier verifier) {}
    private record Sources(String auditor, String foundation) {}
    private static Sources sources() throws IOException {
        return new Sources(Files.readString(Path.of("lean/StructuralAuditV2.lean")), Files.readString(Path.of("lean/Foundation.lean")));
    }
    static Plan read(Path p) throws IOException { return JsonFiles.JSON.readValue(p.toFile(), Plan.class); }
    static String sha(Path p) throws IOException { return JsonFiles.sha256(Files.readAllBytes(p)); }
    static String hash(Object value) throws IOException { return JsonFiles.sha256(JsonFiles.JSON.writeValueAsBytes(value)); }
    static void require(boolean valid, String why) throws IOException { if (!valid) throw new IOException(why); }
    static void line(BufferedWriter writer, Object value) throws IOException {
        writer.write(JsonFiles.JSON.writeValueAsString(value));
        writer.newLine();
    }
    interface LinePolicy { int choose(String method, CurriculumGraph.Graph graph) throws Exception; }
    private Curriculum() {}
}
