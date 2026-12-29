package genesis.learning;

import ai.djl.engine.Engine;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDManager;
import ai.djl.ndarray.types.DataType;
import ai.djl.ndarray.types.Shape;
import ai.djl.nn.Activation;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Decoder-only multi-head causal transformer. All trainable tensors start from the registered seed. */
final class Transformer012 implements AutoCloseable {
    static final int CAP = 192;
    private static final int FORMAT = 12001;
    private static final int HEADS = 4;
    record Example(int[] sequence, int proofStart, String environment, String mechanism, int level, String id) {}
    record Validation(double proofLoss, int proofTokens, int proofCorrect, int statementTokens, int statementCorrect) {}
    record Episode(Example trace, int[] allowedTokens, float advantage) {}
    record MaskedEpisode(Example trace, List<int[]> allowedAtStep, float advantage) {}
    private record Param(Shape shape, float[] value, float[] first, float[] second) {}
    private record Batch(NDArray input, NDArray mask, NDArray targets, NDArray weight, int rows, int length) {}

    private final NDManager manager = NDManager.newBaseManager(ai.djl.Device.cpu(), "PyTorch");
    private final ArrayList<Param> parameters = new ArrayList<>();
    private final int vocabulary, width, layers;
    private long updates;

    Transformer012(int vocabulary, int width, int layers, long seed) {
        this.vocabulary = vocabulary;
        this.width = width;
        this.layers = layers;
        var rng = new Random(seed);
        add(vocabulary, width, rng);
        add(CAP, width, rng);
        for (int i = 0; i < layers; i++) {
            add(width, width * 3, rng);
            add(width, width, rng);
            add(width, width * 4, rng);
            add(width * 4, width, rng);
        }
        add(width, vocabulary, rng);
    }

    private void add(int rows, int columns, Random rng) {
        var shape = new Shape(rows, columns);
        float[] value = new float[Math.toIntExact(shape.size())];
        float bound = (float)Math.sqrt(6.0 / (rows + columns));
        for (int i = 0; i < value.length; i++) value[i] = (2 * rng.nextFloat() - 1) * bound;
        parameters.add(new Param(shape, value, new float[value.length], new float[value.length]));
    }

    int count() { return parameters.stream().mapToInt(p -> p.value().length).sum(); }
    long updates() { return updates; }

    private NDArray[] tensors(NDManager sub, boolean optimize) {
        var result = new NDArray[parameters.size()];
        for (int i = 0; i < result.length; i++) {
            var p = parameters.get(i);
            result[i] = sub.create(p.value(), p.shape());
            if (optimize) result[i].setRequiresGradient(true);
        }
        return result;
    }

    private Batch batch(NDManager sub, List<Example> samples, boolean training) {
        return batch(sub, samples, training, .25f);
    }

    private Batch batch(NDManager sub, List<Example> samples, boolean training, float contextWeight) {
        int rows = samples.size();
        int length = samples.stream().mapToInt(e -> e.sequence().length - (training ? 1 : 0)).max().orElseThrow();
        if (length < 1 || length > CAP) throw new IllegalArgumentException("Sequence out of range");
        var tokens = new int[rows * length];
        var targets = new int[tokens.length];
        var weights = new float[tokens.length];
        var mask = new float[length * length];
        for (int q = 0; q < length; q++)
            for (int k = q + 1; k < length; k++) mask[q * length + k] = -10_000;
        for (int i = 0; i < rows; i++) {
            var row = samples.get(i);
            int size = row.sequence().length - (training ? 1 : 0);
            System.arraycopy(row.sequence(), 0, tokens, i * length, size);
            if (!training) continue;
            for (int j = 0; j < size; j++) {
                targets[i * length + j] = row.sequence()[j + 1];
                weights[i * length + j] = j + 1 >= row.proofStart() ? 1f : contextWeight;
            }
        }
        return new Batch(sub.create(tokens, new Shape(rows * length)), sub.create(mask, new Shape(1, length, length)),
            sub.create(targets, new Shape(rows * length)).oneHot(vocabulary, DataType.FLOAT32),
            sub.create(weights, new Shape(rows * length)), rows, length);
    }

    private static NDArray normalize(NDArray values) {
        return values.div(values.square().mean(new int[]{-1}, true).add(1e-5).sqrt());
    }

    private NDArray heads(NDArray v, int batch, int length) {
        return v.reshape(batch, length, HEADS, width / HEADS).transpose(0, 2, 1, 3)
            .reshape(batch * HEADS, length, width / HEADS);
    }

    private NDArray logits(Batch batch, NDArray[] weights) {
        int batchSize = batch.rows();
        int n = batch.length();
        var positions = weights[1].get("0:" + n);
        positions.attach(batch.input().getManager());
        var embeddings = weights[0].get(batch.input());
        embeddings.attach(batch.input().getManager());
        var x = embeddings.reshape(batchSize, n, width).add(positions).reshape(batchSize * n, width);
        for (int i = 0; i < layers; i++) {
            int p = 2 + i * 4;
            var qkv = normalize(x).matMul(weights[p]).split(3, 1);
            var q = heads(qkv.get(0), batchSize, n);
            var k = heads(qkv.get(1), batchSize, n);
            var v = heads(qkv.get(2), batchSize, n);
            var attention = q.batchMatMul(k.transpose(0, 2, 1)).mul((float)(1 / Math.sqrt(width / HEADS)))
                .add(batch.mask()).softmax(2).batchMatMul(v)
                .reshape(batchSize, HEADS, n, width / HEADS).transpose(0, 2, 1, 3).reshape(batchSize * n, width);
            x = x.add(attention.matMul(weights[p + 1]));
            x = x.add(Activation.gelu(normalize(x).matMul(weights[p + 2])).matMul(weights[p + 3]));
        }
        return normalize(x).matMul(weights[weights.length - 1]);
    }

    float train(List<Example> examples) {
        return train(examples, .25f);
    }

    float trainProofTargets(List<Example> examples) {
        return train(examples, 0f);
    }

    private float train(List<Example> examples, float contextWeight) {
        try (var sub = manager.newSubManager()) {
            var b = batch(sub, examples, true, contextWeight);
            var weights = tensors(sub, true);
            float value;
            try (var gradient = Engine.getEngine("PyTorch").newGradientCollector()) {
                var likelihood = logits(b, weights).logSoftmax(1).mul(b.targets()).sum(new int[]{1});
                var loss = likelihood.mul(b.weight()).sum().neg().div(b.weight().sum());
                gradient.backward(loss);
                value = loss.getFloat();
            }
            if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite transformer loss before update " + (updates + 1));
            update(weights, .00035);
            return value;
        }
    }

    /**
     * One on-policy update. Use the same lexical mask and sampling temperature as the rollout.
     * The caller must independently verify rewards and ensure these examples came from these weights.
     */
    float policyGradient(List<Episode> episodes, double temperature) {
        return maskedPolicyGradient(episodes.stream().map(episode -> new MaskedEpisode(episode.trace(),
            java.util.Collections.nCopies(episode.trace().sequence().length - episode.trace().proofStart(), episode.allowedTokens()),
            episode.advantage())).toList(), temperature);
    }

    float maskedPolicyGradient(List<MaskedEpisode> episodes, double temperature) {
        if (episodes.isEmpty() || !(temperature > 0) || !Double.isFinite(temperature))
            throw new IllegalArgumentException("Invalid on-policy batch");
        try (var sub = manager.newSubManager()) {
            var samples = episodes.stream().map(MaskedEpisode::trace).toList();
            var b = batch(sub, samples, true);
            var weights = tensors(sub, true);
            var mask = new float[b.rows() * b.length() * vocabulary];
            var reinforce = new float[b.rows() * b.length()];
            for (int i = 0; i < episodes.size(); i++) {
                var episode = episodes.get(i);
                var row = episode.trace();
                int actions = row.sequence().length - row.proofStart();
                if (!Float.isFinite(episode.advantage()) || actions <= 0 || episode.allowedAtStep().size() != actions)
                    throw new IllegalArgumentException("Invalid rollout");
                for (int j = 0; j < b.length(); j++) {
                    if (j + 1 < row.proofStart() || j + 1 >= row.sequence().length) continue;
                    int slot = i * b.length() + j;
                    java.util.Arrays.fill(mask, slot * vocabulary, (slot + 1) * vocabulary, -10_000);
                    for (int allowed : episode.allowedAtStep().get(j + 1 - row.proofStart())) mask[slot * vocabulary + allowed] = 0;
                    if (mask[slot * vocabulary + row.sequence()[j + 1]] != 0)
                        throw new IllegalArgumentException("Off-mask rollout token");
                    reinforce[slot] = episode.advantage() / actions;
                }
            }
            float value;
            try (var gradient = Engine.getEngine("PyTorch").newGradientCollector()) {
                var allowed = sub.create(mask, new Shape(b.rows() * b.length(), vocabulary));
                var logp = logits(b, weights).div(temperature).add(allowed).logSoftmax(1)
                    .mul(b.targets()).sum(new int[]{1});
                var loss = logp.mul(sub.create(reinforce)).sum().div(-episodes.size());
                gradient.backward(loss);
                value = loss.getFloat();
            }
            if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite policy gradient loss");
            update(weights, .00005);
            return value;
        }
    }

    private void update(NDArray[] weights, double rate) {
        updates++;
        double a = 1 - Math.pow(.9, updates);
        double b = 1 - Math.pow(.999, updates);
        for (int p = 0; p < parameters.size(); p++) {
            var parameter = parameters.get(p);
            var gradient = weights[p].getGradient().toFloatArray();
            for (int i = 0; i < gradient.length; i++) {
                float g = Math.max(-1f, Math.min(1f, gradient[i]));
                parameter.first()[i] = .9f * parameter.first()[i] + .1f * g;
                parameter.second()[i] = .999f * parameter.second()[i] + .001f * g * g;
                parameter.value()[i] -= (float)(rate * (parameter.first()[i] / a) /
                    (Math.sqrt(parameter.second()[i] / b) + 1e-8));
            }
        }
    }

    Validation validation(List<Example> examples) {
        int pt = 0, pc = 0, st = 0, sc = 0;
        double loss = 0;
        for (int offset = 0; offset < examples.size(); offset += 4) {
            var rows = examples.subList(offset, Math.min(offset + 4, examples.size()));
            try (var sub = manager.newSubManager()) {
                var b = batch(sub, rows, true);
                var out = logits(b, tensors(sub, false));
                var prediction = out.argMax(1).toLongArray();
                var logs = out.logSoftmax(1).mul(b.targets()).sum(new int[]{1}).toFloatArray();
                for (int i = 0; i < rows.size(); i++) {
                    var row = rows.get(i);
                    for (int j = 1; j < row.sequence().length; j++) {
                        int index = i * b.length() + j - 1;
                        boolean correct = prediction[index] == row.sequence()[j];
                        if (j >= row.proofStart()) {
                            pt++;
                            if (correct) pc++;
                            loss -= logs[index];
                        } else {
                            st++;
                            if (correct) sc++;
                        }
                    }
                }
            }
        }
        return new Validation(loss / Math.max(1, pt), pt, pc, st, sc);
    }

    float[] next(int[] prefix) {
        var row = new Example(prefix, prefix.length, "", "", 0, "");
        try (var sub = manager.newSubManager()) {
            var b = batch(sub, List.of(row), false);
            return logits(b, tensors(sub, false)).get((long)prefix.length - 1).toFloatArray();
        }
    }

    final class Prediction implements AutoCloseable {
        private final NDManager owner = manager.newSubManager();
        private final NDArray[] frozen = tensors(owner, false);

        float[] next(int[] prefix) {
            var row = new Example(prefix, prefix.length, "", "", 0, "");
            try (var sub = owner.newSubManager()) {
                var b = batch(sub, List.of(row), false);
                var output = logits(b, frozen);
                return output.get((long)prefix.length - 1).toFloatArray();
            }
        }

        @Override public void close() { owner.close(); }
    }

    Prediction prediction() { return new Prediction(); }

    void save(Path path) throws Exception {
        var temp = Files.createTempFile(path.getParent(), "weights-", ".tmp");
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
            out.writeInt(FORMAT);
            out.writeInt(vocabulary);
            out.writeInt(width);
            out.writeInt(layers);
            out.writeLong(updates);
            for (var param : parameters)
                for (var values : List.of(param.value(), param.first(), param.second()))
                    for (float value : values) out.writeFloat(value);
        }
        Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE);
    }

    void load(Path path) throws Exception {
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            Data.require(in.readInt() == FORMAT && in.readInt() == vocabulary && in.readInt() == width && in.readInt() == layers,
                "Incompatible transformer checkpoint");
            updates = in.readLong();
            for (var param : parameters)
                for (var values : List.of(param.value(), param.first(), param.second()))
                    for (int i = 0; i < values.length; i++) {
                        values[i] = in.readFloat();
                        Data.require(Float.isFinite(values[i]), "Nonfinite checkpoint");
                    }
            Data.require(in.read() == -1, "Trailing checkpoint data");
        }
    }

    @Override public void close() { manager.close(); }
}
