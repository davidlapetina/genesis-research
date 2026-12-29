package genesis.learning;

import ai.djl.engine.Engine;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDManager;
import ai.djl.ndarray.types.Shape;
import ai.djl.nn.Activation;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.DataOutputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.BufferedInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Typed graph neighborhood encoder and independently supervised policy heads. */
final class GroundedModel011 implements AutoCloseable {
    private static final int GROUPS = 16, FEATURES = 40, CHANNELS = 3;
    private static final int[] OUTPUTS = {9, 12, 63, 2};
    private static final List<String> OPERATIONS = List.of("CHAIN", "CONGRUENCE", "SYMMETRY", "PAIR", "WITNESS",
        "NORMALIZE", "PREMISE", "THEOREM", "INTRODUCE");
    private static final List<String> LOGICAL = List.of("equality", "implication", "conjunction", "universal", "existential", "relation");
    private static final List<String> TERMS = List.of("variable", "constructor", "application");

    record Example(float[][] graph, int[] labels) {}
    record Validation(double loss, List<Integer> labeled, List<Integer> correct) {}
    private record Node(int kind, int group, int parent, int binder, int child, int index, int depth) {}
    private record Parameter(Shape shape, float[] value, float[] first, float[] second) {}
    private record Batch(NDArray[] input, NDArray[] labels, int[] counts, int size) {}

    private final NDManager manager = NDManager.newBaseManager(ai.djl.Device.cpu(), "PyTorch");
    private final List<Parameter> parameters = new ArrayList<>();
    private final int edgeWidth;
    private final int hiddenWidth;
    private long updates;

    GroundedModel011(int edges, int hidden, int seed) {
        this.edgeWidth = edges;
        this.hiddenWidth = hidden;
        var random = new Random(seed);
        for (int i = 0; i < CHANNELS; i++) matrix(FEATURES, edges, random);
        bias(edges);
        matrix(GROUPS * edges, hidden, random);
        bias(hidden);
        for (var output : OUTPUTS) {
            matrix(hidden, output, random);
            bias(output);
        }
    }

    static int parameterCount(int edge, int hidden) {
        return CHANNELS * FEATURES * edge + edge + GROUPS * edge * hidden + hidden +
            java.util.Arrays.stream(OUTPUTS).sum() * (hidden + 1);
    }

    private void matrix(int rows, int columns, Random random) {
        var shape = new Shape(rows, columns);
        float[] values = new float[Math.toIntExact(shape.size())];
        float bound = (float)Math.sqrt(6.0 / (rows + columns));
        for (int i = 0; i < values.length; i++) values[i] = (2 * random.nextFloat() - 1) * bound;
        parameters.add(new Parameter(shape, values, new float[values.length], new float[values.length]));
    }

    private void bias(int width) {
        parameters.add(new Parameter(new Shape(width), new float[width], new float[width], new float[width]));
    }

    static Example encode(JsonNode step, Map<Integer,JsonNode> library, boolean valueQualified) {
        var nodes = new ArrayList<Node>();
        var focus = step.required("focus");
        var locals = bindings(nodes, focus.path("scope").asInt());
        append(nodes, focus.required("goal"), -1, 0, 0, 0, locals, true);
        int premise = 0;
        for (var fact : focus.required("premises")) {
            append(nodes, fact, -1, 0, 8 + Math.min(premise++, 3), 0, locals, false);
        }
        int pending = 0;
        for (var obligation : step.required("pending")) {
            int group = 12 + Math.min(pending++, 1);
            var pendingLocals = bindings(nodes, obligation.path("scope").asInt());
            append(nodes, obligation.required("goal"), -1, 0, group, 0, pendingLocals, false);
            for (var fact : obligation.required("premises"))
                append(nodes, fact, -1, 1, group, 0, pendingLocals, false);
        }
        int known = 0;
        for (var key : step.required("theorems")) {
            var statement = library.get(key.asInt());
            if (statement == null) throw new IllegalArgumentException("Unresolved theorem input");
            append(nodes, statement, -1, 0, 14 + Math.min(known++, 1), 0, List.of(), false);
        }
        var encoded = new float[CHANNELS][GROUPS * FEATURES];
        int[] counts = new int[GROUPS];
        for (var node : nodes) {
            int g = node.group();
            counts[g]++;
            features(encoded[0], g * FEATURES, node);
            if (node.parent() >= 0) features(encoded[1], g * FEATURES, nodes.get(node.parent()));
            if (node.binder() >= 0) features(encoded[2], g * FEATURES, nodes.get(node.binder()));
        }
        for (var channel : encoded) {
            for (int group = 0; group < GROUPS; group++) {
                float norm = (float)Math.sqrt(Math.max(1, counts[group]));
                for (int i = 0; i < FEATURES; i++) channel[group * FEATURES + i] /= norm;
            }
        }
        int label = OPERATIONS.indexOf(step.path("action").asText());
        int ref = step.path("premise").asInt(-1);
        int operand = operand(step.path("operand"));
        int value = valueQualified && step.path("solved").isBoolean() ? (step.path("solved").asBoolean() ? 1 : 0) : -1;
        return new Example(encoded, new int[] { label, ref >= 0 && ref < 12 ? ref : -1, operand, value });
    }

    private static int operand(JsonNode term) {
        int depth = 0;
        while (term.path("node").asText().equals("constructor") && term.path("ordinal").asInt() == 1) {
            term = term.path("args").path(0);
            depth++;
        }
        if (depth > 8) return -1;
        int base = switch (term.path("node").asText()) {
            case "variable" -> 1 + term.path("index").asInt(-2);
            case "constructor" -> term.path("ordinal").asInt(-1) == 0 ? 0 : -1;
            default -> -1;
        };
        return base >= 0 && base < 7 ? base * 9 + depth : -1;
    }

    private static List<Integer> bindings(List<Node> nodes, int scope) {
        var result = new ArrayList<Integer>();
        for (int i = 0; i < scope; i++) {
            result.add(nodes.size());
            nodes.add(new Node(10, 7, -1, -1, 0, i, 0));
        }
        return result;
    }

    private static void append(List<Node> nodes, JsonNode value, int parent, int child, int group, int depth,
                               List<Integer> bindings, boolean slicedFocus) {
        String logical = value.path("logical").asText();
        String term = value.path("node").asText();
        int tag = logical.isEmpty() ? 6 + TERMS.indexOf(term) : LOGICAL.indexOf(logical);
        if (tag < 0 || logical.isEmpty() && tag < 6) throw new IllegalArgumentException("Unsupported AST node");
        int location = nodes.size();
        if (slicedFocus) group = Math.min(7, location / 6);
        int index = term.equals("variable") ? value.path("index").asInt() : value.path("ordinal").asInt();
        int binder = term.equals("variable") && index < bindings.size() ? bindings.get(index) : -1;
        nodes.add(new Node(tag, group, parent, binder, child, index, depth));
        switch (logical) {
            case "equality" -> {
                append(nodes, value.path("equality").required("left"), location, 0, group, depth + 1, bindings, slicedFocus);
                append(nodes, value.path("equality").required("right"), location, 1, group, depth + 1, bindings, slicedFocus);
            }
            case "implication" -> {
                append(nodes, value.required("premise"), location, 0, group, depth + 1, bindings, slicedFocus);
                append(nodes, value.required("conclusion"), location, 1, group, depth + 1, bindings, slicedFocus);
            }
            case "conjunction" -> {
                append(nodes, value.required("left"), location, 0, group, depth + 1, bindings, slicedFocus);
                append(nodes, value.required("right"), location, 1, group, depth + 1, bindings, slicedFocus);
            }
            case "universal", "existential" -> {
                var nested = new ArrayList<>(bindings);
                nested.add(location);
                append(nodes, value.required("body"), location, 0, group, depth + 1, nested, slicedFocus);
            }
            default -> {
                var args = value.path("args");
                if (!args.isArray()) args = value.path("arguments");
                for (int i = 0; i < args.size(); i++)
                    append(nodes, args.get(i), location, i, group, depth + 1, bindings, slicedFocus);
            }
        }
    }

    private static void features(float[] target, int offset, Node node) {
        target[offset + node.kind()]++;
        target[offset + 11 + Math.min(7, node.index())]++;
        target[offset + 19 + Math.min(3, node.child())]++;
        target[offset + 23 + Math.min(8, node.depth())]++;
        if (node.binder() >= 0) target[offset + 32]++;
        if (node.parent() >= 0) target[offset + 33]++;
    }

    private Batch batch(NDManager sub, List<Example> examples) {
        int rows = examples.size();
        var input = new NDArray[CHANNELS];
        for (int channel = 0; channel < CHANNELS; channel++) {
            float[] values = new float[rows * GROUPS * FEATURES];
            for (int row = 0; row < rows; row++)
                System.arraycopy(examples.get(row).graph()[channel], 0, values, row * GROUPS * FEATURES, GROUPS * FEATURES);
            input[channel] = sub.create(values, new Shape(rows * GROUPS, FEATURES));
        }
        var labels = new NDArray[OUTPUTS.length];
        int[] counts = new int[labels.length];
        for (int head = 0; head < labels.length; head++) {
            var target = new float[OUTPUTS[head] * rows];
            for (int row = 0; row < rows; row++) {
                int label = examples.get(row).labels()[head];
                if (label < 0) continue;
                target[row * OUTPUTS[head] + label] = 1;
                counts[head]++;
            }
            labels[head] = sub.create(target, new Shape(rows, OUTPUTS[head]));
        }
        return new Batch(input, labels, counts, rows);
    }

    private NDArray[] weights(NDManager sub, boolean optimize) {
        var weights = new NDArray[parameters.size()];
        for (int i = 0; i < weights.length; i++) {
            var p = parameters.get(i);
            weights[i] = sub.create(p.value(), p.shape());
            if (optimize) weights[i].setRequiresGradient(true);
        }
        return weights;
    }

    private NDArray[] forward(Batch batch, NDArray[] weights) {
        var graph = batch.input()[0].matMul(weights[0]);
        for (int i = 1; i < CHANNELS; i++) graph = graph.add(batch.input()[i].matMul(weights[i]));
        var merged = Activation.relu(graph.add(weights[3])).reshape(batch.size(), GROUPS * edgeWidth);
        var hidden = Activation.relu(merged.matMul(weights[4]).add(weights[5]));
        var z = new NDArray[OUTPUTS.length];
        for (int head = 0; head < z.length; head++) z[head] = hidden.matMul(weights[6 + head * 2]).add(weights[7 + head * 2]);
        return z;
    }

    private static NDArray objective(Batch batch, NDArray[] output) {
        NDArray total = null;
        for (int head = 0; head < output.length; head++) {
            var loss = output[head].logSoftmax(1).mul(batch.labels()[head]).sum().div(-Math.max(1, batch.counts()[head]));
            total = total == null ? loss : total.add(loss);
        }
        return total;
    }

    float train(List<Example> examples) {
        try (var sub = manager.newSubManager()) {
            var batch = batch(sub, examples);
            var weights = weights(sub, true);
            float value;
            try (var gradient = Engine.getEngine("PyTorch").newGradientCollector()) {
                var loss = objective(batch, forward(batch, weights));
                gradient.backward(loss);
                value = loss.getFloat();
            }
            if (!Float.isFinite(value)) throw new IllegalStateException("Nonfinite grounded fit");
            updates++;
            double a = 1 - Math.pow(.9, updates);
            double b = 1 - Math.pow(.999, updates);
            for (int p = 0; p < parameters.size(); p++) {
                var target = parameters.get(p);
                var gradients = weights[p].getGradient().toFloatArray();
                for (int i = 0; i < gradients.length; i++) {
                    float g = gradients[i];
                    target.first()[i] = .9f * target.first()[i] + .1f * g;
                    target.second()[i] = .999f * target.second()[i] + .001f * g * g;
                    target.value()[i] -= (float)(.0007 * (target.first()[i] / a) / (Math.sqrt(target.second()[i] / b) + 1e-8));
                }
            }
            return value;
        }
    }

    Validation validate(List<Example> examples) {
        int[] counts = new int[OUTPUTS.length];
        int[] correct = new int[OUTPUTS.length];
        double loss = 0;
        for (int offset = 0; offset < examples.size(); offset += 64) {
            var slice = examples.subList(offset, Math.min(offset + 64, examples.size()));
            try (var sub = manager.newSubManager()) {
                var batch = batch(sub, slice);
                var outputs = forward(batch, weights(sub, false));
                loss += objective(batch, outputs).getFloat() * slice.size();
                for (int head = 0; head < outputs.length; head++) {
                    var guessed = outputs[head].argMax(1).toLongArray();
                    for (int i = 0; i < guessed.length; i++) {
                        int label = slice.get(i).labels()[head];
                        if (label < 0) continue;
                        counts[head]++;
                        if (label == guessed[i]) correct[head]++;
                    }
                }
            }
        }
        return new Validation(loss / examples.size(), java.util.Arrays.stream(counts).boxed().toList(),
            java.util.Arrays.stream(correct).boxed().toList());
    }

    void save(Path path) throws Exception {
        try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(path)))) {
            out.writeInt(edgeWidth);
            out.writeInt(hiddenWidth);
            out.writeLong(updates);
            for (var param : parameters)
                for (var vector : List.of(param.value(), param.first(), param.second()))
                    for (float value : vector) out.writeFloat(value);
        }
    }

    void load(Path path) throws Exception {
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            Data.require(in.readInt() == edgeWidth && in.readInt() == hiddenWidth, "Grounded checkpoint shape changed");
            updates = in.readLong();
            for (var parameter : parameters)
                for (var vector : List.of(parameter.value(), parameter.first(), parameter.second()))
                    for (int i = 0; i < vector.length; i++) {
                        vector[i] = in.readFloat();
                        Data.require(Float.isFinite(vector[i]), "Nonfinite grounded checkpoint");
                    }
            Data.require(in.read() == -1, "Trailing bytes in grounded checkpoint");
        }
    }

    float[][] predict(Example example) {
        try (var sub = manager.newSubManager()) {
            var outputs = forward(batch(sub, List.of(example)), weights(sub, false));
            var result = new float[outputs.length][];
            for (int i = 0; i < outputs.length; i++) result[i] = outputs[i].toFloatArray();
            return result;
        }
    }

    @Override public void close() { manager.close(); }
}
