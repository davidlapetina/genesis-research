package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import static genesis.Territory018.*;
import static genesis.Induction019.Fact;

/** Bounded, resumable counterfactual data factory. */
public final class Factory020 {
    static final String REGISTRATION="5f92a6e210d2189f6049f0ad0756efe708477546d1d228a6c8609638cd8fd399";
    record Source(Goal goal,Repair019.Proof result) {}
    record Trial(World020.World world,Counterfactual020.Candidate candidate,Counterfactual020.Intervention result) {}
    record Lineage(World020.World world,List<Source> attempts,int verified,int inductive,List<Trial> trials,long millis) {}
    record Campaign(int round,long millis,List<Lineage> lineages) {}
    record Reserve(World020.World world,long seed,String track,List<Goal> conjectures) {}

    public static void main(String[] args) throws Exception {
        Factory012.check(Path.of("V020_RESEARCH_PROTOCOL.md"),REGISTRATION);
        var root=Files.createDirectories(Path.of(args[0])).toRealPath();
        switch(args[1]) {
            case "reserve" -> reserve(root);
            case "collect" -> collect(root,Integer.parseInt(args[2]));
            case "audit" -> Audit020.run(root);
            case "critic-control" -> Audit020.criticControl(root);
            case "qualify" -> System.out.println(JsonFiles.JSON.writeValueAsString(Qualification020.assess(root)));
            case "lab" -> Research020.serve(root,Integer.parseInt(args[2]));
            case "adjudicate" -> {
                var tokens=JsonFiles.JSON.readValue(Path.of(args[4]).toFile(),Integer[].class);
                System.out.println(JsonFiles.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(
                    Research020.adjudicate(root,args[2],args[3],List.of(tokens))));
            }
            case "submit" -> {
                if(args.length!=5) throw new IllegalArgumentException("Expected territory, knowledge policy, proposition");
                boolean memory=switch(args[3]) {
                    case "memory" -> true;
                    case "isolated" -> false;
                    default -> throw new IllegalArgumentException("Expected memory or isolated");
                };
                System.out.println(JsonFiles.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(
                    Research020.submit(root,args[2],args[4],memory)));
            }
            default -> throw new IllegalArgumentException("Expected reserve, collect, lab or submit");
        }
    }
    private static void reserve(Path root) throws Exception {
        var path=root.resolve("reserved.json");
        if(Files.exists(path)) {
            var frame=Study017.read(root.resolve("reserve-commitment.json"));
            Factory012.check(path,frame.required("digest").asText());
            return;
        }
        var tasks=new ArrayList<Reserve>();
        for(var territory:Lineage019.TERRITORIES) {
            var validation=World020.world(territory,4);
            var trackA=World020.world(territory,5);
            var trackB=World020.world(territory,6);
            tasks.add(new Reserve(validation,200571L,"VALIDATION_RECIPE",List.of()));
            tasks.add(new Reserve(trackA,200779L,"COUNTERFACTUAL_RECIPE",List.of()));
            var conjectures=Lineage019.conjectures(World020.spec(territory,6),200903L,8,true);
            if(conjectures.size()!=8) throw new IllegalStateException("Insufficient independent unplanted reserve");
            tasks.add(new Reserve(trackB,200903L,"UNPLANTED",conjectures));
        }
        Storage015.commit(path,tasks);
        Study017.commitOrCompare(root.resolve("reserve-commitment.json"),Map.of("protocol",REGISTRATION,
            "digest",Curriculum.sha(path),"opened",false,"selectionDependsOnTraining",false));
    }

    private static void collect(Path root,int round) throws Exception {
        if(round!=1&&round!=2) throw new IllegalArgumentException("At most two collection campaigns");
        var reserve=Study017.read(root.resolve("reserve-commitment.json"));
        Factory012.check(root.resolve("reserved.json"),reserve.required("digest").asText());
        var path=Files.createDirectories(root.resolve("campaign-"+round));
        var summary=path.resolve("campaign.json");
        if(Files.exists(summary)) {
            for(var world:JsonFiles.JSON.readValue(summary.toFile(),Campaign.class).lineages()) {
                for(var row:world.attempts()) authenticate(row.result());
                for(var trial:world.trials()) {
                    authenticate(trial.result().teacher()); authenticate(trial.result().reduced()); authenticate(trial.result().restored());
                }
            }
            return;
        }
        var worlds=new ArrayList<World020.World>();
        int start=(round-1)*2;
        for(var territory:Lineage019.TERRITORIES) for(int i=start;i<start+2;i++) worlds.add(World020.world(territory,i));
        Study017.commitOrCompare(path.resolve("worlds.json"),worlds);
        var verifier=ObservationStudy.verifier();
        long time=System.nanoTime();
        var output=new ArrayList<Lineage>();
        try(var workers=Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Future<Lineage>>();
            for(var world:worlds) jobs.add(workers.submit(()->lineage(path,world,verifier,round==1?200137L:200391L)));
            for(var job:jobs) output.add(job.get());
        }
        Storage015.commit(summary,new Campaign(round,(System.nanoTime()-time)/1_000_000L,output));
    }

    private static Lineage lineage(Path path,World020.World world,LeanVerifier verifier,long seed) throws Exception {
        var dir=Files.createDirectories(path.resolve(world.id()));
        var spec=World020.spec(world.territory(),world.program());
        var guard=dir.resolve("lineage.json");
        if(Files.exists(guard)) return JsonFiles.JSON.readValue(guard.toFile(),Lineage.class);
        long start=System.nanoTime();
        Native015.check(verifier,dir.resolve("definitions"),spec.basis(),List.of(),4000);
        var goals=new LinkedHashMap<String,Goal>();
        boolean mixed=seed==200391L;
        for(var g:Lineage019.conjectures(spec,seed,mixed?14:28,false)) goals.putIfAbsent(Lineage019.canonical(g),g);
        var second=mixed?Theory018.harvest(spec,seed+7,0,20):Lineage019.conjectures(spec,seed+7,20,true);
        for(var g:second) {
            if(goals.size()>=(mixed?26:40)) break;
            goals.putIfAbsent(Lineage019.canonical(g),g);
        }
        Study017.commitOrCompare(dir.resolve("source-candidates.json"),List.copyOf(goals.values()));
        var all=new ArrayList<Source>();
        var memory=new ArrayList<Fact>();
        var inductive=new ArrayList<Fact>();
        var pending=new ArrayList<>(goals.values());
        for(int slot=0;slot<pending.size()&&slot<40;slot++) {
            var g=pending.get(slot);
            var trial=Files.createDirectories(dir.resolve("source-"+slot));
            var receipt=trial.resolve("proof.json");
            var result=Files.exists(receipt)?JsonFiles.JSON.readValue(receipt.toFile(),Repair019.Proof.class):
                Repair019.proof(trial,spec,g,verifier,List.copyOf(memory),Repair019.CAP,false);
            authenticate(result);
            if(!Files.exists(receipt)) Storage015.commit(receipt,result);
            all.add(new Source(g,result));
            if(result.fact()!=null) {
                memory.add(result.fact());
                if(result.depth()>0) inductive.add(result.fact());
            } else if(mixed && pending.size()<40) {
                var failed=new Induction019.Answer(null,result.branches(),result.work(),0,result.exhausted());
                var proposals=Critic019.propose(spec,g,failed);
                int added=0;
                for(var proposal:proposals) {
                    var q=proposal.candidate();
                    if(q==null || q.binders().size()>4) continue;
                    var signature=Lineage019.canonical(q);
                    if(goals.containsKey(signature) ||
                        !Critic019.screen(spec,q,new Induction019.Meter(20)).status().equals("NO_COUNTEREXAMPLE_IN_SAMPLE")) continue;
                    goals.put(signature,q);
                    pending.add(q);
                    added++;
                    if(added==2||pending.size()==40) break;
                }
            }
        }
        var items=Counterfactual020.combine(spec,inductive,seed,22).stream()
            .filter(c->!goals.containsKey(Lineage019.canonical(c.goal()))).toList();
        Study017.commitOrCompare(dir.resolve("compositions.json"),items);
        var proofs=new ArrayList<Trial>();
        for(int i=0;i<items.size();i++) {
            var item=items.get(i);
            var e=Counterfactual020.replay(dir.resolve("composition-"+i),spec,item,memory,verifier);
            proofs.add(new Trial(world,item,e));
        }
        var recorded=new Lineage(world,all,memory.size(),inductive.size(),proofs,(System.nanoTime()-start)/1_000_000L);
        Storage015.commit(guard,recorded);
        System.out.printf("%s source=%d induction=%d targets=%d useful=%d%n",world.id(),memory.size(),inductive.size(),proofs.size(),
            proofs.stream().filter(t->t.result().disposition().equals("USEFUL")).count());
        return recorded;
    }
    private static void authenticate(Repair019.Proof proof) throws Exception {
        if(proof!=null&&proof.audit()!=null) Factory012.check(Path.of(proof.source()),proof.audit().sourceSha256());
    }
    private Factory020() {}
}
