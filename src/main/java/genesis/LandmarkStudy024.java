package genesis;

import java.nio.file.Files;
import java.nio.file.Path;

public final class LandmarkStudy024 {
    public static void main(String[] args) throws Exception {
        Factory012.check(Path.of("V024_RESEARCH_PROTOCOL.md"),"0bb5d0c94e74bfdce9189e7e27c6fa6ce23dee87bab0d8f43b0e16688073350c");
        var root=Files.createDirectories(Path.of(args[0]));
        switch(args[1]) {
            case "forensics" -> LandmarkForensics024.run(root);
            case "prepare" -> {
                if(!Study017.read(root.resolve("planning-gate.json")).required("qualified").asBoolean())
                    throw new IllegalStateException("The forensic gate is closed");
                LandmarkProblems024.prepare(root);
            }
            case "final" -> LandmarkCampaign024.run(root);
            default -> throw new IllegalArgumentException("Expected forensics, prepare or final");
        }
    }
}
