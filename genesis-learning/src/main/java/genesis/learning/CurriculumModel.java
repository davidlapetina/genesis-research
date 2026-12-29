package genesis.learning;

import ai.djl.Device;
import ai.djl.engine.Engine;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDArrays;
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
import java.util.List;
import java.util.Random;

/** Small relational scorer for proof actions. It consumes only the public proof-state graph. */
final class CurriculumModel implements AutoCloseable {
    private static final int WIDTH = 32;
    private static final int NODE_WIDTH = 48;
    private static final int EDGE_CHANNELS = 4;
    private static final float RATE = 0.0015f;
    private final NDManager manager;
    private final List<Parameter> p = new ArrayList<>();
    private final boolean neural;
    private long updates;

    record Parameter(Shape shape, float[] weights, float[] first, float[] second) {}
    record Input(int nodes, float[] kind, float[] neighborhoods, int[] roots, float[] action, boolean[] mask,
                 int root, int current, int goal) {
        int count() { return roots.length; }
    }
    record Example(Input input, int[] verified, int[] unresolved) {}

    CurriculumModel(boolean neural, int seed, Device device) {
        this.neural = neural;
        manager = NDManager.newBaseManager(device, "PyTorch");
        var rng = new Random(seed);
        if (!neural) add(rng, 8, 1);
        else {
            add(rng, NODE_WIDTH, WIDTH);
            add(rng, WIDTH * (EDGE_CHANNELS + 1), WIDTH);
            add(rng, WIDTH * (EDGE_CHANNELS + 1), WIDTH);
            add(rng, 3 * WIDTH + 8, 48);
            add(rng, 48, 1);
        }
    }

    private void add(Random seeded, int in, int out) {
        float[] w = new float[in * out];
        float bound = (float) Math.sqrt(6.0 / (in + out));
        for (int i = 0; i < w.length; i++) w[i] = (2 * seeded.nextFloat() - 1) * bound;
        p.add(new Parameter(new Shape(in, out), w, new float[w.length], new float[w.length]));
        p.add(new Parameter(new Shape(out), new float[out], new float[out], new float[out]));
    }

    int parameters() { return p.stream().mapToInt(v -> v.weights().length).sum(); }
    long updates() { return updates; }

    static Input encode(JsonNode state) throws IOException {
        int n = state.required("nodes").size();
        int a = state.required("actionRoots").size();
        Data.require(n >= 1 && n <= 256 && a >= 1 && a <= 12, "Invalid typed graph shape");
        float[] nodes = new float[n * NODE_WIDTH];
        for (int i = 0; i < n; i++) {
            int type = state.required("nodes").get(i).asInt(-1);
            Data.require(type >= 0 && type < 18, "Invalid node role");
            nodes[i * NODE_WIDTH + type] = 1;
        }
        int root = validIndex(state, "root", n), current = validIndex(state, "current", n), goal = validIndex(state, "goal", n);
        nodes[root * NODE_WIDTH + 18] = 1;
        nodes[current * NODE_WIDTH + 19] = 1;
        nodes[goal * NODE_WIDTH + 20] = 1;
        float[] matrix = new float[EDGE_CHANNELS * n * n];
        for (var edge : state.required("edges")) {
            int i = validIndex(edge, "source", n), j = validIndex(edge, "target", n);
            int kind = edge.required("role").asInt(-1);
            Data.require(kind >= 0 && kind < 16, "Invalid edge role");
            nodes[i * NODE_WIDTH + 21 + kind] += 0.25f;
            nodes[j * NODE_WIDTH + 37 + kind % 11] += 0.25f;
            int channel = kind >= 13 ? 0 : kind == 4 || kind == 9 || kind == 3 ? 1 : 2;
            float weight = kind >= 13 ? 1f / (kind - 12) : 1f;
            matrix[(channel * n + i)*n + j] += weight;
            matrix[(3*n + j)*n + i] += weight;
        }
        for (int row = 0; row < EDGE_CHANNELS * n; row++) {
            float weight = 0;
            for (int j = 0; j < n; j++) weight += matrix[row * n + j];
            if (weight > 1) for (int j = 0; j < n; j++) matrix[row * n + j] /= weight;
        }
        int[] roots = new int[a];
        float[] features = new float[a*8];
        boolean[] mask = new boolean[a];
        boolean any = false;
        for (int i = 0; i < a; i++) {
            roots[i] = state.required("actionRoots").get(i).asInt(-1);
            Data.require(roots[i] >= 0 && roots[i] < n, "Invalid action node");
            mask[i] = state.required("mask").get(i).asBoolean(false);
            any |= mask[i];
            var values = state.required("actionFeatures").get(i);
            Data.require(values.size() == 8, "Unexpected proof-action feature width");
            for (int j = 0; j < 8; j++) {
                features[i*8+j] = (float) values.get(j).asDouble(Double.NaN);
                Data.require(Float.isFinite(features[i*8+j]), "Nonfinite input");
            }
        }
        Data.require(any, "No admissible proof action");
        return new Input(n, nodes, matrix, roots, features, mask, root, current, goal);
    }

    private static int validIndex(JsonNode node, String name, int n) throws IOException {
        int i = node.required(name).asInt(-1);
        Data.require(i >= 0 && i < n, "Graph edge or root out of range");
        return i;
    }

    private NDArray[] tensors(NDManager scope, boolean train) {
        var result = new NDArray[p.size()];
        for (int i = 0; i < p.size(); i++) {
            result[i] = scope.create(p.get(i).weights(), p.get(i).shape());
            if (train) result[i].setRequiresGradient(true);
        }
        return result;
    }

    private static NDArray affine(NDArray x, NDArray[] weights, int i) {
        return x.matMul(weights[i]).add(weights[i+1]);
    }

    private NDArray forward(NDManager scope, Input input, NDArray[] weights) {
        NDArray features = scope.create(input.action(), new Shape(input.count(), 8));
        NDArray values;
        if (neural) {
            var n = input.nodes();
            var neighbors = scope.create(input.neighborhoods(), new Shape(EDGE_CHANNELS * n, n));
            var h = Activation.relu(affine(scope.create(input.kind(), new Shape(n, NODE_WIDTH)), weights, 0));
            for (int layer = 2; layer <= 4; layer += 2) {
                var messages = neighbors.matMul(h).reshape(EDGE_CHANNELS, n, WIDTH)
                    .transpose(1,0,2).reshape(n, EDGE_CHANNELS * WIDTH);
                h = Activation.relu(affine(h.concat(messages,1), weights, layer).add(h));
            }
            var action = Policy.rows(h, input.roots());
            var current = Policy.rows(h, new int[] {input.current()}).broadcast(input.count(), WIDTH);
            var goal = Policy.rows(h, new int[] {input.goal()}).broadcast(input.count(), WIDTH);
            values = affine(Activation.relu(affine(action.concat(current,1).concat(goal,1).concat(features,1),
                weights, 6)), weights, 8).reshape(input.count());
        } else values = affine(features, weights, 0).reshape(input.count());
        float[] excluded = new float[input.count()];
        java.util.Arrays.fill(excluded, Float.NEGATIVE_INFINITY);
        return NDArrays.where(scope.create(input.mask()), values, scope.create(excluded));
    }

    int choose(Input input) {
        try (var scope = manager.newSubManager()) {
            float[] values = forward(scope,input,tensors(scope,false)).toFloatArray();
            int winner = -1;
            for (int i = 0; i < values.length; i++) {
                if (input.mask()[i] && Float.isFinite(values[i]) && (winner < 0 || values[i] > values[winner])) winner = i;
            }
            if (winner < 0) throw new IllegalStateException("No finite admissible prediction");
            return winner;
        }
    }

    private static NDArray scores(NDArray prediction, int[] indices) {
        return Policy.rows(prediction.reshape(prediction.size(), 1), indices).reshape(indices.length);
    }

    float learn(Example example, boolean update) {
        try (var scope = manager.newSubManager()) {
            NDArray[] weights = tensors(scope, update);
            float value;
            try (var gradient = Engine.getEngine("PyTorch").newGradientCollector()) {
                var output = forward(scope, example.input(), weights);
                var yes = scores(output, example.verified()).expandDims(1);
                var no = scores(output, example.unresolved()).expandDims(0);
                var loss = Activation.softPlus(no.sub(yes)).mean();
                value = loss.getFloat();
                if (update) gradient.backward(loss);
            }
            if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite curriculum loss");
            if (update) {
                updates++;
                double rate = RATE * Math.sqrt(1 - Math.pow(0.999, updates)) / (1 - Math.pow(0.9, updates));
                for (int k = 0; k < weights.length; k++) {
                    var v = p.get(k);
                    float[] gradients = weights[k].getGradient().toFloatArray();
                    for (int i = 0; i < gradients.length; i++) {
                        float g = Math.max(-3, Math.min(3, gradients[i]));
                        v.first()[i] = .9f*v.first()[i]+.1f*g;
                        v.second()[i] = .999f*v.second()[i]+.001f*g*g;
                        v.weights()[i] -= (float) (rate * v.first()[i] / (Math.sqrt(v.second()[i])+1e-8));
                    }
                }
            }
            return value;
        }
    }

    void save(Path path) throws IOException {
        Path pending = path.resolveSibling(path.getFileName() + ".pending");
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(pending)))) {
            out.writeUTF("genesis-proof-curriculum-1");
            out.writeBoolean(neural);
            out.writeLong(updates);
            for (var v : p) for (float[] buffer : List.of(v.weights(),v.first(),v.second())) for (float x : buffer) out.writeFloat(x);
        }
        try (var channel = FileChannel.open(pending, StandardOpenOption.WRITE)) { channel.force(true); }
        Files.move(pending,path,StandardCopyOption.ATOMIC_MOVE);
    }

    void load(Path path) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            Data.require(in.readUTF().equals("genesis-proof-curriculum-1") && in.readBoolean() == neural, "Wrong curriculum model");
            updates = in.readLong();
            Data.require(updates >= 0, "Invalid optimizer step");
            for (var v : p) for (float[] buffer : List.of(v.weights(),v.first(),v.second())) for (int i = 0; i < buffer.length; i++) {
                buffer[i] = in.readFloat();
                Data.require(Float.isFinite(buffer[i]), "Nonfinite curriculum parameter");
            }
            Data.require(in.read() == -1, "Excess checkpoint bytes");
        }
    }

    @Override public void close() { manager.close(); }
}
