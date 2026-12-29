package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Budget-frontier acquisition and matched evaluation over the unchanged v0.9.1 prover. */
public final class Distillation093 {
    static final String FROZEN = "1c588b450126802b098d6e58e1025b42cda47b4e07df8774f8146f6a1b262ccd";
    private static final String V092 = "52be6419fc8189bb2e5a120d5630ad4281c66542b0c95961d73ffd7a8c032cde";
    static final List<Integer> BUDGETS = List.of(384, 768, 1600, 3200);
    private static final List<Curriculum092.Family> FAMILIES = List.of(Curriculum092.Family.SCOPED,
        Curriculum092.Family.LONG_CHAIN, Curriculum092.Family.INDUCTION, Curriculum092.Family.THEOREM_REWRITE);
    private static final List<Long> PILOT = List.of(95111L, 95723L, 96157L, 96973L);
    private static final List<Long> EXPAND = List.of(97213L, 97961L, 98479L, 99317L);
    private static final List<Long> VALIDATION = List.of(101033L, 101947L);
    private static final List<Long> EVALUATION = List.of(102667L, 103801L, 104933L, 105971L, 107071L);
    private static final Set<String> INVALID = Set.of("INVALID_CONGRUENCE_CONTEXT", "INVALID_CONVERSION",
        "DEGENERATE_TRANSITIVITY", "INCORRECT_HYPOTHESIS_REFERENCE", "INCORRECT_THEOREM_APPLICATION");

    record Target(String site, int index, String role, Curriculum092.Family family, String recipe, String key, Proposition statement) {}
    record Teacher(Target target, List<Token> program, LeanVerifier.Outcome audit, String receipt) {}
    record Run(Target target, String arm, int budget, String status, long nanos, ProofSearch091.Counter counters,
               String trace, TypedProofSearch.Finite finite) {}
    record Frontier(Target target, String category, int firstBudget, List<Run> runs) {}
    record Acquired(Target target, String category, int budget, String receipt, List<String> skeleton, ProofCorpus091.Lesson lesson) {}
    record Decision(int offset, List<Token> prefix, String phase, Obligation focus, List<Obligation> pending,
                    Token chosen, Map<Token,Double> probabilities, int[] features) {}
    record Pair(String key, String site, Curriculum092.Family family, int offset, Token positive, Token negative,
                InvalidAt failure, boolean seenInSearch, Decision decision) {}

    private final Path run;
    private final LeanVerifier verifier;
    private final Map<String,Corpus> corpora = new HashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final List<Frontier> frontier = new ArrayList<>();
    private final List<Acquired> acquired = new ArrayList<>();
    private final List<Acquired> teachers = new ArrayList<>();
    private final List<Pair> pairs = new ArrayList<>();

    Distillation093(Path run) throws Exception {
        this.run = run;
        this.verifier = ObservationStudy.verifier();
    }

    public static void collect(Path output, Path v091, Path v092, Function<int[],float[]> frozen) throws Exception {
        var root = Files.createDirectory(output).toRealPath();
        var study = new Distillation093(root);
        var selected = JsonFiles.JSON.readTree(v091.resolve("fit/selected.json").toFile());
        var checkpoint = v091.resolve("fit").resolve(selected.required("weights").asText());
        if (!Curriculum.sha(checkpoint).equals(FROZEN) || !Curriculum.sha(v092.resolve("evidence.sha256")).equals(V092)) {
            throw new IOException("Historical checkpoint or archive changed");
        }
        Files.copy(checkpoint, root.resolve("frozen.weights"));
        Files.copy(Path.of("V093_RESEARCH_PROTOCOL.md"), root.resolve("protocol.md"));
        JsonFiles.write(root.resolve("registration.json"), Map.of("checkpoint", FROZEN, "v092", V092,
            "v091", Curriculum.sha(v091.resolve("evidence.sha256")), "protocol", Curriculum.sha(root.resolve("protocol.md")),
            "lean", study.verifier.binaryHash(), "core", study.verifier.coreHash(), "budgets", BUDGETS,
            "ordinary", 768, "registrationClosed", true));
        study.seen.addAll(List.of(JsonFiles.JSON.readValue(v092.resolve("screened-statements.json").toFile(), String[].class)));
        study.collect(frozen);
    }

    private void collect(Function<int[],float[]> scorer) throws Exception {
        var search = Files.createDirectory(run.resolve("frontier-search"));
        acquire(generate("pilot", PILOT, FAMILIES, 2), search, scorer);
        var pilot = gate(4);
        JsonFiles.write(run.resolve("pilot-gate.json"), pilot);
        System.out.println("Pilot " + pilot);
        if ((boolean)pilot.get("qualified")) acquire(generate("expansion", EXPAND, FAMILIES, 2), search, scorer);

        var validation = generate("validation", VALIDATION, FAMILIES, 1);
        var evaluation = generate("evaluation", EVALUATION, FAMILIES, 2);
        var preservation = generate("preservation", List.of(109357L),
            List.of(Curriculum092.Family.SCOPED, Curriculum092.Family.REUSE), 3);
        var unplanted = unplanted();
        int familyCount = (int)evaluation.stream().map(Target::site).distinct().count();
        var cohorts = Map.of("validation", validation, "evaluation", evaluation, "preservation", preservation, "unplanted", unplanted);
        var seals = new TreeMap<String,String>();
        for (var entry : cohorts.entrySet()) {
            var out = run.resolve(entry.getKey() + ".json");
            JsonFiles.write(out, entry.getValue());
            seals.put(entry.getKey(), Curriculum.sha(out));
        }
        JsonFiles.write(run.resolve("cohort-seals.json"), seals);
        JsonFiles.write(run.resolve("qualification.json"), Map.of("qualified", evaluation.size() >= 30 && familyCount == 5,
            "evaluation", evaluation.size(), "lineages", familyCount, "validation", validation.size(),
            "withinMechanism", true, "compositionalOutcomesOpened", false));
        JsonFiles.write(run.resolve("frontier.json"), frontier);
        JsonFiles.write(run.resolve("acquired.json"), acquired);
        JsonFiles.write(run.resolve("teacher-control.json"), teachers);
        JsonFiles.write(run.resolve("contrast.json"), pairs);
        var finalGate = new TreeMap<>(gate(6));
        long pairTargets = pairs.stream().map(Pair::key).distinct().count();
        long pairFamilies = pairs.stream().map(Pair::family).distinct().count();
        finalGate.put("contrastQualified", pairs.size() >= 12 && pairTargets >= 4 && pairFamilies >= 2);
        finalGate.put("pairs", pairs.size());
        finalGate.put("pairTargets", pairTargets);
        finalGate.put("pairFamilies", pairFamilies);
        finalGate.put("acquiredSeal", Curriculum.sha(run.resolve("acquired.json")));
        finalGate.put("teacherSeal", Curriculum.sha(run.resolve("teacher-control.json")));
        finalGate.put("contrastSeal", Curriculum.sha(run.resolve("contrast.json")));
        JsonFiles.write(run.resolve("acquisition-gate.json"), finalGate);
        System.out.println("Final acquisition " + finalGate);
    }

    private Map<String,Object> gate(int minimum) {
        var gap = acquired.stream().filter(a -> a.category().equals("C")).toList();
        long lines = gap.stream().map(a -> a.target().site()).distinct().count();
        long mechanisms = gap.stream().map(a -> a.target().family()).distinct().count();
        return Map.of("qualified", gap.size() >= minimum && lines >= 2 && mechanisms >= 2,
            "goals", frontier.size(), "acquired", acquired.size(), "categoryC", gap.size(), "lineages", lines, "families", mechanisms);
    }

    private List<Target> generate(String role, List<Long> seeds, List<Curriculum092.Family> families, int count) throws Exception {
        var targets = new ArrayList<Target>();
        for (long seed : seeds) {
            var site = role + "-" + seed;
            var folder = Files.createDirectory(run.resolve(site));
            var teacherDir = Files.createDirectory(folder.resolve("teacher-only"));
            var world = ProofFirst09.world(seed);
            var base = ProofCampaign09.createBasis(run, folder, verifier, world);
            corpora.put(site, base);
            var ctx = new Context(base.concepts());
            var rng = new Random(seed ^ 0x9300L);
            int index = 0;
            for (var family : families) {
                int accepted = 0;
                for (int draws = 0; draws < 36 && accepted < count; draws++) {
                    var candidate = Curriculum092.generate(rng, world, family);
                    var derived = candidate.derivation();
                    var key = ProofCorpus091.canonical(derived.goal(), ctx);
                    if (seen.contains(key)) continue;
                    var proof = inspect(ctx, derived.goal(), derived.program(), false, false).proof();
                    if (proof == null) throw new IOException("Teacher failed typed replay " + site + " " + family);
                    if (!ProofCampaign09.quality(ctx, derived.goal(), proof, derived.program(), false).useful()) continue;
                    var target = new Target(site, index++, role, family, candidate.family(), key, derived.goal());
                    var nativeDir = teacherDir.resolve("candidate-" + target.index());
                    var audit = ProofCampaign09.verify(base, target.statement(), proof, nativeDir, 4000);
                    var receipt = run.relativize(nativeDir.resolve("Candidate.lean")).toString();
                    JsonFiles.write(teacherDir.resolve("candidate-" + target.index() + ".json"), new Teacher(target, derived.program(), audit, receipt));
                    if (audit.decision().status() != LeanVerifier.Status.VERIFIED) continue;
                    targets.add(target);
                    seen.add(key);
                    accepted++;
                }
            }
        }
        return List.copyOf(targets);
    }

    private List<Target> unplanted() throws Exception {
        long seed = 108301L;
        String site = "unplanted-" + seed;
        var folder = Files.createDirectory(run.resolve(site));
        var base = ProofCampaign09.createBasis(run, folder, verifier, ProofFirst09.world(seed));
        var ctx = new Context(base.concepts());
        var rng = new Random(seed);
        var targets = new ArrayList<Target>();
        for (int i = 0; i < 48 && targets.size() < 12; i++) {
            var statement = Curriculum092.unplanted(rng, ctx, i);
            var key = ProofCorpus091.canonical(statement, ctx);
            if (seen.add(key)) targets.add(new Target(site, i, "unplanted", null, i % 2 == 0 ? "grammar" : "mutation", key, statement));
        }
        return List.copyOf(targets);
    }

    private void acquire(List<Target> targets, Path search, Function<int[],float[]> scorer) throws Exception {
        var policy = new ProofSearch091.Policy(scorer, false);
        for (var target : targets) {
            var dir = Files.createDirectory(search.resolve(target.site() + "-" + target.index()));
            var runs = new ArrayList<Run>();
            var results = new ArrayList<ProofSearch091.Result>();
            for (int budget : BUDGETS) runs.add(search(dir, target, "frozen", budget, policy, null, results));
            var category = classify(results);
            var first = results.stream().filter(ProofSearch091.Result::proved).findFirst().orElse(null);
            int budget = first == null ? 0 : BUDGETS.get(results.indexOf(first));
            frontier.add(new Frontier(target, category, budget, List.copyOf(runs)));
            if (first == null || !List.of("A", "B", "C").contains(category)) continue;
            var proof = first.submissions().stream().filter(s -> s.status().equals("VERIFIED")).findFirst().orElseThrow();
            var ctx = new Context(corpus(target.site()).concepts());
            var quality = ProofCampaign09.quality(ctx, target.statement(), proof.proof(), proof.program(), false);
            if (!quality.useful()) continue;
            acquired.add(new Acquired(target, category, budget, proof.certificate(), quality.skeleton(),
                lesson(target, ctx, proof.program())));
            if (!category.equals("C")) continue;
            pairs.addAll(decisions(ctx, target, proof.program(), scorer, first, dir));

            // The learner's teacher arm is populated only after search terminates.
            var teacherPath = run.resolve(target.site()).resolve("teacher-only/candidate-" + target.index() + ".json");
            var teacher = JsonFiles.JSON.readValue(teacherPath.toFile(), Teacher.class);
            if (!teacher.target().equals(target) || teacher.audit().decision().status() != LeanVerifier.Status.VERIFIED ||
                !Curriculum.sha(run.resolve(teacher.receipt())).equals(teacher.audit().sourceSha256())) {
                throw new IOException("Teacher certificate changed");
            }
            teachers.add(new Acquired(target, "TEACHER", 0, teacher.receipt(), List.of(), lesson(target, ctx, teacher.program())));
        }
    }

    static String classify(List<ProofSearch091.Result> results) {
        boolean found = false;
        for (var result : results) {
            if (found && !result.proved()) return "NONMONOTONE";
            found |= result.proved();
            if (result.submissions().stream().anyMatch(s -> s.status().equals("UNKNOWN"))) return "AUDIT_CENSORED";
        }
        if (results.getFirst().proved()) return "A";
        if (results.get(1).proved()) return "B";
        if (!found) return "D";
        var ordinary = results.get(1);
        var extended = results.stream().filter(ProofSearch091.Result::proved).findFirst().orElseThrow();
        return ordinary.status().equals("RESOURCE_CENSORED") && ordinary.counters().states() == 768 &&
            extended.counters().states() > 768 ? "C" : "BUDGET_AMBIGUOUS";
    }

    /** Inspect alternative tokens after search, conserving the original predictor and search order. */
    static List<Pair> decisions(Context ctx, Target target, List<Token> program, Function<int[],float[]> scorer,
                           ProofSearch091.Result search, Path out) throws IOException {
        var log = new ArrayList<Decision>();
        var localPairs = new ArrayList<Pair>();
        var explored = new HashSet<>(search.trace().stream().filter(e -> e.status().equals("INVALID")).map(ProofSearch091.Event::prefix).toList());
        int count = 0;
        long start = System.nanoTime();
        for (int i = 0; i < program.size(); i++) {
            var prefix = List.copyOf(program.subList(0, i));
            var state = inspect(ctx, target.statement(), prefix, false, false);
            if (state.legal().size() < 2) continue;
            var feature = ProofState091.encode(ctx, state, prefix);
            var chosen = program.get(i);
            float[] logits = scorer.apply(feature);
            var decision = new Decision(i, prefix, state.phase(), state.focused(), state.pending(), chosen, probabilities(state.legal(), logits), feature);
            log.add(decision);
            if (count >= 4) continue;
            for (var wrong : state.legal()) {
                if (wrong == chosen) continue;
                var alternative = Constructive.extend(prefix, wrong);
                var rejection = inspect(ctx, target.statement(), alternative, false, false).failure();
                if (rejection != null && rejection.offset() == i && INVALID.contains(rejection.kind())) {
                    localPairs.add(new Pair(target.key(), target.site(), target.family(), i, chosen, wrong, rejection, explored.contains(alternative), decision));
                    count++;
                    break;
                }
            }
        }
        JsonFiles.write(out.resolve("frozen-decisions.json"), Map.of("nanos", System.nanoTime() - start, "decisions", log));
        return List.copyOf(localPairs);
    }

    static Map<Token,Double> probabilities(List<Token> legal, float[] logits) {
        double largest = legal.stream().mapToDouble(t -> logits[t.ordinal()]).max().orElseThrow();
        double total = legal.stream().mapToDouble(t -> Math.exp(logits[t.ordinal()] - largest)).sum();
        var p = new java.util.EnumMap<Token,Double>(Token.class);
        for (var token : legal) p.put(token, Math.exp(logits[token.ordinal()] - largest) / total);
        return p;
    }

    static ProofCorpus091.Lesson lesson(Target target, Context ctx, List<Token> program) {
        return ProofCorpus091.lesson(target.site(), target.index(), target.family().ordinal() + 1,
            target.recipe(), target.key(), target.statement(), program, ctx, false);
    }

    public static int validate(Path root, String checkpoint, Function<int[],float[]> scorer) throws Exception {
        var study = new Distillation093(root.toRealPath());
        var parent = study.run.resolve("update-validation");
        Files.createDirectories(parent);
        var output = Files.createDirectory(parent.resolve(checkpoint));
        var policy = new ProofSearch091.Policy(scorer, false);
        var results = new ArrayList<Run>();
        for (var goal : study.panel(checkpoint.startsWith("calibrate-") ? "calibration" : "validation")) {
            var dir = Files.createDirectory(output.resolve(goal.site() + "-" + goal.index()));
            results.add(study.search(dir, goal, checkpoint, 768, policy, null, null));
        }
        JsonFiles.write(output.resolve("summary.json"), results);
        return (int)results.stream().filter(r -> r.status().equals("VERIFIED")).count();
    }

    public static void evaluate(Path root, Map<String,Function<int[],float[]>> models) throws Exception {
        evaluate(root, models, false);
    }

    static void evaluate(Path root, Map<String,Function<int[],float[]>> models, boolean scaled) throws Exception {
        var study = new Distillation093(root.toRealPath());
        var output = Files.createDirectory(study.run.resolve("evaluation-search"));
        var results = new ArrayList<Run>();
        var sampled = new HashSet<String>();
        for (String role : List.of("evaluation", "preservation", "unplanted")) {
            for (var target : study.panel(role)) {
                var ctx = new Context(study.corpus(target.site()).concepts());
                var finite = role.equals("unplanted") ? Curriculum092.finite(target.statement(), ctx) : null;
                var dir = Files.createDirectory(output.resolve(target.site() + "-" + target.index()));
                boolean curve = role.equals("evaluation") && (!scaled || sampled.add(target.site() + "/" + target.family()));
                for (var model : models.entrySet()) {
                    String name = model.getKey();
                    var policy = new ProofSearch091.Policy(model.getValue(), false);
                    var budgets = curve && List.of("frozen", "frontier", "contrast", "general").contains(name)
                        ? BUDGETS : List.of(768);
                    for (int budget : budgets) results.add(study.search(dir, target, name, budget, policy, finite, null));
                }
            }
        }
        JsonFiles.write(output.resolve("summary.json"), results);
    }

    Run search(Path dir, Target target, String arm, int budget, ProofSearch091.Policy policy,
                       TypedProofSearch.Finite finite, List<ProofSearch091.Result> retain) throws Exception {
        if (finite != null && finite.counterexample() != null) return new Run(target, arm, budget, "SAMPLED_REFUTATION", 0, null, null, finite);
        String label = arm + "-" + budget;
        var result = ProofSearch091.compare(run, dir.resolve(label), corpus(target.site()), target.statement(),
            ProofSearch091.Mode.GUIDED, policy, List.of(), 4000, budget, 4, 4, 95117 + target.index());
        var storage = dir.resolve(label + ".json");
        JsonFiles.write(storage, result);
        if (retain != null) retain.add(result);
        return new Run(target, arm, budget, result.status(), result.nanos(), result.counters(), run.relativize(storage).toString(), finite);
    }

    List<Target> panel(String role) throws IOException {
        var file = run.resolve(role + ".json");
        var seals = JsonFiles.JSON.readTree(run.resolve("cohort-seals.json").toFile());
        if (!Curriculum.sha(file).equals(seals.required(role).asText())) throw new IOException("Changed cohort " + role);
        return List.of(JsonFiles.JSON.readValue(file.toFile(), Target[].class));
    }

    synchronized void rememberBasis(String site, Corpus corpus) {
        corpora.put(site, corpus);
    }

    synchronized Corpus corpus(String site) throws Exception {
        if (!corpora.containsKey(site)) {
            var folder = run.resolve(site);
            var basis = ProofCorpus091.storedBasis(folder);
            var rechecks = run.resolve("basis-rechecks");
            Files.createDirectories(rechecks);
            var temp = Files.createTempDirectory(rechecks, site + "-");
            corpora.put(site, LemmaFeasibility.restore(basis.entries(), verifier, temp.resolve("batch")));
        }
        return corpora.get(site);
    }
}
