package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static genesis.StrategyProblems023.Problem;
import static genesis.StrategyLanguage023.*;

final class StrategyPortfolio023 {
    static final int WALL=1200;
    record Run(Problem problem,String status,String solvedBy,List<Result> strategies,List<String> candidates,
               ExperienceSearch022.Result fallback,Repair019.Proof induction,long nanos) {}

    static Run baseline(Problem problem,String arm,Path path,LeanVerifier verifier) throws Exception {
        var spec=StrategyProblems023.spec(problem.world());
        long start=System.nanoTime();
        Files.createDirectories(path);
        if(arm.equals("induction")) {
            var proof=Repair019.proof(path,spec,problem.goal(),verifier,List.of(),22000,false);
            long time=System.nanoTime()-start;
            String status=time>WALL*1_000_000L?"CENSORED":proof.fact()!=null?"VERIFIED":proof.status();
            return new Run(problem,status,arm,List.of(),List.of(),null,proof,time);
        }
        var result=ExperienceSearch022.search(spec,problem.goal(),List.of(),arm,null,path,verifier,83L+problem.world().seed(),remaining(start),null);
        long time=System.nanoTime()-start;
        return new Run(problem,time>WALL*1_000_000L?"CENSORED":result.status(),arm,List.of(),List.of(),result,null,time);
    }

    static Run portfolio(Problem problem,List<Node> programs,Map<String,Node> library,Path path,LeanVerifier verifier) throws Exception {
        var spec=StrategyProblems023.spec(problem.world());
        long start=System.nanoTime();
        var trials=new ArrayList<Result>();
        var candidates=new ArrayList<String>();
        for(var program:programs) {
            int remain=remaining(start);
            if(remain<80) break;
            var result=execute(program,spec,problem.goal(),List.of(),library,path.resolve(program.id()),verifier,Math.min(800,remain));
            trials.add(result);candidates.add(program.id());
            if(result.status().equals("VERIFIED")&&remaining(start)>0)
                return new Run(problem,"VERIFIED",program.id(),List.copyOf(trials),List.copyOf(candidates),null,null,System.nanoTime()-start);
        }
        var result=remaining(start)>0?ExperienceSearch022.search(spec,problem.goal(),List.of(),"random-hybrid",null,path.resolve("fallback"),
            verifier,83L+problem.world().seed(),remaining(start),null):null;
        long time=System.nanoTime()-start;
        return new Run(problem,result==null||time>WALL*1_000_000L?"CENSORED":result.status(),"fallback",
            List.copyOf(trials),List.copyOf(candidates),result,null,time);
    }

    private static int remaining(long start) { return Math.max(0,WALL-(int)((System.nanoTime()-start)/1_000_000L)); }

    static List<Run> assess(Path directory,List<Problem> problems,String arm,List<Node> programs,Map<String,Node> library,
                            LeanVerifier verifier) throws Exception {
        Files.createDirectories(directory);
        var index=directory.resolve("runs.json");
        if(Files.exists(index)) return List.of(JsonFiles.JSON.readValue(index.toFile(),Run[].class));
        var all=new ArrayList<Run>();
        for(var problem:problems) {
            var path=Files.createDirectories(directory.resolve(problem.id()));
            var record=path.resolve("trial.json");
            var result=Files.exists(record)?JsonFiles.JSON.readValue(record.toFile(),Run.class):
                programs==null?baseline(problem,arm,path,verifier):portfolio(problem,programs,library,path,verifier);
            if(!Files.exists(record)) Storage015.commit(record,result);
            all.add(result);
        }
        Storage015.commit(index,all);
        System.out.printf("%s: %d/%d verified%n",directory,verified(all),all.size());
        return all;
    }

    static int verified(List<Run> runs) { return (int)runs.stream().filter(r->r.status().equals("VERIFIED")).count(); }
}
