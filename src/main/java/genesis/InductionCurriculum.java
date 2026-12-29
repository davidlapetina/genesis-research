package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

/** Generated curriculum feasibility. Seal checked references before making independent search offers. */
final class InductionCurriculum {
    record Plan(int version, List<Long> seeds, int maxCandidatesPerMechanism, int maxVerifiedReferencesPerMechanism,
                String scope, List<String> mechanisms) {
        Plan {
            if (version != 1 || seeds.size() != 2 || !mechanisms.equals(List.of("recursive", "nested", "cross-carrier",
                "parameterized", "conditional", "lemma-lift")) || maxCandidatesPerMechanism != 6
                || maxVerifiedReferencesPerMechanism != 2) throw new IllegalArgumentException("Unregistered curriculum feasibility");
        }
    }

    record Exercise(String kind, Statement statement, String referenceMethod, InductionStudy.Check reference) {}
    record Attempt(String kind, Statement statement, String outcome) {}
    record Result(Exercise exercise, InductionStudy.SearchReceipt replay) {}

    static int run(Path output, Path profile, Path gate) throws IOException, InterruptedException {
        var plan = JsonFiles.JSON.readValue(profile.toFile(), Plan.class);
        var limits = InductionStudy.limits(gate);
        Files.createDirectory(output);
        JsonFiles.write(output.resolve("manifest.json"), Map.of("version", 1, "profile", Curriculum.sha(profile),
            "gate", Curriculum.sha(gate), "engine", Experiment.engineHash(), "trainingAuthorized", false));
        int verified = 0;
        for (long seed : plan.seeds()) verified += world(Files.createDirectory(output.resolve("seed-" + seed)), seed, plan, limits);
        return verified;
    }

    private static int world(Path directory, long seed, Plan plan, InductionStudy.Limits limits)
            throws IOException, InterruptedException {
        var verifier = new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean/StructuralAuditV2.lean")),
            Files.readString(Path.of("lean/Foundation.lean")), Config.defaults(seed));
        var corpus = new Corpus(verifier);
        var prefix = new ArrayList<LeanVerifier.Declaration>();
        int lower = 100;
        int upper = 101;
        admit(directory, corpus, prefix, lower, new Data(ReadinessPilot.signature(ReadinessPilot.Recipe.BRANCH, seed, 0, false, U)));
        admit(directory, corpus, prefix, upper, new Data(ReadinessPilot.signature(ReadinessPilot.Recipe.PAYLOAD, seed, 1, false, lower)));
        int serial = 110;
        for (int carrier : List.of(lower, upper)) {
            for (int shift : List.of(1, 0)) {
                var context = new Context(corpus.concepts());
                admit(directory, corpus, prefix, serial++, StructuralGrammar.fold(context, carrier, carrier, shift));
            }
        }
        admit(directory, corpus, prefix, serial++, crossFold(new Context(corpus.concepts()), upper, lower));
        admit(directory, corpus, prefix, serial++, ReadinessGrammar.operations(new Context(corpus.concepts()), upper, lower,
            ReadinessPilot.Recipe.BINARY, true).getFirst());
        var generated = new Context(corpus.concepts());
        for (int carrier : List.of(lower, upper)) {
            for (var goal : StructuralGrammar.goals(generated, carrier, 0)) {
                var proof = new TypedProofSearch(generated, limits.symbolicProofWork(), () -> false, false).prove(goal);
                if (proof.proof() instanceof Eliminate) {
                    admit(directory, corpus, prefix, serial++, new Claim(goal, proof.proof()));
                    break;
                }
            }
        }
        var snapshot = verifier.recheck(directory.resolve("context"), prefix, limits.nativeMillisPerBatch());
        var context = new Context(corpus.concepts());
        var candidates = generate(context, lower, upper);
        var references = new ArrayList<Exercise>();
        var attempts = new ArrayList<Attempt>();
        var certificates = new ArrayList<LeanVerifier.Declaration>();
        var seen = new LinkedHashSet<String>();
        context.claims.values().forEach(claim -> seen.add(Typed.canonical(claim, String::valueOf)));
        for (var kind : plan.mechanisms()) {
            int tried = 0, solved = 0;
            for (var goal : candidates.get(kind)) {
                if (tried == plan.maxCandidatesPerMechanism() || solved == plan.maxVerifiedReferencesPerMechanism()) break;
                if (!seen.add(Typed.canonical(new Claim(goal, null), String::valueOf))) continue;
                tried++;
                var symbolic = new TypedProofSearch(context, 1536, () -> false, true).prove(goal);
                var proof = symbolic.proof();
                String method = symbolic.method();
                if (proof == null) {
                    var environment = new MultiGoalProof(context, goal, limits.maxActionsPerPath());
                    var fallback = InductionSearch.search(environment, environment.initial(), 128, 16_384, 0);
                    proof = fallback.proof();
                    method = "multi-goal-reference";
                }
                if (proof != null) {
                    references.add(new Exercise(kind, goal, method, InductionStudy.candidate(goal, proof, certificates)));
                    solved++;
                }
                attempts.add(new Attempt(kind, goal, proof == null ? "UNRESOLVED" : "CANDIDATE"));
            }
        }
        var referenceDir = Files.createDirectory(directory.resolve("reference"));
        var checked = InductionStudy.verify(referenceDir, verifier, prefix, certificates, limits);
        var sealed = references.stream().map(e -> new Exercise(e.kind(), e.statement(), e.referenceMethod(),
            e.reference().verified(checked.decisions()))).toList();
        JsonFiles.write(directory.resolve("seal.json"), Map.of("version", 1, "seed", seed, "context", snapshot,
            "attempts", attempts, "references", sealed, "verification", checked));
        var evaluated = new ArrayList<Result>();
        var replayCertificates = new ArrayList<LeanVerifier.Declaration>();
        for (var exercise : sealed) {
            if (!exercise.reference().outcome().equals("VERIFIED")) continue;
            var environment = new MultiGoalProof(context, exercise.statement(), limits.maxActionsPerPath());
            var search = InductionSearch.search(environment, environment.initial(), limits.probeStatesPerGoal(),
                limits.searchWorkPerProbe(), 0);
            evaluated.add(new Result(exercise, InductionStudy.receipt(search, exercise.statement(), replayCertificates)));
        }
        var replayDir = Files.createDirectory(directory.resolve("replay"));
        var replay = InductionStudy.verify(replayDir, verifier, prefix, replayCertificates, limits);
        var results = evaluated.stream().map(e -> new Result(e.exercise(), e.replay().verified(replay.decisions()))).toList();
        JsonFiles.write(directory.resolve("results.json"), Map.of("seal", Curriculum.sha(directory.resolve("seal.json")),
            "results", results, "native", replay, "trainingAuthorized", false));
        return results.size();
    }

    private static Operation crossFold(Context context, int input, int output) {
        var signature = context.data.get(input);
        var target = context.data.get(output);
        int base = target.indexOf(List.of());
        if (base < 0) throw new IllegalArgumentException("Expected a nullary constructor in this curriculum recipe");
        var branches = new ArrayList<Term>();
        for (var fields : signature) {
            long recursive = fields.stream().filter(field -> field == input).count();
            int payload = fields.indexOf(output);
            if (recursive > 0) branches.add(new Variable(1 + fields.size()));
            else if (payload >= 0) branches.add(new Variable(1 + payload));
            else branches.add(new Constructor(output, base, List.of()));
        }
        return new Operation(List.of(input), output, signature, branches, null);
    }

    private static Map<String,List<Statement>> generate(Context context, int lower, int upper) {
        var out = new LinkedHashMap<String,List<Statement>>();
        for (var kind : List.of("recursive", "nested", "cross-carrier", "parameterized", "conditional", "lemma-lift")) {
            out.put(kind, new ArrayList<>());
        }
        var base = ReadinessGrammar.goals(context, upper, lower, ReadinessPilot.Recipe.CONDITIONAL);
        for (var statement : base) {
            var equality = statement.goal();
            int output = context.type(equality.left(), statement.sorts());
            if (!statement.premises().isEmpty()) out.get("conditional").add(statement);
            else if (statement.sorts().size() > 1) out.get("parameterized").add(statement);
            else out.get("recursive").add(statement);
            for (var entry : context.operations.entrySet()) {
                var operation = entry.getValue();
                if (!operation.inputs().equals(List.of(output))) continue;
                var goal = new Equality(Parametric.call(entry.getKey(), equality.left()), Parametric.call(entry.getKey(), equality.right()));
                String kind = output == operation.output() ? "nested" : "cross-carrier";
                out.get(kind).add(new Statement(statement.sorts(), goal, statement.premises(), 0));
            }
            if (statement.sorts().size() > 1 && statement.premises().isEmpty()) {
                var sorts = new ArrayList<>(statement.sorts());
                var fresh = new Variable(sorts.size());
                sorts.add(sorts.getLast());
                int variable = statement.sorts().size() - 1;
                var premise = new Equality(new Variable(variable), fresh);
                var target = new Equality(equality.left(), substitute(equality.right(), Map.of(variable, fresh)));
                out.get("conditional").add(new Statement(sorts, target, List.of(premise), 0));
            }
        }
        for (var lemma : context.claims.values()) {
            var statement = lemma.statement();
            int output = context.type(statement.goal().left(), statement.sorts());
            for (var op : context.operations.entrySet()) {
                var inputs = op.getValue().inputs();
                for (int position = 0; position < inputs.size(); position++) {
                    if (inputs.get(position) != output) continue;
                    var sorts = new ArrayList<>(statement.sorts());
                    var arguments = new ArrayList<Term>();
                    for (int i = 0; i < inputs.size(); i++) {
                        if (i == position) arguments.add(statement.goal().left());
                        else {
                            arguments.add(new Variable(sorts.size()));
                            sorts.add(inputs.get(i));
                        }
                    }
                    var left = new Apply(op.getKey(), arguments);
                    arguments.set(position, statement.goal().right());
                    var goal = new Equality(left, new Apply(op.getKey(), arguments));
                    var lifted = new Statement(sorts, goal, List.of(), 0);
                    if (inputs.size() == 1) out.get("lemma-lift").add(lifted);
                    else out.get("parameterized").addFirst(lifted);
                }
            }
        }
        return out;
    }

    private static void admit(Path directory, Corpus corpus, List<LeanVerifier.Declaration> prefix, int id, Concept.Shape shape)
            throws IOException, InterruptedException {
        var declaration = new Concept.Proposal(id, shape, List.of());
        new Context(corpus.concepts()).validate(shape);
        var checked = corpus.submit(declaration, directory.resolve(declaration.name()), 8000);
        if (checked.decision().status() != LeanVerifier.Status.VERIFIED) throw new IOException("Unverified curriculum context");
        prefix.add(new LeanVerifier.Declaration("Genesis." + declaration.name(), declaration.kind(),
            Concept.lean(declaration), checked.decision()));
    }

    private InductionCurriculum() {}
}
