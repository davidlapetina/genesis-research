package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ReuseAblation {
    public static void main(String[] args) throws Exception {
        Path output = Path.of(args[0]);
        for (String root : List.of(args[1], args[2])) {
            Path export = Path.of(root);
            var manifest = JsonFiles.JSON.readValue(export.resolve("universe.json").toFile(), Universe.Manifest.class);
            var profile = manifest.profile();
            var verifier = new LeanVerifier(LeanVerifier.executable(), Files.readString(Path.of("lean/ConceptAudit.lean")),
                Files.readString(export.resolve("Foundation.lean")), profile.budget());
            var definitions = new ArrayList<Syntax.Definition>();
            var theorems = new ArrayList<Syntax.Theorem>();
            try (var stream = Files.lines(export.resolve("experience.jsonl"))) {
                for (var lines = stream.iterator(); lines.hasNext();) {
                    var item = JsonFiles.JSON.readTree(lines.next());
                    var event = item.path("decision");
                    if (!event.path("outcomes").path("verified").asBoolean()) continue;
                    var action = event.path("action");
                    if (action.path("definition").isObject()) {
                        definitions.add(JsonFiles.JSON.treeToValue(action.path("definition"), Syntax.Definition.class));
                    }
                    if (!action.path("theorem").isObject()) continue;
                    var theorem = JsonFiles.JSON.treeToValue(action.path("theorem"), Syntax.Theorem.class);
                    var current = new ProofSearch(profile, new ProofSearch.Knowledge(definitions, theorems), () -> false)
                        .prove(theorem.equation());
                    var noLemmas = new ProofSearch(profile, new ProofSearch.Knowledge(definitions, List.of()), () -> false)
                        .prove(theorem.equation());
                    String checked = "NO_CONSTRUCTED_PROOF";
                    if (noLemmas.proof() != null) {
                        var alternative = new Syntax.Theorem(theorem.id(), theorem.equation(), noLemmas.proof());
                        var result = verifier.verify(output.resolve(export.getFileName() + "-t" + theorem.id()),
                            definitions.stream().map(LeanEmitter::definition).toList(),
                            definitions.stream().map(d -> "Genesis.f" + d.id()).toList(),
                            "Genesis.t" + theorem.id(), "theorem", LeanEmitter.theorem(alternative), 15000);
                        checked = result.decision().status().name();
                    }
                    long recorded = event.path("costs").path("proofSteps").asLong();
                    System.out.printf("%s\tt%d\t%s\t%d\t%s\t%d\t%s\t%d\t%s%n",
                        export.getFileName(), theorem.id(), action.path("method").asText(), recorded,
                        current.method(), current.steps(), noLemmas.method(), noLemmas.steps(), checked);
                    theorems.add(theorem);
                }
            }
        }
    }
}
