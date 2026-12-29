package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class GateTest {
    @TempDir Path temp;
    private static final String HASH = "a".repeat(64);
    private static final Gate.Protocol PROTOCOL = new Gate.Protocol("candidate", List.of("interest", "v02-size"),
        Set.of(1, 2), 2, 8);

    @Test void legacyAggregateCannotPromoteWithNoLockedBranches() throws Exception {
        JsonNode lock = Data.JSON.readTree("""
            {"candidates":[{"included":true},{"included":true}],"cohorts":{},"branches":{}}
            """);
        JsonNode result = Data.JSON.readTree("""
            {"uniqueSnapshots":{"states":9,"policies":{"candidate":{"verifiedPrimary":6,"unknownUtility":0,
            "meanUtility":1.1,"stepsPerAdmission":10,"branchMsPerAdmission":50}}}}
            """);
        assertEquals(false, Gate.judge(lock, result, "candidate", List.of("interest"), 2, 8).get("promoted"));
        assertEquals(false, Gate.adjudicate(PROTOCOL, List.of()).get("promoted"));
    }

    @Test void completeSyntheticPerActionEvidencePassesAndMissingFamilyFails() throws Exception {
        var starts = fixture();
        assertEquals(true, Gate.adjudicate(PROTOCOL, starts).get("promoted"));
        assertEquals(false, Gate.adjudicate(PROTOCOL, starts.subList(0, 4)).get("promoted"));
        assertEquals(false, Gate.adjudicate(new Gate.Protocol("candidate", PROTOCOL.baselines(), Set.of(1, 2, 3), 2, 8),
            starts).get("promoted"));
    }

    @Test void missingBaselineAndIncompleteObservationFailClosed() throws Exception {
        var starts = fixture();
        var first = starts.getFirst();
        starts.set(0, new Gate.Start(first.row(), first.component(), first.variant(), Map.of("candidate", 0, "interest", 1)));
        assertThrows(IOException.class, () -> Gate.adjudicate(PROTOCOL, starts));
        var incomplete = fixture();
        var missing = (ObjectNode) incomplete.getFirst().row().outcomes().get(0);
        missing.put("explored", false).putNull("primary").putNull("downstream").putNull("utility");
        assertThrows(IOException.class, () -> Gate.adjudicate(PROTOCOL, incomplete));
    }

    @Test void outcomeRewardAndExposureAreChecked() throws Exception {
        var row = fixture().getFirst().row();
        assertThrows(IOException.class, () -> Promotion.disjoint(new Campaign.Locked(List.of(row), Map.of()), row.keys()));
        ((ObjectNode) row.outcomes().get(0)).put("utility", 99);
        assertThrows(IOException.class, row::validate);
        var invalid = fixture().getFirst().row();
        ((ObjectNode) invalid.actions().get(0)).put("valid", false);
        assertThrows(IOException.class, invalid::validate);
    }

    @Test void contradictoryAggregateAndWeightsFailExplicitly() throws Exception {
        var provenance = Map.of("candidateWeights", HASH);
        JsonNode exact = Data.JSON.valueToTree(Map.of("provenance", provenance, "aggregate", Map.of("success", 3)));
        Promotion.verifyReport(exact, exact, provenance);
        var modified = (ObjectNode) exact.deepCopy();
        ((ObjectNode) modified.path("aggregate")).put("success", 4);
        assertThrows(IOException.class, () -> Promotion.verifyReport(modified, exact, provenance));
        ((ObjectNode) modified.path("provenance")).put("candidateWeights", "b".repeat(64));
        assertThrows(IOException.class, () -> Promotion.verifyReport(modified, exact, provenance));
    }

    @Test void corruptedLockBranchAndPolicyHistoryFailExplicitly() throws Exception {
        Path branch = temp.resolve("counterfactual.json"), lock = temp.resolve("lock.json");
        Files.writeString(branch, "malformed");
        Data.write(lock, Map.of("version", 1, "branches", Map.of(branch.toString(), HASH), "cohorts", Map.of()));
        assertThrows(IOException.class, () -> Campaign.readLock(lock));
        var previous = Promotion.PolicyState.symbolic();
        var decision = Map.of("previous", previous, "active", previous, "promoted", false);
        var altered = (ObjectNode) Data.JSON.valueToTree(decision);
        Promotion.prior(altered, previous);
        altered.put("promoted", true);
        assertThrows(IOException.class, () -> Promotion.verifyDecision(altered, decision));
        ((ObjectNode) altered.required("previous")).put("name", "unregistered");
        assertThrows(IOException.class, () -> Promotion.prior(altered, previous));
    }

    @Test void phaseProductMissingOrChangedEvidenceFailsClosed() throws Exception {
        Path output = Files.createDirectory(temp.resolve("output"));
        Path contents = Files.writeString(output.resolve("result.json"), "{}");
        assertThrows(IOException.class, () -> Evidence.requireReceipt(output, ".product-receipt.json"));
        Data.write(output.resolve(".product-receipt.json"), Evidence.tree(output, ".product-receipt.json"));
        Evidence.requireReceipt(output, ".product-receipt.json");
        Files.writeString(contents, "{\"different\":true}");
        assertThrows(IOException.class, () -> Evidence.requireReceipt(output, ".product-receipt.json"));
    }

    @Test void repeatedOrBootstrappedStatesCannotTriggerAnotherTrainingCycle() throws Exception {
        var rows = fixture().stream().map(Gate.Start::row).toList();
        var locked = new Campaign.Locked(List.of(), Map.of());
        var bootstrapped = new Evidence.TrainingSet(temp, HASH, rows.size(), rows, List.of());
        var previouslyUsed = new Evidence.TrainingSet(temp, HASH, 0, rows, List.of());
        assertEquals("NO_NEW_ELIGIBLE_EXPERIENCE",
            Evidence.trainingEligibility(bootstrapped, List.of(), locked, 2, 8, Set.of(1, 2)).required("reason").asText());
        assertEquals("NO_NEW_ELIGIBLE_EXPERIENCE",
            Evidence.trainingEligibility(previouslyUsed, List.of(previouslyUsed), locked, 2, 8, Set.of(1, 2))
                .required("reason").asText());
    }

    private static List<Gate.Start> fixture() {
        var starts = new ArrayList<Gate.Start>();
        for (int i = 0; i < 8; i++) {
            int family = i / 4 + 1;
            var actions = Data.JSON.createArrayNode();
            var results = Data.JSON.createArrayNode();
            var request = Data.JSON.createObjectNode().put("version", 1).put("id", "r" + i).put("snapshot", "s" + i)
                .put("family", "family" + family).putNull("followup");
            request.putObject("limits").put("proofWork", 100);
            request.putArray("dependencies");
            request.set("actions", actions);
            for (int action = 0; action < 2; action++) {
                String id = "action" + action;
                boolean verified = action == 0 || i % 4 == 0;
                actions.addObject().put("id", id).put("valid", true).put("concepts", 0).put("encoding", id);
                var outcome = results.addObject().put("action", id).put("explored", true).putNull("downstream").put("reused", 0);
                var trial = outcome.putObject("primary").put("status", verified ? "VERIFIED" : "UNPROVED")
                    .put("proofConstructed", verified).put("steps", 10).put("millis", 20);
                if (verified) {
                    trial.put("checkedSource", HASH);
                    var audit = trial.putObject("audit").put("status", "VERIFIED");
                    audit.putArray("dependencies");
                    audit.putArray("axioms");
                    audit.putArray("forbidden");
                }
                outcome.put("utility", (verified ? 1.0 : 0.0) - 0.01);
            }
            starts.add(new Gate.Start(new Data.Row(request, results), "family" + family, family,
                Map.of("candidate", 0, "interest", 1, "v02-size", 1)));
        }
        return starts;
    }
}
