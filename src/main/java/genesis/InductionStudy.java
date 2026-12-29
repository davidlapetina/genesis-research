package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static genesis.Typed.*;

/** Development receipts for reference replay and independent action opportunity probes. */
final class InductionStudy {
    record Limits(int maxActionsPerPath, int probeStatesPerGoal, int searchStatesPerContinuation,
                  int searchWorkPerProbe, int symbolicProofWork, int nativeMillisPerBatch, int replayWorkPerMenu) {
        Limits {
            if (maxActionsPerPath < 1 || maxActionsPerPath > 128 || probeStatesPerGoal < 1 || probeStatesPerGoal > 128
                || searchStatesPerContinuation < 1 || searchStatesPerContinuation > 128
                || searchWorkPerProbe < 1 || searchWorkPerProbe > 16_384 || symbolicProofWork < 1 || symbolicProofWork > 2048
                || nativeMillisPerBatch < 1000 || nativeMillisPerBatch > 20_000 || replayWorkPerMenu < 1 || replayWorkPerMenu > 16_384) {
                throw new IllegalArgumentException("Unregistered induction study limits");
            }
        }
    }

    record Policy(int probes, int strategies) {
        Policy {
            if (probes < 1 || probes > 2 || strategies < 2 || strategies > 3) throw new IllegalArgumentException("Unregistered branch sampling");
        }
    }
    record Check(String root, String outcome, List<String> dependencies) {
        Check verified(Map<String,LeanVerifier.Decision> decisions) {
            if (root == null) return this;
            var decision = decisions.get(root);
            return new Check(root, decision == null ? "UNKNOWN" : decision.status().name(),
                decision == null ? List.of() : decision.dependencies());
        }
    }
    record Reference(int family, int frontier, int offer, String archivedRoot, Statement statement, String blocker,
                     List<InductionReplay.Decision> decisions, MultiGoalProof.Snapshot state, int proofNodes, Check check) {}
    record SearchReceipt(int reached, int expanded, int actions, int work, boolean cutoff, long nanos,
                         Map<String,Integer> classifications, Check check) {
        SearchReceipt verified(Map<String,LeanVerifier.Decision> decisions) {
            return new SearchReceipt(reached, expanded, actions, work, cutoff, nanos, classifications, check.verified(decisions));
        }
    }
    record Branch(int slot, MultiGoalProof.Kind action, SearchReceipt continuation) {}
    record Probe(int focus, int depth, List<Branch> branches, String classification) {
        Probe verified(Map<String,LeanVerifier.Decision> decisions) {
            var checked = branches.stream().map(b -> new Branch(b.slot(), b.action(), b.continuation().verified(decisions))).toList();
            boolean proved = checked.stream().anyMatch(b -> b.continuation().check().outcome().equals("VERIFIED"));
            boolean unresolved = checked.stream().anyMatch(b -> b.continuation().check().outcome().equals("UNRESOLVED"));
            return new Probe(focus, depth, checked, proved && unresolved ? "E" : "D");
        }
    }
    record Opportunity(int offer, Statement statement, String fingerprint, String typedShape, boolean duplicate,
                       SearchReceipt search, Check symbolic, String symbolicMethod, int symbolicWork, long symbolicNanos,
                       List<Probe> probes) {
        Opportunity verified(Map<String,LeanVerifier.Decision> decisions) {
            return new Opportunity(offer, statement, fingerprint, typedShape, duplicate, search.verified(decisions),
                symbolic.verified(decisions), symbolicMethod, symbolicWork, symbolicNanos,
                probes.stream().map(p -> p.verified(decisions)).toList());
        }
    }
    record Frontier(int index, String phase, int offered, int admissible, String snapshot, LeanVerifier.Batch recheck,
                    LeanVerifier.Batch certificates, String nativeError, List<Opportunity> goals) {}
    record Batch(LeanVerifier.Batch receipt, Map<String,LeanVerifier.Decision> decisions, String error) {}

    static int historical(Path output, Path traces, Path archive, Path gate) throws IOException, InterruptedException {
        var limits = limits(gate);
        var trace = JsonFiles.JSON.readValue(traces.toFile(), InductionTrace.Traces.class);
        if (trace.version() != 1 || trace.fixtures().size() != 34) throw new IOException("Incomplete reference trace set");
        Files.createDirectory(output);
        JsonFiles.write(output.resolve("manifest.json"), Map.of("version", 1, "traces", Curriculum.sha(traces),
            "gate", Curriculum.sha(gate), "engine", Experiment.engineHash(), "limits", limits, "training", false));
        var groups = new TreeMap<String,List<InductionTrace.Fixture>>();
        for (var fixture : trace.fixtures()) {
            var key = "%03d-%03d".formatted(fixture.family(), fixture.frontier());
            groups.computeIfAbsent(key, unused -> new ArrayList<>()).add(fixture);
        }
        var all = new ArrayList<Reference>();
        var studies = new TreeMap<Integer,TypedStudy.Study>();
        for (var item : groups.entrySet()) {
            var directory = Files.createDirectory(output.resolve(item.getKey()));
            var first = item.getValue().getFirst();
            var file = archive.resolve("discovery-" + first.family()).resolve("study.json");
            if (!trace.sources().get(first.family()).equals(Curriculum.sha(file))) throw new IOException("Reference study changed");
            var study = studies.get(first.family());
            if (study == null) {
                study = JsonFiles.JSON.readValue(file.toFile(), TypedStudy.Study.class);
                studies.put(study.family(), study);
            }
            var verifier = verifier(study);
            var prefix = study.states().get(first.frontier());
            var declarations = declarations(prefix);
            var checked = verifier.recheck(directory.resolve("context"), declarations, limits.nativeMillisPerBatch());
            var context = new Context(prefix.context().stream().map(TypedStudy.Admission::declaration).toList());
            var certificates = new ArrayList<LeanVerifier.Declaration>();
            var refs = new ArrayList<Reference>();
            for (var fixture : item.getValue()) {
                if (!fixture.snapshot().equals(prefix.snapshot())) throw new IOException("Reference prefix changed");
                var world = new MultiGoalProof(context, fixture.statement(), limits.maxActionsPerPath());
                var replay = InductionReplay.replay(world, fixture.reference(), limits.replayWorkPerMenu());
                var proof = replay.blocker() == null ? world.certificate(replay.state()) : null;
                var check = candidate(fixture.statement(), proof, certificates);
                refs.add(new Reference(fixture.family(), fixture.frontier(), fixture.offer(), fixture.archivedRoot(),
                    fixture.statement(), replay.blocker(), replay.decisions(), replay.state().snapshot(), proofNodes(proof), check));
                if (replay.state().partial().isEmpty() || refs.size() != 1) continue;
                var initial = world.initial();
                var menu = world.offer(initial, new ProofEnvironment.Work(limits.replayWorkPerMenu()));
                var after = world.advance(initial, menu, replay.decisions().getFirst().selected());
                var caseMenu = world.offer(after, new ProofEnvironment.Work(limits.replayWorkPerMenu()));
                JsonFiles.write(directory.resolve("graph.json"), InductionGraph.make(world, after, caseMenu, limits.replayWorkPerMenu()));
            }
            var batch = verify(directory, verifier, declarations, certificates, limits);
            var results = refs.stream().map(r -> new Reference(r.family(), r.frontier(), r.offer(), r.archivedRoot(), r.statement(),
                r.blocker(), r.decisions(), r.state(), r.proofNodes(), r.check().verified(batch.decisions()))).toList();
            JsonFiles.write(directory.resolve("results.json"), Map.of("recheck", checked, "native", batch, "fixtures", results));
            all.addAll(results);
        }
        JsonFiles.write(output.resolve("results.json"), Map.of("version", 1, "fixtures", all,
            "productionPromotion", false));
        return (int) all.stream().filter(r -> r.check().outcome().equals("VERIFIED")).count();
    }

    static int fresh(Path output, Path studyPath, Path run, Path searchPlan, Path collector) throws IOException, InterruptedException {
        var study = JsonFiles.JSON.readValue(studyPath.toFile(), TypedStudy.Study.class);
        var protocol = ReadinessPilot.read(run.resolve("protocol.json"));
        var limits = limits(run.resolve("gate.json"));
        var sampling = JsonFiles.JSON.readTree(searchPlan.toFile());
        if (sampling.required("version").asInt() != 1) throw new IOException("Unknown sampling version");
        var policy = new Policy(sampling.required("maxProbePointsPerGoal").asInt(), sampling.required("maxStrategiesPerProbe").asInt());
        if (!protocol.unlockedPilot().contains(study.family()) || !study.engine().equals(Curriculum.sha(collector))
            || !study.protocolSha256().equals(Curriculum.sha(run.resolve("protocol.json")))
            || study.seed() != protocol.base().seeds().get(study.family()) || !study.arm().equals("I")) {
            throw new IOException("Unregistered development source");
        }
        var verifier = verifier(study);
        Files.createDirectory(output);
        JsonFiles.write(output.resolve("manifest.json"), Map.ofEntries(Map.entry("version", 1), Map.entry("family", study.family()),
            Map.entry("arm", protocol.recipes().get(study.family())), Map.entry("seed", study.seed()), Map.entry("engine", Experiment.engineHash()),
            Map.entry("source", Curriculum.sha(studyPath)), Map.entry("collector", study.engine()), Map.entry("lean", study.lean()),
            Map.entry("foundation", study.foundation()), Map.entry("auditor", study.auditor()), Map.entry("limits", limits),
            Map.entry("protocol", study.protocolSha256()), Map.entry("gate", Curriculum.sha(run.resolve("gate.json"))),
            Map.entry("sampling", Curriculum.sha(searchPlan))));
        var frontiers = new ArrayList<Frontier>();
        for (var state : study.states()) {
            int index = frontiers.size();
            int admissible = (int) state.offers().stream().filter(TypedStudy.Offer::admissible).count();
            var goals = new ArrayList<Opportunity>();
            LeanVerifier.Batch checked = null;
            var batch = new Batch(null, Map.of(), null);
            if (admissible > 0 && List.of("property", "property-followup").contains(state.phase())) {
                var directory = Files.createDirectory(output.resolve("frontier-%03d".formatted(index)));
                var declarations = declarations(state);
                checked = verifier.recheck(directory.resolve("context"), declarations, limits.nativeMillisPerBatch());
                var context = new Context(state.context().stream().map(TypedStudy.Admission::declaration).toList());
                var certificates = new ArrayList<LeanVerifier.Declaration>();
                for (int i = 0; i < state.offers().size(); i++) {
                    var proposal = state.offers().get(i);
                    if (proposal.admissible() && proposal.proposal().shape() instanceof Claim claim && claim.statement().relation() == 0) {
                        goals.add(probe(i, claim.statement(), context, limits, policy, certificates, directory));
                    }
                }
                batch = verify(directory, verifier, declarations, certificates, limits);
            }
            var decisions = batch.decisions();
            var frontier = new Frontier(index, state.phase(), state.offers().size(), admissible, state.snapshot(), checked,
                batch.receipt(), batch.error(), goals.stream().map(g -> g.verified(decisions)).toList());
            JsonFiles.write(output.resolve("frontier-%03d.json".formatted(index)), frontier);
            frontiers.add(frontier);
        }
        JsonFiles.write(output.resolve("results.json"), Map.of("family", study.family(), "frontiers", frontiers, "productionPromotion", false));
        return frontiers.stream().mapToInt(f -> f.goals().size()).sum();
    }

    private static Opportunity probe(int index, Statement statement, Context context, Limits limits, Policy policy,
                                     List<LeanVerifier.Declaration> certificates, Path directory) throws IOException {
        var world = new MultiGoalProof(context, statement, limits.maxActionsPerPath());
        var search = InductionSearch.search(world, world.initial(), limits.probeStatesPerGoal(),
            limits.searchWorkPerProbe(), policy.probes());
        var observed = receipt(search, statement, certificates);
        long start = System.nanoTime();
        var symbolic = new TypedProofSearch(context, limits.symbolicProofWork(), () -> false, true).prove(statement);
        long nanos = System.nanoTime() - start;
        var baseline = candidate(statement, symbolic.proof(), certificates);
        var probes = new ArrayList<Probe>();
        for (var sample : search.samples()) {
            var outcomes = new ArrayList<Branch>();
            for (int slot : sample.distinct().stream().limit(policy.strategies()).toList()) {
                var action = sample.menu().actions().get(slot);
                var after = world.advance(sample.state(), sample.menu(), slot);
                var continuation = InductionSearch.search(world, after, limits.searchStatesPerContinuation(),
                    limits.searchWorkPerProbe(), 0);
                outcomes.add(new Branch(slot, action.kind(), receipt(continuation, statement, certificates)));
            }
            if (probes.isEmpty()) JsonFiles.write(directory.resolve("offer-%02d-graph.json".formatted(index)),
                InductionGraph.make(world, sample.state(), sample.menu(), limits.searchWorkPerProbe()));
            probes.add(new Probe(sample.state().open().getFirst().id(), sample.state().partial().size(), List.copyOf(outcomes), "D"));
        }
        if (search.proof() != null) JsonFiles.write(directory.resolve("offer-%02d-tree.json".formatted(index)), search.trajectory());
        var task = new CurriculumWorld.Task("", 0, statement.sorts(), statement.premises(), statement.goal(), limits.maxActionsPerPath());
        String shape = Typed.canonical(new Claim(statement, null), id -> {
            var op = context.operations.get(id);
            return op == null ? String.valueOf(context.data.get(id)) : op.inputs().size() + "/" + (op.body() == null ? "fold" : "body");
        });
        var key = Typed.canonical(new Claim(statement, null), String::valueOf);
        boolean duplicate = context.claims.values().stream().anyMatch(c -> c.statement().relation() == 0
            && Typed.canonical(c, String::valueOf).equals(key));
        return new Opportunity(index, statement, CurriculumGraph.riskFingerprint(task, context), Experiment.digest(shape), duplicate,
            observed, baseline, symbolic.method(), symbolic.steps(), nanos, List.copyOf(probes));
    }

    static SearchReceipt receipt(InductionSearch.Result search, Statement statement, List<LeanVerifier.Declaration> certificates) {
        return new SearchReceipt(search.reached(), search.expanded(), search.actions(), search.work(), search.cutoff(),
            search.nanos(), search.classifications(), candidate(statement, search.proof(), certificates));
    }

    static Limits limits(Path path) throws IOException {
        return JsonFiles.JSON.treeToValue(JsonFiles.JSON.readTree(path.toFile()).required("limits"), Limits.class);
    }

    static LeanVerifier verifier(TypedStudy.Study study) throws IOException, InterruptedException {
        String foundation = Files.readString(Path.of("lean/Foundation.lean"));
        String auditor = Files.readString(Path.of("lean/StructuralAuditV2.lean"));
        var verifier = new LeanVerifier(LeanVerifier.executable(), auditor, foundation, Config.defaults(study.seed()));
        if (study.schema() != 1 || !study.foundation().equals(Experiment.digest(foundation))
            || !study.auditor().equals(Experiment.digest(auditor)) || !study.lean().equals(verifier.binaryHash())) {
            throw new IOException("Study foundation, toolchain or format changed");
        }
        return verifier;
    }

    static List<LeanVerifier.Declaration> declarations(TypedStudy.State state) throws IOException {
        if (!state.snapshot().equals(JsonFiles.sha256(JsonFiles.JSON.writeValueAsBytes(state.context())))) {
            throw new IOException("Study context digest mismatch");
        }
        return state.context().stream().map(a -> {
            var p = a.declaration();
            return new LeanVerifier.Declaration("Genesis." + p.name(), p.kind(), Concept.lean(p), a.audit());
        }).toList();
    }

    static Check candidate(Statement statement, Proof proof, List<LeanVerifier.Declaration> certificates) {
        if (proof == null) return new Check(null, "UNRESOLVED", List.of());
        var proposal = new Concept.Proposal(9_100_000 + certificates.size(), new Claim(statement, proof), List.of());
        String root = "Genesis." + proposal.name();
        certificates.add(new LeanVerifier.Declaration(root, "theorem", Concept.lean(proposal), null));
        return new Check(root, "PENDING", List.of());
    }

    static Batch verify(Path directory, LeanVerifier verifier, List<LeanVerifier.Declaration> declarations,
                        List<LeanVerifier.Declaration> certificates, Limits limits) throws InterruptedException {
        if (certificates.isEmpty()) return new Batch(null, Map.of(), null);
        try {
            var check = verifier.checkExercises(directory.resolve("certificates"), declarations, certificates, limits.nativeMillisPerBatch());
            return new Batch(check.batch(), check.roots(), null);
        } catch (IOException e) {
            return new Batch(null, Map.of(), e.getMessage());
        }
    }

    private InductionStudy() {}
}
