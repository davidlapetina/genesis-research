package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.atom;
import static genesis.ProofProgram09.succ;
import static genesis.Typed.*;

/** Bounded forward proof selection without an input target proposition. */
public final class Forward014 {
    private static final List<Integer> SORTS = List.of(U, U, U, Mixed012.TYPE, U);
    private record Fact(Term left, Term right, List<Mixed012.Token> proof, int support) {}
    private record Choice(Mixed012.Token action, Fact fact) {}
    private record Result(String key, Proposition statement, List<String> program, String status, boolean novel,
                          int steps, int alternatives, int modelCalls, String source, String digest,
                          LeanVerifier.Decision audit) {}
    private record Proposed(Proposition statement, List<String> program, int steps, int alternatives, int modelCalls) {}

    public static void explore(Path root, String arm, int cycle, Function<int[],float[]> score) throws Exception {
        if (!List.of("random", "template", "neural").contains(arm) || cycle < 1 || cycle > 2)
            throw new IllegalArgumentException("Unregistered forward arm");
        var directory = Files.createDirectories(root.resolve("forward-" + cycle + "-" + arm));
        if (Files.exists(directory.resolve("trials.json"))) return;
        var seen = Role014.exposure();
        var rows = new ArrayList<Result>();
        for (int site = 0; site < 8; site++) {
            var random = new Random(140470L + cycle + site * 101L);
            var basis = Factory013.basis("mixed", 11 + site * 3);
            var pending = new ArrayList<LeanVerifier.Declaration>();
            var candidates = new ArrayList<Proposed>();
            for (int i = 0; i < 8; i++) {
                long seed = random.nextLong();
                var rng = new Random(seed);
                Proposed output;
                if (arm.equals("template")) {
                    var example = Derive013.mixed(rng, 1 + i % 4, rng.nextInt(8));
                    output = new Proposed(example.goal(), example.program(), 0, 0, 0);
                } else output = generate(basis, rng, arm.equals("neural") ? score : null);
                candidates.add(output);
                var proof = Factory013.compile(basis, output.statement(), output.program());
                if (proof != null) pending.add(Factory012.lean(new Concept.Proposal(1_460_000 + i,
                    new Theorem(output.statement(), proof), List.of()), null));
            }
            var home = directory.resolve("site-" + site);
            var checked = pending.isEmpty() ? null : ObservationStudy.verifier().checkExercises(home,
                basis.declarations().stream().map(p -> Factory012.lean(p, null)).toList(), pending, 16_000);
            if (checked != null) JsonFiles.write(home.resolve("audit.json"), checked);
            for (int i = 0; i < candidates.size(); i++) {
                var item = candidates.get(i);
                String key = basis.fingerprint() + "/" + Factory012.canonical(item.statement());
                var receipt = checked == null ? null : checked.roots().get("Genesis.c" + (1_460_000 + i));
                boolean verified = receipt != null && receipt.status() == LeanVerifier.Status.VERIFIED &&
                    receipt.axioms().isEmpty() && receipt.forbidden().isEmpty();
                rows.add(new Result(key, item.statement(), item.program(), receipt == null ? "INCOMPLETE" : receipt.status().name(),
                    verified && seen.add(key), item.steps(), item.alternatives(), item.modelCalls(),
                    receipt == null ? "" : root.relativize(home.resolve("Candidate.lean")).toString(),
                    receipt == null ? "" : checked.batch().sourceSha256(), receipt));
            }
        }
        JsonFiles.write(directory.resolve("trials.json"), rows);
    }

    private static Proposed generate(Factory013.Basis basis, Random rng, Function<int[],float[]> scorer) {
        var seed = new ArrayList<Fact>();
        var premises = new ArrayList<Proposition>();
        Term left = expression(rng, new Variable(0));
        for (int i = 0; i < 3; i++) {
            Term right = expression(rng, new Variable(i + 1 == 3 ? 4 : i + 1));
            premises.add(atom(left, right));
            seed.add(new Fact(left, right, List.of(Mixed012.Token.values()[i]), 1 << i));
            left = right;
        }
        var vocabulary = Words012.vocabulary();
        var prompt = Words012.context("mixed", basis.profile(), close(atom(new Variable(0), new Variable(0)), premises));
        int[] encoded = prompt.stream().limit(prompt.indexOf("PROVE")).mapToInt(vocabulary::indexOf).toArray();
        // The context ends before the administrative reflexive atom. No goal tokens enter the policy.
        encoded = Arrays.copyOf(encoded, encoded.length - 3);
        var available = new ArrayList<>(seed);
        Fact selected = null;
        int alternatives = 0;
        int calls = 0;
        for (int step = 0; step < 3; step++) {
            var choices = new ArrayList<Choice>();
            for (var a : available) for (var b : available) {
                if (a.right().equals(b.left()) && (a.support() & b.support()) == 0) {
                    var program = new ArrayList<>(a.proof());
                    program.addAll(b.proof());
                    program.add(Mixed012.Token.CHAIN);
                    choices.add(new Choice(Mixed012.Token.CHAIN, new Fact(a.left(), b.right(), program, a.support() | b.support())));
                }
            }
            if (selected != null) {
                var template = new Apply(Mixed012.UNARY, List.of(new Apply(Mixed012.BINARY,
                    List.of(new Variable(3), new Variable(SORTS.size())))));
                var program = new ArrayList<>(selected.proof());
                Mixed012.emit(template, program, SORTS.size());
                program.add(Mixed012.Token.CONGR);
                choices.add(new Choice(Mixed012.Token.CONGR, new Fact(
                    substitute(template, Map.of(SORTS.size(), selected.left())), substitute(template, Map.of(SORTS.size(), selected.right())),
                    program, selected.support())));
                var reversed = new ArrayList<>(selected.proof());
                reversed.add(Mixed012.Token.SYM);
                choices.add(new Choice(Mixed012.Token.SYM, new Fact(selected.right(), selected.left(), reversed, selected.support())));
            }
            var prior = selected;
            var options = choices.stream().filter(x -> available.stream().noneMatch(f ->
                f.left().equals(x.fact().left()) && f.right().equals(x.fact().right())))
                .filter(x -> prior == null || x.fact().support() != prior.support() || x.action() != Mixed012.Token.SYM).toList();
            if (options.isEmpty()) break;
            alternatives += options.size();
            float[] logits = scorer == null ? null : scorer.apply(encoded);
            if (logits != null) calls++;
            var choice = logits == null ? options.get(rng.nextInt(options.size())) : options.stream()
                .max(Comparator.comparingDouble(c -> logits[vocabulary.indexOf("M_" + c.action().name())])).orElseThrow();
            selected = choice.fact();
            available.add(selected);
            if (logits != null) {
                encoded = Arrays.copyOf(encoded, encoded.length + 1);
                encoded[encoded.length - 1] = vocabulary.indexOf("M_" + choice.action().name());
            }
        }
        if (selected == null) throw new IllegalStateException("Uncomposable premise seed");
        var used = new ArrayList<Proposition>();
        // Keep only premises used by the forward certificate and remap references.
        int support = selected.support();
        for (int i = 0; i < premises.size(); i++) if ((support & (1 << i)) != 0) used.add(premises.get(i));
        var program = selected.proof().stream().map(token -> {
            int index = token.ordinal();
            if (index < 3) return "M_" + Mixed012.Token.values()[Integer.bitCount(support & ((1 << index) - 1))].name();
            return "M_" + token.name();
        }).toList();
        return new Proposed(close(atom(selected.left(), selected.right()), used), program, available.size() - seed.size(), alternatives, calls);
    }

    private static Term expression(Random rng, Term term) {
        for (int i = 0, count = 1 + rng.nextInt(2); i < count; i++) {
            term = rng.nextBoolean() ? succ(term) : new Apply(Mixed012.UNARY,
                List.of(new Apply(Mixed012.BINARY, List.of(new Variable(3), term))));
        }
        return term;
    }

    private static Proposition close(Proposition body, List<Proposition> premises) {
        for (var premise : premises.reversed()) body = new Implies(premise, body);
        for (int sort : SORTS.reversed()) body = new All(sort, body);
        return body;
    }

    private Forward014() {}
}
