package genesis;

import java.util.ArrayList;
import java.util.List;

final class ProceduralFamily {
    record Structure(int variant, int recursiveDepth, int baseDepth, List<Integer> arities,
                     List<Concept.Data> constructors, boolean predicates, boolean quantified,
                     boolean typeRelations, int expressionSize, SearchProfile.Strategy transformation) {}
    record Plan(int version, long seed, Structure structure, String fingerprint, String provenance,
                String foundation, SearchProfile profile, Concept.Options concepts, Correction correction) {}

    static Plan generate(long seed, int variant, String foundation) throws java.io.IOException {
        if (variant < 0 || variant > 65) throw new IllegalArgumentException("Family variant outside [0,65]");
        boolean research = variant >= 18;
        boolean extended = variant >= 12;
        int depth = 1 + (variant % 3 + (variant >= 48 ? (variant - 48) / 6 : 0)) % 3;
        int offset = variant >= 48 ? 16 + (variant - 48) % 6
            : research ? 6 + (variant - 18) / 3 : extended ? 4 + (variant - 12) / 3 : variant / 3;
        int arity = 1 + (variant / 2) % 3;
        var arities = arity == 1 ? List.of(1) : List.of(1, arity);
        var constructors = variant >= 48 ? List.of(
            new Concept.Data(List.of(1, depth, 1 + (variant - 48) % 6, 0, 3, 0, 2, 1 + (variant - 48) / 6, 0), variant % 2 == 0),
            new Concept.Data(List.of(1, 1 + (variant - 48) % 6, 0, depth, 1, 3, 0, 2, (variant - 48) / 6, 1), variant % 2 != 0)) : research ? List.of(
            new Concept.Data(List.of(1, variant / 3 % 5, depth, 0, 1 + variant % 5, 0, 2), variant % 2 == 0),
            new Concept.Data(List.of(1, depth, 0, variant / 3 % 5, 1, 1 + variant % 5, 0, 2), variant % 2 != 0)) : extended ? List.of(
            new Concept.Data(List.of(1, offset, depth, 0, depth), variant % 2 == 0),
            new Concept.Data(List.of(1, depth, 0, offset, 1, depth), variant % 2 != 0)) : List.of(
            new Concept.Data(List.of(1, 0, 1 + variant % 3), variant % 2 == 0),
            new Concept.Data(List.of(1, offset, 1, variant % 2), variant % 2 != 0));
        var transformation = variant % 2 == 0 ? SearchProfile.Strategy.NORMALIZE : SearchProfile.Strategy.PORTFOLIO;
        var structure = new Structure(variant, depth, offset, arities, constructors, variant % 3 != 1,
            variant % 3 != 2, true, 5 + variant % 2, transformation);
        String fingerprint = JsonFiles.sha256(JsonFiles.JSON.writeValueAsBytes(structure));
        String provenance = Experiment.digest("procedural-1:" + seed + ":" + fingerprint + ":" + foundation);
        var budget = new Config(seed, 1, 1, 7, 1200, 75, 4, 28, 70, 35, 120, 5000, 120000, 200000);
        var profile = new SearchProfile(1, budget, extended ? Math.max(2, offset + 1) : 5, 6, 384, structure.expressionSize(), 1, 384,
            transformation, SearchProfile.Ranking.SIZE, SearchProfile.Restoration.BATCH, Interest.Weights.defaults());
        var concepts = new Concept.Options(1, arities, structure.predicates(), true, structure.quantified(),
            false, true, false, 8);
        return new Plan(1, seed, structure, fingerprint, provenance, foundation, profile, concepts,
            new Correction(1, research, research && variant % 2 != 0, false, research, depth));
    }

    static List<ConceptSearch.Candidate> structures(Plan plan, List<Concept.Proposal> known) {
        var proposals = new ArrayList<ConceptSearch.Candidate>();
        for (var shape : plan.structure().constructors()) {
            if (known.stream().noneMatch(prior -> prior.shape().equals(shape))) {
                proposals.add(new ConceptSearch.Candidate(shape, List.of()));
            }
        }
        if (!plan.structure().typeRelations()) return proposals;
        var types = known.stream().filter(p -> p.shape() instanceof Concept.Data).limit(2).toList();
        if (types.size() == 2) {
            var a = types.get(0);
            var b = types.get(1);
            int i = unaryConstructor((Concept.Data) a.shape());
            int j = unaryConstructor((Concept.Data) b.shape());
            if (i >= 0 && j >= 0) proposals.add(new ConceptSearch.Candidate(new Concept.TypeRelation(a.id(), i, b.id(), j), List.of()));
        }
        return proposals;
    }

    private static int unaryConstructor(Concept.Data data) {
        for (int i = 0; i < data.fields().size(); i++) {
            if (data.fields().get(i) == 1 && (!data.recursive() || i == 0)) return i;
        }
        return -1;
    }

    private ProceduralFamily() {}
}
