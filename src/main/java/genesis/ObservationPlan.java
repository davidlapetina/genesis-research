package genesis;

import java.util.List;
import java.util.Set;

record ObservationPlan(int version, List<Family> families, Generation generation, Investigation investigation,
                       Readiness readiness, String scope, String competition, String identity, boolean productionPromotion) {
    record Family(int id, String role, long seed, List<String> lower, List<String> upper) {
        Family {
            if (id < 6300 || !Set.of("train", "validation", "test").contains(role)) {
                throw new IllegalArgumentException("Invalid observational family");
            }
        }
    }

    record Generation(int nodes, int depth, int calls, int maxVariables, int terms, int perRootPerSize,
                      int generationWork, int recursionDepth, int valueNodes, int cacheEntries, int evaluationWork,
                      int valueDepth, int valuesPerSort, int discoveryInputs, int challengeInputs, int representatives,
                      int pairs, int offers, int frontierMillis) {
        Generation {
            if (nodes < 2 || nodes > 10 || depth < 2 || depth > 7 || calls < 1 || calls > 5
                || maxVariables != 2 || terms < 32 || terms > 2048 || perRootPerSize < 2 || perRootPerSize > 80
                || generationWork < 1000 || generationWork > 250_000 || recursionDepth < 1 || recursionDepth > 64
                || valueNodes < 4 || valueNodes > 128 || cacheEntries < 16 || cacheEntries > 8192
                || evaluationWork < 1000 || evaluationWork > 500_000 || valueDepth < 2 || valueDepth > 4
                || valuesPerSort < 8 || valuesPerSort > 24 || discoveryInputs < 2 || challengeInputs < 4
                || discoveryInputs + challengeInputs > valuesPerSort || representatives < 2 || representatives > 12
                || pairs < offers || pairs > 96 || offers < 2 || offers > 12 || frontierMillis < 100 || frontierMillis > 6000) {
                throw new IllegalArgumentException("Unbounded observational generation");
            }
        }
    }

    record Investigation(int proofWork, int nativeMillis, int exhaustiveThrough, int sampleAbove, long salt) {
        Investigation {
            if (proofWork != 384 || nativeMillis != 8000 || exhaustiveThrough != 5 || sampleAbove != 5) {
                throw new IllegalArgumentException("Unregistered investigation budget");
            }
        }
    }

    record Readiness(int train, int validation, int distinctTrain, int distinctValidation, int lineagesPerRole,
                     int developmentTrain, int developmentCheck, int developmentCheckFamily,
                     int developmentEpochs, int developmentSeed) {}

    ObservationPlan {
        if (version != 1 || productionPromotion || families.isEmpty() || families.size() > 18
            || families.stream().map(Family::id).distinct().count() != families.size()
            || !Set.copyOf(families.stream().map(Family::role).toList()).equals(Set.of("train", "validation", "test"))
            || families.stream().noneMatch(f -> f.id() == readiness.developmentCheckFamily() && f.role().equals("train"))
            || readiness.train() < 100 || readiness.validation() < 30 || readiness.lineagesPerRole() < 2
            || readiness.developmentTrain() < 6 || readiness.developmentCheck() < 1
            || readiness.developmentEpochs() != 4) {
            throw new IllegalArgumentException("Invalid observational research registration");
        }
    }
}
