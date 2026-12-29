package genesis.learning;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** Versioned development comparison over the unchanged transformer and native verifier. */
public final class Study014 {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: Study014 RUN MODE");
        var root = Path.of(args[0]).toRealPath();
        var mode = args[1];
        Fit014.check();
        switch (mode) {
            case "reserve" -> invoke("genesis.Role014", "reserve", new Class<?>[]{Path.class}, root);
            case "calibrate" -> invoke("genesis.Role014", "calibrate", new Class<?>[]{Path.class}, root);
            case "qualify" -> qualify(root);
            default -> run(root, mode);
        }
    }

    private static void run(Path root, String mode) throws Exception {
        int vocabulary = Fit014.vocabulary().size();
        if (List.of("policy-reference-v012", "policy-reference-v013").contains(mode)) {
            Data.require(Files.isRegularFile(root.resolve("policy-assessment-freeze.json")) &&
                Data.sha(Path.of("V014_POLICY_REFERENCE_ADDENDUM.md")).equals(
                    "9fb9331f26d965728c8e262951dadd6f7fa8235aeb06f8596b05ce104e37507e"), "Frozen reference registration missing");
            Path weights = mode.endsWith("v012") ? Fit014.HISTORICAL : Fit014.CURRENT;
            try (var model = Fit014.model(vocabulary, weights); var prediction = model.prediction()) {
                for (String panel : List.of("rl-familiar", "rl-composition"))
                    rollout(root, mode + "-" + panel, panel, "TYPED", prediction::next);
            }
            return;
        }
        if (mode.equals("historical") || mode.equals("current") || mode.startsWith("fit-")) {
            Path weights = mode.equals("historical") ? Fit014.HISTORICAL : mode.equals("current") ? Fit014.CURRENT : checkpoint(root, mode);
            try (var model = Fit014.model(vocabulary, weights); var prediction = model.prediction()) {
                for (String panel : List.of("familiar", "composition"))
                    rollout(root, mode + "-" + panel, panel, "TYPED", prediction::next);
            }
            return;
        }
        try (var model = Fit014.model(vocabulary, Fit014.CURRENT); var prediction = model.prediction()) {
            switch (mode) {
                case "search-width" -> rollout(root, mode, "composition", "WIDTH_LIMITED", prediction::next);
                case "search-policy" -> rollout(root, mode, "composition", "BEAM", prediction::next);
                case "search-value" -> rollout(root, mode, "composition", "VALUE", prediction::next);
                case "adapt" -> invoke("genesis.Experience014", "adapt",
                    new Class<?>[]{Path.class, Function.class}, root, (Function<int[],float[]>)prediction::next);
                case "cycle-1", "cycle-2" -> {
                    int cycle = Integer.parseInt(mode.substring(6));
                    var pool = root.resolve("policy/" + mode + "-pool.json");
                    if (!Files.exists(pool)) invoke("genesis.Role014", "conjecture",
                        new Class<?>[]{Path.class, int.class, Function.class}, root, cycle, (Function<int[],float[]>)prediction::next);
                    for (String arm : List.of("uniform", "guided"))
                        rollout(root, mode + "-" + arm, mode + "-" + arm, "TYPED", prediction::next);
                    for (String arm : List.of("random", "template", "neural"))
                        invoke("genesis.Forward014", "explore", new Class<?>[]{Path.class, String.class, int.class, Function.class},
                            root, arm, cycle, (Function<int[],float[]>)prediction::next);
                }
                default -> throw new IllegalArgumentException("Unregistered study mode");
            }
        }
    }

    static Path checkpoint(Path root, String arm) throws Exception {
        var folder = root.resolve(arm);
        var progress = Data.read(folder.resolve("progress.json"));
        var result = progress.get(progress.size() - 1);
        Data.require(result.required("tokens").asInt() == 2 * Fit014.PHASE, "Fit not at registered endpoint");
        var path = folder.resolve(result.required("checkpoint").asText());
        Data.require(Data.sha(path).equals(result.required("hash").asText()), "Fit checkpoint changed");
        return path;
    }

    private static void qualify(Path root) throws Exception {
        int familiar = count(root, "historical-familiar");
        int composition = count(root, "historical-composition");
        var comparisons = new TreeMap<String,List<Integer>>();
        var eligible = new ArrayList<String>();
        for (String arm : List.of("C", "D", "E")) {
            int minFamiliar = Integer.MAX_VALUE;
            int minComposition = Integer.MAX_VALUE;
            for (int seed : List.of(140513, 140657)) {
                int old = count(root, "fit-" + arm + "-" + seed + "-familiar");
                int novel = count(root, "fit-" + arm + "-" + seed + "-composition");
                comparisons.put(arm + "-" + seed, List.of(old, novel));
                minFamiliar = Math.min(minFamiliar, old);
                minComposition = Math.min(minComposition, novel);
            }
            if (!arm.equals("C") && minFamiliar >= familiar - 2 && minComposition >= composition + 4)
                eligible.add(arm);
        }
        Fit014.save(root.resolve("competence-gate.json"), Map.of("historical", List.of(familiar, composition),
            "qualified", eligible, "comparisons", comparisons, "requiredHistorical", familiar - 2,
            "requiredComposition", composition + 4, "finalOpened", false));
    }

    private static int count(Path root, String name) throws Exception {
        int total = 0;
        var rows = Data.read(root.resolve("policy/" + name + "/trials.json"));
        for (var trial : rows) if (trial.required("status").asText().equals("VERIFIED")) {
            var audit = trial.required("audit");
            Data.require(audit.required("status").asText().equals("VERIFIED") && audit.required("axioms").isEmpty() &&
                audit.required("forbidden").isEmpty(), "Proof outcome lacks verified audit");
            Data.require(Data.sha(root.resolve(trial.required("source").asText())).equals(trial.required("digest").asText()),
                "Proof outcome source changed");
            total++;
        }
        return total;
    }

    static void rollout(Path root, String tag, String panel, String mode, Function<int[],float[]> model) throws Exception {
        invoke("genesis.Role014", "run", new Class<?>[]{Path.class, String.class, String.class, String.class, Function.class},
            root, tag, panel, mode, model);
    }

    static Object invoke(String type, String method, Class<?>[] signature, Object... args) throws Exception {
        try {
            return Class.forName(type).getMethod(method, signature).invoke(null, args);
        } catch (InvocationTargetException problem) {
            if (problem.getCause() instanceof Exception error) throw error;
            throw problem;
        }
    }

    private Study014() {}
}
