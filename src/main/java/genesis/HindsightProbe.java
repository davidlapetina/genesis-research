package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static genesis.Typed.*;

/** Post-fit trace study. Rechecks constructor cases as implications with their local assumptions.
 * Poesia et al. (2024), MINIMO, motivated hindsight relabeling. Here the original goal stays unresolved
 * and only independently verified local implications are archived.
 */
public final class HindsightProbe {
    record Extraction(String target, int variable, Integer constructor, Statement statement, LeanVerifier.Outcome receipt) {}
    record Replay(int family, String original, int work, boolean stillUnresolved,
                  List<TypedProofSearch.TraceEvent> events, List<Extraction> cases) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected study root and new diagnostic destination");
        var root = Path.of(args[0]);
        var destination = Files.createDirectory(Path.of(args[1]));
        var seal = JsonFiles.JSON.readValue(root.resolve("prepared/seal.json").toFile(), GenerativeStudy.Seal.class);
        var plan = JsonFiles.JSON.readValue(root.resolve("prepared/plan.json").toFile(), GenerativeStudy.Plan.class);
        var verifier = ObservationStudy.verifier();
        if (!seal.nativeBinary().equals(verifier.binaryHash()) || !seal.foundation().equals(Curriculum.sha(Path.of("lean/Foundation.lean")))
            || !seal.auditor().equals(Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")))) {
            throw new IllegalArgumentException("Registered verification boundary changed");
        }
        var records = new ArrayList<Replay>();
        int statementId = 9400000;
        for (var family : plan.families()) {
            if (!family.role().equals("adapt") || records.size() >= 8) continue;
            var worldFile = root.resolve("prepared/family-" + family.id() + "/world.json");
            var snapshot = Curriculum.sha(worldFile);
            if (!snapshot.equals(seal.worlds().get(family.id()))) throw new IllegalArgumentException("Changed diagnostic snapshot");
            var world = JsonFiles.JSON.readValue(worldFile.toFile(), GenerativeStudy.World.class);
            String arm = plan.version() == 2 ? "D" : "C";
            var results = JsonFiles.JSON.readValue(root.resolve("episodes/" + family.id() + "/" + arm + "/results.json").toFile(),
                GenerativeStudy.Results.class);
            var goals = results.attempts().stream().filter(a -> a.epoch() == 0 && a.outcome().equals("BOUNDED_UNRESOLVED")).toList();
            if (goals.isEmpty()) continue;
            var corpus = new Corpus(verifier);
            corpus.recheck(world.declarations().stream().map(d -> new Corpus.Saved(null, null, d.declaration(), d.audit())).toList(),
                destination.resolve("context-" + family.id()), 8000);
            var context = new Context(corpus.concepts());
            var identity = new ResearchIdentity(context);
            var checked = new HashSet<String>();
            for (var goal : goals) {
                if (records.size() >= 8) break;
                var events = new ArrayList<TypedProofSearch.TraceEvent>();
                var result = new TypedProofSearch(context, plan.proofWork(), () -> false, true, events::add).prove(goal.statement());
                var extractions = new ArrayList<Extraction>();
                if (result.proof() == null) {
                    for (var event : events) {
                        if (extractions.size() >= 2) break;
                        if (!event.kind().equals("constructor-closed") || event.proof() == null) continue;
                        var statement = event.statement();
                        String key = identity.target(statement);
                        if (!checked.add(key) || statement.goal().left().equals(statement.goal().right())) continue;
                        context.validate(new Claim(statement, null));
                        var extracted = new Concept.Proposal(statementId++, new Claim(statement, event.proof()), List.of());
                        var verification = corpus.forkVerifiedPrefix().submit(extracted, destination.resolve(extracted.name()), 8000);
                        extractions.add(new Extraction(key, event.variable(), event.constructor(), statement, verification));
                    }
                }
                records.add(new Replay(family.id(), goal.key(), result.steps(), result.proof() == null, events, extractions));
            }
        }
        JsonFiles.write(destination.resolve("results.json"), records);
    }

    private HindsightProbe() {}
}
