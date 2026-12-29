package genesis.learning;

import com.fasterxml.jackson.databind.JsonNode;
import org.bouncycastle.crypto.digests.Blake2bDigest;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

final class Encoding {
    static final int VOCABULARY = 2048;
    static final int ACTION_LENGTH = 80;
    static final int CONTEXT_LENGTH = 192;
    private static final Pattern TOKENS = Pattern.compile("[a-f0-9]{64}|v[0-9]+|[A-Za-z_]+|[0-9]+|[^\\s]");
    private static final Pattern GENERATED = Pattern.compile("[a-f0-9]{64}");

    record Input(long[] actions, long[] context, float[] structure, float[] state, int[] legal,
                 float[] simple, float[] typed, int count, long contextNanos, long actionNanos) {}

    private final Map<String, Integer> vocabulary = new HashMap<>();

    private int token(String word) {
        return vocabulary.computeIfAbsent(word, key -> {
            var hash = new Blake2bDigest(32);
            byte[] bytes = key.getBytes(StandardCharsets.UTF_8);
            hash.update(bytes, 0, bytes.length);
            byte[] result = new byte[4];
            hash.doFinal(result, 0);
            return 1 + Integer.remainderUnsigned(ByteBuffer.wrap(result).getInt(), VOCABULARY - 1);
        });
    }

    long[] tokens(String text, int limit) {
        long[] ids = new long[limit];
        int i = 0;
        var matcher = TOKENS.matcher(text);
        while (i < limit && matcher.find()) {
            String word = matcher.group();
            if (GENERATED.matcher(word).matches()) ids[i++] = token("GENERATED_SYMBOL");
            if (i < limit) ids[i++] = token(word);
        }
        return ids;
    }

    Input encode(JsonNode request) {
        if (request.path("version").asInt() != 1) throw new IllegalArgumentException("Unrecognized policy protocol");
        long start = System.nanoTime();
        JsonNode context = request.required("context");
        JsonNode dependencies = request.required("dependencies");
        var text = new StringBuilder();
        for (int i = 0; i < context.size(); i++) {
            if (i > 0) text.append(" | ");
            text.append(context.get(i).asText());
        }
        text.append(" : ");
        for (int i = Math.max(0, dependencies.size() - 12); i < dependencies.size(); i++) {
            if (i > Math.max(0, dependencies.size() - 12)) text.append(' ');
            text.append(dependencies.get(i).asText());
        }
        long[] contextTokens = tokens(text.toString(), CONTEXT_LENGTH);
        float[] state = {request.required("dependencyDepth").asInt() / 10f, context.size() / 32f, dependencies.size() / 100f};
        long contextNanos = System.nanoTime() - start;
        start = System.nanoTime();
        JsonNode actions = request.required("actions");
        int count = actions.size();
        var actionTokens = new long[count * ACTION_LENGTH];
        var structure = new float[count * 3];
        var simple = new float[count * 8];
        var typed = new float[count * 20];
        var valid = new int[count];
        int legal = 0;
        for (int i = 0; i < count; i++) {
            JsonNode action = actions.get(i);
            if (!action.required("valid").asBoolean()) continue;
            valid[legal++] = i;
            System.arraycopy(tokens("Eq U " + action.required("encoding").asText(), ACTION_LENGTH), 0,
                actionTokens, i * ACTION_LENGTH, ACTION_LENGTH);
            float[] features = {action.required("nodes").asInt() / 16f, action.required("binders").asInt() / 3f,
                action.required("concepts").asInt() / 4f, action.required("legacyRank").asInt() / (float) Math.max(1, request.required("width").asInt()),
                action.required("heuristic").asInt() / 40f, state[0], state[1], state[2]};
            System.arraycopy(features, 0, structure, i * 3, 3);
            System.arraycopy(features, 0, simple, i * 8, 8);
            System.arraycopy(features, 0, typed, i * 20, 8);
            JsonNode equation = action.required("equation");
            tree(equation.required("left"), typed, i * 20 + 8, 0);
            tree(equation.required("right"), typed, i * 20 + 14, 0);
        }
        if (legal == 0) throw new IllegalArgumentException("No valid actions");
        return new Input(actionTokens, contextTokens, structure, state, Arrays.copyOf(valid, legal), simple, typed,
            count, contextNanos, System.nanoTime() - start);
    }

    private static void tree(JsonNode term, float[] result, int offset, int depth) {
        int kind = switch (term.required("node").asText()) {
            case "zero" -> 0;
            case "variable" -> 1;
            case "successor" -> 2;
            case "call" -> 3;
            default -> throw new IllegalArgumentException("Unexpected term node: " + term);
        };
        result[offset + kind] += 0.125f;
        result[offset + 4] = Math.max(result[offset + 4], depth / 8f);
        if (depth == 0) result[offset + 5] = kind / 4f;
        switch (kind) {
            case 2 -> tree(term.required("child"), result, offset, depth + 1);
            case 3 -> {
                tree(term.required("left"), result, offset, depth + 1);
                tree(term.required("right"), result, offset, depth + 1);
            }
            default -> { }
        }
    }
}
