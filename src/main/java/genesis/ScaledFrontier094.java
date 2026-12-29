package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.Distillation093.*;
import static genesis.ProofProgram09.*;

/** Scales acquisition without changing the registered proof search or grammar. */
public final class ScaledFrontier094 {
    private static final String V093 = "7d8ee39d05cf126ad16e587c8fd02875fbdeb5e76186c6c4a154d7caaf32cef3";
    private static final List<Curriculum092.Family> FAMILIES = List.of(Curriculum092.Family.SCOPED,
        Curriculum092.Family.LONG_CHAIN, Curriculum092.Family.INDUCTION, Curriculum092.Family.THEOREM_REWRITE);
    private static final int TIMEOUT = 4000;

    private record Site(String name, long seed, int order) {}
    private record StageTarget(Target target, Certificate proof, List<Token> program) {}
    record TargetResult(Frontier frontier, Acquired acquired, List<Pair> pairs) {}
    private record Yield(int screened, int frontier) {}
    private record Gate(boolean qualified, int proofs, int lineages, int operationBases,
                        int familiesWithThreeProofs, int skeletons, int pairs) {}

    private final Path run;
    private final Distillation093 playback;
    private final LeanVerifier verifier;
    private final Set<String> seen = new HashSet<>();
    private final Map<String,String> basisFingerprints = new TreeMap<>();

    private ScaledFrontier094(Path run) throws Exception {
        this.run = run;
        playback = new Distillation093(run);
        verifier = ObservationStudy.verifier();
    }

    public static void collect(Path output, Path v091, Path v092, Path v093, Function<int[],float[]> model) throws Exception {
        if (!Curriculum.sha(v093.resolve("evidence.sha256")).equals(V093) ||
            !Curriculum.sha(v092.resolve("evidence.sha256")).equals("52be6419fc8189bb2e5a120d5630ad4281c66542b0c95961d73ffd7a8c032cde")) {
            throw new IOException("Historical archive identity changed");
        }
        var selection = JsonFiles.JSON.readTree(v091.resolve("fit/selected.json").toFile());
        var frozen = v091.resolve("fit").resolve(selection.required("weights").asText());
        if (!Curriculum.sha(frozen).equals(FROZEN)) throw new IOException("Historical weights changed");
        Path root = Files.createDirectory(output).toRealPath();
        var study = new ScaledFrontier094(root);
        Files.copy(frozen, root.resolve("frozen.weights"));
        Files.copy(Path.of("V094_RESEARCH_PROTOCOL.md"), root.resolve("protocol.md"));
        JsonFiles.write(root.resolve("registration.json"), Map.of("checkpoint", FROZEN, "v093", V093,
            "lean", study.verifier.binaryHash(), "core", study.verifier.coreHash(),
            "protocol", Curriculum.sha(root.resolve("protocol.md")), "acquisitionCap", 384,
            "workers", 2, "budgets", BUDGETS, "compositionalOutcomesOpened", false));
        study.exposure(v092, v093);
        study.reserve();
        long started = System.nanoTime();
        long deadline = started + 35 * 60_000_000_000L;
        var search = Files.createDirectory(root.resolve("frontier-search"));
        Function<int[],float[]> scorer = features -> {
            synchronized (model) { return model.apply(features); }
        };
        var firstQuotas = new EnumMap<Curriculum092.Family,Integer>(Curriculum092.Family.class);
        FAMILIES.forEach(f -> firstQuotas.put(f, 2));
        List<TargetResult> first = study.wave(sites("wave1", 942011, 16), firstQuotas, search, scorer, deadline);
        var yield = study.yields(first);
        var order = FAMILIES.stream().sorted(Comparator.comparingDouble((Curriculum092.Family f) -> {
            var row = yield.get(f);
            return row.screened() == 0 ? 0 : -(double)row.frontier() / row.screened();
        })).toList();
        var secondQuotas = new EnumMap<Curriculum092.Family,Integer>(Curriculum092.Family.class);
        FAMILIES.forEach(f -> secondQuotas.put(f, 1));
        secondQuotas.merge(order.get(0), 3, Integer::sum);
        secondQuotas.merge(order.get(1), 1, Integer::sum);
        JsonFiles.write(root.resolve("allocation.json"), Map.of("firstQuotas", firstQuotas, "firstYield", yield,
            "rank", order, "secondQuotas", secondQuotas));
        System.out.println("Wave one " + yield + ", next quotas " + secondQuotas);
        var second = study.wave(sites("wave2", 942127, 32), secondQuotas, search, scorer, deadline);
        var results = new ArrayList<>(first);
        results.addAll(second);
        study.sealAcquisition(results, started, second);
    }

    private void exposure(Path v092, Path v093) throws IOException {
        seen.addAll(List.of(JsonFiles.JSON.readValue(v092.resolve("screened-statements.json").toFile(), String[].class)));
        for (var row : JsonFiles.JSON.readTree(v093.resolve("frontier.json").toFile())) {
            seen.add(row.required("target").required("key").asText());
        }
        for (String role : List.of("validation", "evaluation", "preservation", "unplanted")) {
            for (var goal : JsonFiles.JSON.readValue(v093.resolve(role + ".json").toFile(), Target[].class)) seen.add(goal.key());
        }
    }

    private void reserve() throws Exception {
        var cohorts = new TreeMap<String,List<Target>>();
        var one = new EnumMap<Curriculum092.Family,Integer>(Curriculum092.Family.class);
        var two = new EnumMap<Curriculum092.Family,Integer>(Curriculum092.Family.class);
        FAMILIES.forEach(f -> { one.put(f, 1); two.put(f, 2); });
        cohorts.put("calibration", generateRole("calibration", 941101, 2, one));
        cohorts.put("validation", generateRole("validation", 941209, 2, one));
        cohorts.put("evaluation", generateRole("evaluation", 941317, 8, two));
        cohorts.put("preservation", generateRole("preservation", 941423, 2,
            Map.of(Curriculum092.Family.SCOPED, 1, Curriculum092.Family.REUSE, 1)));
        var unplanted = new ArrayList<Target>();
        for (var site : sites("unplanted", 941529, 2)) {
            var dir = Files.createDirectory(run.resolve(site.name()));
            var base = basis(site, dir);
            var context = new Context(base.concepts());
            var rng = new Random(site.seed());
            int start = unplanted.size();
            for (int i = 0; i < 48 && unplanted.size() < start + 8; i++) {
                var goal = Curriculum092.unplanted(rng, context, i);
                var key = ProofCorpus091.canonical(goal, context);
                if (seen.add(key)) unplanted.add(new Target(site.name(), i, "unplanted", null, i % 2 == 0 ? "grammar" : "mutation", key, goal));
            }
        }
        cohorts.put("unplanted", unplanted);
        var seals = new TreeMap<String,String>();
        for (var entry : cohorts.entrySet()) {
            var path = run.resolve(entry.getKey() + ".json");
            JsonFiles.write(path, entry.getValue());
            seals.put(entry.getKey(), Curriculum.sha(path));
        }
        var evaluation = cohorts.get("evaluation");
        long lineages = evaluation.stream().map(Target::site).distinct().count();
        JsonFiles.write(run.resolve("cohort-seals.json"), seals);
        JsonFiles.write(run.resolve("qualification.json"), Map.of("qualified", evaluation.size() >= 48 && lineages == 8,
            "evaluation", evaluation.size(), "lineages", lineages, "validation", cohorts.get("validation").size(),
            "calibration", cohorts.get("calibration").size(), "compositionalOutcomesOpened", false));
        System.out.println("Reserved " + cohorts.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue().size()).toList());
    }

    private List<TargetResult> wave(List<Site> sites, Map<Curriculum092.Family,Integer> quotas, Path search,
                                    Function<int[],float[]> scorer, long deadline) throws Exception {
        var results = new ArrayList<TargetResult>();
        try (var workers = Executors.newFixedThreadPool(2)) {
            for (var site : sites) {
                if (System.nanoTime() >= deadline) break;
                String role = site.name().startsWith("wave1") ? "wave1" : "wave2";
                var targets = generate(role, site, quotas);
                var families = new HashSet<Curriculum092.Family>();
                var tasks = new ArrayList<Callable<TargetResult>>();
                for (var target : targets) {
                    boolean diagnostic = site.order() % 8 == 0 && families.add(target.family());
                    tasks.add(() -> acquire(target, diagnostic, search, scorer));
                }
                for (var future : workers.invokeAll(tasks)) results.add(future.get());
                System.out.printf("%s: %d acquired search targets; %d cumulative frontier proofs in wave%n",
                    site.name(), targets.size(), results.stream().filter(r -> isFrontier(r.acquired())).count());
            }
        }
        return List.copyOf(results);
    }

    private TargetResult acquire(Target target, boolean diagnostic, Path search, Function<int[],float[]> scorer) throws Exception {
        var dir = Files.createDirectory(search.resolve(target.site() + "-" + target.index()));
        var results = new ArrayList<ProofSearch091.Result>();
        var runs = new ArrayList<Run>();
        var policy = new ProofSearch091.Policy(scorer, false);
        runs.add(playback.search(dir, target, "frozen", 768, policy, null, results));
        if (diagnostic) {
            var low = new ArrayList<ProofSearch091.Result>();
            runs.addFirst(playback.search(dir, target, "frozen", 384, policy, null, low));
            results.addFirst(low.getFirst());
        }
        int ordinaryIndex = diagnostic ? 1 : 0;
        var ordinary = results.get(ordinaryIndex);
        if (!ordinary.proved() || diagnostic) {
            runs.add(playback.search(dir, target, "frozen", 1600, policy, null, results));
            if (!results.getLast().proved() || diagnostic)
                runs.add(playback.search(dir, target, "frozen", 3200, policy, null, results));
        }
        var category = categorize(results, ordinaryIndex);
        var first = results.stream().filter(ProofSearch091.Result::proved).findFirst().orElse(null);
        int budget = first == null ? 0 : runs.get(results.indexOf(first)).budget();
        var frontier = new Frontier(target, category, budget, List.copyOf(runs));
        if (!List.of("A", "B", "C").contains(category)) return new TargetResult(frontier, null, List.of());
        var proof = first.submissions().stream().filter(s -> s.status().equals("VERIFIED")).findFirst().orElseThrow();
        var ctx = new Context(playback.corpus(target.site()).concepts());
        var quality = ProofCampaign09.quality(ctx, target.statement(), proof.proof(), proof.program(), false);
        if (!quality.useful()) return new TargetResult(frontier, null, List.of());
        var acquired = new Acquired(target, category, budget, proof.certificate(), quality.skeleton(),
            Distillation093.lesson(target, ctx, proof.program()));
        var pairs = Distillation093.decisions(ctx, target, proof.program(), scorer, first, dir);
        return new TargetResult(frontier, acquired, pairs);
    }

    static String categorize(List<ProofSearch091.Result> results, int ordinaryIndex) {
        if (results.stream().flatMap(r -> r.submissions().stream()).anyMatch(s -> s.status().equals("UNKNOWN"))) return "AUDIT_CENSORED";
        boolean verified = false;
        for (var result : results) {
            if (verified && !result.proved()) return "NONMONOTONE";
            verified |= result.proved();
        }
        if (!verified) return "D";
        if (ordinaryIndex == 1 && results.getFirst().proved()) return "A";
        var ordinary = results.get(ordinaryIndex);
        if (ordinary.proved()) return "B";
        var extended = results.stream().filter(ProofSearch091.Result::proved).findFirst().orElseThrow();
        return ordinary.status().equals("RESOURCE_CENSORED") && ordinary.counters().states() == 768 &&
            extended.counters().states() > 768 ? "C" : "BUDGET_AMBIGUOUS";
    }

    private Map<Curriculum092.Family,Yield> yields(List<TargetResult> rows) {
        var output = new EnumMap<Curriculum092.Family,Yield>(Curriculum092.Family.class);
        for (var family : FAMILIES) {
            var familyRows = rows.stream().filter(r -> r.frontier().target().family() == family).toList();
            output.put(family, new Yield(familyRows.size(), (int)familyRows.stream().filter(r -> isFrontier(r.acquired())).count()));
        }
        return output;
    }

    private List<Target> generateRole(String role, long seed, int n, Map<Curriculum092.Family,Integer> quotas) throws Exception {
        var targets = new ArrayList<Target>();
        for (var site : sites(role, seed, n)) targets.addAll(generate(role, site, quotas));
        return List.copyOf(targets);
    }

    private List<Target> generate(String role, Site site, Map<Curriculum092.Family,Integer> quotas) throws Exception {
        var folder = Files.createDirectory(run.resolve(site.name()));
        var teacherDir = Files.createDirectory(folder.resolve("teacher-only"));
        var base = basis(site, folder);
        var context = new Context(base.concepts());
        var rng = new Random(site.seed() ^ 0x9400L);
        var world = ProofFirst09.world(site.seed());
        var candidates = new ArrayList<StageTarget>();
        var attrition = new TreeMap<String,Map<String,Integer>>();
        for (var family : Curriculum092.Family.values()) {
            int need = quotas.getOrDefault(family, 0);
            if (need == 0) continue;
            int captured = 0, draws = 0, duplicates = 0, filtered = 0;
            while (draws < 64 && captured < need) {
                draws++;
                var candidate = Curriculum092.generate(rng, world, family);
                var derived = candidate.derivation();
                String key = ProofCorpus091.canonical(derived.goal(), context);
                if (seen.contains(key)) { duplicates++; continue; }
                var proof = inspect(context, derived.goal(), derived.program(), false, false).proof();
                if (proof == null) throw new IOException("Cannot compile internally generated teacher " + site.name() + " " + family);
                if (!ProofCampaign09.quality(context, derived.goal(), proof, derived.program(), false).useful()) { filtered++; continue; }
                seen.add(key);
                candidates.add(new StageTarget(new Target(site.name(), candidates.size(), role, family, candidate.family(),
                    key, derived.goal()), proof, derived.program()));
                captured++;
            }
            attrition.put(family.name(), Map.of("quota", need, "draws", draws, "duplicates", duplicates,
                "filtered", filtered, "submitted", captured));
        }
        JsonFiles.write(folder.resolve("proposal-accounting.json"), attrition);
        return auditTeachers(folder, teacherDir, base, candidates);
    }

    private List<Target> auditTeachers(Path folder, Path teacherDir, Corpus base, List<StageTarget> candidates) throws Exception {
        if (candidates.isEmpty()) return List.of();
        var entries = ProofCorpus091.storedBasis(folder).entries();
        var library = ObservationStudy.declarations(entries);
        var submissions = candidates.stream().map(item -> {
            var proposal = new Concept.Proposal(942000 + item.target().index(), new Theorem(item.target().statement(), item.proof()), List.of());
            return new LeanVerifier.Declaration("Genesis." + proposal.name(), "theorem", Concept.lean(proposal), null);
        }).toList();
        var batch = teacherDir.resolve("batch");
        LeanVerifier.Checked checked;
        try {
            checked = verifier.checkExercises(batch, library, submissions, TIMEOUT);
        } catch (IOException failure) {
            JsonFiles.write(teacherDir.resolve("batch-fallback.json"), Map.of("reason", failure.getMessage()));
            var verified = new ArrayList<Target>();
            for (var item : candidates) {
                var path = teacherDir.resolve("native-" + item.target().index());
                var outcome = ProofCampaign09.verify(base, item.target().statement(), item.proof(), path, TIMEOUT);
                receipt(teacherDir, item, outcome, path.resolve("Candidate.lean"));
                if (outcome.decision().status() == LeanVerifier.Status.VERIFIED) verified.add(item.target());
            }
            return List.copyOf(verified);
        }
        JsonFiles.write(teacherDir.resolve("batch-receipt.json"), checked);
        for (int i = 0; i < candidates.size(); i++) {
            var decision = checked.roots().get(submissions.get(i).name());
            var outcome = new LeanVerifier.Outcome(decision, 0, 0, checked.batch().sourceSha256());
            receipt(teacherDir, candidates.get(i), outcome, batch.resolve("Candidate.lean"));
        }
        return candidates.stream().map(StageTarget::target).toList();
    }

    private void receipt(Path teacherDir, StageTarget candidate, LeanVerifier.Outcome outcome, Path source) throws IOException {
        JsonFiles.write(teacherDir.resolve("candidate-" + candidate.target().index() + ".json"),
            new Teacher(candidate.target(), candidate.program(), outcome, run.relativize(source).toString()));
    }

    private Corpus basis(Site site, Path folder) throws Exception {
        var result = ProofCampaign09.createBasis(run, folder, verifier, ProofFirst09.world(site.seed()));
        playback.rememberBasis(site.name(), result);
        basisFingerprints.put(site.name(), String.join("/", ProofCorpus091.storedBasis(folder).operationAncestry()));
        return result;
    }

    private static List<Site> sites(String role, long roleSeed, int count) {
        var rng = new SplittableRandom(roleSeed);
        var result = new ArrayList<Site>();
        for (int i = 0; i < count; i++) {
            long seed = rng.nextLong(1000000, 1000000000);
            result.add(new Site(role + "-" + seed, seed, i));
        }
        return List.copyOf(result);
    }

    private void sealAcquisition(List<TargetResult> results, long started, List<TargetResult> second) throws Exception {
        var acquired = results.stream().map(TargetResult::acquired).filter(java.util.Objects::nonNull).toList();
        var frontier = acquired.stream().filter(ScaledFrontier094::isFrontier).toList();
        var allPairs = results.stream().flatMap(r -> r.pairs().stream()).toList();
        var fKeys = frontier.stream().map(row -> row.target().key()).collect(java.util.stream.Collectors.toSet());
        var frontierPairs = allPairs.stream().filter(pair -> fKeys.contains(pair.key())).toList();
        var fGate = gate(frontier, List.of(), 20);
        var cGate = gate(frontier, frontierPairs, 15);
        var gGate = gate(acquired, allPairs, 15);
        var teachers = new ArrayList<Acquired>();
        if (fGate.qualified()) for (var row : frontier) {
            var t = row.target();
            var dir = run.resolve(t.site()).resolve("teacher-only");
            var teacher = JsonFiles.JSON.readValue(dir.resolve("candidate-" + t.index() + ".json").toFile(), Teacher.class);
            if (!teacher.target().equals(t) || teacher.audit().decision().status() != LeanVerifier.Status.VERIFIED ||
                !Curriculum.sha(run.resolve(teacher.receipt())).equals(teacher.audit().sourceSha256()))
                throw new IOException("Teacher identity changed");
            var ctx = new Context(playback.corpus(t.site()).concepts());
            teachers.add(new Acquired(t, "TEACHER", 0, teacher.receipt(), List.of(),
                Distillation093.lesson(t, ctx, teacher.program())));
        }
        JsonFiles.write(run.resolve("frontier.json"), results.stream().map(TargetResult::frontier).toList());
        JsonFiles.write(run.resolve("acquired.json"), acquired);
        JsonFiles.write(run.resolve("teacher-control.json"), teachers);
        JsonFiles.write(run.resolve("contrast.json"), frontierPairs);
        JsonFiles.write(run.resolve("general-contrast.json"), allPairs);
        JsonFiles.write(run.resolve("operation-bases.json"), basisFingerprints);
        var gate = new TreeMap<String,Object>();
        gate.put("qualified", fGate.qualified() || gGate.qualified());
        gate.put("frontierQualified", fGate.qualified());
        gate.put("contrastQualified", fGate.qualified() && cGate.qualified());
        gate.put("generalQualified", gGate.qualified());
        gate.put("frontier", fGate);
        gate.put("frontierContrast", cGate);
        gate.put("generalContrast", gGate);
        gate.put("acquired", acquired.size());
        gate.put("targets", results.size());
        gate.put("waveTwoYield", yields(second));
        gate.put("acquisitionNanos", System.nanoTime() - started);
        gate.put("acquiredSeal", Curriculum.sha(run.resolve("acquired.json")));
        gate.put("teacherSeal", Curriculum.sha(run.resolve("teacher-control.json")));
        gate.put("contrastSeal", Curriculum.sha(run.resolve("contrast.json")));
        gate.put("generalSeal", Curriculum.sha(run.resolve("general-contrast.json")));
        JsonFiles.write(run.resolve("acquisition-gate.json"), gate);
        System.out.println("Acquisition closed: " + gate);
    }

    private Gate gate(List<Acquired> rows, List<Pair> pairs, int minimum) {
        var pairedKeys = pairs.stream().map(Pair::key).collect(java.util.stream.Collectors.toSet());
        var eligible = minimum == 20 ? rows : rows.stream().filter(a -> pairedKeys.contains(a.target().key())).toList();
        int sites = (int)eligible.stream().map(a -> a.target().site()).distinct().count();
        int bases = (int)eligible.stream().map(a -> basisFingerprints.get(a.target().site())).distinct().count();
        int shapes = (int)eligible.stream().map(Acquired::skeleton).distinct().count();
        int families = (int)FAMILIES.stream().filter(f ->
            eligible.stream().filter(a -> a.target().family() == f).count() >= 3).count();
        boolean qualified = eligible.size() >= minimum && sites >= 6 && bases >= 6 && families >= 2 &&
            (minimum == 20 ? shapes >= 3 : pairs.size() >= 60);
        return new Gate(qualified, eligible.size(), sites, bases, families, shapes, pairs.size());
    }

    private static boolean isFrontier(Acquired acquired) { return acquired != null && acquired.category().equals("C"); }

    public static void evaluate(Path run, Map<String,Function<int[],float[]>> models) throws Exception {
        Distillation093.evaluate(run, models, true);
    }
}
