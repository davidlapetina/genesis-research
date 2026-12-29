package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

import static genesis.Typed.*;

/** Explicitly registered, bounded symbolic branching. It has no policy or model entry point. */
final class TypedStudy {
    record Budgets(int types, int objects, int conjectures, int proofWork, int generalizations, int reuse,
                   int sharedOffers, int executionPerState, int continuation) {
        Budgets {
            range(types, 0, 3); range(objects, 0, 6); range(conjectures, 0, 10); range(proofWork, 1, 2000);
            range(generalizations, 0, 2); range(reuse, 0, 3); range(sharedOffers, 0, 20);
            range(executionPerState, 0, 3); range(continuation, 0, 1);
        }
    }

    record Protocol(int version, Map<Integer,String> familyReservations, List<Integer> activeFamilies, Map<Integer,Long> seeds,
                    int stages, int javaHeapMiB, int leanRssMiB, int commandSeconds, int storageMiB, Budgets budgets,
                    Map<String,String> arms, List<String> endpoints, String baselineComparability, String sampling) {
        Protocol {
            if (version != 1 || budgets == null || !familyReservations.keySet().equals(seeds.keySet())
                || !familyReservations.keySet().containsAll(activeFamilies)
                || activeFamilies.stream().anyMatch(f -> !Set.of("train", "validation").contains(familyReservations.get(f)))
                || !Set.of("train", "validation", "evaluation", "test").equals(Set.copyOf(familyReservations.values()))) {
                throw new IllegalArgumentException("Invalid family reservation or protocol");
            }
            range(stages, 1, 4);
            range(commandSeconds, 10, 90);
            range(storageMiB, 8, 128);
        }
    }

    record Offer(Concept.Proposal proposal, boolean admissible, int inclusion, String reason, long eligibilityNanos) {}
    record Costs(long elapsedNanos, long retrievalNanos, long redundancyNanos, int proofSteps) {}
    record Attempt(int action, String outcome, String achievement, Concept.Proposal elaborated, LeanVerifier.Outcome receipt,
                   TypedProofSearch.Finite finite, List<String> retrieval, String redundancy, Costs costs,
                   Attempt continuation, String artifact, String ablation) {}
    record Admission(Concept.Proposal declaration, LeanVerifier.Decision audit) {}
    record State(int stage, String phase, String snapshot, List<Admission> context, List<Offer> offers, List<Attempt> attempts,
                 Integer committedAction, long generationNanos, long branchNanos) {}
    record Study(int schema, String protocolSha256, String engine, String foundation, String auditor, String lean,
                 int family, long seed, String arm, List<State> states, List<Admission> corpus, LeanVerifier.Batch recheck,
                 long elapsedNanos) {}

    private final Protocol protocol;
    private final int family;
    private final long seed;
    private final String arm;
    private final Path output;
    private final LeanVerifier verifier;
    private Corpus corpus;
    private final String foundation;
    private final String auditor;
    private final List<State> states = new ArrayList<>();
    private final List<Admission> registry = new ArrayList<>();
    private final long started = System.nanoTime();
    private final BooleanSupplier expired;
    private int sharedRemaining;
    private int objectsRemaining;
    private final ReadinessPilot.Setup pilot;
    private final List<ReadinessPilot.Frontier> coverages = new ArrayList<>();
    private int decisionsUsed;
    private int proofStepsUsed;
    private int nativeCalls;
    private boolean cutoff;
    private final boolean prospectiveSeal;

    private TypedStudy(Protocol protocol, int family, String arm, Path output, ReadinessPilot.Setup pilot) throws IOException, InterruptedException {
        this(protocol, family, arm, output, pilot, false);
    }

    private TypedStudy(Protocol protocol, int family, String arm, Path output, ReadinessPilot.Setup pilot, boolean prospectiveSeal)
            throws IOException, InterruptedException {
        boolean eligible = prospectiveSeal ? Set.of("evaluation", "test").contains(protocol.familyReservations().getOrDefault(family, ""))
            : protocol.activeFamilies().contains(family);
        if (!eligible || !Set.of("S", "G", "H", "I", "J", "K").contains(arm)
            || !protocol.arms().containsKey(arm)) throw new IOException("Unregistered arm or held-out family");
        this.protocol = protocol;
        this.family = family;
        this.seed = protocol.seeds().get(family);
        this.arm = arm;
        this.output = output;
        this.pilot = pilot;
        this.prospectiveSeal = prospectiveSeal;
        foundation = Files.readString(Path.of("lean/Foundation.lean"));
        auditor = Files.readString(Path.of("lean/StructuralAuditV2.lean"));
        verifier = new LeanVerifier(LeanVerifier.executable(), auditor, foundation, Config.defaults(seed));
        corpus = new Corpus(verifier);
        expired = () -> System.nanoTime() - started >
            (pilot == null ? (protocol.commandSeconds() - 3L) * 1000 : pilot.wallLimit()) * 1_000_000L;
    }

    static Study run(Path output, Path plan, int family, String arm) throws IOException, InterruptedException {
        byte[] bytes = Files.readAllBytes(plan);
        Protocol loaded = JsonFiles.JSON.readValue(bytes, Protocol.class);
        var study = new TypedStudy(loaded, family, arm, output, null);
        Files.createDirectory(output);
        Files.write(output.resolve("protocol.json"), bytes);
        return study.collect(JsonFiles.sha256(bytes));
    }

    static Study runPilot(Path output, byte[] plan, int family, String arm, ReadinessPilot.Setup settings)
            throws IOException, InterruptedException {
        var study = new TypedStudy(settings.plan().base(), family, arm, output, settings);
        Files.createDirectory(output);
        JsonFiles.atomic(output.resolve("protocol.json"), plan);
        JsonFiles.write(output.resolve("pilot.json"), new ReadinessPilot.RunMode(settings.mode()));
        return study.collect(JsonFiles.sha256(plan));
    }

    static Study sealResearch(Path output, byte[] bytes, int family) throws IOException, InterruptedException {
        var plan = JsonFiles.JSON.readValue(bytes, ReadinessPilot.Plan.class);
        if (!plan.recipes().containsKey(family) || plan.base().budgets().continuation() != 0) {
            throw new IOException("Invalid prospective construction-only profile");
        }
        var setup = new ReadinessPilot.Setup(plan, plan.recipes().get(family), "seal");
        var study = new TypedStudy(plan.base(), family, "I", output, setup, true);
        Files.createDirectory(output);
        JsonFiles.atomic(output.resolve("protocol.json"), bytes);
        JsonFiles.write(output.resolve("pilot.json"), new ReadinessPilot.RunMode(setup.mode()));
        return study.collect(JsonFiles.sha256(bytes));
    }

    private Study collect(String planHash) throws IOException, InterruptedException {
        int prior = 0;
        for (int phase = 0; phase < protocol.stages(); phase++) {
            runStage(phase, prior);
            var sorts = context().data.keySet().stream().filter(n -> n > 0).toList();
            if (!sorts.isEmpty()) prior = sorts.getLast();
        }
        var copy = new Corpus(verifier);
        var batch = copy.recheck(registry.stream().map(a -> new Corpus.Saved(null, null, a.declaration(), a.audit())).toList(),
            output.resolve("recheck"), 8000);
        JsonFiles.atomic(output.resolve("Corpus.lean"),
            (foundation + LeanEmitter.section(copy.sources())).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (pilot != null) {
            JsonFiles.write(output.resolve("accounting.json"), new ReadinessPilot.Accounting(decisionsUsed, proofStepsUsed,
                nativeCalls, 1, cutoff, List.copyOf(coverages)));
        }
        var study = new Study(1, planHash, Experiment.engineHash(), Experiment.digest(foundation), Experiment.digest(auditor),
            verifier.binaryHash(), family, seed, arm, List.copyOf(states), List.copyOf(registry), batch, System.nanoTime() - started);
        JsonFiles.write(output.resolve("study.json"), study);
        return study;
    }

    private void runStage(int stage, int prior) throws IOException, InterruptedException {
        var b = protocol.budgets();
        sharedRemaining = b.sharedOffers();
        objectsRemaining = b.objects();
        long generation = System.nanoTime();
        var primary = pilot == null ? StructuralGrammar.signature(family, stage, arm.equals("J") || arm.equals("K"))
            : new Data(ReadinessPilot.signature(pilot.recipe(), seed, stage, false, prior));
        var alternate = pilot == null ? StructuralGrammar.signature(family, stage, !arm.equals("J") && !arm.equals("K"))
            : new Data(ReadinessPilot.signature(pilot.recipe(), seed, stage, true, prior));
        state(stage, "type", List.of(primary, alternate),
            b.types(), generation);
        var data = context().data.keySet().stream().filter(n -> n > 0).toList();
        int current = data.size() > stage ? data.getLast() : 0;
        generation = System.nanoTime();
        state(stage, "operation", pilot != null ? ReadinessGrammar.operations(context(), current, prior, pilot.recipe(), false)
            : current == 0 ? List.of() : List.of(
            StructuralGrammar.fold(context(), current, current, 1 + (int) (seed & 1L) * 2),
            StructuralGrammar.fold(context(), current, current, 0)), objectsRemaining > 0 ? 2 : 0, generation);
        generation = System.nanoTime();
        state(stage, "cross-map", pilot != null ? ReadinessGrammar.operations(context(), current, prior, pilot.recipe(), true)
            : prior == 0 || current == 0 ? List.of() : List.of(
            StructuralGrammar.fold(context(), current, prior, 0), StructuralGrammar.fold(context(), current, prior, 1)),
            objectsRemaining > 0 ? pilot == null ? 2 : 5 : 0, generation);
        var ctx = context();
        generation = System.nanoTime();
        var map = ctx.operations.entrySet().stream().filter(e -> e.getValue().inputs().equals(List.of(current))
            && e.getValue().output() == prior).findFirst();
        state(stage, "relation", map.<List<Concept.Shape>>map(entry -> List.of(new Relation(List.of(current, prior),
            new Equality(Parametric.call(entry.getKey(), new Variable(0)), new Variable(1))))).orElse(List.of()),
            objectsRemaining > 0 ? 1 : 0, generation);
        generation = System.nanoTime();
        var self = ctx.operations.entrySet().stream().filter(e -> e.getValue().inputs().equals(List.of(current))
            && e.getValue().output() == current).findFirst();
        state(stage, "definition-alias", self.<List<Concept.Shape>>map(entry -> List.of(
            new Operation(List.of(current), current, List.of(), List.of(), Parametric.call(entry.getKey(), new Variable(0)))))
            .orElse(List.of()), objectsRemaining > 0 ? 1 : 0, generation);
        generation = System.nanoTime();
        var claims = (pilot == null ? StructuralGrammar.goals(context(), current, prior)
            : ReadinessGrammar.goals(context(), current, prior, pilot.recipe())).stream().map(s -> (Concept.Shape) new Claim(s, null)).toList();
        var admitted = state(stage, "property", claims, b.conjectures(), generation);
        // Keep a second enrolled context even if the primary proof was unresolved.
        generation = System.nanoTime();
        var later = admitted == null ? claims : claims.stream().skip(1).toList();
        state(stage, "property-followup", later, b.conjectures(), generation);

        generation = System.nanoTime();
        var diagrams = Parametric.eligible(context());
        int schema = registry.stream().filter(a -> a.declaration().shape() instanceof Parametric.Schema)
            .mapToInt(a -> a.declaration().id()).findFirst().orElse(0);
        var template = parameterized() && schema == 0 && Parametric.supported(diagrams, context())
            ? List.<Concept.Shape>of(new Parametric.Schema(2, diagrams.stream().map(Parametric.Diagram::premise).toList())) : List.<Concept.Shape>of();
        var general = state(stage, "generalization", template, b.generalizations(), generation);
        if (general != null) schema = general.id();
        generation = System.nanoTime();
        var instances = new ArrayList<Concept.Shape>();
        if (parameterized() && schema > 0) {
            for (var diagram : diagrams.reversed()) {
                var instance = new Parametric.Instance(schema, diagram, 2);
                if (known(instance) == null) instances.add(instance);
            }
        }
        state(stage, "abstraction-reuse", instances, b.reuse(), generation);
    }

    private Concept.Proposal state(int stage, String role, List<Concept.Shape> generated, int budget, long generationStarted)
            throws IOException, InterruptedException {
        int count = role.equals("type") && budget > 0 ? Math.min(2, budget + 1) : budget;
        if (arm.equals("S")) count = Math.min(count, sharedRemaining);
        var shapes = generated.stream().limit(count).toList();
        var context = List.copyOf(registry);
        String snapshot = JsonFiles.sha256(JsonFiles.JSON.writeValueAsBytes(context));
        var offers = new ArrayList<Offer>();
        var attempts = new ArrayList<Attempt>();
        var preflight = new ArrayList<Long>();
        int selected = 0;
        boolean constructionOnly = prospectiveSeal && List.of("property", "property-followup", "generalization", "abstraction-reuse").contains(role);
        for (int i = 0; i < shapes.size(); i++) {
            var p = new Concept.Proposal(100 + states.size() * 16 + i, shapes.get(i), List.of());
            long start = System.nanoTime();
            String redundancy = early() ? known(shapes.get(i)) : null;
            preflight.add(System.nanoTime() - start);
            boolean eligible = redundancy == null;
            int included = eligible && selected < protocol.budgets().executionPerState() && !expired.getAsBoolean() ? 1 : 0;
            selected += included;
            offers.add(new Offer(p, eligible, included, eligible ? "eligible" : redundancy, preflight.getLast()));
        }
        List<ReadinessPilot.Probability> probabilities = List.of();
        if (pilot != null) {
            int remaining = expired.getAsBoolean() || constructionOnly ? 0 : remainingDecisions();
            if (remaining == 0 && !constructionOnly && offers.stream().anyMatch(Offer::admissible)) cutoff = true;
            probabilities = ReadinessPilot.sample(offers.stream().map(Offer::admissible).toList(),
                pilot.plan().seededCoverage(), remaining, seed ^ ((long) states.size() << 32));
            coverages.add(new ReadinessPilot.Frontier(states.size(), probabilities));
        }
        long generationNanos = System.nanoTime() - generationStarted;
        long branchStart = System.nanoTime();
        var base = corpus.forkVerifiedPrefix();
        Concept.Proposal committed = null;
        Integer chosen = null;
        for (int i = 0; i < offers.size(); i++) {
            if (constructionOnly) break;
            var offer = offers.get(i);
            if (pilot == null ? offer.inclusion() == 0 : !probabilities.get(i).sampled()) continue;
            if (pilot != null && expired.getAsBoolean()) {
                cutoff = true;
                break;
            }
            if (pilot != null) {
                offers.set(i, new Offer(offer.proposal(), offer.admissible(), 1, offer.reason(), offer.eligibilityNanos()));
                decisionsUsed++;
            }
            var branch = base.forkVerifiedPrefix();
            var attempt = evaluate(i, offer.proposal(), branch, "state-" + states.size() + "-action-" + i, true, preflight.get(i));
            attempts.add(attempt);
            if (chosen == null) {
                chosen = i;
                if (attempt.outcome().equals("VERIFIED")) {
                    committed = attempt.elaborated();
                    registry.add(new Admission(committed, attempt.receipt().decision()));
                    // Reuse the checked branch prefix. Continuation is evaluated on its own fork.
                    corpus = branch;
                }
            }
        }
        if (arm.equals("S")) sharedRemaining -= shapes.size();
        if (Set.of("operation", "cross-map", "definition-alias", "relation").contains(role)) objectsRemaining = Math.max(0, objectsRemaining - (role.equals("operation") || role.equals("cross-map") ? Math.min(1, shapes.size()) : shapes.size()));
        if (pilot != null) {
            for (int i = 0; i < offers.size(); i++) {
                final int slot = i;
                var offer = offers.get(i);
                if (attempts.stream().noneMatch(a -> a.action() == slot) && offer.inclusion() != 0) {
                    offers.set(i, new Offer(offer.proposal(), offer.admissible(), 0, offer.reason(), offer.eligibilityNanos()));
                }
            }
        }
        var state = new State(stage, role, snapshot, context, List.copyOf(offers), List.copyOf(attempts), chosen,
            generationNanos, System.nanoTime() - branchStart);
        JsonFiles.write(output.resolve("state-%03d.json".formatted(states.size())), state);
        states.add(state);
        return committed;
    }

    private Context context() {
        return new Context(registry.stream().map(Admission::declaration).toList());
    }

    private boolean early() { return arm.equals("H") || arm.equals("K"); }
    private boolean parameterized() { return arm.equals("I") || arm.equals("K"); }

    private Attempt evaluate(int index, Concept.Proposal candidate, Corpus branch, String artifact, boolean continueConstruction,
                             long preflightNanos) throws IOException, InterruptedException {
        long start = System.nanoTime();
        int proofSteps = 0;
        long retrievalNanos = 0;
        String redundancy = null, ablation = null, achievement = "M0";
        TypedProofSearch.Finite finite = null;
        List<String> retrieval = List.of();
        String status = "UNKNOWN";
        LeanVerifier.Outcome receipt = null;
        Attempt continuation = null;
        var shape = candidate.shape();
        var context = new Context(branch.concepts());
        context.validate(shape);
        if (shape instanceof Claim claim && !expired.getAsBoolean()) {
            long redundancyStarted = System.nanoTime();
            boolean definitional = false;
            if (claim.statement().premises().isEmpty() && claim.statement().relation() == 0 && remainingProof() > 0) {
                var conversion = new TypedProofSearch(context, remainingProof(), expired, false);
                definitional = conversion.convertible(claim.statement());
                if (pilot != null) {
                    proofSteps = conversion.consumedWork();
                    proofStepsUsed += proofSteps;
                }
            }
            if (definitional && early()) {
                redundancy = "DEFINITIONAL_EQUALITY";
                status = "REDUNDANT";
            }
            preflightNanos += System.nanoTime() - redundancyStarted;
            if (redundancy == null) {
                finite = TypedProofSearch.finite(claim.statement(), context, expired);
                if (finite.counterexample() != null) {
                    status = "COUNTEREXAMPLE";
                } else {
                    boolean proofLimit = remainingProof() == 0;
                    var proof = proofLimit ? null : new TypedProofSearch(context, remainingProof(), expired, true).prove(claim.statement());
                    int searchSteps = proof == null ? 0 : proof.steps();
                    proofSteps += searchSteps;
                    proofStepsUsed += searchSteps;
                    retrievalNanos = proof == null ? 0 : proof.retrievalNanos();
                    retrieval = proof == null ? List.of() : proof.retrieval();
                    status = expired.getAsBoolean() || proofLimit ? "UNKNOWN" : "UNRESOLVED";
                    if (proofLimit) cutoff = true;
                    if (proof != null && proof.proof() != null) {
                        candidate = new Concept.Proposal(candidate.id(), new Claim(claim.statement(), proof.proof()), List.of());
                        achievement = Parametric.observe(candidate.id(), claim.statement(), context) != null
                            && proof.proof() instanceof Eliminate ? "M3_DIAGRAM"
                            : definitional ? "M1_DEFINITIONAL" : Typed.proofReferences(proof.proof()).isEmpty() ? "M1" : "M2";
                    }
                }
            }
        }
        if (shape instanceof Parametric.Schema) achievement = "M4";
        TypedProofSearch.Result withheldProof = null;
        if (shape instanceof Parametric.Instance instance) {
            var template = branch.concepts().stream().filter(c -> c.id() == instance.schema()).findFirst().orElseThrow();
            var schema = (Parametric.Schema) template.shape();
            achievement = schema.sourcePremises().contains(instance.diagram().premise()) ? "M4_INSTANCE" : "M5_APPLICATION";
            if (remainingProof() > 0) {
                withheldProof = new TypedProofSearch(context, remainingProof(), expired, true)
                    .prove(instance.diagram().statement(instance.iterations()));
                proofSteps = withheldProof.steps();
                proofStepsUsed += proofSteps;
                retrievalNanos = withheldProof.retrievalNanos();
                ablation = withheldProof.method();
            }
        }
        long duplicateStarted = System.nanoTime();
        String duplicate = known(shape, branch.concepts());
        preflightNanos += System.nanoTime() - duplicateStarted;
        boolean provable = !(candidate.shape() instanceof Claim c) || c.proof() != null;
        if (duplicate != null && !expired.getAsBoolean()) {
            redundancy = duplicate;
            status = "REDUNDANT";
        } else if (provable && redundancy == null && !expired.getAsBoolean() && nativeAvailable()) {
            long remaining = Math.max(1, (protocol.commandSeconds() - 3L) * 1000
                - (System.nanoTime() - started) / 1_000_000);
            nativeCalls++;
            if (pilot != null) remaining = Math.min(remaining, Math.max(1,
                pilot.wallLimit() - (System.nanoTime() - started) / 1_000_000));
            receipt = branch.submit(candidate, output.resolve(artifact), remaining);
            status = receipt.decision().status().name();
        }
        if (status.equals("VERIFIED") && withheldProof != null && withheldProof.proof() != null
            && shape instanceof Parametric.Instance instance && !expired.getAsBoolean() && nativeAvailable()) {
            var control = branch.concepts().subList(0, branch.concepts().size() - 1);
            // The alternative proof is checked on the same prefix before the parameterized instance.
            var proof = new Claim(instance.diagram().statement(instance.iterations()), withheldProof.proof());
            String controlName = "Genesis.c" + (candidate.id() + 200_000);
            var alternate = new Concept.Proposal(candidate.id() + 200_000, proof, List.of());
            long altStart = System.nanoTime();
            nativeCalls++;
            var nativeResult = verifier.verify(output.resolve(artifact + "-continuation"),
                control.stream().map(Concept::lean).toList(), control.stream().map(p -> "Genesis." + p.name()).toList(),
                controlName, "theorem", Concept.lean(alternate), 5000);
            continuation = new Attempt(0, nativeResult.decision().status().name(), null, alternate, nativeResult, null,
                withheldProof.retrieval(), null, new Costs(System.nanoTime() - altStart, 0, 0, 0),
                null, artifact + "-continuation", null);
            ablation = nativeResult.decision().status() == LeanVerifier.Status.VERIFIED
                ? "WITHOUT_SCHEMA_VERIFIED:" + ablation : "WITHOUT_SCHEMA_INCONCLUSIVE:" + ablation;
        }
        if (continueConstruction && protocol.budgets().continuation() > 0 && status.equals("VERIFIED")
            && (shape instanceof Data || shape instanceof Operation) && !expired.getAsBoolean()) {
            var next = branch.forkVerifiedPrefix();
            var nextContext = new Context(next.concepts());
            int continuationId = candidate.id() + 100_000;
            if (shape instanceof Operation op && op.inputs().equals(List.of(op.output()))) {
                var x = new Variable(0);
                var value = Parametric.call(candidate.id(), Parametric.call(candidate.id(), x));
                var conjecture = new Claim(new Statement(op.inputs(), new Equality(value, x), List.of(), 0), null);
                continuation = evaluate(0, new Concept.Proposal(continuationId, conjecture, List.of()), next,
                    artifact + "-continuation", false, 0);
            } else if (shape instanceof Data) {
                var operation = StructuralGrammar.fold(nextContext, candidate.id(), candidate.id(), 1);
                continuation = evaluate(0, new Concept.Proposal(continuationId, operation, List.of()), next,
                    artifact + "-continuation", pilot != null && pilot.plan().seededCoverage().continuationSteps() == 2, 0);
            } else if (pilot != null && shape instanceof Operation op) {
                var possible = ReadinessGrammar.goals(nextContext, op.inputs().getFirst(), op.output(), pilot.recipe());
                if (!possible.isEmpty()) {
                    continuation = evaluate(0, new Concept.Proposal(continuationId, new Claim(possible.getFirst(), null), List.of()),
                        next, artifact + "-continuation", false, 0);
                }
            }
        }
        return new Attempt(index, status, status.equals("VERIFIED") ? achievement : null, candidate, receipt, finite,
            retrieval, redundancy, new Costs(System.nanoTime() - start, retrievalNanos, preflightNanos, proofSteps),
            continuation, receipt == null ? null : artifact, ablation);
    }

    private int remainingDecisions() {
        return pilot == null ? Integer.MAX_VALUE : Math.max(0, pilot.decisionLimit() - decisionsUsed);
    }

    private int remainingProof() {
        return pilot == null ? protocol.budgets().proofWork()
            : Math.min(protocol.budgets().proofWork(), Math.max(0, pilot.proofLimit() - proofStepsUsed));
    }

    private boolean nativeAvailable() {
        boolean allowed = pilot == null || nativeCalls < pilot.leanLimit();
        if (!allowed) cutoff = true;
        return allowed;
    }

    private String known(Concept.Shape shape) {
        return known(shape, corpus.concepts());
    }

    private static String known(Concept.Shape shape, List<Concept.Proposal> prefix) {
        var candidate = new Concept.Proposal(0, shape, List.of());
        String key = canonical(candidate);
        for (var entry : prefix) {
            if (!canonical(entry).equals(key)) continue;
            if (entry.shape() instanceof Parametric.Instance) return "CHECKED_GENERALIZATION_INSTANCE";
            if (shape instanceof Claim claim && entry.shape() instanceof Claim prior) {
                return claim.statement().equals(prior.statement()) ? "EXACT_EXPRESSION" : "ALPHA_OR_ORIENTATION";
            }
            return shape instanceof Operation operation && operation.body() == null
                ? "REPEATED_RECURSION" : "EXACT_EXPRESSION";
        }
        if (shape instanceof Operation operation && operation.body() instanceof Apply call
            && call.args().equals(IntStream.range(0, operation.inputs().size()).mapToObj(i -> (Term) new Variable(i)).toList())) {
            var original = new Context(prefix).operations.get(call.function());
            if (original != null && original.inputs().equals(operation.inputs()) && original.output() == operation.output()) {
                return "DEFINITIONAL_ETA_ALIAS";
            }
        }
        return null;
    }

    private static String canonical(Concept.Proposal p) {
        return p.canonical(id -> "f" + id, id -> "c" + id);
    }

    private static void range(int value, int minimum, int maximum) {
        if (value < minimum || value > maximum) throw new IllegalArgumentException("Unregistered budget");
    }

}
