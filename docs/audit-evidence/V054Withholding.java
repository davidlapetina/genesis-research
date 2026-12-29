package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class V054Withholding {
    record Plan(int version, List<String> historicalSources, int stage, List<Integer> slots, List<Integer> workLimits,
                int nativeSubmissionsPerCondition, int perSubmissionMillis, String schemaCharge, String order,
                String interpretation) {}
    record Trial(int family, String snapshot, int limit, boolean schemaAvailable, int steps, String strategy,
                 Integer declarationId, long searchNanos, LeanVerifier.Outcome nativeReceipt, String proofArtifact) {}

    public static void main(String[] args) throws Exception {
        Path config = Path.of(args[0]);
        var plan = JsonFiles.JSON.readValue(config.toFile(), Plan.class);
        if (plan.version() != 1 || plan.nativeSubmissionsPerCondition() != 1
            || plan.perSubmissionMillis() != 5000 || !plan.slots().equals(List.of(0))
            || !plan.workLimits().equals(List.of(8,24,64))) throw new IllegalArgumentException("Unregistered ablation");
        Path output = Files.createDirectory(Path.of(args[1]));
        Files.copy(config, output.resolve("plan.json"));
        String audit = Files.readString(Path.of("lean/StructuralAuditV2.lean"));
        String foundation = Files.readString(Path.of("lean/Foundation.lean"));
        var trials = new ArrayList<Trial>();
        for (String folder : plan.historicalSources()) {
            var source = Path.of(folder);
            var prior = JsonFiles.JSON.readValue(source.resolve("study.json").toFile(), TypedStudy.Study.class);
            if (!prior.auditor().equals(Experiment.digest(audit)) || !prior.foundation().equals(Experiment.digest(foundation))) {
                throw new IllegalStateException("Source verifier and foundation disagree");
            }
            var frontier = prior.states().stream().filter(s -> s.stage() == plan.stage()
                && s.phase().equals("abstraction-reuse")).findFirst().orElseThrow();
            var verifier = new LeanVerifier(LeanVerifier.executable(), audit, foundation, Config.defaults(prior.seed()));
            Corpus prefix = new Corpus(verifier);
            prefix.recheck(frontier.context().stream().map(a -> new Corpus.Saved(null, null, a.declaration(), a.audit())).toList(),
                output.resolve("prefix-" + prior.family()), 15000);
            var validatedPrefix = prefix.concepts();
            var instance = (Parametric.Instance) frontier.offers().getFirst().proposal().shape();
            var context = new Typed.Context(validatedPrefix);
            var goal = instance.diagram().statement(instance.iterations());
            var hypothesized = Parametric.eligible(context).stream().filter(d -> d.statement(instance.iterations()).equals(goal))
                .toList();
            if (hypothesized.size() != 1) throw new IllegalStateException("Target substitutions are ambiguous");
            for (int i = 0; i < plan.workLimits().size(); i++) {
                int limit = plan.workLimits().get(i);
                boolean first = (prior.family() + i) % 2 == 0;
                for (boolean schema : List.of(first, !first)) {
                    String artifact = prior.family() + "-" + limit + "-" + (schema ? "schema" : "withheld");
                    long start = System.nanoTime();
                    String method;
                    int steps;
                    Concept.Shape candidate;
                    var schemaDeclarations = validatedPrefix.stream().filter(p -> p.shape() instanceof Parametric.Schema).toList();
                    steps = schema ? schemaDeclarations.size() + 1 : 0;
                    if (schema && steps < limit) {
                        var template = schemaDeclarations.stream().filter(p ->
                            ((Parametric.Schema) p.shape()).iterations() == instance.iterations()).findFirst().orElseThrow();
                        candidate = new Parametric.Instance(template.id(), hypothesized.getFirst(), instance.iterations());
                        method = "verified-schema-instantiation";
                    } else {
                        var result = new TypedProofSearch(context, limit - steps, () -> false, true).prove(goal);
                        steps += result.steps();
                        candidate = result.proof() == null ? null : new Typed.Claim(goal, result.proof());
                        method = result.method();
                    }
                    long search = System.nanoTime() - start;
                    LeanVerifier.Outcome receipt = null;
                    Integer root = null;
                    if (candidate != null) {
                        root = 900_000;
                        var proposal = new Concept.Proposal(root, candidate, List.of());
                        receipt = prefix.forkVerifiedPrefix().submit(proposal, output.resolve(artifact), plan.perSubmissionMillis());
                        if (receipt.decision().status() != LeanVerifier.Status.VERIFIED
                            || receipt.decision().dependencies().contains("Genesis.c" + instance.schema()) != schema) {
                            throw new IllegalStateException("Unexpected kernel result or schema citation");
                        }
                    }
                    trials.add(new Trial(prior.family(), frontier.snapshot(), limit, schema, steps, method, root, search, receipt,
                        receipt == null ? null : artifact + "/Candidate.lean"));
                }
            }
        }
        JsonFiles.write(output.resolve("results.json"), trials);
    }
}
