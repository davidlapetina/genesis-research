package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;

/** Research command boundary for interactive proof generation. */
public final class Agent021 {
    static final String REGISTRATION="fa255d4cd7380aef9fe2385e6abec508a78f0e638f6ad6b37acb1e6631e6cf10";
    public static void main(String[] args) throws Exception {
        Factory012.check(Path.of("V021_RESEARCH_PROTOCOL.md"),REGISTRATION);
        var run=Files.createDirectories(Path.of(args[0])).toRealPath();
        switch(args[1]) {
            case "corpus" -> AgentCorpus021.collect(run);
            case "export" -> AgentData021.export(run);
            case "assess" -> AgentEval021.assess(run,args[2],args[3],args[4],null);
            default -> throw new IllegalArgumentException("Expected a v0.21 research command");
        }
    }
    public static int assess(Path run,String split,String arm,String tag,Function<int[],float[]> prediction) throws Exception {
        return AgentEval021.assess(run,split,arm,tag,prediction);
    }
    public static void knowledge(Path run,Function<int[],float[]> prediction) throws Exception {
        AgentKnowledge021.run(run,prediction);
    }
    public static void selfPlay(Path run,Function<int[],float[]> prediction) throws Exception {
        AgentSelfPlay021.run(run,prediction);
    }
    public static void serve(Path run,int port,Function<int[],float[]> prediction) throws Exception {
        AgentLab021.serve(run,port,prediction);
    }
    private Agent021() {}
}
