package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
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

/** Single expert iteration. This orchestration reuses the v0.9.1 prover and verifier verbatim. */
public final class ExpertCycle092 {
    private static final String BASELINE = "1c588b450126802b098d6e58e1025b42cda47b4e07df8774f8146f6a1b262ccd";
    private static final String ARCHIVE = "f4328106948150c21705054a23e460dd944ee2195ccc38c88adac9786f2b6c47";
    private static final int WALL = 1600;
    private static final int WORK = 768;
    private static final List<Long> ACQUIRE = List.of(92381L, 92503L, 92647L, 92801L);
    private static final List<Long> SYNTHETIC = List.of(92927L, 93071L);
    private static final List<Long> VALIDATION = List.of(93223L, 93377L);
    private static final List<Long> EVALUATE = List.of(93503L, 93683L, 93827L, 93971L, 94109L);
    private static final int CUT_LIMIT = 12;

    record Goal(String site, int index, String role, Curriculum092.Family band, String family, String key, Proposition statement) {}
    record Teacher(Goal goal, List<Token> program, Certificate proof, LeanVerifier.Outcome audit, String certificate) {}
    record Trial(Goal goal, String arm, ProofSearch091.Result result, TypedProofSearch.Finite finite) {}
    record Cut(Goal source, String key, Proposition goal, List<Token> program, Obligation scope,
               List<Token> failedPrefix, LeanVerifier.Outcome audit, String certificate) {}
    record Capture(Goal goal, String origin, ProofCorpus091.Lesson lesson, String receipt, int proofTokens) {}
    record Panel(Map<String,List<Goal>> roles, List<Curriculum092.Family> mixture, boolean enoughHeadroom, boolean qualified) {}
    record Difficulty(int goals, int guided, int direct) {
        Difficulty add(boolean g, boolean d) { return new Difficulty(goals + 1, guided + (g ? 1 : 0), direct + (d ? 1 : 0)); }
    }

    private final Path run;
    private final LeanVerifier verifier;
    private final Map<String,Corpus> corpora = new HashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final List<Capture> synthetic = new ArrayList<>();
    private final List<Capture> validation = new ArrayList<>();

    private ExpertCycle092(Path run) throws Exception {
        this.run = run;
        verifier = ObservationStudy.verifier();
    }

    public static void prepare(Path target, Path archive, Function<int[],float[]> frozen) throws Exception {
        var root = Files.createDirectory(target).toRealPath();
        archive = archive.toRealPath();
        var cycle = new ExpertCycle092(root);
        if (!Curriculum.sha(archive.resolve("evidence.sha256")).equals(ARCHIVE)) throw new IOException("Baseline archive changed");
        var selected = JsonFiles.JSON.readTree(archive.resolve("fit/selected.json").toFile());
        var checkpoint = archive.resolve("fit").resolve(selected.required("weights").asText());
        if (!Curriculum.sha(checkpoint).equals(BASELINE)) throw new IOException("Baseline weights changed");
        Files.copy(checkpoint, root.resolve("frozen.weights"));
        Files.copy(Path.of("V092_RESEARCH_PROTOCOL.md"), root.resolve("protocol.md"));
        JsonFiles.write(root.resolve("registration.json"), Map.of("baselineWeights", BASELINE, "archive", ARCHIVE,
            "protocol", Curriculum.sha(root.resolve("protocol.md")), "lean", cycle.verifier.binaryHash(),
            "leanCore", cycle.verifier.coreHash(), "acquisitionSeeds", ACQUIRE, "validationSeeds", VALIDATION,
            "syntheticSeeds", SYNTHETIC, "evaluationSeeds", EVALUATE, "scientificOutcomesOpened", false));
        cycle.exposure(archive);
        JsonFiles.write(root.resolve("historical-exposure.json"), new java.util.TreeSet<>(cycle.seen));
        cycle.prepare(frozen);
    }

    private void prepare(Function<int[],float[]> frozen) throws Exception {
        var policy = new ProofSearch091.Policy(frozen, false);
        var all = List.of(Curriculum092.Family.values());
        var dev = generate("development", List.of(92101L, 92239L), all, 3);
        var report = new EnumMap<Curriculum092.Family,Difficulty>(Curriculum092.Family.class);
        var out = Files.createDirectory(run.resolve("calibration"));
        var trials = new ArrayList<Trial>();
        for (var goal : dev) {
            var directory = Files.createDirectory(out.resolve(goal.site() + "-" + goal.index()));
            var guided = run(directory.resolve("guided"), goal, "guided", ProofSearch091.Mode.GUIDED,
                policy, WALL, WORK, 4, null);
            var direct = run(directory.resolve("direct"), goal, "direct", ProofSearch091.Mode.DIRECT, null, WALL, WORK, 4, null);
            trials.add(guided);
            trials.add(direct);
            report.put(goal.band(), report.getOrDefault(goal.band(), new Difficulty(0, 0, 0))
                .add(guided.result().proved(), direct.result().proved()));
        }
        var mixture = mixture(report);
        int goals = mixture.stream().map(report::get).mapToInt(Difficulty::goals).sum();
        int proofs = mixture.stream().map(report::get).mapToInt(Difficulty::guided).sum();
        double rate = (double)proofs / goals;
        boolean headroom = rate >= 0.25 && rate <= 0.65;
        JsonFiles.write(out.resolve("trials.json"), trials);
        JsonFiles.write(out.resolve("selection.json"), Map.of("families", report, "mixture", mixture,
            "pooledRate", rate, "enoughHeadroom", headroom));
        System.out.printf("Frontier mixture %s, frozen calibration %d/%d%n", mixture, proofs, goals);

        var roles = new TreeMap<String,List<Goal>>();
        roles.put("acquisition", generate("acquisition", ACQUIRE, mixture, 3));
        roles.put("synthetic", generate("synthetic", SYNTHETIC, mixture, 3));
        roles.put("validation", generate("validation", VALIDATION, mixture, 2));
        roles.put("evaluation", generate("evaluation", EVALUATE, mixture, 3));
        roles.put("preservation", generate("preservation", List.of(94427L), List.of(Curriculum092.Family.SCOPED,
            Curriculum092.Family.REUSE), 3));
        roles.put("unplanted-acquisition", unplanted("unplanted-acquisition", 94229L));
        roles.put("unplanted-evaluation", unplanted("unplanted-evaluation", 94379L));
        boolean qualified = headroom && roles.get("evaluation").size() >= 35 &&
            roles.get("evaluation").stream().map(Goal::site).distinct().count() == 5;
        var panel = new Panel(Map.copyOf(roles), mixture, headroom, qualified);
        JsonFiles.write(run.resolve("cohorts.json"), panel);
        for (var role : roles.entrySet()) JsonFiles.write(run.resolve(role.getKey() + "-goals.json"), role.getValue());
        JsonFiles.write(run.resolve("synthetic-training.json"), synthetic);
        JsonFiles.write(run.resolve("validation-teachers.json"), validation);
        var seals = new TreeMap<String,String>();
        for (var role : roles.keySet()) seals.put(role + "-goals", Curriculum.sha(run.resolve(role + "-goals.json")));
        for (var filename : List.of("cohorts", "synthetic-training", "validation-teachers")) {
            seals.put(filename, Curriculum.sha(run.resolve(filename + ".json")));
        }
        JsonFiles.write(run.resolve("cohort-seals.json"), seals);
        JsonFiles.write(run.resolve("screened-statements.json"), new java.util.TreeSet<>(seen));
        System.out.println("Fresh cohort totals " + roles.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue().size()).toList());
    }

    private static List<Curriculum092.Family> mixture(Map<Curriculum092.Family,Difficulty> report) {
        var families = report.keySet().stream().sorted().toList();
        var variants = new ArrayList<List<Curriculum092.Family>>();
        for (int i = 0; i < families.size(); i++) for (int j = i + 1; j < families.size(); j++)
            for (int k = j + 1; k < families.size(); k++) variants.add(List.of(families.get(i), families.get(j), families.get(k)));
        return variants.stream().min(Comparator.comparingDouble(v -> {
            int n = v.stream().map(report::get).mapToInt(Difficulty::goals).sum();
            int win = v.stream().map(report::get).mapToInt(Difficulty::guided).sum();
            long solvable = v.stream().map(report::get).filter(d -> d.guided() > 0).count();
            double rate = (double)win / n;
            return (rate < 0.25 || rate > 0.65 ? 10 : 0) + (solvable < 2 ? 1 : 0) + Math.abs(rate - 0.45);
        })).orElseThrow();
    }

    private List<Goal> generate(String role, List<Long> seeds, List<Curriculum092.Family> bands, int perBand) throws Exception {
        var rows = new ArrayList<Goal>();
        for (long seed : seeds) {
            var site = role + "-" + seed;
            var world = ProofFirst09.world(seed);
            var directory = Files.createDirectory(run.resolve(site));
            var teacherDir = Files.createDirectory(directory.resolve("teacher-only"));
            var corpus = ProofCampaign09.createBasis(run, directory, verifier, world);
            corpora.put(site, corpus);
            var context = new Context(corpus.concepts());
            var random = new Random(seed ^ 0x9200L);
            int index = 0;
            for (var band : bands) {
                int retained = 0;
                for (int attempt = 0; attempt < 18 && retained < perBand; attempt++) {
                    var candidate = Curriculum092.generate(random, world, band);
                    var derived = candidate.derivation();
                    var key = ProofCorpus091.canonical(derived.goal(), context);
                    if (seen.contains(key)) continue;
                    var compiled = inspect(context, derived.goal(), derived.program(), false, false).proof();
                    if (compiled == null) throw new IOException("Invalid teacher derivation: " + band + " / " + derived);
                    if (!ProofCampaign09.quality(context, derived.goal(), compiled, derived.program(), false).useful()) continue;
                    var goal = new Goal(site, index++, role, band, candidate.family(), key, derived.goal());
                    var nativeDir = teacherDir.resolve("candidate-" + goal.index());
                    var audit = ProofCampaign09.verify(corpus, goal.statement(), compiled, nativeDir, 4000);
                    var receipt = run.relativize(nativeDir.resolve("Candidate.lean")).toString();
                    JsonFiles.write(teacherDir.resolve("candidate-" + goal.index() + ".json"),
                        new Teacher(goal, derived.program(), compiled, audit, receipt));
                    if (audit.decision().status() != LeanVerifier.Status.VERIFIED) continue;
                    rows.add(goal);
                    seen.add(key);
                    retained++;
                    if (role.equals("synthetic") || role.equals("validation")) {
                        var lesson = lesson(goal, context, derived.program(), false);
                        (role.equals("synthetic") ? synthetic : validation).add(new Capture(goal, "TEACHER", lesson,
                            receipt, derived.program().size()));
                    }
                }
            }
        }
        return List.copyOf(rows);
    }

    private List<Goal> unplanted(String role, long seed) throws Exception {
        var site = role + "-" + seed;
        var folder = Files.createDirectory(run.resolve(site));
        var world = ProofFirst09.world(seed);
        var corpus = ProofCampaign09.createBasis(run, folder, verifier, world);
        corpora.put(site, corpus);
        var ctx = new Context(corpus.concepts());
        var random = new Random(seed ^ 0x9200L);
        var goals = new ArrayList<Goal>();
        for (int i = 0; i < 48 && goals.size() < 12; i++) {
            var statement = Curriculum092.unplanted(random, ctx, i);
            var key = ProofCorpus091.canonical(statement, ctx);
            if (seen.add(key)) goals.add(new Goal(site, i, role, null, i % 2 == 0 ? "grammar" : "corpus-mutation", key, statement));
        }
        return List.copyOf(goals);
    }

    private void exposure(Path archive) throws IOException {
        seen.addAll(List.of(JsonFiles.JSON.readValue(archive.resolve("exposure.json").toFile(), String[].class)));
        // Target commitments only, including the unopened compositional reserve.
        var reserve = JsonFiles.JSON.readTree(archive.resolve("scientific-reserve/panel.json").toFile());
        for (var item : reserve) seen.add(item.required("key").asText());
        var panel = JsonFiles.JSON.readTree(archive.resolve("benchmark-panel.json").toFile());
        for (var item : panel) seen.add(item.required("ref").required("key").asText());
        var v09 = archive.resolveSibling("v09-qualified-witness");
        for (var role : List.of("train", "development", "validation", "unplanted")) {
            var basis = ProofCorpus091.basis(v09.resolve(role));
            for (var row : ProofCampaign09.readRows(v09.resolve(role))) {
                seen.add(ProofCorpus091.canonical(row.statement(), basis));
            }
        }
    }

    public static void acquire(Path root, Function<int[],float[]> frozen) throws Exception {
        var cycle = new ExpertCycle092(root.toRealPath());
        cycle.acquire(new ProofSearch091.Policy(frozen, false));
    }

    private void acquire(ProofSearch091.Policy frozen) throws Exception {
        var output = Files.createDirectory(run.resolve("acquisition-search"));
        var acquired = new ArrayList<Capture>();
        var cutLessons = new ArrayList<Capture>();
        var trials = new ArrayList<Trial>();
        var occupied = new HashSet<>(List.of(JsonFiles.JSON.readValue(run.resolve("screened-statements.json").toFile(), String[].class)));
        for (String role : List.of("acquisition", "unplanted-acquisition")) {
            for (var goal : panel(role)) {
                var ctx = new Context(corpus(goal.site()).concepts());
                var finite = role.startsWith("unplanted") ? Curriculum092.finite(goal.statement(), ctx) : null;
                var dir = output.resolve(goal.site() + "-" + goal.index());
                var trial = run(dir, goal, "frozen-acquirer", ProofSearch091.Mode.GUIDED, frozen, 3200, 3200, 6, finite);
                trials.add(trial);
                if (trial.result() != null && trial.result().proved()) {
                    var success = trial.result().submissions().stream().filter(sub -> sub.status().equals("VERIFIED")).findFirst().orElseThrow();
                    var quality = ProofCampaign09.quality(ctx, goal.statement(), success.proof(), success.program(), false);
                    if (quality.useful()) acquired.add(new Capture(goal, "MODEL_SEARCH", lesson(goal, ctx, success.program(), false),
                        success.certificate(), success.program().size()));
                } else if (trial.result() != null && cutLessons.size() < CUT_LIMIT) {
                    cutLessons.addAll(Hindsight092.harvest(run, dir, goal, corpus(goal.site()), trial.result(), occupied,
                        Math.min(2, CUT_LIMIT - cutLessons.size())));
                }
                JsonFiles.write(output.resolve(goal.site() + "-" + goal.index() + ".json"), trial);
            }
        }
        long streamA = acquired.stream().filter(a -> a.goal().role().equals("acquisition")).count();
        long sites = acquired.stream().filter(a -> a.goal().role().equals("acquisition")).map(a -> a.goal().site()).distinct().count();
        boolean qualified = streamA >= 8 && sites >= 2;
        JsonFiles.write(run.resolve("acquired-training.json"), acquired);
        JsonFiles.write(run.resolve("hindsight-training.json"), cutLessons);
        JsonFiles.write(output.resolve("trials.json"), trials);
        JsonFiles.write(run.resolve("acquisition-gate.json"), Map.of("qualified", qualified, "streamA", streamA,
            "streamB", acquired.size() - streamA, "acquisitionLineages", sites, "hindsight", cutLessons.size(),
            "acquiredSeal", Curriculum.sha(run.resolve("acquired-training.json")), "hindsightSeal", Curriculum.sha(run.resolve("hindsight-training.json"))));
        System.out.printf("Acquired %d model proofs in A, %d in B, %d checked hindsight cuts%n",
            streamA, acquired.size() - streamA, cutLessons.size());
    }

    static ProofCorpus091.Lesson lesson(Goal goal, Context ctx, List<Token> program, boolean scoped) {
        return ProofCorpus091.lesson(goal.site(), goal.index(), goal.band() == null ? 0 : goal.band().ordinal() + 1,
            goal.family(), goal.key(), goal.statement(), program, ctx, scoped);
    }

    public static int validate(Path root, String name, Function<int[],float[]> weights) throws Exception {
        var cycle = new ExpertCycle092(root.toRealPath());
        var base = root.resolve("update-validation");
        Files.createDirectories(base);
        var dir = Files.createDirectory(base.resolve(name));
        var policy = new ProofSearch091.Policy(weights, false);
        var trials = new ArrayList<Trial>();
        for (var goal : cycle.panel("validation")) trials.add(cycle.run(dir.resolve(goal.site() + "-" + goal.index()),
            goal, name, ProofSearch091.Mode.GUIDED, policy, WALL, WORK, 4, null));
        JsonFiles.write(dir.resolve("trials.json"), trials);
        return (int)trials.stream().filter(x -> x.result().proved()).count();
    }

    public static void evaluate(Path root, Map<String,Function<int[],float[]>> models) throws Exception {
        var cycle = new ExpertCycle092(root.toRealPath());
        var folder = Files.createDirectory(cycle.run.resolve("outcomes"));
        var trials = new ArrayList<Trial>();
        for (var role : List.of("evaluation", "preservation", "unplanted-evaluation")) {
            var perLineage = new HashMap<String,Integer>();
            for (var goal : cycle.panel(role)) {
                var directory = Files.createDirectory(folder.resolve(goal.site() + "-" + goal.index()));
                boolean slice = perLineage.merge(goal.site(), 1, Integer::sum) <= 3;
                var ctx = new Context(cycle.corpus(goal.site()).concepts());
                var finite = role.startsWith("unplanted") ? Curriculum092.finite(goal.statement(), ctx) : null;
                for (var model : models.entrySet()) {
                    var policy = new ProofSearch091.Policy(model.getValue(), false);
                    evaluateArm(trials, cycle, directory, goal, model.getKey() + "/guided", ProofSearch091.Mode.GUIDED,
                        policy, WALL, WORK, finite);
                    if (role.equals("evaluation") && slice) {
                        evaluateArm(trials, cycle, directory, goal, model.getKey() + "/low", ProofSearch091.Mode.GUIDED,
                            policy, WALL, 384, finite);
                        evaluateArm(trials, cycle, directory, goal, model.getKey() + "/sample", ProofSearch091.Mode.SAMPLE,
                            policy, WALL, WORK, finite);
                        if (model.getKey().equals("frozen")) evaluateArm(trials, cycle, directory, goal, "frozen/strong",
                            ProofSearch091.Mode.GUIDED, policy, 3200, 3200, finite);
                    }
                    if (role.equals("evaluation") && List.of("frozen", "expert").contains(model.getKey())) {
                        evaluateArm(trials, cycle, directory, goal, model.getKey() + "/hybrid", ProofSearch091.Mode.HYBRID,
                            policy, WALL, WORK, finite);
                    }
                }
            }
        }
        JsonFiles.write(folder.resolve("trials.json"), trials);
    }

    private static void evaluateArm(List<Trial> trials, ExpertCycle092 cycle, Path dir, Goal goal, String arm,
                                    ProofSearch091.Mode mode, ProofSearch091.Policy policy, int wall, int work,
                                    TypedProofSearch.Finite finite) throws Exception {
        var destination = dir.resolve(arm.replace('/', '-'));
        var trial = cycle.run(destination, goal, arm, mode, policy, wall, work, 4, finite);
        trials.add(trial);
        JsonFiles.write(dir.resolve(arm.replace('/', '-') + ".json"), trial);
    }

    private List<Goal> panel(String role) throws IOException {
        var path = run.resolve(role + "-goals.json");
        var seal = JsonFiles.JSON.readTree(run.resolve("cohort-seals.json").toFile()).required(role + "-goals").asText();
        if (!Curriculum.sha(path).equals(seal)) throw new IOException("Cohort changed: " + role);
        return List.of(JsonFiles.JSON.readValue(path.toFile(), Goal[].class));
    }

    private Trial run(Path dest, Goal goal, String arm, ProofSearch091.Mode mode, ProofSearch091.Policy policy,
                      int wall, int work, int submissions, TypedProofSearch.Finite finite) throws Exception {
        if (finite != null && finite.counterexample() != null) return new Trial(goal, arm, null, finite);
        var result = ProofSearch091.compare(run, dest, corpus(goal.site()), goal.statement(), mode, policy,
            List.of(), wall, work, submissions, 4, 92791 + goal.index());
        return new Trial(goal, arm, result, finite);
    }

    private Corpus corpus(String site) throws Exception {
        if (!corpora.containsKey(site)) {
            var folder = run.resolve(site);
            var basis = ProofCorpus091.storedBasis(folder);
            var scratch = run.resolve("basis-rechecks");
            Files.createDirectories(scratch);
            var out = Files.createTempDirectory(scratch, site + "-");
            corpora.put(site, LemmaFeasibility.restore(basis.entries(), verifier, out.resolve("batch")));
        }
        return corpora.get(site);
    }
}
