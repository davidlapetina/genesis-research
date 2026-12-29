package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.HashSet;

/** Exercises the current decision boundary on the archived anchored comparison. */
public final class V051PromotionReplay {
    public static void main(String[] args) throws Exception {
        Path output = Files.createDirectory(Path.of(args[0]));
        Path historical = Path.of("runs/v05-anchored-confirmation");
        Path dataset = Path.of("runs/v04a-pilot-A8uBHiBW/dataset");
        Path candidate = Path.of("runs/v04b-validation/linear");
        Path selection = historical.resolve("selection.json");
        Path lockPath = historical.resolve("lock.json");
        var locked = Campaign.readLock(lockPath);
        var protocol = new Promotion.Protocol("anchored-audit-fixture", 1, Data.sha(dataset.resolve("dataset.json")),
            Data.sha(lockPath), Data.sha(selection), "java-linear", Training.inspect(candidate).weights(),
            Promotion.PolicyState.symbolic(), "anchored-audit-fixture", List.of("v02-size", "interest"),
            List.of(48, 49, 50), 16, 2, 8, "archived-matched-384-steps", "archived-linear", Gate.DEDUPLICATION);
        Path registered = output.resolve("protocol.json"), results = output.resolve("results.json");
        Data.write(registered, protocol);
        Evaluation.evaluate(locked.rows(), locked.cohorts(), dataset, null, selection, results, List.of(candidate),
            Device.cpu(), Promotion.provenance(registered, protocol));
        var recalculated = Promotion.replay(protocol, registered, locked, dataset, selection, results, candidate, Device.cpu());
        if (!Boolean.FALSE.equals(recalculated.get("promoted"))) throw new AssertionError(recalculated);
        Data.write(output.resolve("decision.json"), recalculated);

        requireRejected(() -> Promotion.replay(protocol, registered, locked, dataset, selection, results,
            Path.of("runs/v04b-validation/reference"), Device.cpu()), "candidate or training inputs changed");

        var inconsistent = (ObjectNode) Data.read(results);
        ((ObjectNode) inconsistent.at("/uniqueSnapshots/policies/java-linear")).put("verifiedPrimary", 100);
        Path corrupted = output.resolve("inconsistent.json");
        Data.write(corrupted, inconsistent);
        requireRejected(() -> Promotion.replay(protocol, registered, locked, dataset, selection, corrupted,
            candidate, Device.cpu()), "contradict independent evaluation");
        System.out.println("Archived matched-evidence replay rejected promotion, wrong weights and false aggregate");
        positive(output, dataset, candidate);
    }

    /**
     * A post-selected software fixture using real archived proof and cost records.
     * It never writes an active-policy transition or claims prospective efficacy.
     */
    private static void positive(Path output, Path dataset, Path candidate) throws Exception {
        Path historical = Path.of("runs/v04b-validation");
        Path selection = historical.resolve("selection.json");
        var original = Data.read(historical.resolve("heldout.json"));
        String cohort = "runs/v04a-pilot-MrUFi2Kt/";
        var branches = new LinkedHashMap<String,Object>();
        var universes = new HashSet<String>();
        for (String state : List.of("12-0:1", "12-0:18", "12-0:26", "12-0:43", "12-0:49", "12-1:29", "15-0:16", "15-1:42")) {
            var pair = state.split(":");
            String path = cohort + "family-" + pair[0] + "-lab/state-" + pair[1] + "/counterfactual.json";
            branches.put(path, original.required("branches").required(path));
            universes.add(Campaign.audited(Path.of(path)).universe());
        }
        var cohorts = new LinkedHashMap<String,Object>();
        for (String universe : universes) cohorts.put(universe, original.required("cohorts").required(universe));
        Path lock = output.resolve("synthetic-positive-lock.json");
        Data.write(lock, Map.of("version", 1, "trainingDataset", Data.sha(dataset.resolve("dataset.json")),
            "branches", branches, "cohorts", cohorts));
        var locked = Campaign.readLock(lock);
        var exposures = new HashSet<String>();
        for (String part : Data.PARTS) Data.split(dataset, part).forEach(row -> exposures.addAll(row.keys()));
        Promotion.disjoint(locked, exposures);
        var protocol = new Promotion.Protocol("post-selected-software-fixture", 1, Data.sha(dataset.resolve("dataset.json")),
            Data.sha(lock), Data.sha(selection), "java-linear", Training.inspect(candidate).weights(),
            Promotion.PolicyState.symbolic(), "post-selected-software-fixture", List.of("v02-size", "interest"),
            List.of(12, 15), 24, 2, 8, "archived-matched-384-steps", "archived-linear", Gate.DEDUPLICATION);
        Path registered = output.resolve("synthetic-positive-protocol.json"), results = output.resolve("synthetic-positive-results.json");
        Data.write(registered, protocol);
        Evaluation.evaluate(locked.rows(), locked.cohorts(), dataset, null, selection, results, List.of(candidate),
            Device.cpu(), Promotion.provenance(registered, protocol));
        var gate = Promotion.replay(protocol, registered, locked, dataset, selection, results, candidate, Device.cpu());
        if (!Boolean.TRUE.equals(gate.get("promoted"))) throw new AssertionError(gate);
        Data.write(output.resolve("synthetic-positive-decision.json"), Map.of("softwareFixture", true,
            "authorizesActivePolicy", false, "computedGate", gate));
        System.out.println("Matched archived proof observations passed the synthetic positive decision boundary");
    }

    private static void requireRejected(CheckedOperation operation, String detail) throws Exception {
        try {
            operation.run();
        } catch (IOException expected) {
            if (expected.getMessage().contains(detail)) return;
            throw expected;
        }
        throw new AssertionError("Expected integrity rejection: " + detail);
    }

    private interface CheckedOperation { void run() throws Exception; }
}
