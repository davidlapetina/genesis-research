package genesis;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class ScaledFrontier094Test {
    @Test void scaledAcquisitionCanClassifyTwoRungsWithoutInventingA384Result() {
        var ordinary = result("RESOURCE_CENSORED", 768, List.of());
        var extended = result("VERIFIED", 1100, List.of());
        assertEquals("C", ScaledFrontier094.categorize(List.of(ordinary, extended), 0));
        assertEquals("B", ScaledFrontier094.categorize(List.of(result("VERIFIED", 282, List.of())), 0));
        assertEquals("BUDGET_AMBIGUOUS", ScaledFrontier094.categorize(
            List.of(result("RESOURCE_CENSORED", 500, List.of()), extended), 0));
    }

    @Test void diagnosticNonmonotonicityDoesNotProvideTrainingProofs() {
        assertEquals("NONMONOTONE", ScaledFrontier094.categorize(List.of(
            result("VERIFIED", 282, List.of()), result("RESOURCE_CENSORED", 768, List.of())), 1));
        var unknown = new ProofSearch091.Submission("test", "UNKNOWN", List.of(), null, null, null, 0, 0);
        assertEquals("AUDIT_CENSORED", ScaledFrontier094.categorize(List.of(
            result("RESOURCE_CENSORED", 768, List.of(unknown)), result("VERIFIED", 1200, List.of())), 0));
    }

    private static ProofSearch091.Result result(String status, int work, List<ProofSearch091.Submission> submissions) {
        return new ProofSearch091.Result(status, 1, new ProofSearch091.Counter(work, 0, 0, 0, 0,
            0, 0, 0, submissions.size(), 0, 0), submissions, List.of());
    }
}
