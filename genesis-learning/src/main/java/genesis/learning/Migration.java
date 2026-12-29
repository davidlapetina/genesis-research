package genesis.learning;

import ai.djl.Device;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.ZipFile;

final class Migration {
    static final double TOLERANCE = 2e-5;

    static void transfer(Path archive, Path reference, Path output) throws IOException {
        var manifest = Data.read(reference.resolve("migration.json"));
        Data.require(Data.sha(archive).equals(manifest.required("weights").asText())
                && Data.sha(archive).equals("b02749896ebe31e8eb81de182b6332fc81db1f951c7f3062220ae0f14cab9c89"),
            "The importer only supports the archived v0.4a tensors");
        int[] dimensions = {49152, 3456, 48, 49152, 3456, 48, 15840, 80, 6400, 80, 480, 6, 5728, 32, 32, 1};
        try (var zip = new ZipFile(archive.toFile());
             var data = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(output)))) {
            try (var order = zip.getInputStream(zip.getEntry("weights/byteorder"))) {
                Data.require(new String(order.readAllBytes(), StandardCharsets.US_ASCII).equals("little"),
                    "Unrecognized archive byte order");
            }
            for (int i = 0; i < dimensions.length; i++) {
                var entry = zip.getEntry("weights/data/" + i);
                Data.require(entry != null && entry.getSize() == dimensions[i] * 4L, "Historical tensor size mismatch");
                try (var bytes = zip.getInputStream(entry)) {
                    var values = ByteBuffer.wrap(bytes.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
                    while (values.hasRemaining()) data.writeInt(values.getInt());
                }
            }
        }
        Data.require(Data.sha(output).equals(manifest.required("portable").asText()), "Historical tensor transfer changed");
    }

    static Policy historical(Path reference, Device device) throws IOException {
        var manifest = Data.read(reference.resolve("migration.json"));
        Path weights = reference.resolve("historical-weights.bin");
        Data.require(manifest.required("portable").asText().equals(Data.sha(weights)), "Historical weights checksum mismatch");
        var model = new Policy(Policy.Architecture.REFERENCE, 0, device);
        try {
            model.load(weights, true);
            return model;
        } catch (IOException | RuntimeException e) {
            model.close();
            throw e;
        }
    }

    static void verify(Path reference, Path output, Device device) throws IOException {
        var manifest = Data.read(reference.resolve("migration.json"));
        Path fixture = reference.resolve("fixtures.json");
        Data.require(Data.sha(fixture).equals(manifest.required("fixtures").asText()), "Historical fixture checksum mismatch");
        var records = Data.read(fixture);
        var errors = new ArrayList<Map<String, Object>>();
        var encoding = new Encoding();
        try (var policy = historical(reference, device)) {
            for (JsonNode record : records) {
                var row = new Data.Row(record.required("record"));
                row.validate();
                var input = encoding.encode(row.request());
                var expected = record.required("inputs");
                var action = new ArrayList<Long>();
                for (JsonNode tokens : expected.get(0)) tokens.forEach(n -> action.add(n.asLong()));
                Data.require(Arrays.equals(input.actions(), action.stream().mapToLong(Long::longValue).toArray()), "Action token mismatch");
                var context = new ArrayList<Long>();
                expected.get(1).forEach(n -> context.add(n.asLong()));
                Data.require(Arrays.equals(input.context(), context.stream().mapToLong(Long::longValue).toArray()), "Context token mismatch");
                for (int i = 0; i < input.count(); i++) {
                    Data.require(expected.get(4).get(i).asBoolean() == (Arrays.binarySearch(input.legal(), i) >= 0),
                        "Mask mismatch");
                    for (int j = 0; j < 3; j++) Data.require(Math.abs(expected.get(2).get(i).get(j).asDouble()
                        - input.structure()[i * 3 + j]) < 1e-7, "Action feature mismatch");
                }
                for (int i = 0; i < 3; i++)
                    Data.require(Math.abs(expected.get(3).get(i).asDouble() - input.state()[i]) < 1e-7, "State feature mismatch");
                var prediction = policy.predict(input);
                double logits = 0, aux = 0, reward = 0;
                for (int i = 0; i < input.count(); i++) {
                    if (record.required("logits").get(i).isNull()) {
                        Data.require(prediction.scores()[i] == Float.NEGATIVE_INFINITY, "Mask did not exclude action");
                    } else logits = Math.max(logits, Math.abs(prediction.scores()[i] - record.required("logits").get(i).asDouble()));
                    for (int j = 0; j < 5; j++) aux = Math.max(aux, Math.abs(prediction.auxiliary()[i * 5 + j]
                        - record.required("auxiliary").get(i).get(j).asDouble()));
                }
                for (int i : row.observed()) reward = Math.max(reward, Math.abs(Objectives.reward(row, i) - row.utility(i)));
                double value = Math.abs(prediction.value() - record.required("value").asDouble());
                double loss = Math.abs(policy.learn(input, Objectives.target(row), false) - record.required("loss").asDouble());
                Data.require(Math.max(Math.max(logits, aux), Math.max(value, loss)) <= TOLERANCE && reward < 1e-12,
                    "Historical forward, loss or reward differs: " + Map.of("logits", logits, "aux", aux, "value", value, "loss", loss));
                errors.add(Map.of("frontier", row.id(), "maxLogitError", logits, "maxAuxiliaryError", aux,
                    "valueError", value, "lossError", loss, "rewardError", reward));
            }
            Data.write(output, Map.of("historicalWeights", manifest.required("weights").asText(),
                "parameters", policy.parameterCount(), "dimensions", policy.dimensions(), "tolerance", TOLERANCE, "cases", errors));
        }
    }
}
