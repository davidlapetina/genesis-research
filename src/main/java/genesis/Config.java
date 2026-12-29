package genesis;

record Config(long seed, int rounds, int definitionsPerRound, int termSize, int terms,
              int candidatesPerRound, int proofsPerRound, int rewriteSteps, int rewriteSize,
              int recursionLimit, int valueLimit, int verificationMillis, int runMillis,
              int leanHeartbeats) {
    static Config defaults(long seed) {
        return new Config(seed, 2, 1, 5, 4500, 600, 20, 28, 70, 35, 120,
            5000, 120000, 200000);
    }

    Config {
        range(rounds, 1, 8);
        range(definitionsPerRound, 1, 4);
        range(termSize, 3, 8);
        range(terms, 8, 5000);
        range(candidatesPerRound, 1, 1500);
        range(proofsPerRound, 1, 50);
        range(rewriteSteps, 1, 80);
        range(rewriteSize, termSize, 120);
        range(recursionLimit, 7, 100);
        range(valueLimit, recursionLimit, 1000);
        range(verificationMillis, 100, 60000);
        range(runMillis, 100, 600000);
        range(leanHeartbeats, 1000, 4000000);
    }

    private static void range(int value, int min, int max) {
        if (value < min || value > max) throw new IllegalArgumentException("Search budget out of range: " + value);
    }
}
