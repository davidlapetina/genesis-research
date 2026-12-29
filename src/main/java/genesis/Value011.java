package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/** Operational value labels on independently certified derivations. Censoring is not mathematical falsity. */
public final class Value011 {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: genesis.Value011 RUN");
        var root = Path.of(args[0]);
        var receipt = root.resolve("value-registration.json");
        if (Files.exists(receipt)) throw new IllegalArgumentException("Value label registration already exists");
        int budget = 20;
        JsonFiles.write(receipt, Map.of("work", budget, "wallMillis", 50, "meaning", "Existing grounded engine returns a candidate within the fixed work cap",
            "domain", "Audited discovery subproblems only", "timeoutPolicy", "Missing label when clock censors before cap"));
        for (String role : java.util.List.of("training", "validation")) {
            var labels = new TreeMap<String, Boolean>();
            var positions = JsonFiles.JSON.readValue(root.resolve(role + "-positions.json").toFile(), Discovery011.Position[].class);
            for (var position : positions) {
                var focus = position.state().focus();
                var goal = Grounded011.close(focus.goal(), focus.scope(), focus.premises());
                try {
                    var proof = Grounded011.prove(goal, java.util.List.of(), budget, 50, 0);
                    if (proof.certificate() != null || !proof.exhausted() || proof.work() >= budget)
                        labels.put(position.key(), proof.certificate() != null);
                } catch (IllegalArgumentException unsupported) {
                    // Unsupported scoped inputs receive no value label.
                }
            }
            JsonFiles.write(root.resolve(role + "-values.json"), labels);
        }
    }

    private Value011() {}
}
