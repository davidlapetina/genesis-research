package genesis;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static genesis.StrategyLanguage023.*;

final class StrategyDiagnostic023 {
    record Trial(ProofFirst021.World world, Territory018.Goal goal,Result fixed,Result generalized,
                 ExperienceSearch022.Result portfolio) {}

    static void run(Path root) throws Exception {
        var path=Files.createDirectories(root.resolve("induction-motive"));
        var result=path.resolve("results.json");
        if(Files.exists(result)) return;
        var seen=new HashSet<String>();
        for(var file:List.of("runs/v021-agent/corpus.json","runs/v022-experience/acquisition.json",
                             "runs/v022-experience/control.json","runs/v022-experience/probe.json",
                             "runs/v022-experience/validation.json","runs/v022-experience/assessment.json")) {
            for(var world:JsonFiles.JSON.readValue(Path.of(file).toFile(),AgentCorpus021.Material[].class)) seen.add(world.foundation());
        }
        var enrolled=new ArrayList<ProofFirst021.World>();
        for(var family:List.of("list-fold","tree-fold")) {
            int n=0;
            for(int seed=235001;n<2;seed++) {
                var world=ProofFirst021.world("strategy-induction-diagnostic",family,seed);
                var basis=ProofFirst021.make(world).spec().basis();
                var key=Experiment.digest(basis.stream().map(LeanVerifier.Declaration::source).reduce("",String::concat));
                if(!seen.add(key)) continue;
                enrolled.add(world);n++;
            }
        }
        Study017.commitOrCompare(path.resolve("commitment.json"),enrolled);
        var verifier=ObservationStudy.verifier();
        var rows=new ArrayList<Trial>();
        var generate=AgentCorpus021.class.getDeclaredMethod("make",Path.class,ProofFirst021.World.class,LeanVerifier.class);
        generate.setAccessible(true);
        var nativeFolder=Files.createDirectories(path.resolve("isolated-feasibility"));
        for(var world:enrolled) {
            var folder=Files.createDirectories(path.resolve(world.family()+"-"+world.seed()));
            var record=folder.resolve("trial.json");
            if(Files.exists(record)) { rows.add(JsonFiles.JSON.readValue(record.toFile(),Trial.class));continue; }
            AgentCorpus021.Material certified;
            try { certified=(AgentCorpus021.Material)generate.invoke(null,nativeFolder,world,verifier); }
            catch(InvocationTargetException failure) { throw new IllegalStateException(failure.getCause()); }
            var p=certified.examples().getFirst();
            Factory012.check(Path.of(p.certificate()),p.digest());
            var spec=ProofFirst021.make(world).spec();
            var continuation=op(Code.DESCEND,3,op(Code.CHOICE,0,op(Code.NORMALIZE,0),op(Code.INDUCT,3)));
            var fixed=execute(op(Code.THEN,0,op(Code.INDUCT,0),continuation),spec,p.goal(),List.of(),Map.of(),folder.resolve("fixed"),verifier,1200);
            var generalized=execute(op(Code.THEN,0,op(Code.GENERALIZE,0),continuation),spec,p.goal(),List.of(),Map.of(),folder.resolve("generalized"),verifier,1200);
            var portfolio=ExperienceSearch022.search(spec,p.goal(),List.of(),"random-hybrid",null,folder.resolve("portfolio"),verifier,83L+world.seed(),1200,null);
            var trial=new Trial(world,p.goal(),fixed,generalized,portfolio);
            Storage015.commit(record,trial);
            rows.add(trial);
        }
        Storage015.commit(result,rows);
    }
}
