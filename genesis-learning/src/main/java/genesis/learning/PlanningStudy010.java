package genesis.learning;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.function.Function;

/** Runs development diagnostics with the unchanged DJL checkpoint. */
public final class PlanningStudy010 {
    private static final String FROZEN = "1c588b450126802b098d6e58e1025b42cda47b4e07df8774f8146f6a1b262ccd";

    public static void main(String[] args) throws Exception {
        if (args.length != 5 || !java.util.List.of("diagnose", "feasibility").contains(args[0]))
            throw new IllegalArgumentException("Usage: PlanningStudy010 diagnose|feasibility RUN V094 V09 V091");
        var old = Path.of(args[4]).toRealPath().resolve("fit");
        var selection = Data.read(old.resolve("selected.json"));
        var weights = old.resolve(selection.required("weights").asText());
        Data.require(Data.sha(weights).equals(FROZEN), "Checkpoint identity changed");
        try (var model = new ProofModel09(512, 27, 91301, 0, 0.00035)) {
            model.load(weights);
            Function<int[],float[]> score = model::predict;
            String name = args[0].equals("diagnose") ? "PlanningDiagnostic010" : "PlanningFeasibility010";
            try {
                Class.forName("genesis." + name)
                    .getMethod(args[0], Path.class, Path.class, Path.class, Path.class, Function.class)
                    .invoke(null, Path.of(args[1]).toAbsolutePath().normalize(),
                        Path.of(args[2]).toRealPath(), Path.of(args[3]).toRealPath(), weights, score);
            } catch (InvocationTargetException error) {
                if (error.getCause() instanceof Exception cause) throw cause;
                throw error;
            }
        }
    }

    private PlanningStudy010() {}
}
