package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class ProofRun012 {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: ProofRun012 RUN register|random|pretrained|assisted|grounded|fallback-library|unplanted-rollout");
        var root = Path.of(args[0]).toRealPath();
        String arm = args[1];
        var core = Class.forName("genesis.Evaluate012");
        var fit = root.resolve("fit");
        if (arm.equals("register")) {
            var rows = new ArrayList<JsonNode>();
            Data.read(fit.resolve("full/progress.json")).forEach(rows::add);
            var chosen = rows.stream().filter(r -> r.required("step").asInt() > 0 && !r.path("validation").isNull())
                .min(Comparator.comparingDouble(r -> r.required("validation").required("proofLoss").asDouble())).orElseThrow();
            Data.require(rows.getLast().required("step").asInt() == 3072, "Primary pretraining schedule is incomplete");
            var out = fit.resolve("selection.json");
            var freeze = Map.of("checkpoint", chosen, "selectionMetric", "proof token validation loss",
                "factory", Data.sha(root.resolve("factory-summary.json")), "sealOpened", false);
            if (Files.exists(out)) Data.require(Data.read(out).equals(Data.JSON.valueToTree(freeze)), "Proof comparison selection changed");
            else Data.JSON.writeValue(out.toFile(), freeze);
            if (!Files.exists(root.resolve("development-registration.json"))) core.getMethod("register", Path.class).invoke(null, root);
            return;
        }
        if (List.of("grounded", "fallback-library").contains(arm)) {
            invoke(core, root, arm, null);
            return;
        }
        if (arm.equals("proof-small") || arm.equals("proof-5m")) {
            runAdditional(core, root, arm);
            return;
        }
        Data.require(List.of("random", "pretrained", "assisted", "unplanted-rollout", "sample-statements").contains(arm), "Unknown proof arm");
        int vocabulary = Data.read(root.resolve("vocabulary.json")).size();
        try (var model = new Transformer012(vocabulary, Fit012.WIDTH, Fit012.LAYERS, Fit012.SEED)) {
            var chosen = Data.read(fit.resolve("selection.json")).required("checkpoint");
            if (!arm.equals("random")) {
                var checkpoint = fit.resolve("full").resolve(chosen.required("checkpoint").asText());
                Data.require(Data.sha(checkpoint).equals(chosen.required("hash").asText()), "Frozen checkpoint changed");
                model.load(checkpoint);
            }
            invoke(core, root, arm, model::next);
        }
    }

    private static void runAdditional(Class<?> core, Path root, String arm) throws Exception {
        var protocol = Path.of("V012_PROOF_COMPARISON_ADDENDUM.md");
        Data.require(Data.sha(protocol).equals("5a6faef589d40c1bdfcab5e6a97e234824bf3f6a87c232c28293a147ed8b6e39"),
            "Proof comparison addendum changed");
        boolean small = arm.equals("proof-small");
        var folder = root.resolve(small ? "fit/small" : "capacity-5m");
        var all = Data.read(folder.resolve("progress.json"));
        var last = all.get(all.size() - 1);
        Data.require(last.path("step").asLong(last.path("updates").asLong()) == 3072, "Additional checkpoint incomplete");
        var checkpoint = folder.resolve(last.required("checkpoint").asText());
        Data.require(Data.sha(checkpoint).equals(last.required("hash").asText()), "Additional checkpoint changed");
        try (var model = new Transformer012(Data.read(root.resolve("vocabulary.json")).size(),
            small ? Fit012.WIDTH : 320, Fit012.LAYERS, Fit012.SEED)) {
            model.load(checkpoint);
            invoke(core, root, arm, model::next);
        }
    }

    private static void invoke(Class<?> core, Path run, String arm, Function<int[],float[]> model) throws Exception {
        try {
            core.getMethod("evaluate", Path.class, String.class, Function.class).invoke(null, run, arm, model);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception cause) throw cause;
            throw e;
        }
    }

    private ProofRun012() {}
}
