package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

/** Fail-closed qualification and terminal rewards for the masked on-policy optimizer. */
public final class Reward012 {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: Reward012 RUN");
        var root = Path.of(args[0]).toRealPath();
        var development = Data.read(root.resolve("development-pretrained/trials.json"));
        var rollouts = Data.read(root.resolve("development-unplanted-rollout/trials.json"));
        int devProofs = 0, proofs = 0, invalid = 0, censored = 0;
        var lineages = new TreeSet<String>();
        var discoveries = new TreeSet<String>();
        var ledger = new ArrayList<Map<String,Object>>();
        for (var trial : development) if (verified(root, trial)) devProofs++;
        for (var row : rollouts) {
            var target = row.required("goal");
            Data.require(target.required("unplanted").asBoolean(), "Reward stream contains a planted target");
            boolean verified = verified(root, row);
            boolean newProof = verified && discoveries.add(target.required("id").asText());
            boolean invalidProgram = row.required("status").asText().equals("INVALID_PROGRAM");
            if (newProof) {
                proofs++;
                lineages.add(target.required("lineage").asText());
            } else if (invalidProgram) invalid++;
            else censored++;
            double reward = newProof ? 1 + .10 * Math.max(0, 1 - row.required("generated").asInt() / 120.0) :
                invalidProgram ? -.05 : 0;
            ledger.add(Map.of("id", target.required("id").asText(), "lineage", target.required("lineage").asText(),
                "status", row.required("status").asText(), "reward", reward, "verified", verified));
        }
        var gate = new LinkedHashMap<String,Object>();
        gate.put("developmentVerified", devProofs);
        gate.put("rolloutVerified", proofs);
        gate.put("rolloutLineages", lineages.size());
        gate.put("invalid", invalid);
        gate.put("otherWithoutProofReward", censored);
        gate.put("qualified", devProofs >= 8 && proofs >= 16 && lineages.size() >= 4);
        gate.put("optimizerUpdates", 0);
        gate.put("expertIterationUpdates", 0);
        gate.put("partialRewardUsed", false);
        gate.put("laterUtilityRewardUsed", false);
        gate.put("scientificOpened", false);
        var folder = Files.createDirectory(root.resolve("reinforcement"));
        Data.JSON.writeValue(folder.resolve("rewards.json").toFile(), ledger);
        Data.JSON.writeValue(folder.resolve("gate.json").toFile(), gate);
        System.out.println(gate);
    }

    private static boolean verified(Path root, JsonNode trial) throws Exception {
        if (!trial.required("status").asText().equals("VERIFIED")) return false;
        var certificate = root.resolve(trial.required("source").asText()).toRealPath();
        Data.require(certificate.startsWith(root) && Data.sha(certificate).equals(trial.required("digest").asText()),
            "Changed mathematical reward source");
        var audit = trial.required("audit");
        Data.require(audit.required("status").asText().equals("VERIFIED") && audit.required("axioms").isEmpty() &&
            audit.required("forbidden").isEmpty(), "Ungrounded mathematical reward");
        return true;
    }

    private Reward012() {}
}
