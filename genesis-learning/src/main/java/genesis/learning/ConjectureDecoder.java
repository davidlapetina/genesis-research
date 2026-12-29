package genesis.learning;

import ai.djl.Device;
import ai.djl.engine.Engine;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDManager;
import ai.djl.ndarray.types.Shape;
import ai.djl.nn.Activation;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Research-only masked autoregressive decoder with a separate non-production checkpoint schema. */
final class ConjectureDecoder implements AutoCloseable {
    private static final String SCHEMA = "genesis-conjecture-decoder-1";
    private static final int FEATURES = 256;
    private static final int ACTIONS = 64;
    private static final int[] WIDTHS = {FEATURES, 384, 128, ACTIONS};
    private static final int BATCH = 128;
    record Input(float[] features, int[] legal) {}
    record Row(Input input, int action, float weight) {}
    record Request(Input input, double uniform) {}
    record Manifest(String phase, String rowsSha, int contexts, int examples, Map<String,String> sources) {}
    private record Tensor(Shape shape, float[] value, float[] first, float[] second) {
        Tensor(Shape shape) {
            this(shape, new float[(int) shape.size()], new float[(int) shape.size()], new float[(int) shape.size()]);
        }
    }

    private final NDManager manager;
    private final List<Tensor> parameters = new ArrayList<>();
    private long updates;

    private ConjectureDecoder(Device device, int seed) {
        manager = NDManager.newBaseManager(device, "PyTorch");
        var rng = new Random(seed);
        for (int i = 0; i + 1 < WIDTHS.length; i++) {
            int from = WIDTHS[i], to = WIDTHS[i + 1];
            var layer = new Tensor(new Shape(from, to));
            float scale = (float) Math.sqrt(6.0 / (from + to));
            for (int j = 0; j < layer.value().length; j++) layer.value()[j] = (2 * rng.nextFloat() - 1) * scale;
            parameters.add(layer);
            parameters.add(new Tensor(new Shape(to)));
        }
    }

    static void fit(Path output, Path data, Path plan, Path parent, Device device) throws IOException {
        var settings = Data.read(plan);
        var manifest = Data.JSON.readValue(data.resolve("manifest.json").toFile(), Manifest.class);
        var examples = data.resolve("rows.json");
        String phase = parent == null ? "bootstrap" : "adapt";
        Data.require(phase.equals(manifest.phase()) && manifest.rowsSha().equals(Data.sha(examples))
            && !manifest.sources().isEmpty() && manifest.contexts() > 0, "Invalid generative dataset binding");
        for (var source : manifest.sources().entrySet()) {
            Data.require(source.getValue().equals(Data.sha(Path.of(source.getKey()))), "Generative source changed");
        }
        var rows = new ArrayList<>(Arrays.asList(Data.JSON.readValue(examples.toFile(), Row[].class)));
        int epochs = settings.required(parent == null ? "bootstrapEpochs" : "adaptEpochs").asInt();
        var seed = settings.required("modelSeed").asInt();
        Data.require(List.of(1, 2).contains(settings.required("version").asInt()) && epochs >= 1 && epochs <= 20 && rows.size() <= 50_000
            && (parent != null || rows.size() >= 128), "Unregistered generative fit");
        Files.createDirectory(output);
        try (var decoder = new ConjectureDecoder(device, seed)) {
            if (parent != null) decoder.load(parent);
            var rng = new Random(seed ^ phase.hashCode());
            var epochsLoss = new ArrayList<Double>();
            long initialUpdates = decoder.updates;
            for (int epoch = 0; epoch < epochs && !rows.isEmpty(); epoch++) {
                Collections.shuffle(rows, rng);
                double loss = 0;
                for (int at = 0; at < rows.size(); at += BATCH) {
                    var batch = rows.subList(at, Math.min(at + BATCH, rows.size()));
                    loss += decoder.fitBatch(batch) * batch.size();
                }
                epochsLoss.add(loss / rows.size());
            }
            var weights = output.resolve("decoder.weights");
            decoder.save(weights);
            var report = new java.util.TreeMap<String,Object>();
            report.put("phase", phase);
            report.put("seed", seed);
            report.put("parameters", decoder.parameters.stream().mapToInt(t -> t.value().length).sum());
            report.put("rows", rows.size());
            report.put("initialUpdates", initialUpdates);
            report.put("updates", decoder.updates);
            report.put("epochLoss", epochsLoss);
            report.put("checkpoint", Data.sha(weights));
            report.put("parent", parent == null ? "random-initialization" : Data.sha(parent));
            report.put("dataset", Data.sha(data.resolve("manifest.json")));
            report.put("profile", Data.sha(plan));
            report.put("productionPromotion", false);
            var pending = output.resolve("fit.json.pending");
            Data.write(pending, report);
            Files.move(pending, output.resolve("fit.json"), StandardCopyOption.ATOMIC_MOVE);
        }
    }

    private float fitBatch(List<Row> rows) throws IOException {
        var features = new float[rows.size() * FEATURES];
        var mask = new float[rows.size() * ACTIONS];
        Arrays.fill(mask, -1.0e9f);
        var wanted = new float[mask.length];
        var weights = new float[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            validate(row.input());
            Data.require(Arrays.stream(row.input().legal()).anyMatch(a -> a == row.action())
                && Float.isFinite(row.weight()) && row.weight() > 0 && row.weight() <= 4, "Invalid demonstration");
            System.arraycopy(row.input().features(), 0, features, i * FEATURES, FEATURES);
            for (int action : row.input().legal()) mask[i * ACTIONS + action] = 0;
            wanted[i * ACTIONS + row.action()] = 1;
            weights[i] = row.weight();
        }
        try (var scope = manager.newSubManager()) {
            var tensors = tensors(scope, true);
            var shape = new Shape(rows.size(), ACTIONS);
            float value;
            try (var gc = Engine.getEngine("PyTorch").newGradientCollector()) {
                var logits = forward(scope.create(features, new Shape(rows.size(), FEATURES)), tensors);
                var loss = logits.add(scope.create(mask, shape)).logSoftmax(1).mul(scope.create(wanted, shape))
                    .sum(new int[]{1}).mul(scope.create(weights)).mean().neg();
                value = loss.getFloat();
                Data.require(Float.isFinite(value), "Nonfinite decoder loss");
                gc.backward(loss);
            }
            adam(tensors);
            return value;
        }
    }

    private NDArray[] tensors(NDManager scope, boolean train) {
        return parameters.stream().map(t -> {
            var array = scope.create(t.value(), t.shape());
            if (train) array.setRequiresGradient(true);
            return array;
        }).toArray(NDArray[]::new);
    }

    private static NDArray forward(NDArray input, NDArray[] weights) {
        var result = input;
        for (int i = 0; i < weights.length; i += 2) {
            result = result.matMul(weights[i]).add(weights[i + 1]);
            if (i + 2 < weights.length) result = Activation.relu(result);
        }
        return result;
    }

    private void adam(NDArray[] tensors) throws IOException {
        double rate = .001 * Math.sqrt(1 - Math.pow(.999, ++updates)) / (1 - Math.pow(.9, updates));
        for (int i = 0; i < tensors.length; i++) {
            var p = parameters.get(i);
            var gradient = tensors[i].getGradient().toFloatArray();
            for (int j = 0; j < gradient.length; j++) {
                Data.require(Float.isFinite(gradient[j]), "Nonfinite decoder gradient");
                float g = Math.clamp(gradient[j], -3, 3);
                p.first()[j] = .9f * p.first()[j] + .1f * g;
                p.second()[j] = .999f * p.second()[j] + .001f * g * g;
                p.value()[j] -= (float) (rate * p.first()[j] / (Math.sqrt(p.second()[j]) + 1e-8));
            }
        }
    }

    static void serve(Path weights, Device device) throws IOException {
        try (var decoder = new ConjectureDecoder(device, 0);
             var reader = new BufferedReader(new InputStreamReader(System.in))) {
            decoder.load(weights);
            var tensors = decoder.tensors(decoder.manager, false);
            System.out.println(SCHEMA);
            for (String line; (line = reader.readLine()) != null;) {
                var request = Data.JSON.readValue(line, Request.class);
                validate(request.input());
                Data.require(request.uniform() >= 0 && request.uniform() < 1, "Invalid sampling draw");
                try (var scope = decoder.manager.newSubManager()) {
                    var x = scope.create(request.input().features(), new Shape(1, FEATURES));
                    System.out.println(sample(forward(x, tensors).toFloatArray(), request.input().legal(), request.uniform()));
                }
            }
        }
    }

    private static int sample(float[] logits, int[] legal, double uniform) {
        double max = Arrays.stream(legal).mapToDouble(a -> logits[a]).max().orElseThrow();
        double remaining = uniform * Arrays.stream(legal).mapToDouble(a -> Math.exp(logits[a] - max)).sum();
        for (int action : legal) {
            remaining -= Math.exp(logits[action] - max);
            if (remaining <= 0) return action;
        }
        return legal[legal.length - 1];
    }

    private static void validate(Input input) throws IOException {
        Data.require(input.features().length == FEATURES && input.legal().length > 0
            && Arrays.stream(input.legal()).allMatch(a -> a >= 0 && a < ACTIONS)
            && Arrays.stream(input.legal()).distinct().count() == input.legal().length, "Malformed decoder input");
        for (float v : input.features()) Data.require(Float.isFinite(v), "Nonfinite decoder input");
    }

    private void save(Path path) throws IOException {
        var pending = Files.createTempFile(path.getParent(), ".decoder-", ".pending");
        try {
            try (var out = new DataOutputStream(Files.newOutputStream(pending))) {
                out.writeUTF(SCHEMA);
                out.writeLong(updates);
                for (var p : parameters) for (var array : List.of(p.value(), p.first(), p.second())) {
                    for (float value : array) out.writeFloat(value);
                }
            }
            try (var file = FileChannel.open(pending, StandardOpenOption.WRITE)) { file.force(true); }
            Files.move(pending, path, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    private void load(Path path) throws IOException {
        try (var in = new DataInputStream(Files.newInputStream(path))) {
            Data.require(SCHEMA.equals(in.readUTF()), "Incompatible decoder checkpoint");
            updates = in.readLong();
            Data.require(updates >= 0, "Invalid decoder steps");
            for (var p : parameters) for (var array : List.of(p.value(), p.first(), p.second())) {
                for (int i = 0; i < array.length; i++) {
                    array[i] = in.readFloat();
                    Data.require(Float.isFinite(array[i]), "Nonfinite checkpoint");
                }
            }
            Data.require(in.read() == -1, "Trailing checkpoint data");
        }
    }

    @Override public void close() { manager.close(); }
}
