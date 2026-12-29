package genesis;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static genesis.Amplification016.*;
import static genesis.Deduction016.*;
import static genesis.LeanVerifier.Declaration;

/** Independently checked document-size accounting for cross-catalog proof refactoring. */
public final class Compression016 {
    private static final String REGISTRATION = "0533cb59fac6560b22b4ffb5df14de3fd8642b5b9cb3729503343b7cfbb1b90d";
    record Totals(int proofs, int altered, long beforeBytes, long afterBytes, int originalNodes,
                  int factoredNodes, Map<Integer,Integer> attributedProofs, Evidence audit) {}

    public static void main(String[] args) throws Exception {
        Panel016.registration();
        Factory012.check(Path.of("V016_COMPRESSION_PROBE.md"), REGISTRATION);
        var run = Path.of(args[0]).toRealPath();
        var output = Files.createDirectories(run.resolve("refactoring"));
        var source = run.resolve("abstraction/source/catalog.json");
        var frozen = JsonFiles.JSON.readTree(run.resolve("abstraction/frozen.json").toFile());
        Factory012.check(source, frozen.required("source").asText());
        var library = JsonFiles.JSON.readValue(source.toFile(), Catalog.class).procedures();
        var priority = library.stream().sorted(Comparator.<Procedure>comparingInt(p -> -p.recipe().primitive())
            .thenComparing(Procedure::address)).toList();
        var verifier = ObservationStudy.verifier();
        var usedTogether = new HashSet<String>();
        var report = new TreeMap<String,Totals>();
        for (String domain : List.of("algebra", "predicate", "recursion")) {
            var path = run.resolve("abstraction/local-" + domain + "/catalog.json");
            Factory012.check(path, frozen.required("localCatalogs").required(domain).asText());
            var catalogue = JsonFiles.JSON.readValue(path.toFile(), Catalog.class);
            var modified = new ArrayList<Declaration>();
            var uses = new HashSet<String>();
            var counts = new TreeMap<Integer,Integer>();
            long before = 0, after = 0;
            int expanded = 0, compact = 0;
            for (var item : catalogue.observations()) {
                var node = item.root();
                var scope = item.scope();
                var arguments = symbols(scope, true);
                var signature = signature(node.conclusion(), scope.givens(), "α", "(α : Type) " + arguments.binders("α"));
                var original = thm(item.name(), signature, wrap(node.lean("α"), scope.givens(), parameters(arguments, true)));
                if (!original.source().equals(item.proof())) throw new IllegalStateException("Source reconstruction changed");
                var dependencies = new LinkedHashMap<String,Integer>();
                var replacement = compress(node, priority, true, dependencies);
                var encoding = thm(item.name(), signature, wrap(replacement.lean("α"), scope.givens(), parameters(arguments, true)));
                before += bytes(original);
                after += bytes(encoding);
                expanded += node.primitive();
                compact += stored(replacement);
                if (!dependencies.isEmpty()) {
                    uses.addAll(dependencies.keySet());
                    new HashSet<>(dependencies.values()).forEach(g -> counts.merge(g, 1, Integer::sum));
                    modified.add(encoding);
                }
            }
            close(library, uses);
            usedTogether.addAll(uses);
            var context = library.stream().filter(p -> uses.contains(p.id())).map(Procedure::declaration).toList();
            var audit = modified.isEmpty() ? null : check(verifier, output.resolve(domain), context, modified);
            report.put(domain, new Totals(catalogue.observations().size(), modified.size(), before, after, expanded, compact, counts, audit));
        }
        long dictionary = library.stream().filter(p -> usedTogether.contains(p.id())).mapToLong(p -> bytes(p.declaration())).sum();
        long before = report.values().stream().mapToLong(Totals::beforeBytes).sum();
        long after = report.values().stream().mapToLong(Totals::afterBytes).sum();
        Storage015.commit(run.resolve("refactoring.json"), Map.of("domains", report, "dictionaryBytes", dictionary,
            "originalBytes", before, "factoredBytes", after, "netBytesSaved", before - after - dictionary,
            "usedProcedures", usedTogether.stream().sorted().toList(), "protocol", REGISTRATION));
    }

    private static long bytes(Declaration d) { return d.source().getBytes(StandardCharsets.UTF_8).length; }

    private static int stored(Node n) {
        return n.rule() == Rule.GIVEN ? 0 : 1 + n.inputs().stream().mapToInt(Compression016::stored).sum();
    }

    private static void close(List<Procedure> library, Set<String> used) {
        for (var p : library.reversed()) if (used.contains(p.id())) used.addAll(p.parents());
    }

    private Compression016() {}
}
