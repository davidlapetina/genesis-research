package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static genesis.Typed.*;

/** Reconstructs the reference proofs from the exact v0.6 prefixes and checks certificate identity. */
final class InductionTrace {
    record Fixture(int family, int frontier, int offer, String snapshot, Statement statement, Proof reference,
                   List<ScopedCases.Case> cases, List<TypedProofSearch.TraceEvent> events, List<String> retrieval,
                   int work, String archivedRoot, String archivedCertificate) {}
    record Traces(int version, String engine, Map<Integer,String> sources, List<Fixture> fixtures) {}

    static int run(Path output, Path historical) throws IOException {
        Files.createDirectory(output);
        var sources = new java.util.TreeMap<Integer,String>();
        var fixtures = new ArrayList<Fixture>();
        try (var studies = Files.list(historical.resolve("replay"))) {
            for (var directory : studies.filter(p -> p.getFileName().toString().startsWith("diagnostic-")).sorted().toList()) {
                var results = JsonFiles.JSON.readTree(directory.resolve("results.json").toFile());
                int family = results.required("family").intValue();
                var source = historical.resolve("discovery-" + family).resolve("study.json");
                sources.put(family, Curriculum.sha(source));
                var study = JsonFiles.JSON.readValue(source.toFile(), TypedStudy.Study.class);
                for (var frontier : results.required("frontiers")) {
                    int index = frontier.required("index").intValue();
                    var state = study.states().get(index);
                    var context = new Context(state.context().stream().map(TypedStudy.Admission::declaration).toList());
                    for (var goal : frontier.required("goals")) {
                        for (var trial : goal.required("trials")) {
                            if (!trial.required("condition").asText().equals("oracle")
                                || !trial.required("method").asText().equals("typed-structural-induction")
                                || !trial.required("outcome").asText().equals("VERIFIED")) continue;
                            int offer = goal.required("offer").intValue();
                            var statement = ((Claim) state.offers().get(offer).proposal().shape()).statement();
                            var events = new ArrayList<TypedProofSearch.TraceEvent>();
                            var replay = new TypedProofSearch(context, 1536, () -> false, true, events::add).prove(statement);
                            if (!(replay.proof() instanceof Eliminate induction) || replay.steps() != trial.required("work").intValue()) {
                                throw new IOException("Historical induction replay changed at " + family + "/" + index + "/" + offer);
                            }
                            String root = trial.required("root").asText();
                            int id = Integer.parseInt(root.substring("Genesis.c".length()));
                            var certificate = directory.resolve("frontier-%03d/certificates/Candidate.lean".formatted(index));
                            var proposal = new Concept.Proposal(id, new Claim(statement, replay.proof()), List.of());
                            if (!Files.readString(certificate).contains(Concept.lean(proposal))) {
                                throw new IOException("Historical certificate changed for " + root);
                            }
                            var cases = new ArrayList<ScopedCases.Case>();
                            for (int ordinal = 0; ordinal < induction.branches().size(); ordinal++) {
                                cases.add(ScopedCases.at(context, statement, induction.variable(), ordinal, true));
                            }
                            fixtures.add(new Fixture(family, index, offer, state.snapshot(), statement, replay.proof(),
                                List.copyOf(cases), List.copyOf(events), replay.retrieval(), replay.steps(), root,
                                Curriculum.sha(certificate)));
                        }
                    }
                }
            }
        }
        if (fixtures.size() != 34) throw new IOException("Expected all 34 archived induction certificates");
        JsonFiles.write(output.resolve("traces.json"), new Traces(1, Experiment.engineHash(), sources, List.copyOf(fixtures)));
        return fixtures.size();
    }

    private InductionTrace() {}
}
