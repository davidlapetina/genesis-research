package genesis;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static genesis.Syntax.*;

final class Corpus {
    record Saved(Definition definition, Theorem theorem, Concept.Proposal concept, LeanVerifier.Decision audit) {
        Saved(Definition definition, Theorem theorem, LeanVerifier.Decision audit) {
            this(definition, theorem, null, audit);
        }
    }
    private final LeanVerifier verifier;
    private final List<Definition> definitions = new ArrayList<>();
    private final List<Theorem> theorems = new ArrayList<>();
    private final List<Concept.Proposal> concepts = new ArrayList<>();
    private final List<String> sources = new ArrayList<>();
    private final List<String> names = new ArrayList<>();

    Corpus(LeanVerifier verifier) {
        this.verifier = verifier;
    }

    Corpus forkVerifiedPrefix() {
        var branch = new Corpus(verifier);
        branch.definitions.addAll(definitions);
        branch.theorems.addAll(theorems);
        branch.concepts.addAll(concepts);
        branch.sources.addAll(sources);
        branch.names.addAll(names);
        return branch;
    }

    List<Definition> definitions() {
        return List.copyOf(definitions);
    }

    List<Theorem> theorems() {
        return List.copyOf(theorems);
    }

    int theoremCount() {
        return theorems.size();
    }

    List<Concept.Proposal> concepts() {
        return List.copyOf(concepts);
    }

    List<String> sources() {
        return List.copyOf(sources);
    }

    LeanVerifier.Batch recheck(List<Saved> saved, Path directory, long budgetMillis)
            throws IOException, InterruptedException {
        if (!names.isEmpty()) throw new IllegalStateException("Batch must restore into an empty corpus");
        var declarations = new ArrayList<LeanVerifier.Declaration>();
        for (var item : saved) {
            if (item.concept() != null) {
                var c = item.concept();
                declarations.add(new LeanVerifier.Declaration("Genesis." + c.name(), c.kind(), Concept.lean(c), item.audit()));
            } else if (item.definition() != null) {
                var d = item.definition();
                declarations.add(new LeanVerifier.Declaration("Genesis.f" + d.id(), "definition",
                    LeanEmitter.definition(d), item.audit()));
            } else {
                var t = item.theorem();
                declarations.add(new LeanVerifier.Declaration("Genesis.t" + t.id(), "theorem",
                    LeanEmitter.theorem(t), item.audit()));
            }
        }
        var result = verifier.recheck(directory, declarations, budgetMillis);
        for (int i = 0; i < saved.size(); i++) {
            var item = saved.get(i);
            var declaration = declarations.get(i);
            if (item.concept() != null) concepts.add(item.concept());
            else if (item.definition() != null) definitions.add(item.definition());
            else theorems.add(item.theorem());
            names.add(declaration.name());
            sources.add(declaration.source());
        }
        return result;
    }

    LeanVerifier.Outcome submit(Concept.Proposal concept, Path directory, long remaining)
            throws IOException, InterruptedException {
        var outcome = submit("Genesis." + concept.name(), concept.kind(), Concept.lean(concept), directory, remaining);
        if (outcome.decision().status() == LeanVerifier.Status.VERIFIED) concepts.add(concept);
        return outcome;
    }

    LeanVerifier.Outcome submit(Definition d, Path directory, long remaining) throws IOException, InterruptedException {
        String name = "Genesis.f" + d.id();
        var result = submit(name, "definition", LeanEmitter.definition(d), directory, remaining);
        if (result.decision().status() == LeanVerifier.Status.VERIFIED) definitions.add(d);
        return result;
    }

    LeanVerifier.Outcome submit(Theorem t, Path directory, long remaining) throws IOException, InterruptedException {
        String name = "Genesis.t" + t.id();
        var result = submit(name, "theorem", LeanEmitter.theorem(t), directory, remaining);
        if (result.decision().status() == LeanVerifier.Status.VERIFIED) theorems.add(t);
        return result;
    }

    private LeanVerifier.Outcome submit(String name, String kind, String source, Path directory, long remaining)
            throws IOException, InterruptedException {
        if (names.contains(name)) throw new IllegalArgumentException("Duplicate declaration " + name);
        var outcome = verifier.verify(directory, sources, names, name, kind, source, remaining);
        if (outcome.decision().status() == LeanVerifier.Status.VERIFIED) {
            sources.add(source);
            names.add(name);
        }
        return outcome;
    }
}
