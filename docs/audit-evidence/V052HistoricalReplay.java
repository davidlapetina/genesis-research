package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Checks the actual c3503/t17 historical prefix with the production retrieval implementation. */
public class V052HistoricalReplay {
    public static void main(String[] args) throws Exception {
        Path export = Path.of(args[0]);
        Path output = Path.of(args[1]);
        Files.createDirectory(output);
        var manifest = JsonFiles.JSON.readValue(export.resolve("universe.json").toFile(), Universe.Manifest.class);
        var verifier = new LeanVerifier(LeanVerifier.executable(), Files.readString(export.resolve("Audit.lean")),
            Files.readString(export.resolve("Foundation.lean")), manifest.setup().config());
        var saved = new ArrayList<Corpus.Saved>();
        Syntax.Theorem target = null;
        try (var rows = Files.newBufferedReader(export.resolve("experience.jsonl"))) {
            for (String line; (line = rows.readLine()) != null;) {
                var event = JsonFiles.JSON.readValue(line, UniverseLedger.Entry.class);
                if (event.decision() == null || !event.decision().outcomes().verified()) continue;
                var action = event.decision().action();
                if ("t17".equals(action.id())) {
                    target = action.theorem();
                    break;
                }
                saved.add(new Corpus.Saved(action.definition(), action.theorem(), action.concept(), action.verification()));
            }
        }
        if (target == null) throw new IllegalStateException("t17 is absent from the archived corpus");
        var branch = new Corpus(verifier);
        branch.recheck(saved, output.resolve("prefix"), 30_000);
        var eligible = CorpusRetrieval.equalities(branch.concepts());
        var duplicate = CorpusRetrieval.duplicate(target.equation(), eligible);
        if (duplicate == null || duplicate.id() != 3503) throw new IllegalStateException("Historical cross-category duplicate missed");
        var ablation = CorpusRetrieval.duplicate(target.equation(), eligible.stream().filter(e -> e.id() != 3503).toList());
        if (ablation != null) throw new IllegalStateException("Additional concept also absorbs t17");
        var proof = new ProofSearch(manifest.profile(), new ProofSearch.Knowledge(branch.definitions(), List.of(),
            List.of(duplicate)), () -> false).prove(target.equation());
        if (!"certified-corpus-instance".equals(proof.method())) throw new IllegalStateException("Expected ordinary retrieval");
        var nativeResult = branch.submit(new Syntax.Theorem(target.id(), target.equation(), proof.proof()),
            output.resolve("named-certificate"), 5_000);
        if (nativeResult.decision().status() != LeanVerifier.Status.VERIFIED
            || !nativeResult.decision().dependencies().contains("Genesis.c3503")) {
            throw new IllegalStateException("Lean did not verify the named source dependency");
        }
        JsonFiles.write(output.resolve("result.json"), Map.of("restoredPrefix", saved.size(), "historicalTarget", "Genesis.t17",
            "matchedConcept", "Genesis.c3503", "originalGoal", target.equation(), "filterWithConcept", true,
            "filterWithoutConcept", false, "trace", proof.trace(), "verifiedCertificate", nativeResult));
    }
}
