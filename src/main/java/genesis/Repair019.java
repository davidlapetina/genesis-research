package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;
import static genesis.Induction019.Fact;

/** Prospective paired research trajectories and authenticated repair episodes. */
public final class Repair019 {
    static final String REGISTRATION="2627da0d4f18b300024cda33c0b8c490e013c0e3a76c13f5ab69dad7b81d50f5";
    static final List<String> ARMS=List.of("direct","untargeted","critic-withheld","persistent");
    static final int CAP=22000;
    record Proof(String status,String source,LeanVerifier.Outcome audit,Fact fact,List<String> dependencies,
                 int work,int depth,boolean exhausted,List<Induction019.Branch> branches) {}
    record Intervention(Critic019.Proposal proposal,Critic019.Screening screening,Proof proof) {}
    record Episode(Goal goal,List<String> knowledge,Proof first,List<Intervention> interventions,Proof last,
                   String outcome,int work,long millis,List<String> priorUsed,List<String> repairUsed) {}
    record Row(Lineage019.Track track,String arm,int slot,Episode episode) {}

    public static void main(String[] args) throws Exception {
        Factory012.check(Path.of("V019_RESEARCH_PROTOCOL.md"),REGISTRATION);
        var run=Files.createDirectories(Path.of(args[0])).toRealPath();
        switch(args[1]) {
            case "campaign" -> campaign(run);
            case "diagnostics" -> RepairAudit019.run(run);
            case "countermodels" -> RepairAudit019.countermodels(run);
            case "distinction" -> RepairAudit019.separateLineages(run);
            case "lab" -> RepairLab019.serve(run,Integer.parseInt(args[2]));
            case "submit" -> {
                var verifier=ObservationStudy.verifier();
                var spec=Lineage019.spec(args[2],1);
                var goal=Theory018.parse(spec,args[3]);
                String id=Experiment.digest(args[2]+"/"+goal.lean()).substring(0,20);
                var e=episode(run.resolve("external").resolve(id),spec,goal,verifier,List.of(),List.of(),"critic-withheld");
                System.out.println(JsonFiles.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(e));
            }
            default -> throw new IllegalArgumentException("Expected campaign, lab or submit");
        }
    }

    private static void campaign(Path run) throws Exception {
        var commitment=run.resolve("cohorts.json");
        var sealed=run.resolve("evaluation-reserve.json");
        var open=new ArrayList<Lineage019.Schedule>();
        if(!Files.exists(commitment)) {
            var held=new ArrayList<Lineage019.Schedule>();
            for(int i=0;i<Lineage019.PARTITIONS.size();i++) for(var territory:Lineage019.TERRITORIES) {
                var track=Lineage019.track(territory,i);
                var spec=Lineage019.spec(territory,i);
                var goals=Lineage019.conjectures(spec,190307+31L*i,8,i!=0);
                if(goals.size()!=8) throw new IllegalStateException("Insufficient independent challenge yield for "+track.id());
                var schedule=new Lineage019.Schedule(track,goals);
                if(i==3) held.add(schedule); else open.add(schedule);
                System.out.println("Reserved "+track.id()+" with "+goals.size()+" goals");
            }
            if(Files.exists(sealed)) Study017.commitOrCompare(sealed,held);
            else Storage015.commit(sealed,held);
            Storage015.commit(commitment,open);
        } else open.addAll(List.of(JsonFiles.JSON.readValue(commitment.toFile(),Lineage019.Schedule[].class)));
        var identity=run.resolve("registration.json");
        Study017.commitOrCompare(identity,Map.of("protocol",REGISTRATION,"open",Curriculum.sha(commitment),
            "sealed",Curriculum.sha(sealed),"evaluationOpened",false));
        var verifier=ObservationStudy.verifier();
        var out=Files.createDirectories(run.resolve("lineages"));
        var result=new ArrayList<Row>();
        try(var workers=java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Future<List<Row>>>();
            for(var schedule:open) jobs.add(workers.submit(()->runLineage(out,schedule,verifier)));
            for(var job:jobs) result.addAll(job.get());
        }
        var outcomes=run.resolve("outcomes.json");
        if(!Files.exists(outcomes)) Storage015.commit(outcomes,result);
        System.out.println(result.size()+" committed episodes");
    }

    private static List<Row> runLineage(Path out,Lineage019.Schedule s,LeanVerifier v) throws Exception {
        var spec=Lineage019.spec(s.track().territory(),s.track().program());
        var home=Files.createDirectories(out.resolve(s.track().id()));
        Native015.check(v,home.resolve("definitions"),spec.basis(),List.of(),4000);
        var data=new ArrayList<Row>();
        var candidates=s.track().partition().equals("calibration")?List.<Goal>of():
            Lineage019.conjectures(spec,193109,28,false);
        var arms=s.track().partition().equals("validation")?ARMS:
            List.of(s.track().partition().equals("calibration")?"direct":"persistent");
        for(var arm:arms) {
            var memory=new ArrayList<Fact>();
            for(int i=0;i<s.goals().size();i++) {
                var goal=s.goals().get(i);
                var docket=home.resolve(arm).resolve(""+i);
                var e=episode(docket,spec,goal,v,memory,candidates,arm);
                if(arm.equals("persistent")) {
                    for(var intervention:e.interventions())
                        if(intervention.proof()!=null && intervention.proof().fact()!=null)
                            admit(memory,intervention.proof().fact());
                    var proof=e.last()==null?e.first():e.last();
                    if(proof.fact()!=null) admit(memory,proof.fact());
                }
                data.add(new Row(s.track(),arm,i,e));
            }
        }
        System.out.println(s.track().id()+" completed "+data.size()+" episodes");
        return data;
    }

    static Episode episode(Path docket,Spec spec,Goal goal,LeanVerifier verifier,List<Fact> memory,
                           List<Goal> untargeted,String arm) throws Exception {
        Files.createDirectories(docket);
        var file=docket.resolve("episode.json");
        if(Files.exists(file)) {
            var old=JsonFiles.JSON.readValue(file.toFile(),Episode.class);
            if(!old.goal().equals(goal) || !old.knowledge().equals(memory.stream().map(Fact::id).toList()))
                throw new IllegalStateException("Episode commitments changed");
            authenticate(old.first()); authenticate(old.last());
            for(var prior:old.interventions()) authenticate(prior.proof());
            return old;
        }
        long start=System.nanoTime();
        var visible=new ArrayList<>(memory);
        var first=proof(docket,spec,goal,verifier,visible,8500,false);
        var repairs=new ArrayList<Intervention>();
        Proof last=null;
        int work=first.work();
        var fresh=new ArrayList<String>();
        if(!first.status().equals("VERIFIED")) {
            if(arm.equals("direct")) {
                last=proof(docket,spec,goal,verifier,visible,CAP-work,true);
                work+=last.work();
            } else {
                List<Critic019.Proposal> options;
                if(arm.equals("untargeted")) options=untargeted.stream()
                    .map(g->new Critic019.Proposal("UNTARGETED","independent conjecture proposal",0,g)).toList();
                else options=Critic019.propose(spec,goal,new Induction019.Answer(null,first.branches(),first.work(),0,first.exhausted()));
                for(var option:options) {
                    if(repairs.size()==3 || work+20>=CAP) break;
                    if(option.candidate()==null) {
                        repairs.add(new Intervention(option,null,null));
                        continue;
                    }
                    if(Lineage019.canonical(option.candidate()).equals(Lineage019.canonical(goal)) ||
                        visible.stream().anyMatch(f->Lineage019.canonical(f.goal()).equals(Lineage019.canonical(option.candidate())))) continue;
                    var screen=Critic019.screen(spec,option.candidate(),new Induction019.Meter(Math.min(20,CAP-work)));
                    work+=screen.work();
                    if(!screen.status().equals("NO_COUNTEREXAMPLE_IN_SAMPLE")) {
                        repairs.add(new Intervention(option,screen,null)); continue;
                    }
                    var result=proof(docket,spec,option.candidate(),verifier,visible,Math.min(2600,CAP-work),false);
                    work+=result.work();
                    repairs.add(new Intervention(option,screen,result));
                    if(result.fact()!=null) {
                        admit(visible,result.fact());
                        fresh.add(result.fact().id());
                    }
                }
                last=proof(docket,spec,goal,verifier,visible,CAP-work,true);
                work+=last.work();
            }
        }
        var proof=last==null?first:last;
        var ids=memory.stream().map(Fact::id).toList();
        var prior=proof.dependencies().stream().filter(ids::contains).toList();
        var repair=proof.dependencies().stream().filter(fresh::contains).toList();
        var row=new Episode(goal,ids,first,List.copyOf(repairs),last,proof.status(),work,
            (System.nanoTime()-start)/1_000_000L,prior,repair);
        Storage015.commit(file,row);
        return row;
    }

    static Proof proof(Path path,Spec spec,Goal goal,LeanVerifier verifier,List<Fact> memory,int cap,boolean reverse) throws Exception {
        var answer=Induction019.prove(spec,goal,memory,new Induction019.Meter(cap),reverse);
        if(answer.proof()==null)
            return new Proof(answer.exhausted()?"RESOURCE_EXHAUSTED":"UNRESOLVED",null,null,null,List.of(),
                answer.work(),answer.depth(),answer.exhausted(),answer.branches());
        var input=new ArrayList<>(spec.basis());
        for(var f:memory) {
            authenticate(f);
            if(!f.goal().key().equals(goal.key())) input.add(f.declaration());
        }
        String id="repair"+Experiment.digest(goal.key()).substring(0,20);
        String declaration="theorem "+id+" : "+goal.lean()+" := "+answer.proof();
        var docket=Files.createTempDirectory(path,"certificate-").resolve("native");
        var result=verifier.verify(docket,input.stream().map(LeanVerifier.Declaration::source).toList(),
            input.stream().map(LeanVerifier.Declaration::name).toList(),"Genesis."+id,"theorem",declaration,4000);
        String source=docket.resolve("Candidate.lean").toString();
        Fact fact=null;
        var dependencies=List.<String>of();
        if(result.decision().status()==LeanVerifier.Status.VERIFIED) {
            var root=new LeanVerifier.Declaration("Genesis."+id,"theorem",declaration,result.decision());
            fact=new Fact(root.name(),goal,root,source,result.sourceSha256());
            var names=memory.stream().map(Fact::id).toList();
            dependencies=result.decision().dependencies().stream().filter(names::contains).toList();
        }
        Storage015.commit(docket.resolve("outcome.json"),result);
        return new Proof(result.decision().status().name(),source,result,fact,dependencies,answer.work(),answer.depth(),
            answer.exhausted(),answer.branches());
    }

    private static void admit(List<Fact> visible,Fact fact) {
        if(visible.stream().noneMatch(f->f.id().equals(fact.id()))) visible.add(fact);
    }
    private static void authenticate(Proof proof) throws Exception {
        if(proof==null || proof.audit()==null) return;
        Factory012.check(Path.of(proof.source()),proof.audit().sourceSha256());
        if(proof.fact()!=null) authenticate(proof.fact());
    }
    private static void authenticate(Fact f) throws Exception {
        var path=Path.of(f.source());
        Factory012.check(path,f.digest());
        var d=f.declaration();
        if(d.recorded().status()!=LeanVerifier.Status.VERIFIED || !d.recorded().axioms().isEmpty() ||
            !d.recorded().forbidden().isEmpty() || !d.name().equals(f.id()) ||
            !Files.readString(path).contains(LeanEmitter.section(List.of(d.source()))))
            throw new IllegalStateException("Uncommitted premise");
    }
    private Repair019() {}
}
