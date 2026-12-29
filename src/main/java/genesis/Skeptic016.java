package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static genesis.LeanVerifier.Declaration;

/** Finite hypothesis refinement with independent proof and counterproof certificates. */
public final class Skeptic016 {
    private static final String REGISTRATION = "3cce1bb943f2aa6c324dc12baa103e3bdb859823c473ec6609ac5381b220d2b7";
    private static final String EMPTY = "(∀ r : Prop, r)";
    record World(String id, List<Integer> f, List<Integer> g, List<Integer> observable, int originalWitness) {}
    record Guard(int operation, int low, int high) {}
    record Trial(String world, String arm, boolean verified, boolean nonvacuous, Integer witness, String theorem) {}

    public static void main(String[] args) throws Exception {
        Panel016.registration();
        Factory012.check(Path.of("V016_COUNTEREXAMPLE_REGISTRATION.md"), REGISTRATION);
        var run = Path.of(args[0]).toRealPath();
        var out = Files.createDirectories(run.resolve("counterexamples"));
        var seen = new HashSet<String>();
        var calibration = generate(162103, "calibration", seen);
        var verifier = ObservationStudy.verifier();
        var basis = new ArrayList<Declaration>();
        var roots = new ArrayList<Declaration>();
        for (var world : calibration) {
            basis.addAll(basis(world));
            roots.add(refutation(world, null, world.originalWitness(), world.id() + "Original"));
        }
        var original = verify(verifier, out.resolve("calibration"), basis, roots);
        var candidates = new ArrayList<Guard>();
        for (int operation = 0; operation < 2; operation++)
            for (int low = 0; low < 3; low++) for (int high = low + 1; high <= 3; high++)
                candidates.add(new Guard(operation, low, high));
        var selected = candidates.stream().min(Comparator.<Guard>comparingInt(g -> -score(calibration, g))
            .thenComparingInt(g -> g.low() + g.high()).thenComparingInt(Guard::operation)).orElseThrow();
        var random = candidates.get(new Random(162331).nextInt(candidates.size()));
        var setting = Map.of("chosen", selected, "random", random, "calibration", calibration, "source",
            original.batch().sourceSha256(), "heldoutSeed", 162207, "registration", REGISTRATION,
            "guardCandidates", candidates);
        var lock = out.resolve("frozen.json");
        if (!Files.exists(lock)) Storage015.commit(lock, setting);
        else if (!JsonFiles.JSON.readTree(lock.toFile()).equals(JsonFiles.JSON.valueToTree(setting)))
            throw new IllegalStateException("Counterexample policy changed");
        var evaluation = generate(162207, "heldout", seen);
        var trials = new ArrayList<Trial>();
        var certificates = new ArrayList<Map<String,Object>>();
        for (int start = 0; start < evaluation.size(); start += 6) {
            basis.clear();
            roots.clear();
            for (var world : evaluation.subList(start, start + 6)) {
                basis.addAll(basis(world));
                roots.add(refutation(world, null, world.originalWitness(), world.id() + "Original"));
                for (String arm : List.of("selected", "random")) {
                    var guard = arm.equals("selected") ? selected : random;
                    String name = world.id() + arm;
                    int bad = failure(world, guard);
                    if (bad >= 0) {
                        roots.add(refutation(world, guard, bad, name));
                        trials.add(new Trial(world.id(), arm, false, false, bad, name));
                    } else {
                        roots.add(refine(world, guard, name));
                        int witness = support(world, guard);
                        if (witness >= 0) roots.add(supportCertificate(world, guard, witness, name + "Witness"));
                        trials.add(new Trial(world.id(), arm, true, witness >= 0, witness < 0 ? null : witness, name));
                    }
                }
            }
            var directory = out.resolve("sample-" + start);
            var checked = verify(verifier, directory, basis, roots);
            certificates.add(Map.of("source", run.relativize(directory.resolve("Candidate.lean")).toString(),
                "digest", checked.batch().sourceSha256(), "roots", roots.size()));
        }
        Storage015.commit(run.resolve("counterexamples.json"), Map.of("selected", selected, "random", random,
            "calibrationSelected", score(calibration, selected), "calibrationRandom", score(calibration, random),
            "evaluation", evaluation, "outcomes", trials, "certificates", certificates));
    }

    private static List<World> generate(long seed, String tag, Set<String> seen) {
        var random = new Random(seed);
        var result = new ArrayList<World>();
        while (result.size() < 24) {
            var f = table(random);
            var g = table(random);
            var p = table(random);
            if (!seen.add(f + "/" + g + "/" + p)) continue;
            var world = new World(tag + result.size(), f, g, p, -1);
            int point = failure(world, null);
            if (point >= 0) result.add(new World(world.id(), f, g, p, point));
        }
        return result;
    }

    private static List<Integer> table(Random random) { return List.of(random.nextInt(3), random.nextInt(3), random.nextInt(3)); }

    private static int score(List<World> worlds, Guard guard) {
        return (int)worlds.stream().filter(w -> failure(w, guard) < 0 && support(w, guard) >= 0).count();
    }

    private static int failure(World world, Guard guard) {
        for (int x = 0; x < 3; x++)
            if (test(world, guard, x) && world.observable().get(x) == 0 && world.observable().get(world.f().get(x)) != 0) return x;
        return -1;
    }

    private static int support(World world, Guard guard) {
        for (int x = 0; x < 3; x++) if (test(world, guard, x) && world.observable().get(x) == 0) return x;
        return -1;
    }

    private static boolean test(World world, Guard guard, int x) {
        if (guard == null) return true;
        var operation = guard.operation() == 0 ? world.f() : world.g();
        return iterate(operation, x, guard.low()) == iterate(operation, x, guard.high());
    }

    private static int iterate(List<Integer> operation, int x, int length) {
        for (int i = 0; i < length; i++) x = operation.get(x);
        return x;
    }

    private static List<Declaration> basis(World world) {
        var carrier = carrier(world);
        return List.of(new Declaration("Genesis." + carrier, "inductive",
            "inductive " + carrier + " : Type where\n | q0 | q1 | q2", null),
            operation(world, "F", world.f()), operation(world, "G", world.g()), operation(world, "Obs", world.observable()));
    }

    private static Declaration operation(World world, String suffix, List<Integer> values) {
        String carrier = carrier(world);
        String name = world.id() + suffix;
        var args = values.stream().map(x -> con(world, x)).toList();
        return new Declaration("Genesis." + name, "definition", "noncomputable def " + name + " : " + carrier + " → " +
            carrier + " := " + carrier + ".rec (motive := fun _ => " + carrier + ") " + String.join(" ", args), null);
    }

    private static Declaration refutation(World world, Guard guard, int x, String name) {
        var counter = con(world, x);
        int target = world.observable().get(world.f().get(x));
        String bad = "(law " + counter + " " + (guard == null ? "" : "rfl ") + "rfl)";
        return theorem(name, "(" + law(world, guard) + ") → " + EMPTY, "fun law => " + contradiction(world, target, 0, bad));
    }

    private static Declaration refine(World world, Guard guard, String name) {
        var branches = new ArrayList<String>();
        var operation = guard.operation() == 0 ? world.f() : world.g();
        for (int x = 0; x < 3; x++) {
            int p = world.observable().get(x);
            String prove;
            if (!test(world, guard, x)) {
                int lhs = iterate(operation, x, guard.low());
                int rhs = iterate(operation, x, guard.high());
                prove = "(" + contradiction(world, lhs, rhs, "hg") + " (" + obs(world, image(world, con(world, x))) + "))";
            } else if (p != 0) {
                prove = "(" + contradiction(world, p, 0, "hp") + " (" + obs(world, image(world, con(world, x))) + "))";
            } else {
                prove = "rfl";
            }
            branches.add("(fun hg hp => " + prove + ")");
        }
        var carrier = carrier(world);
        String conditional = guard(world, guard, "x") + " → " + obs(world, "x") + " → " + obs(world, image(world, "x"));
        return theorem(name, law(world, guard), carrier + ".rec (motive := fun x => " + conditional + ") " +
            String.join(" ", branches));
    }

    private static Declaration supportCertificate(World world, Guard guard, int point, String name) {
        String x = con(world, point);
        return theorem(name, "∀ r : Prop, ((" + guard(world, guard, x) + ") → (" + obs(world, x) + ") → r) → r",
            "fun r use => use rfl rfl");
    }

    private static String law(World world, Guard guard) {
        return "∀ x : " + carrier(world) + ", " + (guard == null ? "" : guard(world, guard, "x") + " → ") +
            obs(world, "x") + " → " + obs(world, image(world, "x"));
    }

    private static String guard(World world, Guard guard, String x) {
        String operation = world.id() + (guard.operation() == 0 ? "F" : "G");
        return iterate(operation, x, guard.low()) + " = " + iterate(operation, x, guard.high());
    }

    private static String iterate(String operation, String expression, int count) {
        for (int i = 0; i < count; i++) expression = "(" + operation + " " + expression + ")";
        return expression;
    }

    private static String obs(World world, String x) { return "(" + world.id() + "Obs " + x + ") = " + con(world, 0); }
    private static String image(World world, String x) { return "(" + world.id() + "F " + x + ")"; }
    private static String carrier(World world) { return world.id() + "Carrier"; }
    private static String con(World world, int x) { return carrier(world) + ".q" + x; }

    private static String contradiction(World world, int lhs, int rhs, String impossible) {
        if (lhs == rhs) throw new IllegalArgumentException("Expected disjoint constructors");
        var branch = new ArrayList<>(List.of(EMPTY, EMPTY, EMPTY));
        branch.set(lhs, "(∀ r : Prop, r → r)");
        return "Eq.ndrec (motive := fun t => " + carrier(world) + ".rec (motive := fun _ => Prop) " +
            String.join(" ", branch) + " t) (fun r hr => hr) " + impossible;
    }

    private static Declaration theorem(String name, String type, String term) {
        return new Declaration("Genesis." + name, "theorem", "theorem " + name + " : " + type + " := " + term, null);
    }

    private static LeanVerifier.Checked verify(LeanVerifier verifier, Path dir, List<Declaration> context, List<Declaration> roots) throws Exception {
        var result = Native015.check(verifier, dir, context, roots, 90_000);
        for (var entry : result.roots().entrySet()) {
            var checked = entry.getValue();
            if (checked.status() != LeanVerifier.Status.VERIFIED || !checked.axioms().isEmpty() || !checked.forbidden().isEmpty())
                throw new IllegalStateException("Noncertified finite trial " + entry.getKey());
        }
        return result;
    }

    private Skeptic016() {}
}
