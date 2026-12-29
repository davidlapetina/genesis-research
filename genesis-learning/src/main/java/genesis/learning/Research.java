package genesis.learning;

import ai.djl.Device;
import genesis.learning.Promotion.PolicyState;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class Research {
    record Family(int variant, long seed) {}
    record Config(int version, String core, String coreSha256, String observer, String observerSha256, String bootstrap, String confirmation,
                  List<String> protectedPilots, List<Family> exploration, List<List<Family>> evaluation,
                  int cycles, int width, int states, int structuralStates, int epochs, int proofWork, long minutes,
                  int processSeconds, boolean warmStart, int minComponents, int minStarts) {}
    private record Phase(int version, String name, String previous, Map<String, Object> outputs) {}

    private static final List<String> PHASES = List.of("explore", "experience", "screen", "train", "evaluate", "report");
    private static final List<Policy.Architecture> MODELS =
        List.of(Policy.Architecture.LINEAR, Policy.Architecture.MLP, Policy.Architecture.TYPED);

    private final Config config;
    private final Path root, repo, core, observer, bootstrap, self;
    private final Device device;
    private final List<Path> protectedPilots;
    private final String runDigest;

    private Research(Path configFile, Path directory, Device device) throws Exception {
        this.device = device;
        config = Data.JSON.readValue(configFile.toFile(), Config.class);
        Data.require(config.version() == 2 && config.cycles() >= 1 && config.evaluation().size() >= config.cycles()
            && config.width() >= 4 && config.width() <= 32 && config.states() >= 1 && config.states() <= 12
            && config.structuralStates() >= 0 && config.structuralStates() <= 11 && config.epochs() >= 1
            && config.minutes() >= 1 && config.processSeconds() >= 1 && config.minComponents() >= 2 && config.minStarts() >= 8
            && config.proofWork() > 0 && !config.exploration().isEmpty()
            && config.evaluation().stream().allMatch(group -> !group.isEmpty()), "Invalid research protocol version or budget");
        var families = new java.util.HashSet<Integer>();
        for (var f : config.exploration()) Data.require(families.add(f.variant()), "Repeated exploration family");
        for (var group : config.evaluation()) for (var f : group)
            Data.require(families.add(f.variant()), "Evaluation families must be fresh within the plan");
        repo = Path.of("").toRealPath();
        root = directory.toAbsolutePath().normalize();
        core = Path.of(config.core()).toRealPath();
        observer = Path.of(config.observer()).toRealPath();
        Data.require(Data.sha(core).equals(config.coreSha256()) && Data.sha(observer).equals(config.observerSha256()),
            "Research executable differs from the predeclared executable fingerprint");
        bootstrap = Path.of(config.bootstrap()).toRealPath();
        self = Path.of(Research.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toRealPath();
        protectedPilots = new ArrayList<>();
        for (String pilot : config.protectedPilots()) protectedPilots.add(Path.of(pilot).toRealPath());
        var paths = List.of(core, observer, self, configFile.toRealPath(), Path.of(config.confirmation()).toRealPath());
        var pinned = new LinkedHashMap<String,Object>();
        for (Path path : paths) pinned.put(path.toString(), Data.sha(path));
        Evidence.approvedBootstrap(bootstrap.resolve("dataset"));
        pinned.put("protocolVersion", 2);
        pinned.put("bootstrapDataset", Data.sha(bootstrap.resolve("dataset/dataset.json")));
        pinned.put("protectedTrajectories", lineage(protectedPilots));
        Files.createDirectories(root);
        Path manifest = root.resolve("run.json");
        if (Files.exists(manifest)) Data.require(Data.read(manifest).equals(Data.JSON.valueToTree(pinned)), "Research run inputs changed");
        else atomic(manifest, pinned);
        runDigest = Data.sha(manifest);
    }

    static void run(Path profile, Path root, int maxPhases, Device device) throws Exception {
        Data.require(maxPhases > 0, "MAX_PHASES must be positive");
        Files.createDirectories(root);
        try (var file = FileChannel.open(root.resolve(".research-lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = file.tryLock()) {
            Data.require(lock != null, "Another process is operating this research run");
            new Research(profile, root, device).execute(maxPhases);
        }
    }

    private void execute(int maxPhases) throws Exception {
        PolicyState active = initial();
        String phaseHead = runDigest;
        long stop = System.nanoTime() + Duration.ofMinutes(config.minutes()).toNanos();
        int remaining = maxPhases;
        for (int i = 1; i <= config.cycles(); i++) {
            Path cycle = cycle(i);
            Files.createDirectories(cycle);
            String priorDecision = i == 1 ? runDigest : Data.sha(cycle(i - 1).resolve("decision.json"));
            for (String phase : PHASES) {
                Path marker = cycle.resolve(phase + ".done.json");
                if (Files.isRegularFile(marker)) {
                    var recorded = Data.read(marker);
                    Data.require(recorded.equals(Data.JSON.valueToTree(new Phase(2, phase, phaseHead, phaseOutputs(cycle, i, phase)))),
                        "Research phase integrity error: " + marker);
                    if (phase.equals("evaluate")) active = transition(cycle, i, active, priorDecision, false);
                } else {
                    if (remaining == 0 || System.nanoTime() >= stop || Files.exists(root.resolve("PAUSE"))) {
                        System.out.println("Paused before cycle " + i + " " + phase);
                        return;
                    }
                    System.out.println("Cycle " + i + " " + phase);
                    switch (phase) {
                        case "explore" -> explore(cycle, i, active);
                        case "experience" -> {
                            verifyLiveTips(cycle);
                            experience(cycle, i);
                        }
                        case "screen" -> screen(cycle, i);
                        case "train" -> train(cycle, i);
                        case "evaluate" -> active = transition(cycle, i, active, priorDecision, true);
                        case "report" -> report(cycle, i);
                        default -> throw new IllegalStateException(phase);
                    }
                    atomic(marker, new Phase(2, phase, phaseHead, phaseOutputs(cycle, i, phase)));
                    remaining--;
                }
                phaseHead = Data.sha(marker);
            }
        }
        verifyLiveTips(cycle(config.cycles()));
        System.out.println("Completed " + config.cycles() + " research cycles");
    }

    private Map<String,Object> phaseOutputs(Path cycle, int index, String phase) throws IOException {
        var output = new java.util.TreeMap<String,Object>();
        List<String> names = switch (phase) {
            case "explore" -> config.exploration().stream().map(Research::name).toList();
            case "experience" -> List.of("observations", "dataset", "retrospective.json", "allocation.json");
            case "screen" -> List.of("evaluation", "lock.json");
            case "train" -> Files.isDirectory(cycle.resolve("models"))
                ? List.of("training-status.json", "models", "selection.json") : List.of("training-status.json");
            case "evaluate" -> Files.exists(cycle.resolve("promotion-protocol.json"))
                ? List.of("decision.json", "evaluation.json", "promotion-protocol.json") : List.of("decision.json", "evaluation.json");
            case "report" -> List.of("observer-input.json");
            default -> throw new IllegalStateException(phase);
        };
        for (String name : names) {
            Path path = cycle.resolve(name);
            output.put(name, Files.isDirectory(path) ? Evidence.tree(path, "") : Data.sha(path));
        }
        if (phase.equals("report")) output.put("dashboard", Data.sha(root.resolve("reports/cycle-" + index + ".html")));
        return output;
    }

    private PolicyState initial() throws IOException {
        Path path = Path.of(config.confirmation());
        var confirmation = Data.read(path);
        Data.require(!confirmation.required("gate").required("promoted").asBoolean()
            && confirmation.required("evaluation").asText().equals(Data.sha(path.toAbsolutePath().getParent().resolve("results.json"))),
            "Historical confirmation cannot authorize an active policy");
        return PolicyState.symbolic();
    }

    private void explore(Path cycle, int index, PolicyState active) throws Exception {
        Path live = root.resolve("universes");
        Files.createDirectories(live);
        for (Family family : config.exploration()) {
            String name = name(family);
            Path universe = live.resolve(name);
            Path work = cycle.resolve(name);
            Files.createDirectories(work);
            Data.require(index == 1 || Files.isDirectory(universe), "Authorized live universe is missing");
            create(universe, family);
            Path entry = work.resolve("entry.json");
            if (!Files.exists(entry)) {
                var current = readLive(universe);
                if (index == 1) Data.require(current.required("lastEvent").asLong() == 0, "Unregistered initial live state");
                else {
                    var previous = Data.read(cycle(index - 1).resolve(name).resolve("symbolic-epoch/complete.json"));
                    Data.require(current.equals(previous), "Live state differs from the previous authorized epoch");
                }
                atomic(entry, current);
            }
            verifyLedgerAnchor(universe, Data.read(entry));
            if (!active.learned() && !Files.exists(work.resolve("symbolic-epoch/intent.json"))) {
                Data.require(readLive(universe).equals(Data.read(entry)), "Live state moved outside its exploration transaction");
            }
            if (active.learned()) {
                var policy = Training.inspect(Path.of(active.checkpoint()));
                Data.require(policy.weights().equals(active.weights()), "Active checkpoint changed");
                Path request = work.resolve("request.json");
                if (!Files.exists(request)) {
                    Path status = readCheckpoint(universe, work);
                    if (Data.read(status).required("declarations").isEmpty())
                        epoch(universe, work.resolve("warmup"));
                    Path run = temp(work, "request");
                    capture(request, "policy-request", universe, run, family.seed(), config.width());
                }
                Path choice = work.resolve("choice.json");
                var frontier = Data.read(request);
                try (var model = Training.restore(Path.of(active.checkpoint()), device)) {
                    int selected = model.predict(new Encoding().encode(frontier)).selected();
                    evidenceFile(choice, Map.of("version", 1, "request", frontier.required("id"), "action",
                        frontier.required("actions").get(selected).required("id")), true);
                }
                Path receipt = work.resolve("learned-commit.json");
                if (!Files.exists(receipt)) capture(receipt, "policy-commit", universe, request, choice, active.weights());
                else verifyLedgerAnchor(universe, Data.read(receipt));
            }
            epoch(universe, work.resolve("symbolic-epoch"));
        }
    }

    private JsonNode readLive(Path universe) throws Exception {
        return Data.read(readCheckpoint(universe, root.resolve("logs")));
    }

    private void verifyLiveTips(Path cycle) throws Exception {
        for (Family family : config.exploration()) {
            String name = name(family);
            var expected = Data.read(cycle.resolve(name).resolve("symbolic-epoch/complete.json"));
            Data.require(readLive(root.resolve("universes").resolve(name)).equals(expected),
                "Live universe does not match the authorized completed epoch: " + name);
        }
    }

    private void experience(Path cycle, int i) throws Exception {
        Path collection = cycle.resolve("observations");
        Files.createDirectories(collection);
        int structural = explorationAllocation(cycle, i);
        for (var family : config.exploration()) {
            Path universe = root.resolve("universes").resolve(name(family));
            collect(collection, universe, family);
            if (structural > 0) product(collection.resolve(name(family) + "-structural"),
                p -> runCore("policy-structural", universe, p, family.seed(), config.width(), structural));
        }
        trajectories(collection, config.exploration());
        var accumulated = new ArrayList<Path>();
        for (int previous = 1; previous <= i; previous++) accumulated.add(cycle(previous).resolve("observations"));
        var reserved = new ArrayList<>(protectedPilots);
        for (int previous = 1; previous < i; previous++) reserved.add(cycle(previous).resolve("evaluation"));
        product(cycle.resolve("dataset"), p -> Campaign.accumulate(bootstrap, p, accumulated, reserved));
        atomic(cycle.resolve("retrospective.json"), Retrospective.analyze(collection, config.exploration().stream().map(Research::name).toList()));
    }

    private int explorationAllocation(Path cycle, int index) throws IOException {
        int equality = config.states(), structural = config.structuralStates();
        String evidence = "Configured reservation for equality and structural actions";
        if (index > 1 && structural > 0) {
            var prior = Data.read(cycle(index - 1).resolve("retrospective.json"));
            if (prior.path("structural").path("auditedReuse").asInt() > 0) {
                structural++;
                evidence = "One extra structural state after an audited successor dependency";
            }
        }
        atomic(cycle.resolve("allocation.json"), Map.of("version", 1, "equalityStates", equality,
            "structuralStates", structural, "categories", List.of("definition generation", "conjectures", "proof search",
                "generalization", "abstraction", "structural expansion", "counterexamples"), "basis", evidence));
        return structural;
    }

    private Evidence.TrainingSet dataset(Path cycle) throws IOException {
        int index = Integer.parseInt(cycle.getFileName().toString().substring("cycle-".length()));
        var accumulated = new ArrayList<Path>();
        var reserved = new ArrayList<>(protectedPilots);
        for (int previous = 1; previous <= index; previous++) {
            accumulated.add(cycle(previous).resolve("observations"));
            if (previous < index) reserved.add(cycle(previous).resolve("evaluation"));
        }
        Path scratch = Files.createTempDirectory(root.resolve("logs"), ".dataset-replay-");
        try {
            Path derived = scratch.resolve("dataset");
            Campaign.accumulate(bootstrap, derived, accumulated, reserved);
            Path published = cycle.resolve("dataset");
            Data.require(Data.sha(published.resolve("dataset.json")).equals(Data.sha(derived.resolve("dataset.json"))),
                "Published training membership differs from independent lineage reconstruction");
            return Evidence.training(published, bootstrap.resolve("dataset"));
        } finally {
            try (var files = Files.walk(scratch)) {
                for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private List<Path> excluded(int cycle) {
        var paths = new ArrayList<>(protectedPilots);
        paths.add(bootstrap);
        for (int previous = 1; previous <= cycle; previous++) {
            paths.add(cycle(previous).resolve("observations"));
            if (previous < cycle) paths.add(cycle(previous).resolve("evaluation"));
        }
        return paths;
    }

    private java.util.Set<Integer> families(int cycle) {
        return config.evaluation().get(cycle - 1).stream().map(Family::variant).collect(java.util.stream.Collectors.toSet());
    }

    private Campaign.Locked locked(Path cycle, int index) throws IOException {
        Path lock = cycle.resolve("lock.json");
        var collection = cycle.resolve("evaluation");
        var expected = config.evaluation().get(index - 1).stream().collect(java.util.stream.Collectors.toSet());
        var actual = Campaign.cohort(collection).stream().map(c -> new Family(c.variant(), c.seed()))
            .collect(java.util.stream.Collectors.toSet());
        Data.require(expected.equals(actual), "Required evaluation families are missing or changed");
        var reproduced = Campaign.lockEvidence(cycle.resolve("dataset"), List.of(collection), excluded(index));
        Data.require(Data.same(Data.read(lock), reproduced), "Evaluation lock contradicts registered lineage");
        var checked = Campaign.readLock(lock);
        for (var path : Data.read(lock).required("branches").properties()) {
            var row = Evidence.verifiedBranch(Path.of(path.getKey()));
            Data.require(row.request().required("width").asInt() == config.width()
                && row.request().required("limits").required("proofWork").asInt() == config.proofWork(),
                "Locked evidence exceeds or differs from the registered branch budget");
        }
        return checked;
    }

    private void screen(Path cycle, int index) throws Exception {
        Path collection = cycle.resolve("evaluation");
        Files.createDirectories(collection);
        for (var family : config.evaluation().get(index - 1)) {
            String name = name(family);
            Path universe = collection.resolve(name);
            create(universe, family);
            if (!Files.exists(collection.resolve(name + "-epoch-1/intent.json"))) {
                Data.require(readLive(universe).required("lastEvent").asLong() == 0, "Unregistered evaluation starting state");
            }
            epoch(universe, collection.resolve(name + "-epoch-1"));
            if (!Files.exists(collection.resolve(name + "-epoch-2/intent.json"))) {
                Data.require(readLive(universe).equals(Data.read(collection.resolve(name + "-epoch-1/complete.json"))),
                    "Evaluation universe moved outside the first authorized epoch");
            }
            epoch(universe, collection.resolve(name + "-epoch-2"));
            Data.require(readLive(universe).equals(Data.read(collection.resolve(name + "-epoch-2/complete.json"))),
                "Evaluation universe moved outside the second authorized epoch");
            collect(collection, universe, family);
        }
        trajectories(collection, config.evaluation().get(index - 1));
        Path lock = cycle.resolve("lock.json");
        if (!Files.exists(lock)) atomic(lock, Campaign.lockEvidence(cycle.resolve("dataset"), List.of(collection), excluded(index)));
        locked(cycle, index);
    }

    private JsonNode eligibility(Path cycle, int index, Evidence.TrainingSet data, Campaign.Locked lock) throws IOException {
        var trained = new ArrayList<Evidence.TrainingSet>();
        for (int prior = 1; prior < index; prior++) {
            var previous = cycle(prior);
            if (Data.read(previous.resolve("training-status.json")).required("status").asText().equals("TRAINING_ELIGIBLE")) {
                trained.add(dataset(previous));
            }
        }
        return Evidence.trainingEligibility(data, trained, lock, config.minComponents(), config.minStarts(), families(index));
    }

    private Path parent(int index, String architecture) {
        if (config.warmStart()) for (int previous = index - 1; previous >= 1; previous--) {
            Path path = cycle(previous).resolve("models").resolve(architecture);
            if (Files.isDirectory(path)) return path;
        }
        return null;
    }

    private void train(Path cycle, int index) throws Exception {
        var data = dataset(cycle);
        var status = eligibility(cycle, index, data, locked(cycle, index));
        Path statusFile = cycle.resolve("training-status.json");
        if (Files.exists(statusFile)) Promotion.verifyDecision(Data.read(statusFile), status);
        else atomic(statusFile, status);
        if (!status.required("status").asText().equals("TRAINING_ELIGIBLE")) {
            Data.require(!Files.exists(cycle.resolve("models")) && !Files.exists(cycle.resolve("selection.json")),
                "Skipped training has unauthorized model outputs");
            return;
        }
        Path directory = cycle.resolve("models");
        product(directory, staging -> {
            Files.createDirectory(staging);
            for (var architecture : MODELS) {
                String name = architecture.name().toLowerCase(Locale.ROOT);
                Training.autonomous(data, staging.resolve(name), architecture, config.epochs(), 404 + index, device, parent(index, name));
            }
        });
        var candidates = MODELS.stream().map(a -> directory.resolve(a.name().toLowerCase(Locale.ROOT))).toList();
        if (!Files.exists(cycle.resolve("selection.json"))) {
            Path staging = Files.createTempFile(cycle, ".selection-", ".json");
            Training.select(cycle.resolve("dataset"), staging, candidates);
            Files.move(staging, cycle.resolve("selection.json"), StandardCopyOption.ATOMIC_MOVE);
        }
    }

    private PolicyState transition(Path cycle, int index, PolicyState active, String priorDecision, boolean publish) throws Exception {
        Path output = cycle.resolve("decision.json"), results = cycle.resolve("evaluation.json");
        if (Files.exists(output)) Promotion.prior(Data.read(output), active);
        var data = dataset(cycle);
        var lock = locked(cycle, index);
        var status = eligibility(cycle, index, data, lock);
        Promotion.verifyDecision(Data.read(cycle.resolve("training-status.json")), status);
        if (!status.required("status").asText().equals("TRAINING_ELIGIBLE")) {
            var evidence = Map.of("version", 2, "status", "NO_AUTHORIZED_EVALUATION", "training", status);
            evidenceFile(results, evidence, publish);
            var decision = Map.of("version", 2, "previous", active, "active", active, "priorDecision", priorDecision,
                "gate", Map.of("promoted", false, "reasons", List.of(status.required("reason").asText())),
                "evaluation", Data.sha(results));
            evidenceFile(output, decision, publish);
            return active;
        }

        Path selection = cycle.resolve("selection.json"), protocolPath = cycle.resolve("promotion-protocol.json");
        var checkpoints = MODELS.stream().map(a -> cycle.resolve("models").resolve(a.name().toLowerCase(Locale.ROOT))).toList();
        var ancestry = new ArrayList<Map<String,String>>();
        var exposures = new java.util.HashSet<>(Promotion.exposure(data));
        for (int previous = 1; previous < index; previous++) {
            var old = cycle(previous);
            if (Files.isDirectory(old.resolve("models"))) {
                exposures.addAll(Promotion.exposure(dataset(old)));
                for (var architecture : MODELS) {
                    var saved = old.resolve("models").resolve(architecture.name().toLowerCase(Locale.ROOT));
                    var checked = Training.inspect(saved);
                    ancestry.add(Map.of("weights", checked.weights(), "dataset", checked.dataset(),
                        "receipt", Data.sha(saved.resolve("checkpoint.json"))));
                }
            }
        }
        for (var checkpoint : checkpoints) {
            var checked = Training.inspect(checkpoint);
            Path parent = parent(index, checkpoint.getFileName().toString());
            Data.require(checked.dataset().equals(data.manifest())
                && java.util.Objects.equals(checked.parent(), parent == null ? null : Training.inspect(parent).weights()),
                "Candidate checkpoint dataset or parent ancestry changed");
            ancestry.add(Map.of("weights", checked.weights(), "dataset", checked.dataset(),
                "receipt", Data.sha(checkpoint.resolve("checkpoint.json"))));
        }
        Promotion.disjoint(lock, exposures);
        Path selectedReplay = Files.createTempFile(cycle, ".selection-replay-", ".json");
        try {
            Training.select(data.directory(), selectedReplay, checkpoints);
            Promotion.verifyDecision(Data.read(selection), Data.read(selectedReplay));
        } finally {
            Files.deleteIfExists(selectedReplay);
        }
        String weights = Data.read(selection).required("selectedWeights").asText();
        Path chosen = null;
        for (Path checkpoint : checkpoints) if (Training.inspect(checkpoint).weights().equals(weights)) chosen = checkpoint;
        Data.require(chosen != null, "Validation-selected checkpoint is missing");
        var baselines = active.learned() ? List.of("v02-size", "interest", "incumbent") : List.of("v02-size", "interest");
        String budgetDigest = digest(lock.rows().stream().map(row -> row.request().required("limits")).toList());
        var protocol = new Promotion.Protocol(runDigest, index, data.manifest(), Data.sha(cycle.resolve("lock.json")),
            Data.sha(selection), "java-" + chosen.getFileName(), weights, active, priorDecision, baselines, families(index).stream().sorted().toList(),
            config.width(), config.minComponents(), config.minStarts(), budgetDigest, digest(ancestry), Gate.DEDUPLICATION);
        evidenceFile(protocolPath, protocol, publish);
        if (publish && !Files.exists(results)) {
            Path stage = Files.createTempFile(cycle, ".evaluation-", ".json");
            Evaluation.evaluate(lock.rows(), lock.cohorts(), data.directory(), null, selection, stage, List.of(chosen),
                device, Promotion.provenance(protocolPath, protocol), active.learned() ? Path.of(active.checkpoint()) : null);
            Files.move(stage, results, StandardCopyOption.ATOMIC_MOVE);
        }
        var gate = Promotion.replay(protocol, protocolPath, lock, data.directory(), selection, results, chosen, device);
        var next = gate.get("promoted").equals(true) ? new PolicyState(chosen.getFileName().toString(), chosen.toString(), weights) : active;
        evidenceFile(output, Map.of("version", 2, "previous", active, "active", next, "priorDecision", priorDecision,
            "candidate", chosen.toString(), "candidateWeights", weights, "gate", gate, "evaluation", Data.sha(results),
            "protocol", Data.sha(protocolPath)), publish);
        return next;
    }

    private static String digest(Object value) throws IOException {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(Data.JSON.writeValueAsBytes(value)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void evidenceFile(Path file, Object expected, boolean publish) throws IOException {
        if (Files.exists(file) || !publish) Promotion.verifyDecision(Data.read(file), expected);
        else atomic(file, expected);
    }

    private void report(Path cycle, int index) throws Exception {
        var source = new ArrayList<Object>();
        var decisions = new ArrayList<JsonNode>();
        for (int previous = 1; previous <= index; previous++) decisions.add(Data.read(cycle(previous).resolve("decision.json")));
        for (var architecture : MODELS) {
            Path model = cycle.resolve("models").resolve(architecture.name().toLowerCase(Locale.ROOT));
            if (Files.isDirectory(model)) source.add(Training.inspect(model));
        }
        var metadata = Map.of("cycle", index, "decision", decisions.getLast(), "policyHistory", decisions,
            "models", source, "dataset", Data.read(cycle.resolve("dataset/dataset.json")), "evaluation", Data.read(cycle.resolve("evaluation.json")),
            "integrity", Data.read(cycle.resolve("lock.json")), "allocation", Data.read(cycle.resolve("allocation.json")),
            "retrospective", Data.read(cycle.resolve("retrospective.json")));
        Path context = cycle.resolve("observer-input.json");
        atomic(context, metadata);
        Path destination = root.resolve("reports");
        Files.createDirectories(destination);
        Path dashboard = destination.resolve("cycle-" + index + ".html");
        Path stage = Files.createTempFile(destination, ".dashboard-", ".html");
        Files.delete(stage);
        var command = new ArrayList<Object>(List.of("report", stage, context));
        for (var family : config.exploration()) command.add(cycle.resolve("observations").resolve(name(family) + "-export"));
        start(observer, destination, log(destination, "observatory"), command.toArray());
        if (Files.isRegularFile(dashboard)) {
            Data.require(Data.sha(stage).equals(Data.sha(dashboard)), "Saved dashboard differs from authorized evidence");
            Files.delete(stage);
        } else Files.move(stage, dashboard, StandardCopyOption.ATOMIC_MOVE);
    }

    private void create(Path path, Family family) throws Exception {
        if (!Files.exists(path)) {
            Path stage = temp(path.getParent(), path.getFileName().toString());
            runCore("family-create", stage, family.seed(), family.variant());
            Files.move(stage, path, StandardCopyOption.ATOMIC_MOVE);
        }
        var manifest = Data.read(path.resolve("universe.json"));
        Data.require(manifest.path("family").path("seed").asLong() == family.seed()
            && manifest.path("family").path("structure").path("variant").asInt() == family.variant(),
            "Live universe identity differs from registered family");
    }

    private void epoch(Path universe, Path work) throws Exception {
        Files.createDirectories(work);
        Path intent = work.resolve("intent.json"), receipt = work.resolve("complete.json");
        if (Files.isRegularFile(receipt)) {
            verifyLedgerAnchor(universe, Data.read(receipt));
            return;
        }
        Path status = readCheckpoint(universe, work);
        int epoch = Data.read(status).required("frontier").required("epoch").asInt();
        if (!Files.exists(intent)) atomic(intent, Map.of("epoch", epoch, "checkpoint", Data.read(status)));
        verifyLedgerAnchor(universe, Data.read(intent).required("checkpoint"));
        int target = Data.read(intent).required("epoch").asInt();
        Data.require(epoch == target || epoch == target + 1, "Universe advanced outside its research transaction");
        for (int attempt = 0; epoch == target && attempt < 4; attempt++) {
            runCore("universe-run", universe);
            status = readCheckpoint(universe, work);
            epoch = Data.read(status).required("frontier").required("epoch").asInt();
        }
        Data.require(epoch == target + 1, "Epoch did not finish in the configured recovery attempts");
        atomic(receipt, Data.read(status));
    }

    private Path readCheckpoint(Path universe, Path work) throws Exception {
        for (int attempt = 0;; attempt++) {
            Path result = Files.createTempFile(work, "checkpoint-", ".json");
            try {
                start(core, repo, result, "universe-checkpoint", universe);
                return result;
            } catch (IOException failure) {
                Path errors = result.resolveSibling(result.getFileName() + ".stderr");
                if (attempt >= 9 || !Files.isRegularFile(errors)
                    || !Files.readString(errors).contains("Universe is already open for writing")) throw failure;
                TimeUnit.MILLISECONDS.sleep(200);
            }
        }
    }

    private static void verifyLedgerAnchor(Path universe, JsonNode anchor) throws IOException {
        long event = anchor.required("lastEvent").asLong();
        Path manifest = universe.resolve("universe.json");
        Path file = event == 0 ? manifest : universe.resolve("ledger").resolve(
            String.format(Locale.ROOT, "%012d.json", event));
        Data.require(anchor.required("manifest").asText().equals(Data.sha(manifest))
            && anchor.required("journalHead").asText().equals(Data.sha(file)), "Live ledger changed since the authorized checkpoint");
    }

    private void collect(Path collection, Path universe, Family family) throws Exception {
        String name = name(family);
        product(collection.resolve(name + "-export"), p -> runCore("universe-export", universe, p));
        Path export = collection.resolve(name + "-export");
        runCore("universe-audit-export", export, temp(root.resolve("logs"), "export-audit"));
        product(collection.resolve(name + "-lab"), path -> {
            runCore("policy-collect", universe, path, family.seed(), config.width(), config.states());
            for (Path branch : Campaign.branches(path)) {
                Path scratch = temp(root.resolve("logs"), "replay");
                Path receipt = branch.resolveSibling("replay-receipt.json");
                runCore("policy-recheck", universe, scratch, branch, receipt);
                Evidence.verifiedBranch(branch);
            }
        });
    }

    private void trajectories(Path collection, List<Family> families) throws Exception {
        product(collection.resolve("trajectory-learning"), p -> {
            var arguments = new ArrayList<Object>(List.of("learning-build", p));
            for (Family family : families) arguments.add(collection.resolve(name(family) + "-export"));
            runCore(arguments.toArray());
        });
    }

    private static Map<String,String> lineage(List<Path> roots) throws IOException {
        var hashes = new LinkedHashMap<String,String>();
        for (Path root : roots) hashes.put(root.toString(), Data.sha(root.resolve("trajectory-learning/learning.json")));
        return hashes;
    }

    static void confirm(Path protocol, Path bootstrap, Path fresh, Path output, Path linear, Path neural,
                        List<Path> prior, Device device) throws IOException {
        Path file = output.resolve("confirmation.json");
        if (Files.isRegularFile(file)) throw new IOException("Confirmation already recorded");
        var frozen = Data.read(protocol);
        var linearMeta = Training.inspect(linear);
        var neuralMeta = Training.inspect(neural);
        Data.require(frozen.required("linear").asText().equals(linearMeta.weights())
            && frozen.required("reference").asText().equals(neuralMeta.weights()), "Confirmation weights changed");
        Files.createDirectories(output);
        var excluded = new ArrayList<Path>(prior);
        excluded.add(bootstrap);
        Path dataset = bootstrap.resolve("dataset");
        Path lock = output.resolve("lock.json"), result = output.resolve("results.json"), selection = output.resolve("selection.json");
        var expected = new java.util.HashSet<String>();
        for (var variant : frozen.required("variants")) for (int replicate = 0; replicate < frozen.required("replicates").asInt(); replicate++)
            expected.add(variant.asInt() + ":" + (6143L + 811L * variant.asInt() + 1009L * replicate));
        for (var cohort : Campaign.cohort(fresh)) {
            Data.require(expected.remove(cohort.variant() + ":" + cohort.seed())
                && cohort.branches().size() == frozen.required("states").asInt(), "Confirmation cohort differs from the frozen design");
            for (Path source : cohort.branches()) {
                var row = Campaign.audited(source);
                Data.require(row.request().path("width").asInt() == frozen.required("width").asInt()
                    && row.request().path("limits").path("proofWork").asInt() == frozen.required("workCap").asInt(),
                    "Confirmation action budgets changed");
            }
        }
        Data.require(expected.isEmpty(), "Missing frozen confirmation cohort");
        Campaign.lock(dataset, lock, List.of(fresh), excluded);
        Training.select(dataset, selection, List.of(linear, neural));
        var locked = Campaign.readLock(lock);
        if (locked.rows().isEmpty()) atomic(result, Map.of("status", "NO_ISOLATED_EVALUATION_STATES"));
        else Evaluation.evaluate(locked.rows(), locked.cohorts(), dataset, null, selection, result, List.of(linear, neural), device,
            Map.of("protocol", Data.sha(protocol), "lock", Data.sha(lock)));
        var gate = Gate.judge(Data.read(lock), Data.read(result), "java-linear", List.of("interest", "v02-size", "java-reference"), 2, 8);
        atomic(file, Map.of("version", 1, "gate", gate, "linearCheckpoint", linear.toAbsolutePath().toString(),
            "linearWeights", linearMeta.weights(), "protocol", Data.sha(protocol), "evaluation", Data.sha(result)));
    }

    private Path cycle(int index) { return root.resolve(String.format(Locale.ROOT, "cycle-%03d", index)); }
    private static String name(Family family) { return "family-" + family.variant() + "-0"; }

    @FunctionalInterface interface Operation { void run(Path path) throws Exception; }

    private static Path temp(Path dir, String purpose) throws IOException {
        return Files.createTempDirectory(dir, "." + purpose + "-").resolve("output");
    }

    private static void product(Path path, Operation op) throws Exception {
        String receipt = ".product-receipt.json";
        if (Files.isDirectory(path)) {
            Evidence.requireReceipt(path, receipt);
            return;
        }
        Path stage = temp(path.getParent(), path.getFileName().toString());
        op.run(stage);
        atomic(stage.resolve(receipt), Evidence.tree(stage, receipt));
        Files.move(stage, path, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void atomic(Path file, Object value) throws IOException {
        Path stage = Files.createTempFile(file.toAbsolutePath().getParent(), ".manifest-", ".json");
        Data.write(stage, value);
        try (var channel = FileChannel.open(stage, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
        Files.move(stage, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private void capture(Path file, Object... args) throws Exception {
        Path stage = Files.createTempFile(file.getParent(), ".capture-", ".json");
        start(core, repo, stage, args);
        Data.read(stage);
        Files.move(stage, file, StandardCopyOption.ATOMIC_MOVE);
    }

    private Path log(Path directory, String prefix) throws IOException {
        Files.createDirectories(directory);
        return Files.createTempFile(directory, prefix + "-", ".log");
    }

    private void runCore(Object... args) throws Exception {
        start(core, repo, log(root.resolve("logs"), args[0].toString()), args);
    }

    private void start(Path jar, Path cwd, Path output, Object... args) throws IOException, InterruptedException {
        var argv = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            jar.equals(core) ? "-Xmx256m" : "-Xmx512m", "-jar", jar.toString()));
        Arrays.stream(args).map(Object::toString).forEach(argv::add);
        var builder = new ProcessBuilder(argv).directory(cwd.toFile()).redirectOutput(output.toFile())
            .redirectError(output.resolveSibling(output.getFileName() + ".stderr").toFile());
        var process = builder.start();
        var shutdown = new Thread(() -> {
            stop(process);
            try {
                process.waitFor(5, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }, "stop-research-child");
        Runtime.getRuntime().addShutdownHook(shutdown);
        try {
            if (!process.waitFor(config.processSeconds(), TimeUnit.SECONDS))
                throw new IOException("Child budget expired for " + args[0] + " (see " + output + ")");
            Data.require(process.exitValue() == 0, "Child failed for " + args[0] + " (see " + output + ".stderr)");
        } finally {
            stop(process);
            Runtime.getRuntime().removeShutdownHook(shutdown);
        }
    }

    private static void stop(Process process) {
        if (process.isAlive()) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }
}
