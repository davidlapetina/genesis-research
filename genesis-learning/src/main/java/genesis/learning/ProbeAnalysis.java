package genesis.learning;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class ProbeAnalysis {
    static void report(Path historical, Path study, Path output) throws IOException {
        var filtered = Campaign.narrow(historical, study.resolve("baseline"));
        var summary = new LinkedHashMap<String, Object>();
        for (String arm : List.of("baseline", "budget", "portfolio")) {
            int trials = 0, states = 0, successful = 0;
            long steps = 0, milliseconds = 0, maxSteps = 0;
            var statuses = new TreeMap<String, Integer>();
            var changed = new ArrayList<Object>();
            for (var baseline : filtered) {
                String name = "state-" + baseline.request().required("event").asInt();
                Path directory = arm.equals("baseline") ? study.resolve("baseline").resolve(name)
                    : study.resolve(arm + "-" + name).resolve(name);
                var result = Campaign.audited(directory.resolve("counterfactual.json"));
                Data.require(result.snapshot().equals(baseline.snapshot()), "Different corpus snapshot in budget probe");
                boolean any = false;
                for (int i : baseline.legal()) {
                    Data.require(baseline.actions().get(i).required("id").equals(result.actions().get(i).required("id")),
                        "Different available action in budget probe");
                    var primary = result.outcomes().get(i).required("primary");
                    String status = primary.required("status").asText();
                    String previous = baseline.outcomes().get(i).required("primary").required("status").asText();
                    if (!previous.equals(status)) changed.add(Map.of("state", name,
                        "action", result.actions().get(i).required("id").asText(), "before", previous, "after", status));
                    statuses.merge(status, 1, Integer::sum);
                    steps += primary.required("steps").asLong();
                    maxSteps = Math.max(maxSteps, primary.required("steps").asLong());
                    milliseconds += primary.required("millis").asLong();
                    any |= Data.verified(primary);
                    trials++;
                }
                states++;
                if (any) successful++;
            }
            summary.put(arm, Map.of("states", states, "trials", trials, "statesWithSuccess", successful, "statuses", statuses,
                "proofSteps", steps, "maximumSteps", maxSteps, "branchMillis", milliseconds, "changed", changed));
        }
        Data.write(output, Map.of("version", 1, "scope", "Historical overlap filter applied to reproducibly rebuilt prefixes",
            "results", summary));
    }
}
