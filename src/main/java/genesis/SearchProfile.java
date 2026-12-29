package genesis;

record SearchProfile(int version, Config budget, int baseSize, int stepSize, int definitionProposals,
                     int initialExpressionSize, int growthEveryRounds, int proofWork,
                     Strategy strategy, Ranking ranking, Restoration restoration, Interest.Weights interest) {
    enum Strategy { NORMALIZE, PORTFOLIO }
    enum Ranking { SIZE, INTEREST }
    enum Restoration { SERIAL, BATCH }

    SearchProfile {
        if (version != 1 || budget == null || strategy == null || ranking == null || restoration == null || interest == null
            || baseSize < 1 || baseSize > 22 || stepSize < 2 || stepSize > 7
            || definitionProposals < 1 || definitionProposals > 20000
            || initialExpressionSize < 3 || initialExpressionSize > budget.termSize()
            || growthEveryRounds < 0 || growthEveryRounds > 10000 || proofWork < 1 || proofWork > 100000) {
            throw new IllegalArgumentException("Invalid exploration profile");
        }
    }

    static SearchProfile reference(Config budget) {
        return new SearchProfile(1, budget, 2, 3, 20000, budget.termSize(), 0, 100000,
            Strategy.NORMALIZE, Ranking.SIZE, Restoration.SERIAL, Interest.Weights.defaults());
    }

    int expressionSize(int round) {
        return growthEveryRounds == 0 ? initialExpressionSize
            : Math.min(budget.termSize(), initialExpressionSize + (round - 1) / growthEveryRounds);
    }

    SearchProfile withExpressionSize(int size) {
        return new SearchProfile(version, budget, baseSize, stepSize, definitionProposals, size, 0,
            proofWork, strategy, ranking, restoration, interest);
    }

    SearchProfile withProofSearch(int work, Strategy selected) {
        return new SearchProfile(version, budget, baseSize, stepSize, definitionProposals, initialExpressionSize,
            growthEveryRounds, work, selected, ranking, restoration, interest);
    }
}
