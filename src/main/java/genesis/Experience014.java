package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.normalize;
import static genesis.Typed.*;

/** Audited probes of forward lemma reuse and unplanted conjecture counterexamples. */
public final class Experience014 {
    private static final int CAP = 64;
    private static final int LEMMA = 1_461_000;
    private record Probe(String key, String without, String with, int withoutWork, int withWork, boolean used,
                         String source, String digest) {}
    private record Counterexample(String id, int assignments, List<Term> witness, String status) {}
    private static final class Sample {
        int work;
        List<Term> witness = List.of();
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: Experience014 RUN");
        inspect(Path.of(args[0]).toRealPath());
    }

    public static void inspect(Path root) throws Exception {
        checkRegistration();
        var policy = root.resolve("policy");
        for (int cycle = 1; cycle <= 2; cycle++) {
            samplePanel(root, policy.resolve("cycle-" + cycle + "-pool.json"),
                root.resolve("cycle-" + cycle + "-counterexamples.json"));
        }
        var adaptive = policy.resolve("adaptive-2.json");
        if (Files.exists(adaptive)) samplePanel(root, adaptive, root.resolve("adaptive-2-counterexamples.json"));
        reuse(root);
    }

    private static void samplePanel(Path root, Path panel, Path output) throws Exception {
        var goals = JsonFiles.JSON.readValue(panel.toFile(), Policy013.Goal[].class);
        var results = new ArrayList<Counterexample>();
        for (var goal : goals) {
            var file = root.resolve(goal.basisFile());
            Factory012.check(file, goal.basisHash());
            var basis = JsonFiles.JSON.readValue(file.toFile(), Factory013.Basis.class);
            var scope = new Scope(basis.declarations());
            var sample = new Sample();
            boolean found = counterexample(scope, goal.proposition(), List.of(), sample);
            results.add(new Counterexample(goal.id(), sample.work, sample.witness,
                found ? "SAMPLED_COUNTEREXAMPLE" : "NO_SAMPLED_COUNTEREXAMPLE"));
        }
        if (Files.exists(output)) {
            if (!JsonFiles.JSON.readTree(output.toFile()).equals(JsonFiles.JSON.valueToTree(results)))
                throw new IllegalStateException("Counterexample evidence changed");
        } else JsonFiles.write(output, results);
    }

    public static void adapt(Path root, Function<int[],float[]> model) throws Exception {
        checkRegistration();
        var directory = root.resolve("policy");
        var panel = directory.resolve("adaptive-2.json");
        var file = root.resolve("forward-1-neural/trials.json");
        if (!Files.exists(panel)) {
            var seen = Role014.exposure();
            for (int cycle = 1; cycle <= 2; cycle++) {
                var previous = directory.resolve("cycle-" + cycle + "-pool.json");
                if (Files.exists(previous)) for (var goal : JsonFiles.JSON.readTree(previous.toFile())) seen.add(goal.required("key").asText());
            }
            var goals = new ArrayList<Policy013.Goal>();
            var provenance = new TreeMap<String,String>();
            var counts = new TreeMap<Integer,Integer>();
            for (var row : JsonFiles.JSON.readTree(file.toFile())) {
                if (!row.required("status").asText().equals("VERIFIED") || !row.required("novel").asBoolean()) continue;
                var source = root.resolve(row.required("source").asText());
                Factory012.check(source, row.required("digest").asText());
                int site = Integer.parseInt(source.getParent().getFileName().toString().substring(5));
                if (counts.getOrDefault(site, 0) >= 2) continue;
                var basis = Factory013.basis("mixed", 11 + site * 3);
                var established = JsonFiles.JSON.treeToValue(row.required("statement"), Proposition.class);
                var candidate = drop(established, 0);
                if (candidate == null) continue;
                String key = basis.fingerprint() + "/" + Factory012.canonical(candidate);
                if (seen.contains(key)) {
                    candidate = drop(established, 1);
                    if (candidate == null) continue;
                    key = basis.fingerprint() + "/" + Factory012.canonical(candidate);
                }
                if (!seen.add(key)) continue;
                String lineage = "adaptive-2-" + site;
                var local = Files.createDirectories(directory.resolve(lineage)).resolve("basis.json");
                if (!Files.exists(local)) JsonFiles.write(local, basis);
                int index = counts.getOrDefault(site, 0);
                counts.put(site, index + 1);
                var goal = new Policy013.Goal(Experiment.digest(key), key, lineage, index, -1, 4, "mixed",
                    root.relativize(local).toString(), Curriculum.sha(local), candidate,
                    Words012.context("mixed", basis.profile(), candidate), true);
                goals.add(goal);
                provenance.put(goal.id(), row.required("key").asText());
            }
            JsonFiles.write(panel, goals);
            JsonFiles.write(directory.resolve("adaptive-2-provenance.json"), provenance);
        }
        var registrationPath = directory.resolve("registration.json");
        var registration = (com.fasterxml.jackson.databind.node.ObjectNode) JsonFiles.JSON.readTree(registrationPath.toFile());
        var panels = (com.fasterxml.jackson.databind.node.ObjectNode) registration.required("panels");
        if (panels.has("adaptive-2")) Factory012.check(panel, panels.required("adaptive-2").asText());
        else {
            panels.put("adaptive-2", Curriculum.sha(panel));
            JsonFiles.write(registrationPath, registration);
        }
        Role014.run(root, "adaptive-2", "adaptive-2", "TYPED", model);
    }

    private static void checkRegistration() throws Exception {
        Factory012.check(Path.of("V014_EXPERIENCE_ADDENDUM.md"),
            "62e8b8a8dd5b716c3a084b6261dfdf239df09db6f276fa0843ac4207a3ffab96");
    }

    private static Proposition drop(Proposition formula, int premise) {
        return switch (formula) {
            case All all -> {
                var body = drop(all.body(), premise);
                yield body == null ? null : new All(all.sort(), body);
            }
            case Implies implication -> {
                if (premise == 0) yield implication.conclusion();
                var conclusion = drop(implication.conclusion(), premise - 1);
                yield conclusion == null ? null : new Implies(implication.premise(), conclusion);
            }
            default -> null;
        };
    }

    private static boolean counterexample(Scope scope, Proposition formula, List<Term> values, Sample sample) {
        if (sample.work >= CAP) return false;
        if (formula instanceof All all) {
            for (var value : ConstructiveSearch.terms(scope.typed, List.of(), all.sort()).stream().limit(3).toList()) {
                var body = instantiate(all.body(), 0, value);
                if (counterexample(scope, body, extend(values, value), sample)) return true;
            }
            return false;
        }
        sample.work++;
        if (Boolean.FALSE.equals(truth(scope, formula, 12))) {
            sample.witness = List.copyOf(values);
            return true;
        }
        return false;
    }

    private static Boolean truth(Scope scope, Proposition formula, int depth) {
        if (depth == 0) return null;
        return switch (formula) {
            case Atom atom -> {
                var a = normalize(scope.typed, atom.equality().left(), 48);
                var b = normalize(scope.typed, atom.equality().right(), 48);
                yield constructors(a) && constructors(b) ? a.equals(b) : null;
            }
            case Constructive.Relation relation -> scope.definitions.containsKey(relation.id()) ?
                truth(scope, scope.unfold(relation), depth - 1) : null;
            case Implies implies -> {
                var condition = truth(scope, implies.premise(), depth - 1);
                yield condition == null ? null : condition ? truth(scope, implies.conclusion(), depth - 1) : Boolean.TRUE;
            }
            case Both both -> {
                var a = truth(scope, both.left(), depth - 1);
                var b = truth(scope, both.right(), depth - 1);
                yield Boolean.FALSE.equals(a) || Boolean.FALSE.equals(b) ? Boolean.FALSE :
                    Boolean.TRUE.equals(a) && Boolean.TRUE.equals(b) ? Boolean.TRUE : null;
            }
            default -> null;
        };
    }

    private static boolean constructors(Term term) {
        return term instanceof Constructor c && c.args().stream().allMatch(Experience014::constructors);
    }

    private static void reuse(Path root) throws Exception {
        var input = root.resolve("forward-1-neural/trials.json");
        var output = root.resolve("reuse");
        if (Files.exists(output.resolve("probes.json"))) return;
        Files.createDirectories(output);
        var rows = new ArrayList<Probe>();
        var paths = new HashSet<String>();
        for (var item : JsonFiles.JSON.readTree(input.toFile())) {
            if (!item.required("status").asText().equals("VERIFIED") || !item.required("novel").asBoolean()) continue;
            String source = item.required("source").asText();
            if (!paths.add(source)) continue;
            Factory012.check(root.resolve(source), item.required("digest").asText());
            int site = Integer.parseInt(root.resolve(source).getParent().getFileName().toString().substring(5));
            var basis = Factory013.basis("mixed", 11 + site * 3);
            var theorem = JsonFiles.JSON.treeToValue(item.required("statement"), Proposition.class);
            var program = new ArrayList<String>();
            item.required("program").forEach(word -> program.add(word.asText()));
            var proof = Factory013.compile(basis, theorem, program);
            if (proof == null) continue;
            var target = lift(theorem);
            if (target == null) continue;
            var lemma = new Concept.Proposal(LEMMA, new Theorem(theorem, proof), List.of());
            var context = new ArrayList<>(basis.declarations());
            context.add(lemma);
            var available = new Factory013.Basis(List.copyOf(context), basis.profile(), basis.environment(), basis.fingerprint());
            var absent = Symbolic013.compare(basis, target, 256, 1800, false);
            var present = Symbolic013.compare(available, target, 256, 1800, true);
            var declared = new ArrayList<LeanVerifier.Declaration>();
            if (absent.proof() != null) declared.add(Factory012.lean(new Concept.Proposal(LEMMA + 1,
                new Theorem(target, absent.proof()), List.of()), null));
            if (present.proof() != null) declared.add(Factory012.lean(new Concept.Proposal(LEMMA + 2,
                new Theorem(target, present.proof()), List.of()), null));
            if (declared.isEmpty()) {
                rows.add(new Probe(item.required("key").asText(), "UNRESOLVED", "UNRESOLVED", absent.work(),
                    present.work(), false, "", ""));
                continue;
            }
            var trial = output.resolve("site-" + site);
            var checked = ObservationStudy.verifier().checkExercises(trial,
                context.stream().map(p -> Factory012.lean(p, null)).toList(), declared, 16_000);
            JsonFiles.write(trial.resolve("audit.json"), checked);
            var a = checked.roots().get("Genesis.c" + (LEMMA + 1));
            var b = checked.roots().get("Genesis.c" + (LEMMA + 2));
            rows.add(new Probe(item.required("key").asText(), status(a), status(b), absent.work(), present.work(),
                b != null && b.dependencies().contains("Genesis.c" + LEMMA), root.relativize(trial.resolve("Candidate.lean")).toString(),
                checked.batch().sourceSha256()));
        }
        JsonFiles.write(output.resolve("probes.json"), rows);
    }

    private static String status(LeanVerifier.Decision audit) { return audit == null ? "UNRESOLVED" : audit.status().name(); }

    private static Proposition lift(Proposition value) {
        if (value instanceof All quantifier) {
            var body = lift(quantifier.body());
            return body == null ? null : new All(quantifier.sort(), body);
        }
        if (value instanceof Implies implication) {
            var body = lift(implication.conclusion());
            return body == null ? null : new Implies(implication.premise(), body);
        }
        if (value instanceof Atom atom) {
            return ProofProgram09.atom(ProofProgram09.succ(atom.equality().left()), ProofProgram09.succ(atom.equality().right()));
        }
        return null;
    }

    private Experience014() {}
}
