package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;

final class LandmarkCampaign024 {
    private static final int WALL=3200;
    private static final List<String> ARMS=List.of("frozen","direct","forward","backward","bidirectional","memo-withheld");

    record Planning(List<LandmarkGraph024.Node> nodes,int ruleTests,int expanded,long nanos) {}
    record Trial(LandmarkProblems024.Problem problem,String arm,String status,ExperienceSearch022.Result frozen,
                 LandmarkProof024.Attempt direct,LandmarkDiscovery024.Pool hypotheses,Planning generated,
                 LandmarkGraph024.Result graph,List<LandmarkProof024.Attempt> forwardAttempts,
                 Induction019.Fact verified,List<String> acquiredUsed,long elapsedNanos) {}

    static void run(Path root) throws Exception {
        if(!Study017.read(root.resolve("planning-gate.json")).required("qualified").asBoolean())
            throw new IllegalStateException("The forensic gate is closed");
        var problems=LandmarkProblems024.read(root);
        var verifier=ObservationStudy.verifier();
        for(String arm:ARMS) {
            var out=Files.createDirectories(root.resolve("qualified-prospective").resolve(arm));
            var index=out.resolve("trials.json");
            if(Files.exists(index)) continue;
            var rows=new ArrayList<Trial>();
            for(var problem:problems) {
                var job=Files.createDirectories(out.resolve(problem.id()));
                var result=job.resolve("trial.json");
                var row=Files.exists(result)?JsonFiles.JSON.readValue(result.toFile(),Trial.class):attempt(job,problem,arm,verifier);
                if(!Files.exists(result)) Storage015.commit(result,row);
                rows.add(row);
            }
            Storage015.commit(index,rows);
            System.out.printf("%s %d/%d verified%n",arm,rows.stream().filter(r->r.status().equals("VERIFIED")).count(),rows.size());
        }
    }

    private static Trial attempt(Path job,LandmarkProblems024.Problem problem,String arm,LeanVerifier verifier) throws Exception {
        var spec=StrategyProblems023.spec(problem.world());
        long start=System.nanoTime(),deadline=start+WALL*1_000_000L;
        var target=problem.goal();
        if(arm.equals("frozen")) {
            var frozen=ExperienceSearch022.search(spec,target,List.of(),"random-hybrid",null,job.resolve("frozen"),verifier,
                83L+problem.world().seed(),remaining(deadline),null);
            return new Trial(problem,arm,frozen.status(),frozen,null,null,null,null,List.of(),null,List.of(),System.nanoTime()-start);
        }
        var direct=LandmarkProof024.prove(job.resolve("direct"),spec,target,List.of(),verifier,deadline,48000);
        if(arm.equals("direct")||direct.fact()!=null||remaining(deadline)==0)
            return new Trial(problem,arm,direct.status(),null,direct,null,null,null,List.of(),direct.fact(),List.of(),System.nanoTime()-start);

        String direction=arm.equals("memo-withheld")?"bidirectional":arm;
        var hypotheses=LandmarkDiscovery024.collect(spec,target,direct.stalled(),direction,deadline);
        Planning structure=null;
        LandmarkGraph024.Result graph=null;
        var explored=new ArrayList<LandmarkProof024.Attempt>();
        var memory=new ArrayList<Induction019.Fact>();
        Induction019.Fact verified=null;
        if(!direction.equals("forward")&&remaining(deadline)>200) {
            var planner=new Planner(spec,hypotheses.candidates().stream().map(LandmarkDiscovery024.Candidate::goal).toList(),deadline);
            structure=planner.plan(target);
            boolean usable=structure.nodes().stream().anyMatch(x->x.id().equals("target")&&!x.alternatives().isEmpty());
            if(usable) {
                graph=LandmarkGraph024.execute(job.resolve("graph"),spec,structure.nodes(),"target",verifier,deadline,!arm.equals("memo-withheld"));
                verified=graph.root();
                for(var event:graph.events()) if(!event.node().equals("target")&&event.attempt()!=null&&event.attempt().fact()!=null)
                    memory.add(event.attempt().fact());
            }
        }
        if(verified==null&&(direction.equals("forward")||direction.equals("bidirectional"))) {
            var acquired=new HashSet<String>();
            var stable=new LinkedHashMap<String,Induction019.Fact>();
            for(var f:memory) stable.putIfAbsent(f.id(),f);
            memory=new ArrayList<>(stable.values());
            for(var fact:memory) acquired.add(Lineage019.canonical(fact.goal()));
            int ordinal=0;
            for(var candidate:hypotheses.candidates()) {
                if(remaining(deadline)<190||ordinal>=12) break;
                if(acquired.contains(Lineage019.canonical(candidate.goal()))) continue;
                var fit=LandmarkProof024.prove(job.resolve("forward").resolve("candidate-"+ordinal++),spec,candidate.goal(),
                    memory,verifier,deadline,18000);
                explored.add(fit);
                if(fit.fact()==null) continue;
                memory.add(fit.fact());
                acquired.add(Lineage019.canonical(fit.fact().goal()));
                var finish=LandmarkProof024.prove(job.resolve("forward").resolve("target-"+ordinal),spec,target,
                    memory,verifier,deadline,20000);
                explored.add(finish);
                if(finish.fact()!=null) { verified=finish.fact();break; }
            }
        }
        List<String> used=List.of();
        if(verified!=null) {
            var dependencies=verified.declaration().recorded().dependencies();
            used=memory.stream().map(Induction019.Fact::id).filter(dependencies::contains).distinct().sorted().toList();
        }
        return new Trial(problem,arm,verified!=null?"VERIFIED":remaining(deadline)==0?"CENSORED":"UNRESOLVED",
            null,direct,hypotheses,structure,graph,List.copyOf(explored),verified,used,System.nanoTime()-start);
    }

    private static int remaining(long deadline) { return (int)Math.max(0,(deadline-System.nanoTime())/1_000_000L); }

    /**
     * Turns hypothetical rewrite connections into OR plans. Each hyperedge carries every
     * equality used by its proposed derivation. The independent graph executor reproves them.
     */
    private static final class Planner {
        final Spec spec;
        final List<Goal> possible;
        final long deadline;
        final Map<Integer,LandmarkGraph024.Node> nodes=new LinkedHashMap<>();
        final LinkedHashSet<Integer> active=new LinkedHashSet<>();
        int tests,expanded;
        Planner(Spec spec,List<Goal> possible,long deadline) {
            this.spec=spec;this.possible=possible;this.deadline=Math.min(deadline,System.nanoTime()+750_000_000L);
        }

        Planning plan(Goal objective) throws Exception {
            long start=System.nanoTime();
            make(-1,objective,0);
            return new Planning(List.copyOf(nodes.values()),tests,expanded,System.nanoTime()-start);
        }

        private void make(int n,Goal goal,int depth) throws Exception {
            if(nodes.containsKey(n)) return;
            active.add(n);
            var alternatives=new ArrayList<LandmarkGraph024.Plan>();
            if(n>=0) alternatives.add(new LandmarkGraph024.Plan("independent-inference",List.of()));
            if(depth<3&&remaining(deadline)>0) {
                var allowed=new ArrayList<Integer>();
                for(int i=0;i<possible.size();i++) if(!active.contains(i)&&!reachesActive(i,new HashSet<>())) allowed.add(i);
                for(int route=0;route<2&&!allowed.isEmpty()&&remaining(deadline)>0;route++) {
                    var corpus=allowed.stream().map(possible::get).toList();
                    var hint=LandmarkProof024.suggest(spec,goal,corpus,deadline,15000);
                    tests+=hint.ruleTests();expanded+=hint.expanded();
                    var used=hint.needed().stream().map(allowed::get).toList();
                    if(used.isEmpty()||used.size()>5) break;
                    for(var child:used) make(child,possible.get(child),depth+1);
                    var required=used.stream().map(Planner::id).toList();
                    alternatives.add(new LandmarkGraph024.Plan(route==0?"typed-meeting":"alternative-typed-meeting",required));
                    allowed.remove(used.getFirst());
                }
            }
            nodes.put(n,new LandmarkGraph024.Node(id(n),goal,alternatives));
            active.remove(n);
        }

        private boolean reachesActive(int n,HashSet<Integer> seen) {
            if(active.contains(n)) return true;
            if(!seen.add(n)||!nodes.containsKey(n)) return false;
            for(var plan:nodes.get(n).alternatives())
                for(var p:plan.required()) if(reachesActive(Integer.parseInt(p.substring(1)),seen)) return true;
            return false;
        }

        private static String id(int n) { return n<0?"target":"n"+n; }
    }

    private LandmarkCampaign024() {}
}
