package genesis;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;

/** A proof hypergraph. Each alternative requires all of its declared dependencies. */
final class LandmarkGraph024 {
    record Plan(String origin,List<String> required) {
        Plan { required=List.copyOf(required); }
    }
    record Node(String id,Goal goal,List<Plan> alternatives) {
        Node {
            if(!id.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Invalid graph node");
            alternatives=List.copyOf(alternatives);
        }
    }
    record Event(String node,String plan,String outcome,List<String> requirements,LandmarkProof024.Attempt attempt) {}
    record Result(String status,Induction019.Fact root,List<Event> events,int independentFacts,int cacheHits,long elapsedNanos) {}
    private record Entry(Induction019.Fact fact,List<Induction019.Fact> context) {}

    static Result execute(Path output,Spec spec,List<Node> nodes,String root,LeanVerifier verifier,long deadline,boolean reuse) throws Exception {
        long start=System.nanoTime();
        var index=new LinkedHashMap<String,Node>();
        var normalized=new HashSet<String>();
        for(var node:nodes) {
            spec.check(node.goal());
            if(index.putIfAbsent(node.id(),node)!=null||!normalized.add(Lineage019.canonical(node.goal())))
                throw new IllegalArgumentException("Duplicate goal in planning graph");
        }
        check(root,index,new HashSet<>(),new HashSet<>());
        var executor=new Executor(output,spec,index,verifier,deadline,reuse);
        var found=executor.resolve(root);
        return new Result(found==null?System.nanoTime()>=deadline?"CENSORED":"UNRESOLVED":"VERIFIED",
            found==null?null:found.fact(),List.copyOf(executor.events),executor.count,executor.hits,System.nanoTime()-start);
    }

    private static void check(String id,Map<String,Node> nodes,HashSet<String> active,HashSet<String> done) {
        if(done.contains(id)) return;
        var node=nodes.get(id);
        if(node==null||!active.add(id)) throw new IllegalArgumentException("Cycle or missing mathematical obligation: "+id);
        for(var plan:node.alternatives()) for(var item:plan.required()) check(item,nodes,active,done);
        active.remove(id);
        done.add(id);
    }

    private static final class Executor {
        final Path output;
        final Spec spec;
        final Map<String,Node> nodes;
        final LeanVerifier verifier;
        final long deadline;
        final boolean reuse;
        final Map<String,Entry> admitted=new LinkedHashMap<>();
        final List<Event> events=new ArrayList<>();
        int count,hits,serial;

        Executor(Path out,Spec spec,Map<String,Node> nodes,LeanVerifier verifier,long deadline,boolean reuse) {
            this.output=out;this.spec=spec;this.nodes=nodes;this.verifier=verifier;this.deadline=deadline;this.reuse=reuse;
        }

        Entry resolve(String id) throws Exception {
            if(System.nanoTime()>=deadline||serial>=42) return null;
            if(reuse&&admitted.containsKey(id)) { hits++;return admitted.get(id); }
            var node=nodes.get(id);
            for(var plan:node.alternatives()) {
                var known=new LinkedHashMap<String,Induction019.Fact>();
                boolean ready=true;
                for(var prerequisite:plan.required()) {
                    var proof=resolve(prerequisite);
                    if(proof==null) { ready=false;break; }
                    for(var ancestor:proof.context()) known.putIfAbsent(ancestor.id(),ancestor);
                    known.putIfAbsent(proof.fact().id(),proof.fact());
                }
                if(!ready) {
                    events.add(new Event(id,plan.origin(),"PREREQUISITE_UNRESOLVED",plan.required(),null));
                    continue;
                }
                if(System.nanoTime()>=deadline||serial>=42) return null;
                var available=List.copyOf(known.values());
                var attempt=LandmarkProof024.prove(output.resolve(id+"-"+serial++),spec,node.goal(),available,verifier,deadline,48000);
                events.add(new Event(id,plan.origin(),attempt.status(),plan.required(),attempt));
                if(attempt.fact()!=null) {
                    var retained=new Entry(attempt.fact(),available);
                    admitted.put(id,retained);
                    count++;
                    return retained;
                }
            }
            return null;
        }
    }

    private LandmarkGraph024() {}
}
