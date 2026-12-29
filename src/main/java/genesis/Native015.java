package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Resume an audited native batch under the same declaration docket. */
final class Native015 {
    static final String REGISTRATION = "a07e3e8ffc310617c224f2daab39a7836027bb97ad1e4fa1fa6bba84c004d7ab";

    static LeanVerifier.Checked check(LeanVerifier verifier, Path directory, List<LeanVerifier.Declaration> context,
                                     List<LeanVerifier.Declaration> candidates, long millis) throws Exception {
        var path = directory.resolve("audit.json");
        if (Files.exists(path)) {
            var stored = JsonFiles.JSON.readValue(path.toFile(), LeanVerifier.Checked.class);
            var source = directory.resolve("Candidate.lean");
            Factory012.check(source, stored.batch().sourceSha256());
            String text = Files.readString(source);
            var names = new HashSet<String>();
            var declarations = new ArrayList<>(context);
            declarations.addAll(candidates);
            for (var item : declarations) {
                var decision = stored.roots().get(item.name());
                if (decision == null || decision.status() != LeanVerifier.Status.VERIFIED ||
                    !decision.axioms().isEmpty() || !decision.forbidden().isEmpty() ||
                    !text.contains(LeanEmitter.section(List.of(item.source()))) ||
                    (item.recorded() != null && !item.recorded().equals(decision))) throw new IOException("Cached docket mismatch");
                names.add(item.name());
            }
            if (!stored.roots().keySet().equals(names)) throw new IOException("Cached docket has additional declarations");
            return stored;
        }
        if (Files.exists(directory)) preserve(directory);
        for (int attempt = 0; ; attempt++) {
            try {
                var result = verifier.checkExercises(directory, context, candidates, millis);
                JsonFiles.write(path, result);
                return result;
            } catch (IOException problem) {
                if (attempt != 0 || !problem.getMessage().contains("timed out")) throw problem;
                preserve(directory);
            }
        }
    }

    private static void preserve(Path directory) throws IOException {
        var spare = Files.createTempDirectory(directory.getParent(), directory.getFileName() + "-attempt-");
        Files.move(directory, spare.resolve("submission"));
    }

    private Native015() {}
}
