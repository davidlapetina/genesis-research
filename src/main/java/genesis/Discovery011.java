package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static genesis.Constructive.*;
import static genesis.Grounded011.*;
import static genesis.ProofProgram09.atom;
import static genesis.ProofProgram09.empty;
import static genesis.Typed.*;

/** Axioms-only forward acquisition and isolated knowledge ablations, adapted from Ota, Osa and Harada (2026). */
public final class Discovery011 {
    private static final String PROTOCOL = "de69ff67f90d45c2bc75bc86b81350c9c502aa17f6726b914ed6566b44ebcdf8";
    private static final int CAP = 64;
    private static final int KNOWLEDGE_WORK = 96;
    private static final int NATIVE_MILLIS = 8_000;
    enum Family { CHAIN, CONGRUENCE, CONJUNCTION, WITNESS }
    record Target(String role, int lineage, int index, Family family, String key, Proposition statement, boolean unplanted) {}
    record Root(int id, Target target, Certificate proof, List<Step> steps, LeanVerifier.Decision audit, String source, String digest) {}
    record Draft(Target target, Certificate proof, List<Step> steps) {}
    record Position(String key, Family family, int lineage, int root, Step state) {}
    record Metric(int id, int specializations, int attempts, int reproved, double reprovability, int marginal, int savings) {}
    record Trial(String arm, Target target, int work, boolean exhausted, int invalidOperands, long nanos, List<Integer> used,
                 Certificate proof, LeanVerifier.Decision audit) {}
    record Gate(boolean engineering, boolean developmental, int roots, int trainingPositions, int validationPositions,
                int trainingLineages, int mechanisms, int evaluationReserved, boolean scientificOpened, long acquisitionNanos) {}
    private record Edge(Equality premise, int lift, boolean reverse, Equality reached) {}

    private final Path run;
    private final LeanVerifier verifier;
    private final long deadline;
    private final Map<String,Integer> offers = new TreeMap<>();
    private final Map<String,Integer> duplicates = new TreeMap<>();
    private final HashSet<String> seen = new HashSet<>();
    private int nextId = 1_100_000;

    private Discovery011(Path run) throws Exception {
        this.run = run;
        verifier = ObservationStudy.verifier();
        deadline = System.nanoTime() + 25 * 60_000_000_000L;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: genesis.Discovery011 NEW_RUN");
        var protocol = Path.of("V011_RESEARCH_PROTOCOL.md");
        if (!Curriculum.sha(protocol).equals(PROTOCOL)) throw new IOException("Registration changed");
        var root = Files.createDirectory(Path.of(args[0])).toRealPath();
        Files.copy(protocol, root.resolve("protocol.md"));
        new Discovery011(root).execute();
    }

    private void execute() throws Exception {
        long started = System.nanoTime();
        var evaluation = generate("evaluation", 110557, 12, 8, true);
        var validation = generate("validation", 110443, 8, 24, false);
        var development = generate("development", 110329, 12, 8, false);
        var reservation = run.resolve("evaluation-reservation.json");
        JsonFiles.write(reservation, evaluation.stream().map(Draft::target).toList());
        // The reservation deliberately contains no teacher proof or solver outcomes.
        JsonFiles.write(run.resolve("registration.json"), Map.of("protocol", PROTOCOL, "cohort", Curriculum.sha(reservation),
            "foundation", verifier.coreHash(), "lean", verifier.binaryHash(), "opened", false,
            "seedRoots", List.of(110217, 110329, 110443, 110557), "startingLibrary", 0));
        JsonFiles.write(run.resolve("development-targets.json"), development.stream().map(Draft::target).toList());
        JsonFiles.write(run.resolve("validation-targets.json"), validation.stream().map(Draft::target).toList());
        var valRoots = audit("validation", validation, List.of());
        var training = generate("train", 110217, 24, 64, false);
        var roots = audit("train", training, List.of());
        var trainingPositions = positions(roots, new HashSet<>());
        var exposure = new HashSet<>(trainingPositions.stream().map(Position::key).toList());
        var validationPositions = positions(valRoots, exposure);
        JsonFiles.write(run.resolve("library.json"), roots);
        JsonFiles.write(run.resolve("validation-library.json"), valRoots);
        JsonFiles.write(run.resolve("training-positions.json"), trainingPositions);
        JsonFiles.write(run.resolve("validation-positions.json"), validationPositions);
        JsonFiles.write(run.resolve("attrition.json"), Map.of("offers", offers, "duplicates", duplicates,
            "accepted", roots.size(), "validation", valRoots.size()));
        long elapsed = System.nanoTime() - started;
        int lineages = (int)trainingPositions.stream().map(Position::lineage).distinct().count();
        int familyCount = (int)roots.stream().map(r -> r.target().family()).distinct().count();
        var restored = replayLibrary(roots);
        boolean censored = prove(evaluation.getFirst().target().statement(), List.of(), 0, 100, 0).exhausted();
        boolean engineering = !restored.isEmpty() && censored && familyCount == Family.values().length;
        boolean developmental = engineering && trainingPositions.size() >= 2_000 && lineages >= 10 &&
            validationPositions.size() >= 512 && valRoots.size() >= 96;
        var gate = new Gate(engineering, developmental, roots.size(), trainingPositions.size(), validationPositions.size(),
            lineages, familyCount, evaluation.size(), false, elapsed);
        JsonFiles.write(run.resolve("dataset-gate.json"), gate);
        System.out.println(gate);
        if (engineering) compare(roots, restored, development);
    }

    private List<Draft> generate(String role, long seed, int lineages, int quota, boolean mixUnplanted) {
        var result = new ArrayList<Draft>();
        var splits = new java.util.SplittableRandom(seed);
        for (int site = 0; site < lineages && System.nanoTime() < deadline; site++) {
            var random = new Random(splits.nextLong());
            int captured = 0;
            for (int draw = 0; draw < quota * 8 && captured < quota; draw++) {
                Family family = Family.values()[captured % Family.values().length];
                boolean unplanted = mixUnplanted && captured % 4 == 3;
                var draft = derive(role, site, draw, family, random, unplanted);
                offers.merge(role, 1, Integer::sum);
                if (!seen.add(draft.target().key())) { duplicates.merge(role, 1, Integer::sum); continue; }
                result.add(draft);
                captured++;
            }
        }
        return List.copyOf(result);
    }

    static Draft derive(String role, int lineage, int index, Family family, Random random, boolean unplanted) {
        int count = 3 + random.nextInt(family == Family.WITNESS ? 2 : 3);
        var terms = new ArrayList<Term>();
        var variables = new ArrayList<>(java.util.stream.IntStream.range(0, count).boxed().toList());
        Collections.shuffle(variables, random);
        for (int i = 0; i < count; i++) terms.add(wrap(new Variable(variables.get(i)), random.nextInt(6) + 2));
        var transitions = new ArrayList<Edge>();
        for (int i = 1; i < terms.size(); i++) {
            var a = terms.get(i - 1);
            var b = terms.get(i);
            int lift = family == Family.CHAIN ? 0 : random.nextInt(Math.min(height(a), height(b)) + 1);
            var left = peel(a, lift);
            var right = peel(b, lift);
            boolean reverse = random.nextBoolean();
            transitions.add(new Edge(reverse ? new Equality(right, left) : new Equality(left, right),
                lift, reverse, new Equality(a, b)));
        }
        var shuffled = new ArrayList<>(transitions);
        Collections.shuffle(shuffled, random);
        List<Proposition> facts = shuffled.stream().map(e -> (Proposition)new Atom(e.premise())).toList();
        var choices = new ArrayList<Step>();
        var proofs = new ArrayList<Certificate>();
        Certificate joined = null;
        for (var edge : transitions) {
            int slot = shuffled.indexOf(edge);
            var chosen = local(slot);
            choices.add(step(new Atom(edge.premise()), count, facts, Action.PREMISE, Choice.AMBIGUOUS, slot, null, List.of()));
            if (edge.reverse()) {
                chosen = symmetric(chosen);
                choices.add(step(new Atom(new Equality(edge.premise().right(), edge.premise().left())),
                    count, facts, Action.SYMMETRY, Choice.INFERRED, slot, null, List.of()));
            }
            if (edge.lift() > 0) {
                chosen = lift(count, edge.lift(), chosen);
                choices.add(step(new Atom(edge.reached()), count, facts, Action.CONGRUENCE, Choice.INFERRED,
                    slot, wrap(new Variable(count), edge.lift()), List.of()));
            }
            proofs.add(chosen);
            if (joined != null) choices.add(step(atom(terms.getFirst(), edge.reached().right()), count, facts,
                Action.CHAIN, Choice.AMBIGUOUS, slot, edge.reached().left(), List.of()));
            joined = joined == null ? chosen : chain(joined, chosen);
        }
        var equality = atom(terms.getFirst(), terms.getLast());
        Proposition goal = equality;
        Certificate proof = joined;
        if (family == Family.CONJUNCTION) {
            var second = new Atom(transitions.get(random.nextInt(transitions.size())).reached());
            int other = java.util.stream.IntStream.range(0, transitions.size())
                .filter(i -> transitions.get(i).reached().equals(second.equality())).findFirst().orElseThrow();
            goal = new Both(equality, second);
            proof = Certificate.step(Rule.CONJUNCTION, 0, 0, 0, proof, proofs.get(other));
            choices.add(step(goal, count, facts, Action.PAIR, Choice.AMBIGUOUS, -1, null,
                List.of(new Obligation(second, count, facts))));
        } else if (family == Family.WITNESS) {
            var w = new Variable(count);
            var constructed = terms.getFirst();
            var firstObligation = atom(w, constructed);
            var secondObligation = atom(w, terms.getLast());
            goal = new Some(U, new Both(firstObligation, secondObligation));
            proof = witness(constructed, Certificate.step(Rule.CONJUNCTION, 0, 0, 0,
                equality(new Convert(new Equality(constructed, constructed))), proof));
            choices.add(step(goal, count, facts, Action.WITNESS, Choice.CONSTRUCTED, -1, constructed,
                List.of(new Obligation(equality, count, facts))));
        }
        if (unplanted) {
            // Reserve a grammar mutation before search. No proof for it is carried into any later stage.
            goal = atom(wrap(terms.getFirst(), random.nextInt(3)), wrap(terms.getLast(), 1 + random.nextInt(3)));
            proof = null;
            choices.clear();
        }
        var closed = close(goal, count, facts);
        String key = ProofCorpus091.canonical(closed, empty());
        return new Draft(new Target(role, lineage, index, family, key, closed, unplanted),
            proof == null ? null : close(proof, count, facts.size()), List.copyOf(choices));
    }

    private static Step step(Proposition focus, int scope, List<Proposition> premises, Action action,
                             Choice choice, int premise, Term operand, List<Obligation> pending) {
        return new Step(new Obligation(focus, scope, premises), pending, action, choice, premise, operand, List.of(), true);
    }

    private static Term peel(Term t, int depth) {
        for (int i = 0; i < depth; i++) t = children(t).getFirst();
        return t;
    }

    private static Concept.Proposal declaration(int id, Proposition statement, Certificate proof) {
        return new Concept.Proposal(id, new Theorem(statement, proof), List.of());
    }

    private static LeanVerifier.Declaration nativeDeclaration(Concept.Proposal proposal, LeanVerifier.Decision receipt) {
        return new LeanVerifier.Declaration("Genesis." + proposal.name(), "theorem", Concept.lean(proposal), receipt);
    }

    private List<Root> audit(String name, List<Draft> rows, List<LeanVerifier.Declaration> context) throws Exception {
        var folder = Files.createDirectory(run.resolve(name));
        var results = new ArrayList<Root>();
        for (int i = 0; i < rows.size() && System.nanoTime() < deadline; i += CAP) {
            var partition = rows.subList(i, Math.min(i + CAP, rows.size()));
            var declarations = new ArrayList<LeanVerifier.Declaration>();
            int firstId = nextId;
            for (var draft : partition)
                declarations.add(nativeDeclaration(declaration(nextId++, draft.target().statement(), draft.proof()), null));
            auditBatch(folder.resolve("batch-" + i), partition, declarations, context, firstId, results, true);
        }
        return List.copyOf(results);
    }

    private void auditBatch(Path folder, List<Draft> partition, List<LeanVerifier.Declaration> candidates,
                            List<LeanVerifier.Declaration> context, int firstId, List<Root> output, boolean canSplit) throws Exception {
        LeanVerifier.Checked checked;
        try {
            checked = verifier.checkExercises(folder, context, candidates, NATIVE_MILLIS);
        } catch (IOException problem) {
            JsonFiles.write(folder.resolveSibling(folder.getFileName() + "-failure.json"), Map.of("reason", problem.getMessage(),
                "first", firstId, "count", partition.size(), "canSplit", canSplit));
            if (!canSplit || partition.size() < 2) throw problem;
            int half = partition.size() / 2;
            auditBatch(folder.resolveSibling(folder.getFileName() + "-a"), partition.subList(0, half),
                candidates.subList(0, half), context, firstId, output, false);
            auditBatch(folder.resolveSibling(folder.getFileName() + "-b"), partition.subList(half, partition.size()),
                candidates.subList(half, candidates.size()), context, firstId + half, output, false);
            return;
        }
        JsonFiles.write(folder.resolve("audit.json"), checked);
        var source = run.relativize(folder.resolve("Candidate.lean")).toString();
        for (int i = 0; i < partition.size(); i++) {
            var row = partition.get(i);
            var receipt = checked.roots().get(candidates.get(i).name());
            output.add(new Root(firstId + i, row.target(), row.proof(), row.steps(), receipt, source, checked.batch().sourceSha256()));
        }
    }

    private static List<Position> positions(List<Root> roots, HashSet<String> exposure) {
        var result = new ArrayList<Position>();
        for (var root : roots) {
            for (var state : root.steps()) {
                var focus = state.focus();
                // Exact proposition, local context and pending list, independent of teacher label.
                var closed = close(focus.goal(), focus.scope(), focus.premises());
                var key = Constructive.key(closed, Integer::toString) + "|" + state.pending().stream()
                    .map(p -> Constructive.key(close(p.goal(), p.scope(), p.premises()), Integer::toString)).toList();
                if (exposure.add(key)) result.add(new Position(key, root.target().family(), root.target().lineage(), root.id(), state));
            }
        }
        return List.copyOf(result);
    }

    private List<Root> replayLibrary(List<Root> library) throws Exception {
        var restored = JsonFiles.JSON.readValue(run.resolve("library.json").toFile(), Root[].class);
        var candidates = java.util.Arrays.stream(restored).filter(r -> r.target().family() == Family.CHAIN ||
            r.target().family() == Family.CONGRUENCE).limit(48).toList();
        if (candidates.isEmpty()) return candidates;
        var declared = new ArrayList<LeanVerifier.Declaration>();
        var hashes = new HashMap<String,String>();
        for (var row : candidates) {
            var source = run.resolve(row.source());
            String digest = hashes.get(row.source());
            if (digest == null) { digest = Curriculum.sha(source); hashes.put(row.source(), digest); }
            if (!digest.equals(row.digest()) || row.audit().status() != LeanVerifier.Status.VERIFIED)
                throw new IOException("Persistent theorem changed");
            declared.add(nativeDeclaration(declaration(row.id(), row.target().statement(), row.proof()), row.audit()));
        }
        var receipt = verifier.recheck(run.resolve("library-replay"), declared, NATIVE_MILLIS);
        JsonFiles.write(run.resolve("library-replay/receipt.json"), receipt);
        return candidates;
    }

    private static List<Integer> dependencies(Certificate proof) {
        var references = new java.util.TreeSet<Integer>();
        if (proof != null) collect(proof, references);
        return List.copyOf(references);
    }

    private static void collect(Certificate proof, java.util.Set<Integer> references) {
        if (proof.rule() == Rule.VERIFIED) references.add(proof.first());
        proof.children().forEach(child -> collect(child, references));
    }

    private void compare(List<Root> library, List<Root> eligible, List<Draft> development) throws Exception {
        var probes = development.stream().filter(r -> r.target().lineage() < 6).map(Draft::target).toList();
        var tests = development.stream().filter(r -> r.target().lineage() >= 6).map(Draft::target).toList();
        var visits = probes.stream().map(p -> prove(p.statement(), List.of(), KNOWLEDGE_WORK, 50, 0)).toList();
        var metrics = new ArrayList<Metric>();
        for (var row : eligible) {
            var lemma = new Lemma(row.id(), row.target().statement());
            int reproved = 0, marginal = 0, savings = 0, subsumed = 0;
            for (int i = 0; i < 4; i++)
                if (prove(row.target().statement(), List.of(), 24 + 8 * i, 50, i).certificate() != null) reproved++;
            for (var other : eligible)
                if (other.id() != row.id() && specializes(row.target().statement(), other.target().statement())) subsumed++;
            for (int i = 0; i < probes.size(); i++) {
                var after = prove(probes.get(i).statement(), List.of(lemma), KNOWLEDGE_WORK, 50, 0);
                if (after.certificate() == null) continue;
                if (visits.get(i).certificate() == null) marginal++;
                else savings += visits.get(i).work() - after.work();
            }
            metrics.add(new Metric(row.id(), subsumed, 4, reproved, (reproved + 1.0) / 6, marginal, savings));
        }
        JsonFiles.write(run.resolve("lemma-metrics.json"), metrics);
        var random = new ArrayList<>(metrics);
        Collections.shuffle(random, new Random(110329));
        var arms = new LinkedHashMap<String,List<Integer>>();
        arms.put("axioms-only", List.of());
        arms.put("random", select(random, null));
        arms.put("generality", select(metrics, Comparator.comparingInt(Metric::specializations).reversed()));
        arms.put("reprovability", select(metrics, Comparator.comparingDouble(Metric::reprovability)));
        arms.put("usefulness", select(metrics, Comparator.comparingInt(Metric::marginal).reversed()
            .thenComparing(Comparator.comparingInt(Metric::savings).reversed())));
        JsonFiles.write(run.resolve("lemma-selection.json"), arms);
        var summaries = new LinkedHashMap<String,Map<String,Long>>();
        var byId = new HashMap<Integer,Root>();
        library.forEach(r -> byId.put(r.id(), r));
        for (var arm : arms.entrySet()) {
            var context = arm.getValue().stream().map(byId::get).map(r -> new Lemma(r.id(), r.target().statement())).toList();
            var saved = arm.getValue().stream().map(byId::get).map(r ->
                nativeDeclaration(declaration(r.id(), r.target().statement(), r.proof()), r.audit())).toList();
            var traces = new ArrayList<Trial>();
            var accepted = new ArrayList<Draft>();
            for (Target goal : tests) {
                long start = System.nanoTime();
                var result = prove(goal.statement(), context, KNOWLEDGE_WORK, 50, 0);
                long elapsed = System.nanoTime() - start;
                traces.add(new Trial(arm.getKey(), goal, result.work(), result.exhausted(), result.invalidOperands(),
                    elapsed, dependencies(result.certificate()), result.certificate(), null));
                if (result.certificate() != null) accepted.add(new Draft(goal, result.certificate(), result.steps()));
            }
            var verified = audit("comparison-" + arm.getKey(), accepted, saved);
            var receipts = new HashMap<String,LeanVerifier.Decision>();
            verified.forEach(r -> receipts.put(r.target().key(), r.audit()));
            var decorated = traces.stream().map(t -> new Trial(t.arm(), t.target(), t.work(), t.exhausted(), t.invalidOperands(),
                t.nanos(), t.used(), t.proof(), receipts.get(t.target().key()))).toList();
            JsonFiles.write(run.resolve("comparison-" + arm.getKey() + "/trials.json"), decorated);
            JsonFiles.write(run.resolve("comparison-" + arm.getKey() + "/roots.json"), verified);
            var sum = new TreeMap<String,Long>();
            sum.put("targets", (long)tests.size());
            sum.put("verified", (long)verified.size());
            sum.put("work", decorated.stream().mapToLong(Trial::work).sum());
            sum.put("nanos", decorated.stream().mapToLong(Trial::nanos).sum());
            sum.put("lemmaClosures", decorated.stream().filter(t -> t.audit() != null && !t.used().isEmpty()).count());
            summaries.put(arm.getKey(), sum);
        }
        JsonFiles.write(run.resolve("knowledge-summary.json"), summaries);
        System.out.println(summaries);
    }

    private static List<Integer> select(List<Metric> rows, Comparator<Metric> order) {
        var stream = rows.stream();
        if (order != null) stream = stream.sorted(order);
        return stream.limit(8).map(Metric::id).toList();
    }

    private Discovery011() { throw new UnsupportedOperationException(); }
}
