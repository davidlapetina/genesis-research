package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static genesis.LeanVerifier.Declaration;

final class AgentKnowledge021 {
    record Trial(ProofFirst021.World world,int slot,String mechanism,AgentSearch021.Result access,AgentSearch021.Result withheld) {}
    static void run(Path root,Function<int[],float[]> model) throws Exception {
        var home=Files.createDirectories(root.resolve("knowledge-withholding"));
        var result=home.resolve("results.json");
        if(Files.exists(result)) return;
        var verifier=ObservationStudy.verifier();
        var primary=List.of(JsonFiles.JSON.readValue(root.resolve("assessment/development-trained-frozen/trials.json").toFile(),AgentEval021.Trial[].class));
        var examples=List.of(JsonFiles.JSON.readValue(root.resolve("corpus.json").toFile(),AgentCorpus021.Material[].class));
        var rows=new ArrayList<Trial>();
        for(var world:examples) {
            var w=world.world();
            if(!w.split().equals("development")||!w.family().endsWith("fold")) continue;
            var acquired=primary.stream().filter(r->r.world().equals(w)&&r.slot()==0&&r.result().status().equals("VERIFIED")).findFirst();
            if(acquired.isEmpty()) continue;
            var casePath=Files.createDirectories(home.resolve(w.family()+"-"+w.seed()));
            var a=acquired.orElseThrow();
            Factory012.check(Path.of(a.result().source()),a.result().audit().sourceSha256());
            var program=ProofFirst021.make(w);
            var replay=new AgentEnvironment021(program.spec(),a.target(),List.of());
            for(var action:a.result().successfulPath()) {
                var stepped=replay.step(action,casePath,verifier);
                if(!stepped.admitted()) throw new IllegalStateException("The acquired theorem path changed");
            }
            String name="Genesis.acquiredInduction";
            var declaration=new Declaration(name,"theorem","theorem acquiredInduction : "+a.target().lean()+" := "+replay.certificate(),null);
            var nativeProof=Native015.check(verifier,casePath.resolve("admission"),program.spec().basis(),List.of(declaration),8000);
            var audit=nativeProof.roots().get(name);
            var verified=new Induction019.Fact(name,a.target(),new Declaration(name,declaration.kind(),declaration.source(),audit),
                casePath.resolve("admission/Candidate.lean").toString(),nativeProof.batch().sourceSha256());
            for(var e:world.examples()) {
                if(e.available().isEmpty()) continue;
                long seed=218237L+w.seed()*17L+e.slot();
                var access=AgentSearch021.search(program.spec(),e.goal(),List.of(verified),"trained",model,
                    casePath.resolve("access-"+e.slot()),verifier,seed);
                var held=AgentSearch021.search(program.spec(),e.goal(),List.of(),"trained",model,
                    casePath.resolve("withheld-"+e.slot()),verifier,seed);
                rows.add(new Trial(w,e.slot(),e.mechanism(),access,held));
            }
        }
        Storage015.commit(result,rows);
    }
    private AgentKnowledge021() {}
}
