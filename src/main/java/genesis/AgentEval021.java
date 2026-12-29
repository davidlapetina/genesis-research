package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

final class AgentEval021 {
    record Trial(ProofFirst021.World world,int slot,String mechanism,Territory018.Goal target,AgentSearch021.Result result) {}

    static int assess(Path run,String split,String arm,String tag,Function<int[],float[]> model) throws Exception {
        if(!List.of("validation","development").contains(split) || !List.of("random","symbolic","untrained","trained","hybrid").contains(arm) ||
            !tag.matches("[a-z0-9-]{1,48}")) throw new IllegalArgumentException("Unregistered assessment");
        var root=Files.createDirectories(run.resolve("assessment").resolve(split+"-"+arm+"-"+tag));
        var index=root.resolve("trials.json");
        if(Files.exists(index)) {
            var stored=List.of(JsonFiles.JSON.readValue(index.toFile(),Trial[].class));
            for(var item:stored) if(item.result().status().equals("VERIFIED"))
                Factory012.check(Path.of(item.result().source()),item.result().audit().sourceSha256());
            return (int)stored.stream().filter(x->x.result().status().equals("VERIFIED")).count();
        }
        var verifier=ObservationStudy.verifier();
        var corpus=List.of(JsonFiles.JSON.readValue(run.resolve("corpus.json").toFile(),AgentCorpus021.Material[].class));
        var results=new ArrayList<Trial>();
        for(var world:corpus) {
            if(!world.world().split().equals(split)) continue;
            var spec=ProofFirst021.make(world.world()).spec();
            for(var row:world.examples()) {
                var job=Files.createDirectories(root.resolve(world.world().family()+"-"+world.world().seed()+"-"+row.slot()));
                var file=job.resolve("trial.json");
                if(Files.exists(file)) {
                    var existing=JsonFiles.JSON.readValue(file.toFile(),Trial.class);
                    if(!existing.target().equals(row.goal())) throw new IllegalStateException("Assessment identity changed");
                    if(existing.result().status().equals("VERIFIED"))
                        Factory012.check(Path.of(existing.result().source()),existing.result().audit().sourceSha256());
                    results.add(existing);
                    continue;
                }
                var answer=AgentSearch021.search(spec,row.goal(),row.available(),arm,model,job,verifier,215001L+row.world().seed()*17L+row.slot());
                var trial=new Trial(world.world(),row.slot(),row.mechanism(),row.goal(),answer);
                Storage015.commit(file,trial);
                results.add(trial);
            }
        }
        Storage015.commit(index,results);
        int verified=(int)results.stream().filter(x->x.result().status().equals("VERIFIED")).count();
        Storage015.commit(root.resolve("summary.json"),Map.of("verified",verified,"targets",results.size(),"arm",arm,"split",split));
        System.out.printf("%s %s %s: %d / %d%n",split,arm,tag,verified,results.size());
        return verified;
    }
    private AgentEval021() {}
}
