package genesis.learning;

import ai.djl.Device;
import ai.djl.engine.Engine;
import ai.djl.ndarray.NDArray;
import ai.djl.ndarray.NDManager;
import ai.djl.ndarray.types.Shape;
import ai.djl.nn.Activation;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/** Goal-conditioned autoregressive token model, inspired by Polu and Sutskever (2020).
 * A closed typed parser in the core supplies prefix features and the admissible token mask. */
public final class ProofModel09 implements AutoCloseable {
    private static final int HIDDEN = 96;
    private static final int BATCH = 64;
    private static final int EPOCHS = 16;
    private static final int SEED = 90523;
    private static final int FORMAT = 0x47503039;
    private final NDManager manager = NDManager.newBaseManager(Device.cpu(), "PyTorch");
    private final int input;
    private final int output;
    private final List<Parameter> parameters = new ArrayList<>();
    private long updates;
    private final double decay;
    private final double learningRate;

    record Example(int[] features, int[] legal, int target) {}
    record Parameter(Shape shape, float[] value, float[] first, float[] second) {}
    record Epoch(int epoch, long updates, double trainLoss, double validationLoss, String checkpoint) {}

    private ProofModel09(int input, int output) {
        this(input, output, SEED, 0);
    }

    ProofModel09(int input, int output, int seed, double decay) {
        this(input, output, seed, decay, 0.002);
    }

    ProofModel09(int input, int output, int seed, double decay, double learningRate) {
        this.input = input;
        this.output = output;
        this.decay = decay;
        this.learningRate = learningRate;
        var random = new Random(seed);
        addMatrix(input, HIDDEN, random);
        add(new Shape(HIDDEN));
        addMatrix(HIDDEN, output, random);
        add(new Shape(output));
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !List.of("fit", "benchmark").contains(args[0])) {
            throw new IllegalArgumentException("Usage: genesis.learning.ProofModel09 fit|benchmark RUN");
        }
        Path run = Path.of(args[1]);
        var gate = Data.JSON.readTree(run.resolve("gate.json").toFile());
        Data.require(gate.required("developmentEligible").asBoolean(), "Development training gate is closed");
        var registration = Data.JSON.readTree(run.resolve("registration.json").toFile());
        int width = registration.required("featureWidth").asInt();
        int vocab = registration.required("vocabulary").size();
        Data.require(width == 512 && vocab == 27 && registration.required("modelSeed").asInt() == SEED,
            "Unexpected decoder registration");
        Path folder = run.resolve("model");
        try (var random = new ProofModel09(width, vocab); var model = new ProofModel09(width, vocab)) {
            if (args[0].equals("fit")) {
                Files.createDirectory(folder);
                var train = loadExamples(run, gate.required("supervisionSeals").required("train").asText(), "train", width, vocab);
                var validation = loadExamples(run, gate.required("supervisionSeals").required("validation").asText(),
                    "validation", width, vocab);
                fit(folder, model, train, validation);
            } else {
                var seals = Data.JSON.readTree(folder.resolve("fit.json").toFile());
                var initial = folder.resolve("initial.weights");
                var trained = folder.resolve("epoch-" + EPOCHS + ".weights");
                Data.require(Data.sha(initial).equals(seals.required("initial").asText())
                    && Data.sha(trained).equals(seals.required("trained").asText()), "Frozen model changed");
                random.load(initial);
                model.load(trained);
                // Keep the learning and core jars separately usable. This is the single
                // optional bridge, using only standard Java callback and path types.
                var campaign = Class.forName("genesis.ProofCampaign09");
                Function<int[],float[]> initialScore = random::predict;
                Function<int[],float[]> trainedScore = model::predict;
                try {
                    campaign.getMethod("benchmark", Path.class, Function.class, Function.class)
                        .invoke(null, run, initialScore, trainedScore);
                } catch (java.lang.reflect.InvocationTargetException e) {
                    if (e.getCause() instanceof Exception cause) throw cause;
                    throw e;
                }
            }
        }
    }

    private static List<Example> loadExamples(Path run, String seal, String role, int width, int vocab) throws IOException {
        var path = run.resolve(role).resolve("supervision.json");
        Data.require(Data.sha(path).equals(seal), "Verified supervision seal changed");
        var examples = List.of(Data.JSON.readValue(path.toFile(), Example[].class));
        Data.require(!examples.isEmpty(), "Empty supervision");
        for (var example : examples) {
            for (int feature : example.features()) Data.require(feature >= 0 && feature < width, "Invalid decoder feature");
            for (int token : example.legal()) Data.require(token >= 0 && token < vocab, "Invalid decoder vocabulary entry");
            Data.require(java.util.Arrays.stream(example.legal()).anyMatch(t -> t == example.target()), "Teacher violates grammar");
        }
        return examples;
    }

    private static void fit(Path folder, ProofModel09 model, List<Example> train, List<Example> validation) throws IOException {
        var initial = folder.resolve("initial.weights");
        model.save(initial);
        var curve = new ArrayList<Epoch>();
        long started = System.nanoTime();
        Path checkpoint = initial;
        for (int epoch = 1; epoch <= EPOCHS; epoch++) {
            var order = new ArrayList<>(train);
            Collections.shuffle(order, new Random(SEED + epoch));
            double loss = model.loss(order, true);
            double held = model.loss(validation, false);
            if (!Double.isFinite(loss) || !Double.isFinite(held)) throw new IOException("Nonfinite proof training loss");
            checkpoint = folder.resolve("epoch-" + epoch + ".weights");
            model.save(checkpoint);
            var result = new Epoch(epoch, model.updates, loss, held, Data.sha(checkpoint));
            curve.add(result);
            Data.JSON.writeValue(folder.resolve("epoch-" + epoch + ".json").toFile(), result);
            System.out.printf("proof tokens epoch %d train %.4f validation %.4f%n", epoch, loss, held);
        }
        var result = Map.of("version", 1, "initial", Data.sha(initial), "trained", Data.sha(checkpoint), "curve", curve,
            "trainTokenChoices", train.size(), "validationTokenChoices", validation.size(), "elapsedNanos", System.nanoTime() - started,
            "parameters", model.parameters.stream().mapToInt(p -> p.value().length).sum(),
            "engine", Engine.getEngine("PyTorch").getVersion(), "developmentOnly", true);
        Data.JSON.writeValue(folder.resolve("fit.json").toFile(), result);
    }

    private void addMatrix(int rows, int columns, Random random) {
        add(new Shape(rows, columns));
        float bound = (float)Math.sqrt(6.0 / (rows + columns));
        var values = parameters.getLast().value();
        for (int i = 0; i < values.length; i++) values[i] = (2 * random.nextFloat() - 1) * bound;
    }

    private void add(Shape shape) {
        int n = Math.toIntExact(shape.size());
        parameters.add(new Parameter(shape, new float[n], new float[n], new float[n]));
    }

    private NDArray[] tensors(NDManager sub, boolean learn) {
        var weights = new NDArray[parameters.size()];
        for (int i = 0; i < weights.length; i++) {
            var p = parameters.get(i);
            weights[i] = sub.create(p.value(), p.shape());
            if (learn) weights[i].setRequiresGradient(true);
        }
        return weights;
    }

    private static NDArray logits(NDArray x, NDArray[] weights) {
        return Activation.relu(x.matMul(weights[0]).add(weights[1])).matMul(weights[2]).add(weights[3]);
    }

    float[] predict(int[] features) {
        var inputRow = new float[input];
        for (int i : features) inputRow[i] = 1;
        try (var sub = manager.newSubManager()) {
            return logits(sub.create(inputRow, new Shape(1, input)), tensors(sub, false)).toFloatArray();
        }
    }

    double loss(List<Example> examples, boolean learn) {
        double total = 0;
        for (int offset = 0; offset < examples.size(); offset += BATCH) {
            var batch = examples.subList(offset, Math.min(offset + BATCH, examples.size()));
            total += batch.size() * batchLoss(batch, learn);
        }
        return total / examples.size();
    }

    float contrastiveBatch(List<Example> batch, int[] negative, double weight) {
        if (negative.length != batch.size() || batch.size() > BATCH) throw new IllegalArgumentException("Invalid pair batch");
        return batchLoss(batch, true, negative, weight);
    }

    private float batchLoss(List<Example> batch, boolean learn) {
        return batchLoss(batch, learn, null, 0);
    }

    private float batchLoss(List<Example> batch, boolean learn, int[] negative, double pairWeight) {
        int rows = batch.size();
        var x = new float[rows * input];
        var mask = new float[rows * output];
        var labels = new float[rows * output];
        java.util.Arrays.fill(mask, -10_000);
        for (int i = 0; i < rows; i++) {
            var example = batch.get(i);
            for (int active : example.features()) x[i * input + active] = 1;
            for (int legal : example.legal()) mask[i * output + legal] = 0;
            labels[i * output + example.target()] = 1;
        }
        try (var sub = manager.newSubManager()) {
            var weights = tensors(sub, learn);
            var inputs = sub.create(x, new Shape(rows, input));
            var allowed = sub.create(mask, new Shape(rows, output));
            var teacher = sub.create(labels, new Shape(rows, output));
            if (!learn) return objective(inputs, allowed, teacher, weights, rows).getFloat();
            float loss;
            try (var gradient = Engine.getEngine("PyTorch").newGradientCollector()) {
                var scores = logits(inputs, weights);
                var value = scores.add(allowed).logSoftmax(1).mul(teacher).sum().div(-rows);
                if (negative != null) {
                    var pairLoss = contrastiveLoss(sub, scores, batch, negative);
                    if (pairLoss != null) value = value.add(pairLoss.mul((float) pairWeight));
                }
                gradient.backward(value);
                loss = value.getFloat();
            }
            update(weights);
            return loss;
        }
    }

    private NDArray contrastiveLoss(NDManager sub, NDArray scores, List<Example> batch, int[] negative) {
        var direction = new float[batch.size() * output];
        var active = new float[batch.size()];
        int count = 0;
        for (int i = 0; i < batch.size(); i++) {
            int rejected = negative[i];
            if (rejected < 0) continue;
            var row = batch.get(i);
            if (rejected == row.target() || java.util.Arrays.stream(row.legal()).noneMatch(t -> t == rejected)) {
                throw new IllegalArgumentException("Contrastive pair is outside the matched token mask");
            }
            direction[i * output + rejected] = 1;
            direction[i * output + row.target()] = -1;
            active[i] = 1;
            count++;
        }
        if (count == 0) return null;
        var margin = scores.mul(sub.create(direction, new Shape(batch.size(), output))).sum(new int[] {1});
        var softplus = Activation.relu(margin).add(margin.abs().neg().exp().add(1).log());
        return softplus.mul(sub.create(active)).sum().div(count);
    }

    private static NDArray objective(NDArray x, NDArray mask, NDArray teacher, NDArray[] weights, int rows) {
        return logits(x, weights).add(mask).logSoftmax(1).mul(teacher).sum().div(-rows);
    }

    private void update(NDArray[] weights) {
        updates++;
        double correction1 = 1 - Math.pow(0.9, updates), correction2 = 1 - Math.pow(0.999, updates);
        for (int p = 0; p < weights.length; p++) {
            var param = parameters.get(p);
            var grad = weights[p].getGradient().toFloatArray();
            for (int i = 0; i < grad.length; i++) {
                float g = grad[i];
                param.first()[i] = 0.9f * param.first()[i] + 0.1f * g;
                param.second()[i] = 0.999f * param.second()[i] + 0.001f * g * g;
                if (decay != 0 && p % 2 == 0) param.value()[i] *= 1 - learningRate * decay;
                param.value()[i] -= (float)(learningRate * (param.first()[i] / correction1)
                    / (Math.sqrt(param.second()[i] / correction2) + 1e-8));
            }
        }
    }

    void save(Path path) throws IOException {
        try (var output = new DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(path,
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)))) {
            output.writeInt(FORMAT);
            output.writeInt(input);
            output.writeInt(this.output);
            output.writeLong(updates);
            for (var parameter : parameters) {
                for (var vector : List.of(parameter.value(), parameter.first(), parameter.second())) {
                    for (float value : vector) output.writeFloat(value);
                }
            }
        }
    }

    void load(Path path) throws IOException {
        try (var source = new DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(path)))) {
            Data.require(source.readInt() == FORMAT && source.readInt() == input && source.readInt() == output,
                "Incompatible proof checkpoint");
            updates = source.readLong();
            for (var parameter : parameters) {
                for (var vector : List.of(parameter.value(), parameter.first(), parameter.second())) {
                    for (int i = 0; i < vector.length; i++) {
                        vector[i] = source.readFloat();
                        Data.require(Float.isFinite(vector[i]), "Nonfinite checkpoint");
                    }
                }
            }
            Data.require(source.read() < 0, "Trailing checkpoint data");
        }
    }

    @Override public void close() { manager.close(); }
}
