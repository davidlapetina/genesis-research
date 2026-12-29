package genesis;

import java.nio.file.Files;
import java.nio.file.Path;

public final class StrategyStudy023 {
    public static void main(String[] args) throws Exception {
        var path=Files.createDirectories(Path.of(args[0]));
        switch(args[1]) {
            case "prepare" -> StrategyProblems023.prepare(path);
            case "calibrate" -> calibrate(path);
            case "develop" -> StrategyEvolution023.develop(path);
            case "final" -> StrategyEvolution023.evaluate(path);
            case "diagnostic" -> StrategyDiagnostic023.run(path);
            default -> throw new IllegalArgumentException("Expected prepare, calibrate, develop, final or diagnostic");
        }
    }

    static boolean calibrate(Path run) throws Exception {
        var gate=run.resolve("calibration-gate.json");
        if(Files.exists(gate)) return Study017.read(gate).required("qualified").asBoolean();
        var problems=StrategyProblems023.read(run,"calibration");
        var verifier=ObservationStudy.verifier();
        var scores=new java.util.TreeMap<String,Integer>();
        for(var arm:java.util.List.of("symbolic","random-hybrid","induction"))
            scores.put(arm,StrategyPortfolio023.verified(StrategyPortfolio023.assess(
                run.resolve("calibration-controls").resolve(arm),problems,arm,null,java.util.Map.of(),verifier)));
        double rate=(double)scores.values().stream().mapToInt(Integer::intValue).max().orElseThrow()/problems.size();
        boolean qualified=rate>=.15&&rate<=.80;
        Study017.commitOrCompare(gate,java.util.Map.of("qualified",qualified,"targets",problems.size(),"controlSuccess",scores,"strongestRate",rate,
            "clarification",Curriculum.sha(Path.of("V023_CONTROL_REGISTRATION.md"))));
        return qualified;
    }
}
