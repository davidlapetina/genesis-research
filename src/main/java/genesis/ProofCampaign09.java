package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Bounded proof-first collection and blinded development comparison. */
public final class ProofCampaign09 {
    private static final long MODEL_SEED = 90523;
    private static final int WALL_MILLIS = 4000;
    private static final int ATTEMPTS = 8;
    private static final Path PROTOCOL = Path.of("V09_RESEARCH_PROTOCOL.md");
    private static final List<Lineage> LINEAGES = List.of(
        new Lineage("train", 90101, 180), new Lineage("validation", 90203, 35),
        new Lineage("development", 90317, 50), new Lineage("unplanted", 90419, 12));

    record Lineage(String name, long seed, int budget) {}
    record Quality(List<String> labels, List<String> skeleton, List<String> mechanisms, int meaningfulNodes) {
        boolean useful() {
            return labels.stream().noneMatch(Set.of("REFLEXIVE", "DEFINITIONAL", "REPEATED_HYPOTHESIS",
                "UNUSED_ASSUMPTION", "TRIVIAL_WRAPPER", "STATEMENT_REPEAT", "REDUNDANT_PROOF")::contains);
        }
    }
    record Row(int index, int level, String family, String key, Proposition statement, String rendered,
               List<Token> program, Certificate proof, Typed.Term witness, String witnessClass,
               Quality quality, String status, boolean included, LeanVerifier.Outcome audit, String certificate) {}
    record Basis(List<TypedStudy.Admission> entries, List<String> operationAncestry) {}
    record Attempt(String status, List<Token> program, Certificate proof, LeanVerifier.Outcome audit,
                   String certificate, long elapsedNanos, String witness) {}
    record Trial(String lineage, int index, int level, String family, String key, String statement, String arm,
                 int work, long elapsedNanos, List<Attempt> attempts) {
        boolean proved() { return attempts.stream().anyMatch(a -> a.status().equals("VERIFIED")); }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].equals("collect")) {
            throw new IllegalArgumentException("Usage: genesis.ProofCampaign09 collect RUN");
        }
        collect(Path.of(args[1]));
    }

    static void collect(Path root) throws Exception {
        Files.createDirectory(root);
        var verifier = ObservationStudy.verifier();
        var registration = new TreeMap<String,Object>();
        registration.put("version", 1);
        registration.put("protocol", Curriculum.sha(PROTOCOL));
        registration.put("lineages", LINEAGES);
        registration.put("modelSeed", MODEL_SEED);
        registration.put("vocabulary", Arrays.stream(Token.values()).map(Enum::name).toList());
        registration.put("featureWidth", WIDTH);
        registration.put("maxProgramTokens", LIMIT);
        registration.put("leanVersion", verifier.version());
        registration.put("leanBinary", verifier.binaryHash());
        registration.put("leanCore", verifier.coreHash());
        registration.put("foundation", Curriculum.sha(Path.of("lean/Foundation.lean")));
        registration.put("auditor", Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")));
        registration.put("scientificTracks", Map.of("A", "UNOPENED", "B", "UNOPENED", "C", "UNOPENED"));
        registration.put("historicalOutcomesOpened", false);
        JsonFiles.write(root.resolve("registration.json"), registration);

        var seen = new HashSet<String>();
        var all = new TreeMap<String,List<Row>>();
        for (var lineage : LINEAGES) {
            var directory = Files.createDirectory(root.resolve(lineage.name()));
            var world = ProofFirst09.world(lineage.seed());
            var basis = createBasis(root, directory, verifier, world);
            var context = new ProofProgram09.Context(basis.concepts());
            var random = new Random(lineage.seed() ^ 0x9010L);
            var rows = new ArrayList<Row>();
            var training = new ArrayList<Example>();
            var frequencies = new java.util.HashMap<List<String>,Integer>();
            for (int i = 0; i < lineage.budget(); i++) {
                if (lineage.name().equals("unplanted")) {
                    var goal = ProofFirst09.unplanted(random);
                    String key = key(goal, context);
                    if (seen.add(key)) rows.add(new Row(i, 0, "independent-proposition-sampling", key, goal,
                        Constructive.lean(goal, 0, 0), List.of(), null, null, "NONE",
                        new Quality(List.of(), List.of(), List.of(), 0), "UNPLANTED", true, null, null));
                    continue;
                }
                int level = 1 + i % 5;
                var candidate = ProofFirst09.generate(random, world, level);
                var derivation = candidate.derivation();
                var goal = derivation.goal();
                new Scope(basis.concepts()).validate(goal, List.of(), 0);
                String key = key(goal, context);
                var state = inspect(context, goal, derivation.program());
                if (state.proof() == null) throw new IOException("Teacher failed typed compilation: "+lineage+" "+i+" "+derivation);
                var quality = quality(context, goal, state.proof(), derivation.program(), seen.contains(key));
                var labels = new ArrayList<>(quality.labels());
                if (frequencies.merge(quality.skeleton(), 1, Integer::sum) > 1) labels.add("SHARED_PROOF_SKELETON");
                quality = new Quality(List.copyOf(labels), quality.skeleton(), quality.mechanisms(), quality.meaningfulNodes());
                var path = directory.resolve("candidate-" + i);
                var audit = verify(basis, goal, state.proof(), path, WALL_MILLIS);
                String artifact = root.relativize(path.resolve("Candidate.lean")).toString();
                String status = audit.decision().status().name();
                boolean included = status.equals("VERIFIED") && quality.useful();
                if (included) {
                    seen.add(key);
                    if (List.of("train", "validation").contains(lineage.name())) {
                        training.addAll(examples(context, goal, derivation.program()));
                    }
                }
                var row = new Row(i, level, candidate.family(), key, goal, Constructive.lean(goal, 0, 0),
                    derivation.program(), state.proof(), candidate.witness(),
                    witnessClass(goal, candidate.witness()), quality, status, included, audit, artifact);
                JsonFiles.write(directory.resolve("row-" + i + ".json"), row);
                rows.add(row);
            }
            JsonFiles.write(directory.resolve("rows.json"), rows);
            if (!training.isEmpty()) JsonFiles.write(directory.resolve("supervision.json"), training);
            all.put(lineage.name(), List.copyOf(rows));
            System.out.printf("%s: %d / %d included%n", lineage.name(), rows.stream().filter(Row::included).count(), rows.size());
        }
        long train = included(all, "train"), development = included(all, "development");
        boolean eligible = train >= 32 && development >= 8 && included(all, "validation") > 0;
        var gate = new TreeMap<String, Object>();
        gate.put("developmentEligible", eligible);
        gate.put("trainRows", train);
        gate.put("validationRows", included(all, "validation"));
        gate.put("developmentRows", development);
        gate.put("unplantedRows", included(all, "unplanted"));
        gate.put("scientificEvaluation", false);
        gate.put("productionPromotion", false);
        gate.put("supervisionSeals", eligible ? Map.of("train", Curriculum.sha(root.resolve("train/supervision.json")),
            "validation", Curriculum.sha(root.resolve("validation/supervision.json"))) : Map.of());
        JsonFiles.write(root.resolve("gate.json"), gate);
    }

    private static long included(Map<String,List<Row>> rows, String role) {
        return rows.get(role).stream().filter(Row::included).count();
    }

    static Corpus createBasis(Path root, Path directory, LeanVerifier verifier, ProofFirst09.World world) throws Exception {
        var corpus = new Corpus(verifier);
        var entries = new ArrayList<TypedStudy.Admission>();
        for (var operation : world.definitions()) {
            var audit = corpus.submit(operation, directory.resolve(operation.name()), WALL_MILLIS);
            if (audit.decision().status() != LeanVerifier.Status.VERIFIED) throw new IOException("Operation basis rejected: "+audit);
            entries.add(new TypedStudy.Admission(operation, audit.decision()));
        }
        var context = new ProofProgram09.Context(corpus.concepts());
        var lemma = world.lemma();
        var proof = inspect(context, lemma.goal(), lemma.program()).proof();
        if (proof == null) throw new IOException("Unable to compile generated reusable lemma: " + lemma);
        var proposal = new Concept.Proposal(901002, new Theorem(lemma.goal(), proof), List.of());
        var audit = corpus.submit(proposal, directory.resolve(proposal.name()), WALL_MILLIS);
        if (audit.decision().status() != LeanVerifier.Status.VERIFIED) throw new IOException("Generated basis lemma rejected: "+audit);
        entries.add(new TypedStudy.Admission(proposal, audit.decision()));
        var ancestry = world.definitions().stream().map(p -> structuralOperation(p.shape())).toList();
        JsonFiles.write(directory.resolve("basis.json"), new Basis(entries, ancestry));
        JsonFiles.write(directory.resolve("basis-derivation.json"), Map.of("program", lemma.program(),
            "statement", lemma.goal(), "audit", audit, "certificate",
            root.relativize(directory.resolve(proposal.name()).resolve("Candidate.lean")).toString()));
        return corpus;
    }

    private static String structuralOperation(Concept.Shape shape) {
        return JsonFiles.sha256(shape.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    static String key(Proposition goal, ProofProgram09.Context context) {
        return Constructive.key(goal, id -> structuralOperation(context.typed().operations.get(id)));
    }

    static String witnessClass(Proposition goal, Typed.Term witness) {
        int binder = 0;
        while (goal instanceof All || goal instanceof Implies) {
            if (goal instanceof All a) {
                binder++;
                goal = a.body();
            } else goal = ((Implies)goal).conclusion();
        }
        if (!(goal instanceof Some some)) return "NONE";
        if (some.body() instanceof Both both && directWitnessEquation(both.left(), binder)
            && directWitnessEquation(both.right(), binder)) return "EQUALITY_OBLIGATION_WRAPPER";
        if (witness != null) return witness instanceof Typed.Variable ? "DIRECT_EXTRACTION" : "CONSTRUCTED_SUBTERM";
        return some.body() instanceof Both ? "CONJUNCTION_REQUIRES_CLASSIFICATION" : "UNCLASSIFIED";
    }

    private static boolean directWitnessEquation(Proposition proposition, int binder) {
        if (!(proposition instanceof Atom atom)) return false;
        var variable = new Typed.Variable(binder);
        var equality = atom.equality();
        return equality.left().equals(variable) && !contains(equality.right(), variable)
            || equality.right().equals(variable) && !contains(equality.left(), variable);
    }

    private static boolean contains(Typed.Term term, Typed.Variable variable) {
        return term.equals(variable) || Typed.children(term).stream().anyMatch(t -> contains(t, variable));
    }

    static Quality quality(ProofProgram09.Context context, Proposition goal, Certificate proof,
                                   List<Token> program, boolean repeat) {
        var labels = new ArrayList<String>();
        if (repeat) labels.add("STATEMENT_REPEAT");
        var assumptions = new ArrayList<Proposition>();
        var body = goal;
        while (body instanceof All || body instanceof Implies) {
            if (body instanceof All a) body = a.body();
            else {
                var i = (Implies)body;
                assumptions.add(i.premise());
                body = i.conclusion();
            }
        }
        if (body instanceof Atom atom) {
            var eq = atom.equality();
            if (eq.left().equals(eq.right())) labels.add("REFLEXIVE");
            else if (normalize(context.typed(), eq.left(), 24).equals(normalize(context.typed(), eq.right(), 24))) {
                labels.add("DEFINITIONAL");
            }
        }
        if (assumptions.contains(body)) labels.add("REPEATED_HYPOTHESIS");
        var used = new HashSet<Integer>();
        localReferences(proof, used);
        for (int i = 0; i < assumptions.size(); i++) if (!used.contains(i)) labels.add("UNUSED_ASSUMPTION");
        var skeleton = program.stream().filter(t -> t.ordinal() <= Token.INDUCT.ordinal()).map(Enum::name).toList();
        var mechanisms = skeleton.stream().filter(s -> !Set.of("ALL", "ASSUME", "LOCAL", "REFL", "CONVERT").contains(s))
            .distinct().sorted().toList();
        if (mechanisms.isEmpty()) labels.add("TRIVIAL_WRAPPER");
        for (int i = 1; i < program.size(); i++) {
            if (program.get(i) == Token.SYM && program.get(i - 1) == Token.SYM) {
                labels.add("REDUNDANT_PROOF");
                break;
            }
        }
        int meaningful = (int)skeleton.stream().filter(mechanisms::contains).count();
        return new Quality(List.copyOf(labels), skeleton, mechanisms, meaningful);
    }

    private static void localReferences(Certificate proof, Set<Integer> used) {
        if (proof.rule() == Rule.LOCAL) used.add(proof.first());
        proof.children().forEach(child -> localReferences(child, used));
    }

    static LeanVerifier.Outcome verify(Corpus basis, Proposition goal, Certificate proof, Path path, long millis)
            throws Exception {
        return basis.forkVerifiedPrefix().submit(new Concept.Proposal(901010, new Theorem(goal, proof), List.of()), path, millis);
    }

    public static void benchmark(Path root, Function<int[],float[]> randomModel, Function<int[],float[]> trainedModel)
            throws Exception {
        var gate = JsonFiles.JSON.readTree(root.resolve("gate.json").toFile());
        if (!gate.required("developmentEligible").asBoolean()) throw new IOException("Development gate closed");
        var results = Files.createDirectory(root.resolve("benchmark"));
        var verifier = ObservationStudy.verifier();
        var train = Arrays.stream(readRows(root.resolve("train"))).filter(Row::included).toList();
        var trials = new ArrayList<Trial>();
        for (var role : List.of("development", "unplanted")) {
            var directory = Files.createDirectory(results.resolve(role));
            var source = root.resolve(role);
            var basis = JsonFiles.JSON.readValue(source.resolve("basis.json").toFile(), Basis.class);
            var corpus = LemmaFeasibility.restore(basis.entries(), verifier, directory.resolve("basis-recheck"));
            var context = new ProofProgram09.Context(corpus.concepts());
            for (var row : readRows(source)) {
                if (!row.included()) continue;
                var target = Files.createDirectory(directory.resolve("goal-" + row.index()));
                for (var arm : List.of("uniform", "direct", "systematic", "retrieval", "random-neural", "trained-neural")) {
                    var model = arm.equals("random-neural") ? randomModel : trainedModel;
                    var trial = trial(root, target, row, role, arm, corpus, context, train, model);
                    JsonFiles.write(target.resolve(arm + ".json"), trial);
                    trials.add(trial);
                }
            }
        }
        JsonFiles.write(results.resolve("trials.json"), trials);
        var summary = new TreeMap<String,Map<String,Long>>();
        for (var trial : trials) {
            var counts = summary.computeIfAbsent(trial.lineage() + "/" + trial.arm(), ignored -> new TreeMap<>());
            counts.merge("goals", 1L, Long::sum);
            if (trial.proved()) counts.merge("proved", 1L, Long::sum);
            counts.merge("elapsedNanos", trial.elapsedNanos(), Long::sum);
            counts.merge("work", (long)trial.work(), Long::sum);
            for (var attempt : trial.attempts()) counts.merge(attempt.status(), 1L, Long::sum);
        }
        JsonFiles.write(results.resolve("summary.json"), summary);
    }

    static Row[] readRows(Path path) throws IOException {
        return JsonFiles.JSON.readValue(path.resolve("rows.json").toFile(), Row[].class);
    }

    private static Trial trial(Path root, Path target, Row row, String lineage, String arm, Corpus corpus,
                               ProofProgram09.Context context, List<Row> train, Function<int[],float[]> model) throws Exception {
        var output = Files.createDirectory(target.resolve(arm));
        long start = System.nanoTime(), deadline = start + WALL_MILLIS * 1_000_000L;
        var attempts = new ArrayList<Attempt>();
        var random = new Random(90631L + row.index());
        var goal = row.statement();
        int work = 0;
        if (arm.equals("direct")) {
            var direct = new ConstructiveSearch(new Scope(corpus.concepts()), 320, () -> spent(deadline), List.of()).prove(goal);
            work = direct.work();
            attempts.add(check(root, output, 0, corpus, goal, List.of(), direct.certificate(),
                direct.exhausted() ? "RESOURCE_CENSORED" : "INCOMPLETE", start, deadline));
        } else if (arm.equals("systematic")) {
            var queue = new ArrayDeque<List<Token>>();
            queue.add(List.of());
            while (!queue.isEmpty() && work < 4096 && attempts.size() < ATTEMPTS && !spent(deadline)) {
                var program = queue.removeFirst();
                var state = inspect(context, goal, program);
                work++;
                if (state.proof() != null) {
                    var result = check(root, output, attempts.size(), corpus, goal, program, state.proof(), "", start, deadline);
                    attempts.add(result);
                    if (result.status().equals("VERIFIED")) break;
                } else if (program.size() < LIMIT) {
                    for (var token : state.legal()) queue.addLast(extend(program, token));
                }
            }
            if (attempts.isEmpty()) attempts.add(check(root, output, 0, corpus, goal, List.of(), null,
                spent(deadline) || work >= 4096 ? "RESOURCE_CENSORED" : "INCOMPLETE", start, deadline));
        } else {
            var templates = arm.equals("retrieval") ? train.stream().sorted(java.util.Comparator.comparingInt(
                sample -> Math.abs(Constructive.nodes(sample.statement()) - Constructive.nodes(goal))))
                .limit(ATTEMPTS).toList() : List.<Row>of();
            int limit = arm.equals("retrieval") ? templates.size() : ATTEMPTS;
            for (int i = 0; i < limit && !spent(deadline); i++) {
                long attemptStart = System.nanoTime();
                var program = new ArrayList<Token>();
                State state = inspect(context, goal, program);
                if (arm.equals("retrieval")) {
                    program.addAll(templates.get(i).program());
                    state = inspect(context, goal, program);
                    work++;
                } else while (state.proof() == null && !state.legal().isEmpty() && program.size() < LIMIT && !spent(deadline)) {
                    Token choice = state.legal().getFirst();
                    if (state.legal().size() > 1) {
                        if (arm.equals("uniform")) choice = state.legal().get(random.nextInt(state.legal().size()));
                        else choice = choose(state, model.apply(state.features()), random, i == 0);
                    }
                    program.add(choice);
                    state = inspect(context, goal, program);
                    work++;
                }
                var result = check(root, output, i, corpus, goal, List.copyOf(program), state.proof(),
                    state.invalid() ? "INVALID_PROGRAM" : "INCOMPLETE", attemptStart, deadline);
                attempts.add(result);
                if (result.status().equals("VERIFIED")) break;
            }
        }
        return new Trial(lineage, row.index(), row.level(), row.family(), row.key(), row.rendered(), arm, work,
            System.nanoTime() - start, List.copyOf(attempts));
    }

    private static Token choose(State state, float[] logits, Random random, boolean greedy) {
        if (logits.length != Token.values().length) throw new IllegalArgumentException("Wrong neural vocabulary");
        Token best = null;
        double score = Double.NEGATIVE_INFINITY;
        for (var token : state.legal()) {
            double value = logits[token.ordinal()];
            if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite neural output");
            if (!greedy) value -= Math.log(-Math.log(1.0 - random.nextDouble()));
            if (value > score) {
                best = token;
                score = value;
            }
        }
        return best;
    }

    private static Attempt check(Path root, Path output, int index, Corpus corpus, Proposition goal,
                                 List<Token> program, Certificate proof, String failed, long start, long deadline) throws Exception {
        if (spent(deadline)) return new Attempt("RESOURCE_CENSORED", program, proof, null, null, System.nanoTime() - start,
            witnessKind(proof));
        if (proof == null) return new Attempt(failed, program, null, null, null, System.nanoTime() - start, "NONE");
        var path = output.resolve("attempt-" + index);
        var receipt = verify(corpus, goal, proof, path, Math.max((deadline - System.nanoTime()) / 1_000_000L, 1));
        return new Attempt(receipt.decision().status().name(), program, proof, receipt,
            root.relativize(path.resolve("Candidate.lean")).toString(), System.nanoTime() - start, witnessKind(proof));
    }

    private static String witnessKind(Certificate proof) {
        if (proof == null) return "NONE";
        if (proof.rule() == Rule.WITNESS) return proof.arguments().getFirst() instanceof Typed.Variable
            ? "DIRECT_EXTRACTION" : "CONSTRUCTED_SUBTERM";
        return proof.children().stream().map(ProofCampaign09::witnessKind).filter(s -> !s.equals("NONE")).findFirst().orElse("NONE");
    }

    private static boolean spent(long deadline) { return System.nanoTime() >= deadline; }

    private ProofCampaign09() {}
}
