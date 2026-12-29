package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Constructive.*;
import static genesis.Grounded011.*;
import static genesis.ProofProgram09.atom;
import static genesis.ProofProgram09.empty;
import static genesis.Typed.*;

/** Disjoint exploratory compositions and checked hindsight, inspired by Minimo and ProofEvolve. */
public final class Experience011 {
    private static final String REGISTRATION = "69b57fd8c17fea666689b72ffe0fc1aee535c5cd948704be52c9dd62c3d162d6";
    record Target(int site, int index, String key, Proposition statement, String stream) {}
    record Candidate(Target target, Certificate proof, List<Integer> provenance) {}
    record Observed(Target target, List<Integer> sampledCounterexample, Result axioms, Result withLibrary) {}
    record Receipt(Target target, List<Integer> dependencies, LeanVerifier.Decision audit, String source, String digest) {}
    private record Applied(Proposition goal, Certificate proof) {}

    private final Path run;
    private final Path out;
    private final HashSet<String> seen = new HashSet<>();
    private final LeanVerifier verifier;
    private final Map<Integer,Discovery011.Root> library = new HashMap<>();
    private final List<Receipt> receipts = new ArrayList<>();
    private int next = 1_300_000;

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: genesis.Experience011 RUN");
        var protocol = Path.of("V011_EXPERIENCE_EXTENSION.md");
        if (!Curriculum.sha(protocol).equals(REGISTRATION)) throw new IllegalArgumentException("Experience registration changed");
        new Experience011(Path.of(args[0]).toRealPath(), protocol).run();
    }

    private Experience011(Path run, Path protocol) throws Exception {
        this.run = run;
        out = Files.createDirectory(run.resolve("experience-extension"));
        Files.copy(protocol, out.resolve("registration.md"));
        verifier = ObservationStudy.verifier();
        for (String file : List.of("evaluation-reservation.json", "development-targets.json", "validation-targets.json"))
            for (var target : JsonFiles.JSON.readTree(run.resolve(file).toFile())) seen.add(target.required("key").asText());
        for (var row : JsonFiles.JSON.readValue(run.resolve("library.json").toFile(), Discovery011.Root[].class)) {
            seen.add(row.target().key());
            library.put(row.id(), row);
        }
    }

    private void run() throws Exception {
        var ids = JsonFiles.JSON.readTree(run.resolve("lemma-selection.json").toFile()).required("usefulness");
        var selected = new ArrayList<Discovery011.Root>();
        for (var id : ids) selected.add(library.get(id.asInt()));
        var known = selected.stream().map(r -> new Lemma(r.id(), r.target().statement())).toList();
        var context = selected.stream().map(Experience011::reference).toList();
        verifier.recheck(out.resolve("memory-replay"), context, 8_000);
        var observations = new ArrayList<Observed>();
        var candidates = new ArrayList<Candidate>();
        int extracted = 0;
        var seeds = new java.util.SplittableRandom(110821);
        for (int site = 0; site < 12; site++) {
            var rng = new Random(seeds.nextLong());
            int captured = 0;
            for (int draw = 0; draw < 64 && captured < 8; draw++) {
                int scope = 3;
                List<Proposition> assumptions = List.of(randomAtom(rng, scope), randomAtom(rng, scope));
                Proposition conclusion = draw % 2 == 0 ? new Both(randomAtom(rng, scope), randomAtom(rng, scope)) : randomAtom(rng, scope);
                var statement = close(conclusion, scope, assumptions);
                var key = key(statement);
                if (!seen.add(key)) continue;
                var target = new Target(site, draw, key, statement, "unplanted");
                var counterexample = counterexample(assumptions, conclusion, scope);
                var base = prove(statement, List.of(), 96, 100, 0);
                var augmented = prove(statement, known, 96, 100, 0);
                observations.add(new Observed(target, counterexample, base, augmented));
                if (!counterexample.isEmpty() && (base.certificate() != null || augmented.certificate() != null))
                    throw new IllegalStateException("Candidate conflicts with a concrete constructor counterexample");
                if (base.certificate() != null) candidates.add(new Candidate(target, base.certificate(), List.of()));
                else if (augmented.certificate() != null) candidates.add(new Candidate(target, augmented.certificate(),
                    references(augmented.certificate())));
                if (augmented.certificate() == null && extracted < 64) {
                    int kept = 0;
                    for (var fragment : augmented.fragments()) {
                        var focus = fragment.focus();
                        var equality = ((Atom)focus.goal()).equality();
                        if (kept == 2 || extracted == 64) break;
                        if (equality.left().equals(equality.right()) || focus.premises().contains(focus.goal())) continue;
                        var closed = close(focus.goal(), focus.scope(), focus.premises());
                        var identity = key(closed);
                        if (!seen.add(identity)) continue;
                        var proof = close(fragment.certificate(), focus.scope(), focus.premises().size());
                        candidates.add(new Candidate(new Target(site, draw, identity, closed, "hindsight"), proof, references(proof)));
                        kept++;
                        extracted++;
                    }
                }
                captured++;
            }
        }
        JsonFiles.write(out.resolve("unplanted.json"), observations);
        audit(candidates, context, "unplanted-batch-");

        var compositions = compose();
        var compositionContext = compositions.stream().flatMap(c -> c.provenance().stream()).distinct().sorted()
            .map(library::get).map(Experience011::reference).toList();
        verifier.recheck(out.resolve("composition-library-replay"), compositionContext, 8_000);
        audit(compositions, compositionContext, "composition-batch-");
        JsonFiles.write(out.resolve("compositions.json"), compositions);
        JsonFiles.write(out.resolve("receipts.json"), receipts);
        var result = Map.of("unplanted", observations.size(), "sampledRefutations", observations.stream()
            .filter(r -> !r.sampledCounterexample().isEmpty()).count(),
            "unplantedWithAxiomsCertificate", observations.stream().filter(row -> row.axioms().certificate() != null).count(),
            "unplantedWithMemoryCertificate", observations.stream().filter(row -> row.withLibrary().certificate() != null).count(),
            "unplantedVerified", receipts.stream().filter(r -> r.target().stream().equals("unplanted")).count(),
            "hindsightVerified", receipts.stream().filter(r -> r.target().stream().equals("hindsight")).count(),
            "composedVerified", receipts.stream().filter(r -> r.target().stream().equals("composition")).count());
        JsonFiles.write(out.resolve("summary.json"), result);
        System.out.println(result);
    }

    private List<Candidate> compose() {
        var eligible = library.values().stream().filter(r -> r.target().family() == Discovery011.Family.CHAIN)
            .filter(r -> {
                Proposition body = r.target().statement();
                for (int i = 0; i < 3; i++) {
                    if (!(body instanceof All q)) return false;
                    body = q.body();
                }
                return body instanceof Implies;
            }).sorted(java.util.Comparator.comparingInt(Discovery011.Root::id)).toList();
        var result = new ArrayList<Candidate>();
        var random = new Random(110913);
        for (int draw = 0; draw < 192 && result.size() < 24; draw++) {
            var left = eligible.get(random.nextInt(eligible.size()));
            var right = eligible.get(random.nextInt(eligible.size()));
            if (left.target().lineage() == right.target().lineage()) continue;
            var assumptions = new ArrayList<Proposition>();
            var a = instantiate(left, 3, assumptions, random);
            var b = instantiate(right, 3, assumptions, random);
            var goal = close(new Both(a.goal(), b.goal()), 3, assumptions);
            var key = key(goal);
            if (!seen.add(key)) continue;
            var built = Certificate.step(Rule.CONJUNCTION, 0, 0, 0, a.proof(), b.proof());
            result.add(new Candidate(new Target(draw / 8, draw, key, goal, "composition"),
                close(built, 3, assumptions.size()), List.of(left.id(), right.id())));
        }
        return result;
    }

    private static Applied instantiate(Discovery011.Root lemma, int scope, List<Proposition> facts, Random random) {
        var body = lemma.target().statement();
        var substitution = new HashMap<Integer,Term>();
        var args = new ArrayList<Term>();
        while (body instanceof All all) {
            var term = wrap(new Variable(args.size()), random.nextInt(3));
            substitution.put(args.size(), term);
            args.add(term);
            body = all.body();
        }
        body = rename(body, substitution);
        var proof = new Certificate(Rule.VERIFIED, lemma.id(), 0, 0, args, null, List.of());
        while (body instanceof Implies implication) {
            int local = facts.indexOf(implication.premise());
            if (local < 0) { local = facts.size(); facts.add(implication.premise()); }
            proof = Certificate.step(Rule.APPLICATION, 0, 0, 0, proof, local(local));
            body = implication.conclusion();
        }
        return new Applied(body, proof);
    }

    private static LeanVerifier.Declaration reference(Discovery011.Root row) {
        var proposal = new Concept.Proposal(row.id(), new Theorem(row.target().statement(), row.proof()), List.of());
        return new LeanVerifier.Declaration("Genesis." + proposal.name(), "theorem", Concept.lean(proposal), row.audit());
    }

    private void audit(List<Candidate> candidates, List<LeanVerifier.Declaration> context, String prefix) throws Exception {
        for (int offset = 0; offset < candidates.size(); offset += 32) {
            var batch = candidates.subList(offset, Math.min(offset + 32, candidates.size()));
            var declarations = new ArrayList<LeanVerifier.Declaration>();
            for (var row : batch) {
                var proposal = new Concept.Proposal(next++, new Theorem(row.target().statement(), row.proof()), List.of());
                declarations.add(new LeanVerifier.Declaration("Genesis." + proposal.name(), "theorem", Concept.lean(proposal), null));
            }
            var directory = out.resolve(prefix + offset);
            var verified = verifier.checkExercises(directory, context, declarations, 8_000);
            JsonFiles.write(directory.resolve("audit.json"), verified);
            for (int i = 0; i < batch.size(); i++) {
                var row = batch.get(i);
                receipts.add(new Receipt(row.target(), row.provenance(), verified.roots().get(declarations.get(i).name()),
                    run.relativize(directory.resolve("Candidate.lean")).toString(), verified.batch().sourceSha256()));
            }
        }
    }

    private static Proposition randomAtom(Random random, int scopes) {
        return atom(randomTerm(random, scopes), randomTerm(random, scopes));
    }

    private static Term randomTerm(Random random, int scopes) {
        int base = random.nextInt(scopes + 1);
        return wrap(base == scopes ? ProofProgram09.zero() : new Variable(base), random.nextInt(4));
    }

    private static List<Integer> counterexample(List<Proposition> assumptions, Proposition goal, int scope) {
        for (int encoded = 0; encoded < 216; encoded++) {
            int digits = encoded;
            var values = new ArrayList<Integer>();
            for (int i = 0; i < scope; i++) { values.add(digits % 6); digits /= 6; }
            if (assumptions.stream().allMatch(p -> valid(p, values)) && !valid(goal, values)) return values;
        }
        return List.of();
    }

    private static boolean valid(Proposition p, List<Integer> assignment) {
        return switch (p) {
            case Atom a -> value(a.equality().left(), assignment) == value(a.equality().right(), assignment);
            case Both b -> valid(b.left(), assignment) && valid(b.right(), assignment);
            default -> throw new IllegalArgumentException("Out-of-fragment sampled valuation");
        };
    }

    private static int value(Term term, List<Integer> assignment) {
        int depth = height(term);
        for (int i = 0; i < depth; i++) term = children(term).getFirst();
        return depth + (term instanceof Variable v ? assignment.get(v.index()) : 0);
    }

    private static List<Integer> references(Certificate proof) {
        var found = new java.util.TreeSet<Integer>();
        collect(proof, found);
        return List.copyOf(found);
    }

    private static void collect(Certificate proof, java.util.Set<Integer> found) {
        if (proof.rule() == Rule.VERIFIED) found.add(proof.first());
        proof.children().forEach(p -> collect(p, found));
    }

    private static String key(Proposition goal) { return ProofCorpus091.canonical(goal, empty()); }
}
