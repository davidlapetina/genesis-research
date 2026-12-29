package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Mines two-rule dependency motifs and replays scope-preserving certificate expansion.
 * This uses the library-compression idea of DreamCoder and dependency-aware proposals of TacMiner.
 */
public final class Procedures011 {
    record Pattern(String outer, String inner, int child) {}
    record Candidate(Pattern pattern, int corpusUses, int definitionCost, int netUnits) {}
    record Use(int root, Certificate expanded, int calls, int primitiveNodes, String verificationSource,
               LeanVerifier.Decision audit) {}
    record ProcedureCall(Certificate frame, Certificate innerFrame, int innerInputs, int child,
                         List<ProcedureCall> arguments) {}
    record StoredInvocation(int root, ProcedureCall program, String verifiedExpansionSource) {}
    private record Match(Certificate expanded, int calls) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || args.length == 2 && !args[1].equals("materialize"))
            throw new IllegalArgumentException("Usage: genesis.Procedures011 RUN [materialize]");
        var root = Path.of(args[0]).toRealPath();
        if (args.length == 2) {
            materialize(root.resolve("procedures"));
            return;
        }
        var out = Files.createDirectory(root.resolve("procedures"));
        var train = JsonFiles.JSON.readValue(root.resolve("library.json").toFile(), Discovery011.Root[].class);
        var validation = JsonFiles.JSON.readValue(root.resolve("validation-library.json").toFile(), Discovery011.Root[].class);
        var candidates = new TreeMap<Pattern,Integer>(Comparator.comparing(Pattern::outer)
            .thenComparing(Pattern::inner).thenComparingInt(Pattern::child));
        int corpusNodes = 0;
        for (var theorem : train) {
            motifs(theorem.proof(), candidates);
            corpusNodes += primitive(theorem.proof());
        }
        var measured = new ArrayList<Candidate>();
        for (var pattern : candidates.keySet()) {
            int calls = 0;
            for (var theorem : train) calls += expand(theorem.proof(), pattern).calls();
            // The description stores two opcode tags, their child link and both operand schemas.
            int cost = 5;
            measured.add(new Candidate(pattern, calls, cost, calls - cost));
        }
        measured.sort(Comparator.comparingInt(Candidate::netUnits).reversed().thenComparing(c -> c.pattern().toString()));
        JsonFiles.write(out.resolve("candidates.json"), measured);
        if (measured.isEmpty() || measured.getFirst().netUnits() <= 0) {
            JsonFiles.write(out.resolve("summary.json"), Map.of("qualifiedPattern", false, "primitiveCorpusNodes", corpusNodes));
            return;
        }
        var selected = measured.getFirst();
        var verifier = ObservationStudy.verifier();
        var uses = new ArrayList<Use>();
        for (int batch = 0; batch < validation.length; batch += 48) {
            var declarations = new ArrayList<LeanVerifier.Declaration>();
            var awaiting = new ArrayList<Use>();
            for (int i = batch; i < Math.min(batch + 48, validation.length); i++) {
                var row = validation[i];
                var expanded = expand(row.proof(), selected.pattern());
                if (expanded.calls() == 0) continue;
                if (!expanded.expanded().equals(row.proof()))
                    throw new IllegalStateException("Procedure expansion changes the certificate or scope");
                var decl = new Concept.Proposal(1_210_000 + i, new Theorem(row.target().statement(), expanded.expanded()), List.of());
                declarations.add(new LeanVerifier.Declaration("Genesis." + decl.name(), "theorem", Concept.lean(decl), null));
                awaiting.add(new Use(row.id(), expanded.expanded(), expanded.calls(), primitive(expanded.expanded()), "", null));
            }
            if (awaiting.isEmpty()) continue;
            var folder = out.resolve("batch-" + batch);
            var nativeResult = verifier.checkExercises(folder, List.of(), declarations, 8_000);
            JsonFiles.write(folder.resolve("audit.json"), nativeResult);
            for (int i = 0; i < awaiting.size(); i++) {
                var use = awaiting.get(i);
                uses.add(new Use(use.root(), use.expanded(), use.calls(), use.primitiveNodes(),
                    root.relativize(folder.resolve("Candidate.lean")).toString(), nativeResult.roots().get(declarations.get(i).name())));
            }
        }
        JsonFiles.write(out.resolve("validated-invocations.json"), uses);
        int validationCalls = uses.stream().mapToInt(Use::calls).sum();
        JsonFiles.write(out.resolve("summary.json"), Map.of("qualifiedPattern", true, "selected", selected,
            "primitiveCorpusNodes", corpusNodes, "compressedCorpusUnits", corpusNodes - selected.netUnits(),
            "validationProofs", uses.size(), "validationCalls", validationCalls, "expandedPrimitiveNodes",
            uses.stream().mapToInt(Use::primitiveNodes).sum(), "nativeReplayPass", !uses.isEmpty(), "searchBenefitMeasured", false));
        materialize(out);
    }

    private static void materialize(Path out) throws Exception {
        var summary = JsonFiles.JSON.readTree(out.resolve("summary.json").toFile());
        var pattern = JsonFiles.JSON.treeToValue(summary.required("selected").required("pattern"), Pattern.class);
        var uses = JsonFiles.JSON.readValue(out.resolve("validated-invocations.json").toFile(), Use[].class);
        var archive = new ArrayList<StoredInvocation>();
        for (var use : uses) archive.add(new StoredInvocation(use.root(), encode(use.expanded(), pattern),
            use.verificationSource()));
        var output = out.resolve("stored-invocations.json");
        if (Files.exists(output)) throw new IllegalArgumentException("Invocations already materialized");
        JsonFiles.write(output, archive);
        var reopened = JsonFiles.JSON.readValue(output.toFile(), StoredInvocation[].class);
        for (int i = 0; i < reopened.length; i++) {
            if (!replay(reopened[i].program()).equals(uses[i].expanded()))
                throw new IllegalStateException("Stored procedure arguments changed the audited expansion");
        }
    }

    private static ProcedureCall encode(Certificate proof, Pattern pattern) {
        var args = new ArrayList<ProcedureCall>();
        Certificate innerFrame = null;
        int innerInputs = 0;
        boolean matches = operation(proof).equals(pattern.outer()) && pattern.child() < proof.children().size() &&
            operation(proof.children().get(pattern.child())).equals(pattern.inner());
        for (int i = 0; i < proof.children().size(); i++) {
            var child = proof.children().get(i);
            if (matches && i == pattern.child()) {
                innerFrame = withChildren(child, List.of());
                innerInputs = child.children().size();
                for (var argument : child.children()) args.add(encode(argument, pattern));
            } else args.add(encode(child, pattern));
        }
        return new ProcedureCall(withChildren(proof, List.of()), innerFrame, innerInputs,
            matches ? pattern.child() : -1, args);
    }

    private static Certificate replay(ProcedureCall node) {
        var args = new ArrayList<>(node.arguments().stream().map(Procedures011::replay).toList());
        if (node.innerFrame() != null) {
            int position = node.child();
            var inputs = args.subList(position, position + node.innerInputs());
            var inner = withChildren(node.innerFrame(), List.copyOf(inputs));
            inputs.clear();
            args.add(position, inner);
        }
        return withChildren(node.frame(), args);
    }

    private static void motifs(Certificate proof, Map<Pattern,Integer> patterns) {
        String outer = operation(proof);
        for (int i = 0; i < proof.children().size(); i++) {
            var child = proof.children().get(i);
            String inner = operation(child);
            if (!outer.isEmpty() && !inner.isEmpty()) patterns.merge(new Pattern(outer, inner, i), 1, Integer::sum);
            motifs(child, patterns);
        }
    }

    private static Match expand(Certificate proof, Pattern pattern) {
        if (proof.children().isEmpty()) return new Match(proof, 0);
        boolean matched = operation(proof).equals(pattern.outer()) && pattern.child() < proof.children().size() &&
            operation(proof.children().get(pattern.child())).equals(pattern.inner());
        var children = new ArrayList<Certificate>();
        int calls = matched ? 1 : 0;
        for (int i = 0; i < proof.children().size(); i++) {
            var child = proof.children().get(i);
            if (matched && i == pattern.child()) {
                var leaves = new ArrayList<Certificate>();
                for (var leaf : child.children()) {
                    var expanded = expand(leaf, pattern);
                    leaves.add(expanded.expanded());
                    calls += expanded.calls();
                }
                children.add(withChildren(child, leaves));
            } else {
                var expanded = expand(child, pattern);
                children.add(expanded.expanded());
                calls += expanded.calls();
            }
        }
        return new Match(withChildren(proof, children), calls);
    }

    private static Certificate withChildren(Certificate proof, List<Certificate> children) {
        return new Certificate(proof.rule(), proof.first(), proof.second(), proof.third(), proof.arguments(), proof.equality(), children);
    }

    private static String operation(Certificate proof) {
        if (proof.rule() != Rule.EQUALITY) return "";
        return switch (proof.equality()) {
            case Chain ignored -> "transitivity";
            case Symmetry ignored -> "symmetry";
            case Congruence ignored -> "congruence";
            default -> "";
        };
    }

    private static int primitive(Certificate proof) {
        return 1 + proof.children().stream().mapToInt(Procedures011::primitive).sum();
    }

    private Procedures011() {}
}
