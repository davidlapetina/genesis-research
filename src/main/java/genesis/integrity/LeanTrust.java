package genesis.integrity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

/** Release-maintained pins. Changes require separate toolchain and foundation review. */
public final class LeanTrust {
    public static final String VERSION = "4.19.0";
    public static final String COMMIT = "6caaee842e94";
    public static final String BINARY = "5c1fe58db7d10b1cd0ddff1a1cbc49db2396fff9c6c983cc3b49f1c5c1ae241b";
    public static final String CORE = "67a82d6ea30f54a67bdd0bc58c8fd9c4fe5a25acac2bac550f131add43d4c2dd";
    public static final String FOUNDATION = "4d15b49fa76dc6d13d38d12070efa58c49f527bdd923748e05ce21434e2925f3";
    private static final Set<String> AUDITORS = Set.of(
        "ed3ec1e3087a53a20142eb63d1c975c3f060d7ca58d5cd21047357c29cf4ca3c",
        "961349a3d8c8f34a20e5cab3f9b5a477ed434980fcef16ab3f144293d68f4129",
        "57e4956930c570331f13fc36f52ad00406be1886919bf1709c704a9018d2d44b");
    private static final Map<String, String> NATIVE = Map.of(
        "libleanshared_1.dylib", "67cfae2a7dda7ea1244931d65156f3dc383d1b7803cc30a16662affbf9373364",
        "libLake_shared.dylib", "520e8fd1be3811191719e49025e053f960551aab0a58d7615fd255dcc42eabcd",
        "libleanshared.dylib", "4f881093bd9980674943b8424a88c2d1556566be89f21b41f54d8a266f054c7f",
        "libInit_shared.dylib", "946d8bec00cc8996b18021a65b62c9c530d3bad344cf8076c76338c4e6c59ee8");

    private LeanTrust() {}

    public static Path executable() {
        String explicit = System.getenv("GENESIS_LEAN");
        return explicit == null
            ? Path.of(".lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean")
            : Path.of(explicit);
    }

    public static Path approve(Path executable) throws IOException {
        Path binary = executable.toRealPath();
        if (!Files.isExecutable(binary) || !BINARY.equals(sha(binary))) {
            throw new IOException("Unapproved Lean executable fingerprint");
        }
        Path library = binary.getParent().getParent().resolve("lib/lean").toRealPath();
        for (var entry : NATIVE.entrySet()) {
            if (!entry.getValue().equals(sha(library.resolve(entry.getKey())))) {
                throw new IOException("Unapproved Lean native library " + entry.getKey());
            }
        }
        StringBuilder fingerprints = new StringBuilder();
        try (var files = Files.walk(library)) {
            for (Path path : files.filter(p -> p.toString().endsWith(".olean")).sorted().toList()) {
                fingerprints.append(library.relativize(path)).append(' ').append(sha(path)).append('\n');
            }
        }
        if (!CORE.equals(sha(fingerprints.toString()))) throw new IOException("Unapproved Lean core library fingerprints");
        return binary;
    }

    public static void approveSources(String foundation, String auditor) throws IOException {
        if (!FOUNDATION.equals(sha(foundation))) throw new IOException("Unapproved Genesis foundation");
        if (!AUDITORS.contains(sha(auditor))) throw new IOException("Unapproved Genesis auditor");
    }

    public static ProcessBuilder clean(ProcessBuilder builder) {
        builder.environment().keySet().removeIf(k -> k.startsWith("LEAN_") || k.startsWith("DYLD_") || k.startsWith("LD_"));
        return builder;
    }

    public static String sha(String value) {
        return HexFormat.of().formatHex(digest().digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static String sha(Path path) throws IOException {
        MessageDigest digest = digest();
        try (var input = Files.newInputStream(path)) {
            byte[] buffer = new byte[16384];
            for (int count; (count = input.read(buffer)) != -1;) digest.update(buffer, 0, count);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
