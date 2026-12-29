package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static genesis.Amplification016.*;
import static genesis.Deduction016.*;
import static genesis.LeanVerifier.Declaration;

/** Prospectively scoped proof transport for counterexample-selected guards. */
public final class Refine016 {
    private static final String REGISTRATION = "0bb78444864eeef5bd4d2182260fb493e1f7f2bb3442e88f89eda8d05c9ff6d0";

    public static void main(String[] args) throws Exception {
        Panel016.registration();
        Factory012.check(Path.of("V016_REFINEMENT_TRANSPORT.md"), REGISTRATION);
        var run = Path.of(args[0]).toRealPath();
        var out = Files.createDirectories(run.resolve("guard-transport"));
        var finite = run.resolve("counterexamples.json");
        var choice = JsonFiles.JSON.readTree(finite.toFile());
        var lock = out.resolve("registration.json");
        var commit = Map.of("registration", REGISTRATION, "counterexamples", Curriculum.sha(finite),
            "selected", choice.required("selected"), "random", choice.required("random"));
        if (!Files.exists(lock)) Storage015.commit(lock, commit);
        else if (!JsonFiles.JSON.readTree(lock.toFile()).equals(JsonFiles.JSON.valueToTree(commit)))
            throw new IllegalStateException("Guard transport evidence changed");
        var rows = new ArrayList<Map<String,Object>>();
        var nativeRoots = new ArrayList<Declaration>();
        for (var arm : List.of("selected", "random")) {
            var recorded = choice.required(arm);
            var x = Term.variable("x");
            var functions = List.of("f", "g");
            var operation = functions.get(recorded.required("operation").asInt());
            Formula eq = new Equality(iterate(x, operation, recorded.required("low").asInt()),
                iterate(x, operation, recorded.required("high").asInt()));
            var premises = List.of(Node.given(eq, "guard"), Node.given(new Atom("p", x), "initial"));
            var scope = new Scope("α", List.of("x"), functions, List.of("p"), premises, List.of());
            Formula goal = new Atom("p", x.under("f"));
            var cost = new Meter();
            var proof = new Primitive(scope, cost).prove(goal);
            var signature = symbols(scope, true);
            String statement = signature(goal, premises, "α", "(α : Type) " + signature.binders("α"));
            String name = arm + "GuardTransport";
            if (proof != null) nativeRoots.add(thm(name, statement,
                wrap(proof.lean("α"), premises, parameters(signature, true))));
            rows.add(Map.of("arm", arm, "statement", statement, "status", proof == null ? "UNRESOLVED" : "VERIFIED",
                "inspections", cost.work, "theorem", proof == null ? "" : name));
        }
        var result = check(ObservationStudy.verifier(), out.resolve("native"), List.of(), nativeRoots);
        Storage015.commit(run.resolve("guard-transport.json"), Map.of("outcomes", rows, "audit", result, "protocol", REGISTRATION));
    }

    private static Term iterate(Term seed, String operation, int count) {
        for (int i = 0; i < count; i++) seed = seed.under(operation);
        return seed;
    }

    private Refine016() {}
}
