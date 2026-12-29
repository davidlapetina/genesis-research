package genesis;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

import static genesis.Syntax.*;

final class CorpusRetrieval {
    record Entry(int id, Equation equation, List<Variable> binders, String kind) {}
    record Instance(Proof proof, List<String> trace) {}

    static List<Entry> equalities(List<Concept.Proposal> verified) {
        var entries = new ArrayList<Entry>();
        for (var c : verified) {
            switch (c.shape()) {
                case Concept.Generalized g -> entries.add(new Entry(c.id(), g.statement(), g.statement().binders(), "generalization"));
                case Concept.ProvenFamily g -> entries.add(new Entry(c.id(), g.statement(), g.statement().binders(), "certified-family"));
                case Concept.Fold f -> entries.add(new Entry(c.id(), f.statement(), f.statement().binders(), "definitionally-expanded-fold"));
                case Concept.Witness w -> {
                    var equation = w.body().equation();
                    if (w.body().quantified().isEmpty()) entries.add(new Entry(c.id(), equation, equation.binders(), "unfolded-relation-witness"));
                }
                default -> { }
            }
        }
        return List.copyOf(entries);
    }

    static Instance instantiate(List<Entry> entries, Equation goal, java.util.function.BooleanSupplier expired) {
        var details = new ArrayList<String>();
        int checked = 0;
        for (var entry : entries) {
            if (expired.getAsBoolean() || checked++ == 64) break;
            var pattern = entry.equation();
            for (boolean reverse : List.of(false, true)) {
                Term left = reverse ? pattern.right() : pattern.left();
                Term right = reverse ? pattern.left() : pattern.right();
                if (left instanceof Call l && (!(goal.left() instanceof Call r) || l.id() != r.id())) continue;
                if (right instanceof Call l && (!(goal.right() instanceof Call r) || l.id() != r.id())) continue;
                var bindings = new EnumMap<Variable, Term>(Variable.class);
                String source = "c" + entry.id() + ":" + entry.kind();
                if (!ProofSearch.match(left, goal.left(), entry.binders(), bindings)
                    || !ProofSearch.match(right, goal.right(), entry.binders(), bindings)
                    || bindings.size() != entry.binders().size()) {
                    details.add(source + ":instance-substitution-rejected");
                    continue;
                }
                var args = entry.binders().stream().map(bindings::get).toList();
                var proof = new ConceptLemma(entry.id(), args);
                details.add(source + ":instance-substitution-confirmed:" + bindings);
                return new Instance(reverse ? new Symm(proof) : proof, List.copyOf(details));
            }
        }
        return new Instance(null, List.copyOf(details));
    }

    /** Equality symmetry and bijective binder renaming are the only unsubmitted suppressions. */
    static Entry duplicate(Equation goal, List<Entry> entries) {
        String key = goal.canonical();
        return entries.stream().filter(e -> key.equals(e.equation().canonical())).findFirst().orElse(null);
    }

    private CorpusRetrieval() {}
}
