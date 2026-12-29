package genesis.learning;

import ai.djl.Device;
import ai.djl.engine.Engine;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDManager;
import ai.djl.ndarray.types.Shape;
import ai.djl.nn.Activation;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Research-only controller, with a checkpoint format separate from every production policy. */
final class ResearchController implements AutoCloseable {
    static final String SCHEMA = "genesis-research-controller-1";
    static final int FEATURES = 256;
    private static final int HEADS = 4;
    private static final double RATE = 0.0015;

    enum Objective { CONJECTURE, STRATEGY }
    record Batch(Objective objective, float[] features, boolean[] mask, int[] actions) {
        int size() { return mask.length; }
    }
    record Observation(int row, boolean complete, boolean useful, int work) {}
    record Prediction(int action, double completion, double searchWork, double rank, double strategy) {}
    private record Parameter(Shape shape, float[] values, float[] first, float[] second) {}

    private final NDManager manager;
    private final List<Parameter> parameters = new ArrayList<>();
    private final boolean linear;
    private long updates;

    ResearchController(Device device, int seed, boolean linear) {
        this.linear = linear;
        manager = NDManager.newBaseManager(device, "PyTorch");
        var rng = new Random(seed);
        if (linear) layer(rng, FEATURES, HEADS);
        else {
            layer(rng, FEATURES, 32);
            layer(rng, 32, 64);
            layer(rng, 64, HEADS);
        }
    }

    private void layer(Random rng, int input, int output) {
        float[] values = new float[input * output];
        float scale = (float) Math.sqrt(6.0 / (input + output));
        for (int i = 0; i < values.length; i++) values[i] = (2 * rng.nextFloat() - 1) * scale;
        parameters.add(parameter(new Shape(input, output), values));
        parameters.add(parameter(new Shape(output), new float[output]));
    }

    private static Parameter parameter(Shape shape, float[] values) {
        return new Parameter(shape, values, new float[values.length], new float[values.length]);
    }

    int parameterCount() { return parameters.stream().mapToInt(p -> p.values().length).sum(); }
    long updates() { return updates; }

    static Map<String,Object> initialCheckpoint(Path output, Path profile, Device device) throws IOException {
        var plan = Data.read(profile);
        var fitting = plan.required("training");
        int seed = fitting.required("seed").asInt();
        Data.require(plan.required("version").asInt() == 1 && plan.required("track").asText().equals("B-mathematical-transfer")
            && fitting.required("width").asInt() == 32 && seed == 6209301, "Unregistered initialization");
        Files.createDirectory(output);
        var typedPath = output.resolve("typed.initial.weights");
        var linearPath = output.resolve("linear.initial.weights");
        try (var typed = new ResearchController(device, seed, false); var linear = new ResearchController(device, seed, true)) {
            typed.save(typedPath);
            linear.save(linearPath);
            var manifest = Map.<String,Object>of("schema", SCHEMA, "seed", seed, "updates", 0, "profile", Data.sha(profile),
                "typed", Data.sha(typedPath), "linear", Data.sha(linearPath), "typedParameters", typed.parameterCount(),
                "linearParameters", linear.parameterCount(), "productionPromotion", false);
            var pending = output.resolve("initialization.json.pending");
            Data.write(pending, manifest);
            try (var channel = FileChannel.open(pending, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(pending, output.resolve("initialization.json"), StandardCopyOption.ATOMIC_MOVE);
            return manifest;
        }
    }

    static Batch encode(Objective objective, List<JsonNode> inputs) throws IOException {
        Data.require(!inputs.isEmpty() && inputs.size() <= 12, "Invalid complete frontier");
        Data.require(objective != Objective.STRATEGY || inputs.size() == 1, "Fix the conjecture before selecting a strategy");
        var rows = new ArrayList<float[]>();
        var mask = new ArrayList<Boolean>();
        var slots = new ArrayList<Integer>();
        for (int i = 0; i < inputs.size(); i++) {
            var input = inputs.get(i);
            var graph = input.required("mathematics");
            boolean eligible = input.required("eligible").booleanValue();
            float[] features = features(input, graph);
            if (objective == Objective.CONJECTURE) {
                rows.add(features);
                mask.add(eligible);
                slots.add(i);
            } else {
                var used = new HashSet<Integer>();
                for (var strategy : input.required("strategies")) {
                    int slot = strategy.required("slot").asInt(-1);
                    var roots = graph.required("actionRoots");
                    Data.require(slot >= 0 && slot < roots.size() && used.add(slot), "Invalid strategy slot");
                    float[] local = features.clone();
                    local[8] = 1;
                    local[9] = strategy.required("variable").asInt(-1) >= 0 ? 1 : 0;
                    local[10] = scaled(strategy.required("obligations").asInt());
                    local[11] = scaled(strategy.required("nodes").asInt());
                    add(local, 112, 16, strategy.required("kind").asText());
                    int action = roots.get(slot).asInt(-1);
                    for (var edge : graph.required("edges")) {
                        if (edge.required("source").asInt() == action || edge.required("target").asInt() == action) {
                            add(local, 128, 48, edge.required("role").asText() + ":" + edge.required("ordinal").asInt());
                        }
                    }
                    rows.add(local);
                    mask.add(eligible && graph.required("mask").get(slot).booleanValue());
                    slots.add(slot);
                }
            }
        }
        Data.require(mask.stream().anyMatch(Boolean::booleanValue), "No legal research option");
        var average = new float[64];
        int legal = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (!mask.get(i)) continue;
            legal++;
            for (int j = 0; j < average.length; j++) average[j] += rows.get(i)[j];
        }
        float[] buffer = new float[rows.size() * FEATURES];
        boolean[] valid = new boolean[rows.size()];
        int[] actions = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            float[] features = rows.get(i);
            features[12] = scaled(legal);
            for (int j = 0; j < average.length; j++) features[192 + j] = average[j] / legal;
            System.arraycopy(features, 0, buffer, i * FEATURES, FEATURES);
            valid[i] = mask.get(i);
            actions[i] = slots.get(i);
        }
        return new Batch(objective, buffer, valid, actions);
    }

    private static float[] features(JsonNode input, JsonNode graph) throws IOException {
        Data.require(graph.required("version").asInt() == 1 && graph.required("nodes").size() <= 4096
            && graph.required("edges").size() <= 16_384, "Unsupported typed research graph");
        float[] x = new float[FEATURES];
        x[0] = scaled(input.required("nodes").asInt());
        x[1] = scaled(input.required("variables").asInt());
        x[2] = scaled(input.required("premises").asInt());
        x[3] = scaled(input.required("operations").asInt());
        x[4] = Math.max(-1, Math.min(1, input.required("interest").asInt() / 64f));
        x[5] = scaled(input.required("workBudget").asInt());
        x[6] = scaled(input.required("strategyWork").asInt());
        x[7] = scaled(input.required("strategyStates").asInt());
        var nodes = graph.required("nodes");
        for (var node : nodes) add(x, 16, 32, node.required("kind").asText());
        for (var edge : graph.required("edges")) {
            int from = edge.required("source").asInt(-1), to = edge.required("target").asInt(-1);
            Data.require(from >= 0 && from < nodes.size() && to >= 0 && to < nodes.size(), "Malformed research graph edge");
            add(x, 48, 64, nodes.get(from).required("kind").asText() + "/" + edge.required("role").asText()
                + "/" + edge.required("ordinal").asInt() + "/" + nodes.get(to).required("kind").asText());
        }
        for (int i = 16; i < 112; i++) x[i] = scaled((int) x[i]);
        return x;
    }

    private static void add(float[] array, int offset, int width, String key) {
        array[offset + Math.floorMod(key.hashCode(), width)]++;
    }

    private static float scaled(int value) { return (float) (Math.log1p(Math.max(0, value)) / 8); }

    List<Prediction> predict(Batch batch) {
        try (var scope = manager.newSubManager()) {
            var output = forward(scope, batch, tensors(scope, false)).toFloatArray();
            var results = new ArrayList<Prediction>();
            for (int i = 0; i < batch.size(); i++) {
                if (!batch.mask()[i]) continue;
                int at = i * HEADS;
                results.add(new Prediction(batch.actions()[i], 1.0 / (1.0 + Math.exp(-output[at])),
                    Math.expm1(Math.max(0, Math.min(12, output[at + 1]))), output[at + 2], output[at + 3]));
            }
            return List.copyOf(results);
        }
    }

    float loss(Batch batch, List<Observation> observations, boolean update) throws IOException {
        return loss(batch, observations, update, true);
    }

    float loss(Batch batch, List<Observation> observations, boolean update, boolean pointwise) throws IOException {
        return loss(batch, observations, update, pointwise, true);
    }

    float loss(Batch batch, List<Observation> observations, boolean update, boolean pointwise, boolean ranking) throws IOException {
        Data.require(!observations.isEmpty(), "Missing observed controller outcomes");
        var used = new HashSet<Integer>();
        for (var observation : observations) {
            int row = observation.row();
            Data.require(row >= 0 && row < batch.size() && batch.mask()[row] && used.add(row)
                && observation.work() >= 0 && (!observation.useful() || observation.complete()), "Invalid observed controller outcome");
        }
        try (var scope = manager.newSubManager()) {
            var weights = tensors(scope, update);
            float value;
            try (var gradient = Engine.getEngine("PyTorch").newGradientCollector()) {
                var output = forward(scope, batch, weights);
                var observed = Policy.rows(output, observations.stream().mapToInt(Observation::row).toArray()).transpose();
                float[] completion = new float[observations.size()], cost = new float[observations.size()];
                for (int i = 0; i < observations.size(); i++) {
                    completion[i] = observations.get(i).complete() ? 1 : 0;
                    cost[i] = (float) Math.log1p(observations.get(i).work());
                }
                NDArray logits = observed.get(0);
                NDArray costError = observed.get(1).sub(scope.create(cost));
                NDArray total = pointwise ? Activation.softPlus(logits).sub(logits.mul(scope.create(completion))).mean()
                    .add(costError.mul(costError).mean().mul(0.1f)) : output.sum().mul(0);
                int[] yes = observations.stream().filter(o -> good(batch, o)).mapToInt(Observation::row).toArray();
                int[] no = observations.stream().filter(o -> !good(batch, o)).mapToInt(Observation::row).toArray();
                if (ranking && yes.length > 0 && no.length > 0) {
                    int head = batch.objective() == Objective.CONJECTURE ? 2 : 3;
                    var best = Policy.rows(output, yes).transpose().get(head).expandDims(1);
                    var worse = Policy.rows(output, no).transpose().get(head).expandDims(0);
                    total = total.add(Activation.softPlus(worse.sub(best)).mean());
                }
                value = total.getFloat();
                if (update) gradient.backward(total);
            }
            Data.require(Float.isFinite(value), "Nonfinite research controller loss");
            if (update) adam(weights);
            return value;
        }
    }

    private static boolean good(Batch batch, Observation observation) {
        return batch.objective() == Objective.CONJECTURE ? observation.useful() : observation.complete();
    }

    private NDArray[] tensors(NDManager scope, boolean train) {
        NDArray[] out = new NDArray[parameters.size()];
        for (int i = 0; i < out.length; i++) {
            var p = parameters.get(i);
            out[i] = scope.create(p.values(), p.shape());
            if (train) out[i].setRequiresGradient(true);
        }
        return out;
    }

    private static NDArray forward(NDManager scope, Batch batch, NDArray[] weights) {
        NDArray result = scope.create(batch.features(), new Shape(batch.size(), FEATURES));
        for (int i = 0; i < weights.length; i += 2) {
            result = result.matMul(weights[i]).add(weights[i + 1]);
            if (i + 2 < weights.length) result = Activation.relu(result);
        }
        return result;
    }

    private void adam(NDArray[] weights) throws IOException {
        var gradients = new ArrayList<float[]>();
        for (var tensor : weights) {
            var values = tensor.getGradient().toFloatArray();
            for (float v : values) Data.require(Float.isFinite(v), "Invalid controller gradient");
            gradients.add(values);
        }
        double step = RATE * Math.sqrt(1 - Math.pow(.999, ++updates)) / (1 - Math.pow(.9, updates));
        for (int layer = 0; layer < weights.length; layer++) {
            var p = parameters.get(layer);
            for (int i = 0; i < p.values().length; i++) {
                float g = Math.max(-3, Math.min(3, gradients.get(layer)[i]));
                p.first()[i] = .9f * p.first()[i] + .1f * g;
                p.second()[i] = .999f * p.second()[i] + .001f * g * g;
                p.values()[i] -= (float) (step * p.first()[i] / (Math.sqrt(p.second()[i]) + 1e-8));
            }
        }
    }

    void save(Path path) throws IOException {
        Path pending = Files.createTempFile(path.toAbsolutePath().getParent(), ".research-weights-", ".pending");
        try {
            try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(pending)))) {
                out.writeUTF(SCHEMA);
                out.writeBoolean(linear);
                out.writeLong(updates);
                for (var p : parameters) for (var array : List.of(p.values(), p.first(), p.second())) {
                    for (float value : array) out.writeFloat(value);
                }
            }
            try (var channel = FileChannel.open(pending, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(pending, path, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    void load(Path path) throws IOException {
        var staged = new ArrayList<float[]>();
        var buffers = parameters.stream().flatMap(p -> List.of(p.values(), p.first(), p.second()).stream()).toList();
        long steps;
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            Data.require(in.readUTF().equals(SCHEMA) && in.readBoolean() == linear, "Wrong research controller checkpoint");
            steps = in.readLong();
            Data.require(steps >= 0, "Invalid controller update count");
            for (var current : buffers) {
                float[] values = new float[current.length];
                for (int i = 0; i < values.length; i++) {
                    values[i] = in.readFloat();
                    Data.require(Float.isFinite(values[i]), "Nonfinite controller checkpoint tensor");
                }
                staged.add(values);
            }
            Data.require(in.read() == -1, "Excess checkpoint bytes");
        }
        for (int i = 0; i < staged.size(); i++) System.arraycopy(staged.get(i), 0, buffers.get(i), 0, staged.get(i).length);
        updates = steps;
    }

    @Override public void close() { manager.close(); }
}
