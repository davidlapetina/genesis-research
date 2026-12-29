package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Research-only fitting and inference. These checkpoints are outside the production policy format. */
final class CurriculumFit {
    record Epoch(int epoch, long updates, double trainLoss, double validationLoss, int validationCorrect,
                 int validationStates, String weights) {}
    record Fit(String name, int parameters, String initialization, Epoch selected, List<Epoch> curve, String digest) {}

    static void run(Path output, Path dataset, Path authorization, Device device) throws Exception {
        var registered = Data.read(authorization);
        Data.require(registered.required("protocol").asText().equals("curriculum-transfer-research-1")
            && registered.required("independentlyReplayed").asBoolean()
            && !registered.required("promotionAuthority").asBoolean(), "Invalid curriculum research authorization");
        String identity = Data.sha(authorization);
        String engine = self();
        int epochs = registered.required("epochs").asInt();
        int seed = registered.required("seed").asInt();
        Data.require(epochs >= 1 && epochs <= 20, "Unregistered epoch ceiling");
        Path trainFile = dataset.resolve("train.jsonl");
        Path validationFile = dataset.resolve("validation.jsonl");
        Data.require(Data.sha(trainFile).equals(registered.required("train").asText())
            && Data.sha(validationFile).equals(registered.required("validation").asText()), "Curriculum partition hashes differ");
        List<CurriculumModel.Example> train = read(trainFile);
        List<CurriculumModel.Example> validation = read(validationFile);
        Data.require(train.size() >= 150 && validation.size() >= 30, "Insufficient informative decisions");
        Path run = output.toAbsolutePath().normalize();
        Path spent = authorization.toAbsolutePath().getParent().resolve("fit.claim");
        if (!Files.exists(spent)) {
            try (var lock = FileChannel.open(spent, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                lock.write(java.nio.ByteBuffer.wrap(run.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                lock.force(true);
            }
        }
        Data.require(Files.readString(spent).equals(run.toString()), "Curriculum campaign already claimed by another run");
        Files.createDirectories(run);
        try (var channel = FileChannel.open(run.resolve(".lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var runLock = channel.tryLock()) {
            Data.require(runLock != null && !Files.exists(run.resolve("frozen.json")), "Curriculum already active or frozen");
            var manifest = Map.of("authorization", identity, "learner", engine, "seed", seed, "epochs", epochs,
                "train", Data.sha(trainFile), "validation", Data.sha(validationFile), "productionPromotion", false);
            Path setup = run.resolve("setup.json");
            if (Files.exists(setup)) Data.require(Data.same(Data.read(setup), manifest), "Training resume configuration changed");
            else atomic(setup,manifest);
            var linear = fit(run, false, seed, epochs, train, validation, device);
            var typed = fit(run, true, seed, epochs, train, validation, device);
            atomic(run.resolve("curve.json"), Map.of("linear",linear,"typed",typed));
            var proof = new LinkedHashMap<String,Object>();
            for (boolean neural : List.of(false,true)) {
                String kind = neural ? "typed" : "linear";
                Path saved = run.resolve(kind + ".weights");
                try (var first = new CurriculumModel(neural, seed, device);
                     var second = new CurriculumModel(neural, seed, device)) {
                    first.load(saved);
                    second.load(saved);
                    first.learn(train.getFirst(), true);
                    second.learn(train.getFirst(), true);
                    Path left = run.resolve(kind + ".resume-left");
                    Path right = run.resolve(kind + ".resume-right");
                    if (!Files.exists(left)) first.save(left);
                    if (!Files.exists(right)) second.save(right);
                    Data.require(Files.mismatch(left,right) == -1, "Optimizer restart changed the next update");
                    proof.put(kind, Map.of("nextStep", first.updates(), "byteIdentical", true, "checkpoint",
                        Data.sha(saved), "nextUpdateSha256", Data.sha(left)));
                }
            }
            atomic(run.resolve("resume.json"), proof);
            var frozen = Map.of("version",1,"authorization",identity,"learner",engine,"productionPromotion",false,
                "linear",linear.digest(),"typed",typed.digest(),"linearParameters",linear.parameters(),
                "typedParameters",typed.parameters());
            atomic(run.resolve("frozen.json"), frozen);
            System.out.println(Data.JSON.writeValueAsString(frozen));
        }
    }

    private static Fit fit(Path root, boolean neural, int seed, int epochs, List<CurriculumModel.Example> train,
                           List<CurriculumModel.Example> validation, Device device) throws Exception {
        String kind = neural ? "typed" : "linear";
        Path state = root.resolve(kind + "-epochs");
        Files.createDirectories(state);
        try (var model = new CurriculumModel(neural,seed,device)) {
            Path initial = state.resolve("initial.weights");
            if (!Files.exists(initial)) model.save(initial);
            model.load(initial);
            String initialization = Data.sha(initial);
            var curve = new ArrayList<Epoch>();
            long maximum = 65_000_000_000L;
            long started = System.nanoTime();
            for (int epoch = 1; epoch <= epochs; epoch++) {
                Path marker = state.resolve("epoch-" + epoch + ".json");
                Path checkpoint = state.resolve("epoch-" + epoch + ".weights");
                if (Files.exists(marker)) {
                    var existing = Data.JSON.readValue(marker.toFile(), Epoch.class);
                    Data.require(existing.epoch() == epoch && existing.weights().equals(Data.sha(checkpoint)),
                        "Checkpoint epoch seal changed");
                    model.load(checkpoint);
                    Data.require(model.updates() == existing.updates(), "Optimizer exposure changed");
                    curve.add(existing);
                    continue;
                }
                if (System.nanoTime() - started > maximum) throw new IOException("Bounded curriculum training exhausted time");
                // An unpublished epoch file is never resumed. Preserve it and restart from the prior sealed optimizer.
                if (Files.exists(checkpoint)) Files.move(checkpoint, state.resolve("unpublished-" + epoch + "-" + System.nanoTime()));
                var order = new ArrayList<>(train);
                java.util.Collections.shuffle(order, new Random(seed ^ ((long)epoch << 18)));
                double loss = 0;
                for (var item : order) loss += model.learn(item,true);
                double hold = 0;
                int correct = 0;
                for (var item : validation) {
                    hold += model.learn(item,false);
                    int chosen = model.choose(item.input());
                    if (java.util.Arrays.stream(item.verified()).anyMatch(v -> v == chosen)) correct++;
                }
                model.save(checkpoint);
                var result = new Epoch(epoch, model.updates(), loss/train.size(), hold/validation.size(),
                    correct, validation.size(), Data.sha(checkpoint));
                atomic(marker,result);
                curve.add(result);
                System.err.printf("%s epoch %d validation %d/%d loss %.5f%n",kind,epoch,correct,validation.size(),result.validationLoss());
            }
            var best = curve.stream().sorted(java.util.Comparator.comparingInt(Epoch::validationCorrect).reversed()
                .thenComparingDouble(Epoch::validationLoss).thenComparingInt(Epoch::epoch)).findFirst().orElseThrow();
            Path chosen = root.resolve(kind + ".weights");
            Path selected = state.resolve("epoch-" + best.epoch() + ".weights");
            if (!Files.exists(chosen)) {
                Path pending = root.resolve(kind + ".selection-pending");
                Files.copy(selected,pending,StandardCopyOption.REPLACE_EXISTING);
                try (var channel = FileChannel.open(pending, StandardOpenOption.WRITE)) { channel.force(true); }
                Files.move(pending, chosen, StandardCopyOption.ATOMIC_MOVE);
            }
            Data.require(Data.sha(chosen).equals(best.weights()), "Frozen checkpoint differs from selected epoch");
            return new Fit(kind, model.parameters(), initialization, best, List.copyOf(curve), Data.sha(chosen));
        }
    }

    private static List<CurriculumModel.Example> read(Path file) throws IOException {
        var result = new ArrayList<CurriculumModel.Example>();
        var decisions = new java.util.HashSet<String>();
        try (var lines = Files.newBufferedReader(file)) {
            for (String line; (line = lines.readLine()) != null;) {
                var row = Data.JSON.readTree(line);
                var labels = row.required("labels");
                if (!labels.required("informative").asBoolean()) continue;
                String key = row.required("task").asText() + ":" + row.required("step").asInt();
                Data.require(decisions.add(key), "Duplicate proof decision");
                var input = CurriculumModel.encode(row.required("input"));
                var statuses = labels.required("outcomes");
                Data.require(statuses.size() == input.count(), "Action labels and mask differ");
                var yes = new ArrayList<Integer>();
                var no = new ArrayList<Integer>();
                for (int i = 0; i < statuses.size(); i++) {
                    if (!input.mask()[i]) continue;
                    if (statuses.get(i).asText().equals("VERIFIED")) {
                        Data.require(!labels.required("nativeRoots").get(i).asText().isBlank(), "Positive label lacks native root");
                        yes.add(i);
                    } else if (statuses.get(i).asText().equals("UNRESOLVED")) no.add(i);
                }
                Data.require(!yes.isEmpty() && !no.isEmpty(), "Claimed informative decision has no action contrast");
                result.add(new CurriculumModel.Example(input, yes.stream().mapToInt(Integer::intValue).toArray(),
                    no.stream().mapToInt(Integer::intValue).toArray()));
            }
        }
        return List.copyOf(result);
    }

    static void score(Path model, Device device) throws Exception {
        var manifest = Data.read(model.resolve("frozen.json"));
        Data.require(manifest.required("learner").asText().equals(self()), "Unexpected inference executable");
        try (var linear = new CurriculumModel(false,0,device); var typed = new CurriculumModel(true,0,device)) {
            for (String kind : List.of("linear", "typed")) {
                Path path = model.resolve(kind + ".weights");
                Data.require(manifest.required(kind).asText().equals(Data.sha(path)), "Scoring checkpoint hash differs");
                (kind.equals("linear") ? linear : typed).load(path);
            }
            try (var input = new java.io.BufferedReader(new java.io.InputStreamReader(System.in))) {
                for (String line; (line = input.readLine()) != null;) {
                    var request = Data.JSON.readTree(line);
                    var chooser = switch (request.required("method").asText()) {
                        case "linear" -> linear;
                        case "typed" -> typed;
                        default -> throw new IOException("Unknown typed proof scorer");
                    };
                    int action = chooser.choose(CurriculumModel.encode(request.required("input")));
                    System.out.println(Data.JSON.writeValueAsString(Map.of("action", action)));
                    System.out.flush();
                }
            }
        }
    }

    private static String self() throws Exception {
        return Data.sha(Path.of(Main.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
    }

    private static void atomic(Path path, Object value) throws IOException {
        Path pending = path.resolveSibling(path.getFileName() + ".pending");
        Data.write(pending,value);
        try (var channel = FileChannel.open(pending, StandardOpenOption.WRITE)) { channel.force(true); }
        Files.move(pending,path,StandardCopyOption.ATOMIC_MOVE);
    }

    private CurriculumFit() {}
}
