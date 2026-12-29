package genesis;

record Correction(int version, boolean guided, boolean refine, boolean compressionRanking, boolean curriculum,
                  int familyPolicy) {
    static final Correction OFF = new Correction(1, false, false, false, false, 0);

    Correction {
        if (version != 1 && version != 2 || familyPolicy < 0 || (version == 1 ? familyPolicy > 3
            : (familyPolicy & 63) > 55 || (familyPolicy >>> 6) > 127) || (refine && !guided)
            || (compressionRanking && !guided)) throw new IllegalArgumentException("Invalid correction profile");
    }

    int definitionPolicy() { return version == 1 ? familyPolicy : 0; }
    int structuralLevel() { return version == 2 ? (familyPolicy & 63) / 8 : 0; }
    boolean fullRetrieval() { return version == 2 && (familyPolicy & 1) != 0; }
    boolean crossRedundancy() { return version == 2 && (familyPolicy & 2) != 0; }
    int diversity() { return version == 2 ? (familyPolicy & 4) != 0 ? 127 : familyPolicy >>> 6 : 0; }

    int level(int round, int definitions, int theorems, int reused) {
        if (!curriculum) return 6;
        int attained = Math.min(6, (definitions == 0 ? 0 : definitions + 1) + theorems / 4 + reused / 2);
        // Periodic exploration reserves room above the currently observed frontier.
        return round % 3 == 0 ? Math.min(6, attained + 2) : attained;
    }
}
