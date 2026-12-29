package genesis.learning;

import ai.djl.Device;
import ai.djl.engine.Engine;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDArrays;
import ai.djl.ndarray.NDManager;
import ai.djl.ndarray.types.DataType;
import ai.djl.ndarray.types.Shape;
import ai.djl.ndarray.types.SparseFormat;
import ai.djl.nn.Activation;
import ai.djl.nn.convolutional.Conv1d;
import ai.djl.nn.core.Embedding;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

final class Policy implements AutoCloseable {
    enum Architecture { LINEAR, MLP, REFERENCE, TYPED }
    static final double LEARNING_RATE = 0.002;
    static final double WEIGHT_DECAY = 0.01;

    record Prediction(float[] scores, float[] auxiliary, float value, int selected,
                      long inferenceNanos, long rankingNanos) {}
    record Forward(NDArray scores, NDArray auxiliary, NDArray value) {}
    record Parameter(Shape shape, float[] weights, float[] first, float[] second) {}

    private final NDManager manager;
    private final List<Parameter> parameters = new ArrayList<>();
    final Architecture architecture;
    final Device device;
    long updates;

    Policy(Architecture architecture, int seed, Device device) {
        this.architecture = architecture;
        this.device = device;
        manager = NDManager.newBaseManager(device, "PyTorch");
        var random = new Random(seed);
        switch (architecture) {
            case REFERENCE -> {
                for (int i = 0; i < 2; i++) {
                    add(random, 1, new Shape(2048, 24), 24);
                    add(random, 1.0 / Math.sqrt(72), new Shape(48, 24, 3), 0);
                    add(random, 1.0 / Math.sqrt(72), new Shape(48), 0);
                }
                addLinear(random, 198, 80);
                addLinear(random, 80, 80);
                addLinear(random, 80, 6);
                addLinear(random, 179, 32);
                addLinear(random, 32, 1);
            }
            case LINEAR -> addLinear(random, 8, 7);
            case MLP -> {
                addLinear(random, 8, 16);
                addLinear(random, 16, 7);
            }
            case TYPED -> {
                addLinear(random, 20, 24);
                addLinear(random, 24, 7);
            }
        }
    }

    private void addLinear(Random random, int inputs, int outputs) {
        double bound = 1.0 / Math.sqrt(inputs);
        add(random, bound, new Shape(outputs, inputs), 0);
        add(random, bound, new Shape(outputs), 0);
    }

    private void add(Random random, double bound, Shape shape, int padding) {
        int size = Math.toIntExact(shape.size());
        var weights = new float[size];
        for (int i = padding; i < weights.length; i++) {
            double sample = padding > 0 ? random.nextGaussian() : (2 * random.nextDouble() - 1) * bound;
            weights[i] = (float) sample;
        }
        parameters.add(new Parameter(shape, weights, new float[size], new float[size]));
    }

    int parameterCount() { return parameters.stream().mapToInt(p -> p.weights().length).sum(); }
    List<List<Long>> dimensions() {
        return parameters.stream().map(p -> Arrays.stream(p.shape().getShape()).boxed().toList()).toList();
    }

    private NDArray[] tensors(NDManager scope, boolean training) {
        var tensors = new NDArray[parameters.size()];
        for (int i = 0; i < parameters.size(); i++) {
            Parameter p = parameters.get(i);
            tensors[i] = scope.create(p.weights(), p.shape());
            if (training) tensors[i].setRequiresGradient(true);
        }
        return tensors;
    }

    private static NDArray encode(NDArray tokens, NDArray[] p, int offset) {
        NDArray mask = tokens.neq(0).expandDims(1);
        NDArray tiled = Embedding.embedding(tokens, p[offset], SparseFormat.DENSE).singletonOrThrow().transpose(0, 2, 1);
        NDArray signal = Activation.gelu(Conv1d.conv1d(tiled, p[offset + 1], p[offset + 2],
            new Shape(1), new Shape(1)).singletonOrThrow());
        NDArray mean = signal.mul(mask.toType(DataType.FLOAT32, false)).sum(new int[]{2})
            .div(mask.sum(new int[]{2}).maximum(1));
        NDArray peak = signal.add(mask.logicalNot().toType(DataType.FLOAT32, false).mul(-1.0e4f)).max(new int[]{2});
        peak = peak.mul(mask.sum(new int[]{2}).gt(0).toType(DataType.FLOAT32, false));
        return mean.concat(peak, 1);
    }

    private static NDArray linear(NDArray x, NDArray[] p, int offset) {
        return x.matMul(p[offset].transpose()).add(p[offset + 1]);
    }

    static NDArray rows(NDArray array, int[] indices) {
        long columns = array.getShape().get(1);
        var index = array.getManager().create(Arrays.stream(indices).asLongStream().toArray())
            .reshape(indices.length, 1).broadcast(indices.length, columns);
        return array.gather(index, 0);
    }

    private Forward forward(NDManager scope, Encoding.Input x, NDArray[] p) {
        NDArray raw;
        NDArray value;
        if (architecture == Architecture.REFERENCE) {
            var action = encode(scope.create(x.actions(), new Shape(x.count(), Encoding.ACTION_LENGTH)), p, 0);
            var context = encode(scope.create(x.context(), new Shape(1, Encoding.CONTEXT_LENGTH)), p, 3);
            var state = scope.create(x.state(), new Shape(1, 3));
            var structure = scope.create(x.structure(), new Shape(x.count(), 3));
            var hidden = action.concat(context.broadcast(x.count(), 96), 1)
                .concat(structure, 1).concat(state.broadcast(x.count(), 3), 1);
            hidden = Activation.gelu(linear(Activation.gelu(linear(hidden, p, 6)), p, 8));
            raw = linear(hidden, p, 10);
            var pooled = rows(hidden, x.legal()).mean(new int[]{0}, true);
            value = linear(Activation.gelu(linear(context.concat(pooled, 1).concat(state, 1), p, 12)), p, 14).reshape();
        } else {
            var features = architecture == Architecture.TYPED
                ? scope.create(x.typed(), new Shape(x.count(), 20)) : scope.create(x.simple(), new Shape(x.count(), 8));
            raw = architecture == Architecture.LINEAR ? linear(features, p, 0)
                : linear(Activation.gelu(linear(features, p, 0)), p, 2);
            value = rows(raw.get(":, 6:7"), x.legal()).mean();
        }
        var allowed = new boolean[x.count()];
        for (int i : x.legal()) allowed[i] = true;
        var excluded = new float[x.count()];
        Arrays.fill(excluded, Float.NEGATIVE_INFINITY);
        NDArray scores = NDArrays.where(scope.create(allowed), raw.get(":, 0"), scope.create(excluded));
        return new Forward(scores, raw.get(":, 1:6"), value);
    }

    Prediction predict(Encoding.Input input) {
        try (var scope = manager.newSubManager()) {
            long start = System.nanoTime();
            var out = forward(scope, input, tensors(scope, false));
            var scores = out.scores().toFloatArray();
            var auxiliary = out.auxiliary().toFloatArray();
            float value = out.value().getFloat();
            long inference = System.nanoTime() - start;
            start = System.nanoTime();
            int winner = input.legal()[0];
            for (int i : input.legal()) if (scores[i] > scores[winner]) winner = i;
            return new Prediction(scores, auxiliary, value, winner, inference, System.nanoTime() - start);
        }
    }

    float learn(Encoding.Input input, Objectives.Target target, boolean training) {
        try (var scope = manager.newSubManager()) {
            NDArray[] weights = tensors(scope, training);
            if (!training) return Objectives.loss(scope, forward(scope, input, weights), target).getFloat();
            float loss;
            try (var gradients = Engine.getEngine("PyTorch").newGradientCollector()) {
                var computed = Objectives.loss(scope, forward(scope, input, weights), target);
                loss = computed.getFloat();
                gradients.backward(computed);
            }
            updates++;
            double rate = LEARNING_RATE * Math.sqrt(1 - Math.pow(0.999, updates)) / (1 - Math.pow(0.9, updates));
            for (int i = 0; i < weights.length; i++) {
                Parameter p = parameters.get(i);
                float[] g = weights[i].getGradient().toFloatArray();
                for (int j = 0; j < g.length; j++) {
                    if (architecture == Architecture.REFERENCE && (i == 0 || i == 3) && j < 24) continue;
                    p.first()[j] = 0.9f * p.first()[j] + 0.1f * g[j];
                    p.second()[j] = 0.999f * p.second()[j] + 0.001f * g[j] * g[j];
                    p.weights()[j] = (float) (p.weights()[j] * (1 - LEARNING_RATE * WEIGHT_DECAY)
                        - rate * p.first()[j] / (Math.sqrt(p.second()[j]) + 1e-8 * Math.sqrt(1 - Math.pow(0.999, updates))));
                }
            }
            return loss;
        }
    }

    void save(Path path) throws IOException {
        try (var stream = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(path)))) {
            stream.writeInt(1);
            stream.writeUTF(architecture.name());
            stream.writeLong(updates);
            for (Parameter p : parameters) {
                for (float[] values : List.of(p.weights(), p.first(), p.second()))
                    for (float value : values) stream.writeFloat(value);
            }
        }
    }

    void resetOptimizer() {
        updates = 0;
        for (Parameter p : parameters) {
            Arrays.fill(p.first(), 0f);
            Arrays.fill(p.second(), 0f);
        }
    }

    void load(Path path, boolean historical) throws IOException {
        try (var stream = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            if (!historical) {
                Data.require(stream.readInt() == 1 && stream.readUTF().equals(architecture.name()), "Incompatible parameter file");
                updates = stream.readLong();
                Data.require(updates >= 0, "Invalid optimizer step");
            }
            for (Parameter p : parameters) {
                for (float[] target : historical ? List.of(p.weights()) : List.of(p.weights(), p.first(), p.second())) {
                    for (int i = 0; i < target.length; i++) {
                        target[i] = stream.readFloat();
                        Data.require(Float.isFinite(target[i]), "Nonfinite parameter");
                    }
                }
            }
            Data.require(stream.read() == -1, "Excess data in parameter file");
        }
    }

    @Override public void close() { manager.close(); }
}
