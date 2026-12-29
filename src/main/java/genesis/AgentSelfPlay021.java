package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

final class AgentSelfPlay021 {
    record Trial(ProofFirst021.World world,int slot,Territory018.Goal conjecture,String outcome,
                 AgentSearch021.Result agent,Theory018.Resolution skeptic) {}
    static void run(Path root,Function<int[],float[]> model) throws Exception {
        var selected=Study017.read(root.resolve("model/selected.json"));
        if(selected.required("verified").asInt()<12) throw new IllegalStateException("Supervisor has not qualified a diagnostic");
        var home=Files.createDirectories(root.resolve("self-play"));
        var result=home.resolve("results.json");
        if(Files.exists(result)) return;
        var verifier=ObservationStudy.verifier();
        var rows=new ArrayList<Trial>();
        for(var family:ProofFirst021.FAMILIES) {
            var world=ProofFirst021.world("self-play",family,219721);
            var spec=ProofFirst021.make(world).spec();
            var unique=new HashSet<String>();
            for(int i=0;i<3;i++) {
                var goal=AgentSearch021.conjecture(spec,spec.focus(),model,219721L+i*31L+family.hashCode());
                if(goal==null || goal.conclusion().left().equals(goal.conclusion().right()) ||
                    !unique.add(Lineage019.canonical(goal))) {
                    rows.add(new Trial(world,i,goal,"FILTERED",null,null));continue;
                }
                var path=Files.createDirectories(home.resolve(family+"-"+i));
                var agent=AgentSearch021.search(spec,goal,List.of(),"trained",model,path.resolve("agent"),verifier,219721L+i);
                var skeptical=Theory018.research(spec,goal,path.resolve("skeptic"),verifier,new ArrayList<>(),"direct",false,219721L+i);
                if(agent.status().equals("VERIFIED")&&skeptical.status().equals("REFUTED"))
                    throw new IllegalStateException("Conflicting independently audited results");
                String status=agent.status().equals("VERIFIED")?"NEURAL_PROOF":skeptical.status().equals("REFUTED")?"CERTIFIED_REFUTATION":
                    skeptical.status().equals("PROVED")?"SYMBOLIC_PROOF":"UNRESOLVED";
                rows.add(new Trial(world,i,goal,status,agent,skeptical));
            }
        }
        Storage015.commit(result,Map.of("protocol",Curriculum.sha(Path.of("V021_SELF_PLAY_REGISTRATION.md")),
            "checkpoint",selected.required("sha256").asText(),"weightUpdates",false,"trials",rows));
    }
    private AgentSelfPlay021() {}
}
