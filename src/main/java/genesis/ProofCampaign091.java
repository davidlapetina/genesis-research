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
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Development diagnostics and matched proof-search arms. Historical cohorts are never read here. */
public final class ProofCampaign091 {
    private static final int WALL = 1600;
    private static final int EXPANSIONS = 768;
    private static final int SUBMISSIONS = 4;
    private static final List<String> ARMS = List.of("direct", "frozen-v09", "improved", "incremental", "guided", "symbolic", "hybrid");

    record Failure(int goal, int attempt, String oldStatus, String category, String detail, int offset,
                   String phase, int firstTeacherDivergence, ProofProgram09.Obligation scope) {}
    record CollisionStats(int observations, int distinctTypedStates, long fieldHashCollisions, int legacyAliasedGroups,
                          int structuredAliasedGroups, int multiGoalPositions, int beyondTwelvePositions) {}
    record WitnessTrial(int target, String condition, int sourceAttempt, Typed.Term witness, List<Token> prefix,
                        ProofSearch091.Result result) {}
    record Trial(ProofCorpus091.Target target, String cohort, String arm, ProofSearch091.Result result) {}

    public static void diagnostics(Path run, Path archive, Function<int[],float[]> frozen) throws Exception {
        Path diagnostic = Files.createDirectory(run.resolve("diagnostics"));
        var old = archive.resolve("development");
        var evidence = JsonFiles.JSON.readTree(archive.resolve("benchmark/trials.json").toFile());
        var indexed = new HashMap<Integer,ProofCampaign09.Row>();
        for (var row : ProofCampaign09.readRows(old)) indexed.put(row.index(), row);
        var context = ProofCorpus091.basis(old);
        var verifier = ObservationStudy.verifier();
        var corpus = LemmaFeasibility.restore(ProofCorpus091.storedBasis(old).entries(), verifier, diagnostic.resolve("basis"));
        var failures = new ArrayList<Failure>();
        var diagnostics = new ArrayList<WitnessTrial>();
        var legacyFeatures = new HashMap<String,Set<String>>();
        var structuredFeatures = new HashMap<String,Set<String>>();
        var typedStates = new HashSet<String>();
        int observations = 0, multiGoals = 0, longerContext = 0, successes = 0;
        long collided = 0;
        var policy = new ProofSearch091.Policy(frozen, true);
        for (var trial : evidence) {
            if (!trial.required("lineage").asText().equals("development") ||
                !trial.required("arm").asText().equals("trained-neural")) continue;
            var row = indexed.get(trial.required("index").asInt());
            List<Token> modelWitnessPrefix = null;
            Typed.Term modelWitness = null;
            int witnessAttempt = -1;
            int index = 0;
            for (var attempt : trial.required("attempts")) {
                var tokens = List.of(JsonFiles.JSON.treeToValue(attempt.required("program"), Token[].class));
                var state = inspect(context, row.statement(), tokens, false, false);
                var oldStatus = attempt.required("status").asText();
                if (oldStatus.equals("VERIFIED")) {
                    if (state.proof() == null) throw new IOException("Historical successful program no longer compiles");
                    successes++;
                } else {
                    int divergence = divergence(tokens, row.program());
                    var failure = state.failure();
                    String category;
                    if (failure != null) {
                        category = switch (failure.kind()) {
                            case "DEGENERATE_TRANSITIVITY", "INVALID_CONGRUENCE_CONTEXT", "INVALID_CONVERSION" ->
                                "INVALID_INTERMEDIATE_EXPRESSION";
                            case "SCOPE_BOUND" -> "RESOURCE_EXHAUSTION";
                            default -> failure.kind();
                        };
                    } else if (oldStatus.equals("RESOURCE_CENSORED") || oldStatus.equals("UNKNOWN")) category = "RESOURCE_EXHAUSTION";
                    else category = tokens.size() == LIMIT ? "EXCESSIVE_PROOF_LENGTH" : "UNCLOSED_SUBGOAL";
                    failures.add(new Failure(row.index(), index, oldStatus, category,
                        failure == null ? "" : failure.kind(), failure == null ? tokens.size() : failure.offset(),
                        failure == null ? state.phase() : failure.phase(), divergence, state.focused()));
                }
                if (row.witness() != null && state.witness() != null &&
                    (modelWitness == null || !modelWitness.equals(row.witness()) && state.witness().equals(row.witness()))) {
                    modelWitness = state.witness();
                    modelWitnessPrefix = tokens.subList(0, state.witnessEnd());
                    witnessAttempt = index;
                }
                for (int i = 0; i < tokens.size(); i++) {
                    var prefix = tokens.subList(0, i);
                    var sample = inspect(context, row.statement(), prefix, true, false);
                    if (sample.legal().isEmpty()) break;
                    observations++;
                    if (i > 12) longerContext++;
                    if (!sample.pending().isEmpty()) multiGoals++;
                    collided += sample.legacyFeatures() - sample.legacy().length;
                    String typed = row.statement() + "|" + sample.focused() + "|" + sample.pending() + "|" + sample.phase() + "|" + prefix;
                    typedStates.add(typed);
                    legacyFeatures.computeIfAbsent(Arrays.toString(sample.legacy()), ignored -> new HashSet<>()).add(typed);
                    var structured = ProofState091.encode(context, sample, prefix);
                    structuredFeatures.computeIfAbsent(Arrays.toString(structured), ignored -> new HashSet<>()).add(typed);
                }
                index++;
            }
            if (row.witness() == null) continue;
            var dir = Files.createDirectory(diagnostic.resolve("witness-" + row.index()));
            var teacher = inspect(context, row.statement(), row.program(), false, false);
            var teacherWitness = row.program().subList(0, teacher.witnessEnd());
            int conversion = row.program().indexOf(Token.CONVERT);
            int afterOperands = conversion + 1;
            while (afterOperands < row.program().size() && !inspect(context, row.statement(),
                row.program().subList(0, afterOperands), false, false).phase().equals("rule")) afterOperands++;
            var teacherPrefix = row.program().subList(0, afterOperands);
            diagnostics.add(witness(run, dir, row, corpus, policy, "teacher-witness-neural",
                -1, row.witness(), teacherWitness, ProofSearch091.Mode.SAMPLE));
            diagnostics.add(witness(run, dir, row, corpus, policy, "teacher-conversion-prefix-neural",
                -1, row.witness(), teacherPrefix, ProofSearch091.Mode.SAMPLE));
            if (modelWitnessPrefix != null) {
                var fixed = ProofSearch091.fixedWitness(run, dir.resolve("model-witness-symbolic"), corpus,
                    row.statement(), modelWitness, 91431 + row.index());
                diagnostics.add(new WitnessTrial(row.index(), "model-witness-symbolic", witnessAttempt, modelWitness,
                    modelWitnessPrefix, fixed));
                diagnostics.add(witness(run, dir, row, corpus, policy, "model-valid-prefix-search",
                    witnessAttempt, modelWitness, modelWitnessPrefix, ProofSearch091.Mode.GUIDED));
            }
        }
        if (successes != 6 || failures.size() != 244) throw new IOException("Incorrect archived development coverage");
        var collisions = new CollisionStats(observations, typedStates.size(), collided, aliasCount(legacyFeatures),
            aliasCount(structuredFeatures), multiGoals, longerContext);
        JsonFiles.write(diagnostic.resolve("failure-attempts.json"), failures);
        JsonFiles.write(diagnostic.resolve("representation.json"), collisions);
        JsonFiles.write(diagnostic.resolve("witness-trials.json"), diagnostics);
        var counts = new TreeMap<String,Integer>();
        failures.forEach(f -> counts.merge(f.category() + "/" + f.detail(), 1, Integer::sum));
        JsonFiles.write(diagnostic.resolve("summary.json"), counts);
    }

    private static WitnessTrial witness(Path run, Path dir, ProofCampaign09.Row row, Corpus corpus,
                                        ProofSearch091.Policy policy, String name, int attempt, Typed.Term witness,
                                        List<Token> prefix, ProofSearch091.Mode mode) throws Exception {
        var result = ProofSearch091.compare(run, dir.resolve(name), corpus, row.statement(), mode, policy, prefix,
            2000, EXPANSIONS, 4, 4, 91431 + row.index());
        return new WitnessTrial(row.index(), name, attempt, witness, prefix, result);
    }

    private static int aliasCount(Map<String,Set<String>> groups) {
        return (int)groups.values().stream().filter(states -> states.size() > 1).count();
    }

    private static int divergence(List<Token> proof, List<Token> teacher) {
        int i = 0;
        while (i < Math.min(proof.size(), teacher.size()) && proof.get(i) == teacher.get(i)) i++;
        return i;
    }

    public static int validate(Path run, String label, Function<int[],float[]> score, boolean legacy) throws Exception {
        var folder = run.resolve("validation-runs");
        Files.createDirectories(folder);
        var output = Files.createDirectory(folder.resolve(label));
        var panel = targets(run.resolve("validation-panel.json"));
        var verifier = ObservationStudy.verifier();
        var corpora = new HashMap<String,Corpus>();
        int accepted = 0;
        var trials = new ArrayList<Trial>();
        for (var target : panel) {
            var corpus = corpus(run, target.site(), corpora, output, verifier);
            var result = ProofSearch091.compare(run, output.resolve(target.site() + "-" + target.ref().index()),
                corpus, target.ref().statement(), ProofSearch091.Mode.SAMPLE, new ProofSearch091.Policy(score, legacy),
                List.of(), 1100, 256, 1, 2, 91517 + target.ref().index());
            if (result.proved()) accepted++;
            trials.add(new Trial(target, "validation", label, result));
        }
        JsonFiles.write(output.resolve("trials.json"), trials);
        return accepted;
    }

    public static void benchmark(Path run, Path archive, Function<int[],float[]> frozen,
                                 Function<int[],float[]> improved, boolean legacy) throws Exception {
        var checkpoint = JsonFiles.JSON.readTree(run.resolve("fit/selected.json").toFile());
        if (!Curriculum.sha(run.resolve("fit").resolve(checkpoint.required("weights").asText()))
                .equals(checkpoint.required("sha256").asText())) throw new IOException("Selected model seal changed");
        var verifier = ObservationStudy.verifier();
        new ProofCorpus091(run, archive, verifier).fresh();
        var output = Files.createDirectory(run.resolve("benchmark"));
        comparePanel(run, output, targets(run.resolve("benchmark-panel.json")), verifier, frozen, improved, legacy, false);
    }

    public static void scientificA(Path run, Path archive, Function<int[],float[]> frozen,
                                   Function<int[],float[]> improved, boolean legacy) throws Exception {
        var reserve = run.resolve("scientific-reserve");
        var output = Files.createDirectory(run.resolve("scientific-a"));
        var profile = Path.of("profiles/v091-scientific-a.json");
        var gate = JsonFiles.JSON.readTree(profile.toFile());
        Files.copy(profile, output.resolve("profile.json"));
        var selected = JsonFiles.JSON.readTree(run.resolve("fit/selected.json").toFile());
        var train = JsonFiles.JSON.readTree(run.resolve("train.json").toFile());
        var knownFamilies = new HashSet<String>();
        for (int i = 0; i < selected.required("size").asInt(); i++) knownFamilies.add(train.get(i).required("family").asText());
        var exposed = new HashSet<>(List.of(JsonFiles.JSON.readValue(run.resolve("exposure.json").toFile(), String[].class)));
        for (String role : List.of("train", "validation", "development", "unplanted")) {
            var folder = archive.resolve(role);
            var context = ProofCorpus091.basis(folder);
            for (var row : ProofCampaign09.readRows(folder)) exposed.add(ProofCorpus091.canonical(row.statement(), context));
        }
        var teacherPanel = JsonFiles.JSON.readValue(reserve.resolve("panel.json").toFile(), ProofReserve091.Goal[].class);
        var eligible = new ArrayList<ProofCorpus091.Target>();
        var reasons = new TreeMap<String,Integer>();
        var seeds = new HashSet<String>();
        for (var goal : teacherPanel) {
            if (!goal.site().startsWith("withinMechanism-")) continue;
            var teacherPath = reserve.resolve(goal.site()).resolve("teacher-" + goal.index() + ".json");
            var teacher = JsonFiles.JSON.readValue(teacherPath.toFile(), ProofReserve091.Teacher.class);
            var receipt = run.resolve(teacher.certificate()).toRealPath();
            if (!teacher.target().equals(goal) || !receipt.startsWith(reserve) ||
                !Curriculum.sha(receipt).equals(teacher.audit().sourceSha256()) ||
                teacher.audit().decision().status() != LeanVerifier.Status.VERIFIED) {
                throw new IOException("Reserved teacher changed: " + teacherPath);
            }
            if (exposed.contains(goal.key())) {
                reasons.merge("known-statement", 1, Integer::sum);
                continue;
            }
            if (!knownFamilies.contains(goal.family())) {
                reasons.merge("unknown-mechanism-family", 1, Integer::sum);
                continue;
            }
            if (!exposed.add(goal.key())) throw new IOException("Repeated reserve target");
            seeds.add(goal.site());
            eligible.add(new ProofCorpus091.Target("scientific-reserve/" + goal.site(), new ProofCorpus091.RowRef(
                goal.index(), goal.level(), goal.family(), goal.key(), goal.statement(), Constructive.lean(goal.statement(), 0, 0))));
        }
        boolean qualified = eligible.size() >= gate.required("minDistinctTargets").asInt()
            && seeds.size() >= gate.required("minSeedLineages").asInt();
        JsonFiles.write(output.resolve("qualification.json"), Map.of("qualified", qualified, "eligible", eligible.size(),
            "lineages", seeds.stream().sorted().toList(), "excluded", reasons, "teacherPanel", Curriculum.sha(reserve.resolve("panel.json")),
            "weights", selected.required("sha256").asText(), "profile", Curriculum.sha(profile)));
        if (!qualified) return;
        JsonFiles.write(output.resolve("panel.json"), eligible);
        comparePanel(run, output, eligible, ObservationStudy.verifier(), frozen, improved, legacy, true);
    }

    private static void comparePanel(Path run, Path output, List<ProofCorpus091.Target> panel, LeanVerifier verifier,
                                     Function<int[],float[]> frozen, Function<int[],float[]> improved,
                                     boolean legacy, boolean scientific) throws Exception {
        var corpora = new HashMap<String,Corpus>();
        var trials = new ArrayList<Trial>();
        var improvedPolicy = new ProofSearch091.Policy(improved, legacy);
        for (var target : panel) {
            var cohort = scientific ? "scientific-a" : target.site().startsWith("unplanted") ? "unplanted" : "development";
            var corpus = corpus(run, target.site(), corpora, output, verifier);
            var dir = Files.createDirectory(output.resolve(Path.of(target.site()).getFileName() + "-" + target.ref().index()));
            for (var arm : ARMS) {
                var mode = switch (arm) {
                    case "direct" -> ProofSearch091.Mode.DIRECT;
                    case "incremental" -> ProofSearch091.Mode.REPAIR;
                    case "guided" -> ProofSearch091.Mode.GUIDED;
                    case "symbolic" -> ProofSearch091.Mode.SYMBOLIC;
                    case "hybrid" -> ProofSearch091.Mode.HYBRID;
                    default -> ProofSearch091.Mode.SAMPLE;
                };
                var policy = switch (arm) {
                    case "direct", "symbolic" -> null;
                    case "frozen-v09" -> new ProofSearch091.Policy(frozen, true);
                    default -> improvedPolicy;
                };
                var result = ProofSearch091.compare(run, dir.resolve(arm), corpus, target.ref().statement(), mode, policy,
                    List.of(), WALL, EXPANSIONS, SUBMISSIONS, 4, 91531 + target.ref().index());
                var trial = new Trial(target, cohort, arm, result);
                JsonFiles.write(dir.resolve(arm + ".json"), trial);
                trials.add(trial);
            }
        }
        JsonFiles.write(output.resolve("trials.json"), trials);
        var summary = new TreeMap<String,Map<String,Long>>();
        for (var trial : trials) {
            var row = summary.computeIfAbsent(trial.cohort() + "/" + trial.arm(), ignored -> new TreeMap<>());
            var result = trial.result();
            var counts = result.counters();
            row.merge("goals", 1L, Long::sum);
            row.merge("proved", result.proved() ? 1L : 0L, Long::sum);
            row.merge("elapsedNanos", result.nanos(), Long::sum);
            row.merge("expandedStates", (long)counts.states(), Long::sum);
            row.merge("modelCalls", (long)counts.modelCalls(), Long::sum);
            row.merge("invalid", (long)counts.invalid(), Long::sum);
            row.merge("backtracks", (long)counts.backtracks(), Long::sum);
            row.merge("forcedTokens", (long)counts.forcedTokens(), Long::sum);
            row.merge("submissions", (long)counts.submissions(), Long::sum);
        }
        JsonFiles.write(output.resolve("summary.json"), summary);
    }

    private static List<ProofCorpus091.Target> targets(Path file) throws IOException {
        return List.of(JsonFiles.JSON.readValue(file.toFile(), ProofCorpus091.Target[].class));
    }

    private static Corpus corpus(Path run, String site, Map<String,Corpus> corpora, Path out, LeanVerifier verifier)
            throws Exception {
        if (!corpora.containsKey(site)) {
            var basis = ProofCorpus091.storedBasis(run.resolve(site));
            corpora.put(site, LemmaFeasibility.restore(basis.entries(), verifier,
                out.resolve("basis-" + Path.of(site).getFileName())));
        }
        return corpora.get(site);
    }

    private ProofCampaign091() {}
}
