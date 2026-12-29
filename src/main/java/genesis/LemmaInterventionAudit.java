package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static genesis.Typed.*;

/** Post-feasibility dependency and downstream reuse diagnostics. Test contexts remain sealed. */
public final class LemmaInterventionAudit {
    record Form(int family, String target, String lemma, boolean targetIsLemmaInstance, String mechanism,
                boolean solvesBeyondFullBudgetDirect, long endToEndNanos, int totalProofWork) {}
    record Reuse(int family, String originatingGoal, String lemma, String downstreamGoal,
                 LemmaFeasibility.Trial acquisition, LemmaFeasibility.Trial without, LemmaFeasibility.Trial with,
                 String effect, long totalNanos) {}

    public static void main(String[] args) throws Exception {
        var root = Path.of(args[0]);
        var destination = Files.createDirectory(root.resolve("reuse-diagnostics"));
        var seal = JsonFiles.JSON.readValue(root.resolve("prepared/seal.json").toFile(), LemmaFeasibility.Seal.class);
        var verifier = ObservationStudy.verifier();
        if (!seal.lean().equals(verifier.binaryHash())
            || !seal.foundation().equals(Curriculum.sha(Path.of("lean/Foundation.lean")))
            || !seal.auditor().equals(Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")))) {
            throw new IllegalStateException("Rerun verification boundary changed");
        }
        var forms = new ArrayList<Form>();
        var reuse = new ArrayList<Reuse>();
        var cases = new TreeMap<String,List<String>>();
        int selected = 0;
        for (var entry : new TreeMap<>(seal.worlds()).entrySet()) {
            int family = entry.getKey();
            var source = root.resolve("prepared/world-" + family + "/world.json");
            if (!Curriculum.sha(source).equals(entry.getValue())) throw new IllegalStateException("Changed registered context");
            var world = JsonFiles.JSON.readValue(source.toFile(), LemmaFeasibility.World.class);
            if (world.family().role().equals("test")) continue;
            var base = root.resolve("episodes/" + family);
            var direct = List.of(JsonFiles.JSON.readValue(base.resolve("A/episodes.json").toFile(), LemmaFeasibility.Episode[].class));
            var invented = List.of(JsonFiles.JSON.readValue(base.resolve("B/episodes.json").toFile(), LemmaFeasibility.Episode[].class));
            var context = new Context(world.declarations().stream().map(TypedStudy.Admission::declaration).toList());
            LemmaFeasibility.Episode choose = null;
            for (var result : invented) {
                if (!LemmaFeasibility.isUseful(result.outcome())) continue;
                var lemma = result.attempts().getLast();
                if (lemma.acquisition() == null || !lemma.acquisition().proved()
                    || !LemmaFeasibility.uses(result.replay(), LemmaFeasibility.LEMMA_ID)) {
                    throw new IllegalStateException("Expected a replayed intervention");
                }
                boolean subsumes = ObstacleLemma.instance(lemma.statement(), result.statement(), context);
                var a = direct.stream().filter(d -> d.target().equals(result.target())).findFirst().orElseThrow();
                forms.add(new Form(family, result.target(), lemma.key(), subsumes, lemma.method(),
                    !a.direct().proved() && result.outcome().equals("PROOF_ENABLING"), result.elapsedNanos(), result.proofWork()));
                if (choose == null && !subsumes && result.outcome().equals("PROOF_ENABLING")) choose = result;
            }
            if (choose == null || selected >= 6 || !world.family().role().equals("train")) continue;
            selected++;
            var scope = Files.createDirectory(destination.resolve("family-" + family));
            var prefix = LemmaFeasibility.restore(world.declarations(), verifier, scope.resolve("prefix"));
            var chosen = choose;
            var lemma = chosen.attempts().getLast();
            var origin = world.targets().stream().filter(t -> t.key().equals(chosen.target())).findFirst().orElseThrow();
            for (var other : world.targets()) {
                if (other.key().equals(chosen.target()) || other.skeleton().equals(origin.skeleton()) || other.key().equals(lemma.key())
                    || ObstacleLemma.instance(lemma.statement(), other.statement(), context)) continue;
                var target = Files.createDirectory(scope.resolve(other.key().substring(0, 16)));
                long start = System.nanoTime();
                long deadline = start + LemmaFeasibility.EPISODE_MILLIS * 1_000_000L;
                var without = LemmaFeasibility.attempt(prefix, other.statement(), LemmaFeasibility.TARGET_ID,
                    target.resolve("without"), LemmaFeasibility.SHORT, deadline, false).trial();
                var branch = prefix.forkVerifiedPrefix();
                var acquisition = LemmaFeasibility.attempt(branch, lemma.statement(), LemmaFeasibility.LEMMA_ID,
                    target.resolve("lemma"), LemmaFeasibility.SHORT, deadline, false).trial();
                LemmaFeasibility.Trial with = null;
                String effect = "ACQUISITION_" + acquisition.status();
                if (acquisition.proved()) {
                    with = LemmaFeasibility.attempt(branch, other.statement(), LemmaFeasibility.TARGET_ID,
                        target.resolve("with"), LemmaFeasibility.SHORT, deadline, false).trial();
                    effect = LemmaFeasibility.usefulness(without, with, LemmaFeasibility.LEMMA_ID);
                }
                var diagnostic = new Reuse(family, chosen.target(), lemma.key(), other.key(), acquisition, without,
                    with, effect, System.nanoTime() - start);
                JsonFiles.write(target.resolve("paired.json"), diagnostic);
                reuse.add(diagnostic);
                if (LemmaFeasibility.isUseful(effect)) {
                    cases.computeIfAbsent(chosen.target(), ignored -> new ArrayList<>()).add(other.key());
                }
            }
        }
        JsonFiles.write(destination.resolve("summary.json"), Map.of("forms", forms, "downstream", reuse,
            "usefulDownstreamTargetsByOrigin", cases, "selectedFamilies", selected,
            "use", "exploratory-development-only", "promotion", false));
    }

    private LemmaInterventionAudit() {}
}
