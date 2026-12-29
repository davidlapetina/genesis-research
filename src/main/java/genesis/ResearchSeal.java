package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

/** Publishes mathematical target surfaces for reserved recipes without investigating any target. */
final class ResearchSeal {
    record Target(int frontier, int slot, String snapshot, String fingerprint, Statement statement) {}

    static int run(Path output, Path registration, int family) throws IOException, InterruptedException {
        var profile = registration.resolve("research.json");
        var receipt = JsonFiles.JSON.readTree(registration.resolve("registration.json").toFile());
        ResearchFrontier.Plan.read(JsonFiles.JSON.readTree(profile.toFile()));
        boolean reserved = false;
        for (var id : receipt.required("reserved")) if (id.intValue() == family) reserved = true;
        if (!reserved || !receipt.required("profile").asText().equals(Curriculum.sha(profile))) {
            throw new IOException("Missing reserved family registration");
        }
        var protocol = registration.resolve("collector.json");
        var plan = ReadinessPilot.read(protocol);
        var study = TypedStudy.sealResearch(output, Files.readAllBytes(protocol), family);
        var targets = new ArrayList<Target>();
        for (int i = 0; i < study.states().size(); i++) {
            var state = study.states().get(i);
            if (!List.of("property", "property-followup").contains(state.phase())) continue;
            if (!state.attempts().isEmpty() || state.committedAction() != null
                || state.context().stream().anyMatch(a -> a.declaration().shape() instanceof Claim)) {
                throw new IOException("Reserved prefix contains a theorem investigation");
            }
            var identity = new ResearchIdentity(new Context(state.context().stream().map(TypedStudy.Admission::declaration).toList()));
            for (int j = 0; j < state.offers().size(); j++) {
                var offer = state.offers().get(j);
                if (offer.admissible() && offer.proposal().shape() instanceof Claim claim && claim.statement().relation() == 0) {
                    if (claim.proof() != null || offer.inclusion() != 0) throw new IOException("Reserved offer contains proof information");
                    targets.add(new Target(i, j, state.snapshot(), identity.target(claim.statement()), claim.statement()));
                }
            }
        }
        JsonFiles.write(output.resolve("seal.json"), Map.of("version", 1, "family", family, "role", plan.base().familyReservations().get(family),
            "recipe", plan.recipes().get(family), "profile", Curriculum.sha(profile), "source", Curriculum.sha(output.resolve("study.json")),
            "targets", targets, "outcomesOpened", false, "productionPromotion", false));
        return targets.size();
    }

    private ResearchSeal() {}
}
