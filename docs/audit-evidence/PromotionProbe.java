package genesis.learning;

import java.util.List;

public final class PromotionProbe {
    public static void main(String[] args) throws Exception {
        var lock = Data.JSON.readTree("""
            {"candidates":[{"included":true},{"included":true}],"cohorts":{},"branches":{}}
            """);
        var result = Data.JSON.readTree("""
            {"uniqueSnapshots":{"states":9,"policies":{
              "candidate":{"verifiedPrimary":6,"unknownUtility":0,"meanUtility":1.1,
                "stepsPerAdmission":10,"branchMsPerAdmission":50},
              "interest":{"verifiedPrimary":3,"unknownUtility":9,"meanUtility":0.5,
                "stepsPerAdmission":20,"branchMsPerAdmission":70}
            }}}
            """);
        System.out.println(Data.JSON.writeValueAsString(Gate.judge(lock, result, "candidate", List.of("interest"), 2, 8)));
    }
}
