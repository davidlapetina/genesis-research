package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.G2Universe.*;
import static genesis.G2Lean.*;
import static genesis.LeanVerifier.Declaration;

/** Genesis 2 concept-first finite experiment. No proof policy, pretrained model, or historical task input. */
public final class Genesis2Study {
    record Docket(long seed,String regime,List<Query> round1,List<Query> round2) {}
    record Concept(String origin,Partition candidate,Machine machine,List<Declaration> context,Link link,
                   Batch receipt,long wallNanos) {
        boolean admitted() { return receipt!=null&&receipt.status().equals("VERIFIED"); }
    }
    record Trial(int query,String status,int rawLeft,int rawRight,boolean semanticUse,boolean macroUsed) {}
    record Arm(String name,int round,int work,long wallNanos,long proofBytes,long auditNanos,List<Trial> outcomes,
               String proofStatus,String parentDigest,String conceptDigest,int targetClasses) {
        long solved() { return outcomes.stream().filter(r->r.status().equals("VERIFIED")).count(); }
        boolean used() { return outcomes.stream().anyMatch(Trial::semanticUse); }
        List<Integer> coverage() { return outcomes.stream().filter(r->r.status().equals("VERIFIED")).map(Trial::query).toList(); }
    }
    record WorldReport(long seed,String regime,int raw,int first,int second,int exactFirst,int exactSecond,
                       int firstRefinements,int secondRefinements,boolean sameExactChild,boolean sameRestoredChild,
                       List<Arm> arms) {}

    public static void main(String[] args) throws Exception {
        if(args.length!=3) throw new IllegalArgumentException("Expected mode, output path and protocol digest");
        Factory012.check(Path.of("GENESIS2_RESEARCH_PROTOCOL.md"),args[2]);
        var out=Files.createDirectory(Path.of(args[1]));
        var verifier=ObservationStudy.verifier();
        if(args[0].equals("fixture")) { fixture(out,verifier);return; }
        if(!args[0].equals("run")) throw new IllegalArgumentException("Unknown mode");
        var worlds=List.of(generate(200201,18,1,1),generate(200202,24,1,1),
            generate(200203,3,3,2),generate(200204,4,2,3));
        var docket=worlds.stream().map(w->new Docket(w.seed(),w.regime(),queries(w.tables().size(),w.seed(),1),
            queries(w.tables().size(),w.seed(),2))).toList();
        Storage015.commit(out.resolve("query-commitment.json"),docket);
        var outputs=new ArrayList<WorldReport>();
        for(int i=0;i<worlds.size();i++) outputs.add(runWorld(Files.createDirectory(out.resolve("world-"+worlds.get(i).seed())),
            worlds.get(i),docket.get(i),verifier));
        Storage015.commit(out.resolve("study.json"),outputs);
        decision(out,outputs);
    }

    private static void fixture(Path out,LeanVerifier verifier) throws Exception {
        var tables=new Tables(new int[][]{{1,0},{1,0},{2,2}},new int[][]{{0,1},{0,1},{1,0}});
        var world=new World("engineering-fixture",0,tables);
        var first=List.of(new Query(0,1,0,1,List.of(),0),new Query(1,1,0,2,List.of(),1));
        var second=List.of(new Query(0,2,0,1,List.of(0),0));
        var outcome=runWorld(out,world,new Docket(0,"fixture",first,second),verifier);
        if(outcome.arms().stream().noneMatch(r->r.name().equals("evolving")&&r.solved()>0)||
            outcome.arms().stream().noneMatch(r->r.name().equals("fixed")&&r.solved()>0))
            throw new IllegalStateException("Fixture proof pipeline is incomplete");
        Storage015.commit(out.resolve("fixture.json"),outcome);
    }

    private static WorldReport runWorld(Path out,World universe,Docket docket,LeanVerifier verifier) throws Exception {
        var raw=new Machine("Raw","raw",universe.tables());
        var foundation=base(raw);
        Storage015.commit(out.resolve("universe.json"),universe);
        var first=List.of(0,1);
        var second=List.of(0);
        var acquired=active(out,"parent",raw,raw.tables(),foundation,first,false,universe.seed(),verifier);
        reifyCounterexample(out.resolve("parent-counterexample"),raw,foundation,acquired.candidate(),verifier);
        var exact1=exactConcept(out,"exact-parent",raw,foundation,first,verifier);
        var random1=active(out,"random-parent",raw,raw.tables(),foundation,first,true,universe.seed()+177,verifier);
        reifyCounterexample(out.resolve("random-counterexample"),raw,foundation,random1.candidate(),verifier);
        var macro=macro(acquired.candidate().probes());
        var sources=certifyFacts(out.resolve("facts"),raw,foundation,verifier);
        var arms=new ArrayList<Arm>();
        var phase1=Files.createDirectory(out.resolve("round1"));
        addFixed(phase1,docket.round1(),raw,foundation,sources,macro,verifier,arms);
        arms.add(transfer(phase1,"evolving",docket.round1(),raw,List.of(acquired),verifier));
        arms.add(transfer(phase1,"random",docket.round1(),raw,List.of(random1),verifier));
        arms.add(transfer(phase1,"exact",docket.round1(),raw,List.of(exact1),verifier));

        var withheld=active(out,"withheld",raw,raw.tables(),foundation,second,false,universe.seed(),verifier);
        var directExact=exactConcept(out,"exact-child",raw,foundation,second,verifier);
        var random2=active(out,"random-child",raw,raw.tables(),foundation,second,true,universe.seed()+179,verifier);
        Concept composed=null,restored=null,expanded=null;
        if(acquired.admitted()) {
            composed=active(out,"child",acquired.machine(),acquired.machine().tables(),acquired.context(),second,false,universe.seed(),verifier);
            reifyCounterexample(out.resolve("child-counterexample"),acquired.machine(),acquired.context(),composed.candidate(),verifier);
            var saved=restore(out.resolve("parent"),acquired);
            restored=active(out,"restored",saved.machine(),saved.machine().tables(),saved.context(),second,false,universe.seed(),verifier);
            expanded=active(out,"expanded",acquired.machine(),expanded(raw.tables(),acquired.candidate()),acquired.context(),second,false,universe.seed(),verifier);
        }
        var phase2=Files.createDirectory(out.resolve("round2"));
        addFixed(phase2,docket.round2(),raw,foundation,sources,macro,verifier,arms);
        arms.add(transfer(phase2,"evolving",docket.round2(),raw,chain(acquired,composed),verifier));
        arms.add(transfer(phase2,"withheld",docket.round2(),raw,List.of(withheld),verifier));
        arms.add(transfer(phase2,"restored",docket.round2(),raw,chain(acquired,restored),verifier));
        arms.add(transfer(phase2,"expanded",docket.round2(),raw,chain(acquired,expanded),verifier));
        arms.add(transfer(phase2,"random",docket.round2(),raw,List.of(random2),verifier));
        arms.add(transfer(phase2,"exact",docket.round2(),raw,List.of(directExact),verifier));

        boolean equal=composed!=null&&composed.admitted()&&directExact.admitted()&&equivalent(
            composition(acquired.candidate(),composed.candidate()),
            directExact.candidate().code());
        boolean restoration=composed!=null&&composed.admitted()&&restored!=null&&restored.admitted()
            &&Arrays.equals(composed.candidate().code(),restored.candidate().code());
        System.out.printf("%d %s %d → %d → %d, round-two symbolic %d, evolved %d%n",universe.seed(),universe.regime(),
            raw.tables().size(),size(acquired),size(composed),find(arms,"exact",2).solved(),find(arms,"evolving",2).solved());
        return new WorldReport(universe.seed(),universe.regime(),raw.tables().size(),size(acquired),size(composed),
            size(exact1),size(directExact),acquired.candidate().rejected().size(),
            composed==null?0:composed.candidate().rejected().size(),equal,restoration,arms);
    }

    private static int[] composition(Partition parent,Partition child) {
        return Arrays.stream(parent.code()).map(i->child.code()[i]).toArray();
    }

    private static List<Concept> chain(Concept parent,Concept child) {
        return child==null?List.of():List.of(parent,child);
    }

    private static boolean equivalent(int[] left,int[] right) {
        for(int i=0;i<left.length;i++) for(int j=0;j<i;j++)
            if((left[i]==left[j])!=(right[i]==right[j])) return false;
        return true;
    }

    private static int size(Concept concept) {
        return concept==null||!concept.admitted()?0:concept.machine().tables().size();
    }

    private static Concept active(Path out,String name,Machine source,Instrument instrument,List<Declaration> context,
                                  List<Integer> scope,boolean random,long seed,LeanVerifier verifier) throws Exception {
        long start=System.nanoTime();
        return admit(out,name,source,context,scope,refine(instrument,scope,random,seed),start,verifier);
    }

    private static Concept exactConcept(Path out,String name,Machine source,List<Declaration> context,List<Integer> scope,
                                        LeanVerifier verifier) throws Exception {
        long start=System.nanoTime();
        return admit(out,name,source,context,scope,exact(source.tables(),scope),start,verifier);
    }

    private static Concept admit(Path root,String label,Machine from,List<Declaration> original,List<Integer> scope,
                                 Partition candidate,long start,LeanVerifier verifier) throws Exception {
        var folder=Files.createDirectory(root.resolve(label));
        Storage015.commit(folder.resolve("candidate.json"),candidate);
        if(!candidate.usable()) return new Concept(label,candidate,null,List.of(),null,null,System.nanoTime()-start);
        String id=label.replace("-","");
        var m=new Machine("Q"+id,id,candidate.tables());
        var defs=new ArrayList<>(original);
        machine(defs,m,scope);
        var link=new Link(id+"Map",from,m,scope);
        link(defs,link,candidate.code());
        var nativeRun=audit(verifier,folder.resolve("native"),defs.subList(0,defs.size()-1),List.of(defs.getLast()));
        Storage015.commit(folder.resolve("ancestry.json"),Map.of("sourceCarrier",from.type(),"targetCarrier",m.type(),
            "scope",scope,"encodingDigest",Curriculum.sha(folder.resolve("candidate.json")),
            "admitted",nativeRun.status().equals("VERIFIED"),"certificateDigest",nativeRun.digest()));
        return new Concept(label,candidate,m,List.copyOf(defs),link,nativeRun,System.nanoTime()-start);
    }

    private static void reifyCounterexample(Path out,Machine source,List<Declaration> context,Partition candidate,
                                            LeanVerifier verifier) throws Exception {
        if(!candidate.rejected().isEmpty()) audit(verifier,out,context,List.of(negative(source,candidate.rejected().getFirst())));
    }

    private static Concept restore(Path folder,Concept certified) throws Exception {
        var metadata=Study017.read(folder.resolve("ancestry.json"));
        var path=folder.resolve("candidate.json");
        Factory012.check(path,metadata.required("encodingDigest").asText());
        var certificate=metadata.required("certificateDigest").asText();
        Factory012.check(folder.resolve("native/Candidate.lean"),certificate);
        var receipt=JsonFiles.JSON.readValue(folder.resolve("native/receipt.json").toFile(),Batch.class);
        if(!metadata.required("admitted").asBoolean()||!receipt.status().equals("VERIFIED")||
            !certificate.equals(receipt.digest())||!receipt.equals(certified.receipt()))
            throw new IllegalStateException("Unauthenticated concept restore");
        var candidate=JsonFiles.JSON.readValue(path.toFile(),Partition.class);
        var m=certified.machine();
        return new Concept(certified.origin(),candidate,new Machine(m.type(),m.prefix(),candidate.tables()),
            certified.context(),certified.link(),receipt,certified.wallNanos());
    }

    private record Facts(List<Declaration> declarations,boolean[][] known,Batch audit) {}

    private static Facts certifyFacts(Path out,Machine raw,List<Declaration> context,LeanVerifier verifier) throws Exception {
        var facts=new ArrayList<Declaration>();
        var known=new boolean[raw.tables().size()][CHANNELS];
        for(int i=0;i<Math.min(4,raw.tables().size());i++) for(int c=0;c<CHANNELS;c++) {
            facts.add(observationFact(raw,i,c));known[i][c]=true;
        }
        var receipt=audit(verifier,out,context,facts);
        return receipt.status().equals("VERIFIED")?new Facts(facts,known,receipt):new Facts(List.of(),null,receipt);
    }

    private static List<Integer> macro(List<Probe> probes) {
        var candidates=new LinkedHashMap<List<Integer>,Integer>();
        for(var p:probes) for(int length=1;length<=p.word().size();length++) {
            var word=List.copyOf(p.word().subList(0,length));
            candidates.merge(word,1,Integer::sum);
        }
        return candidates.entrySet().stream().filter(e->e.getValue()>1).max(java.util.Comparator
            .<Map.Entry<List<Integer>,Integer>>comparingInt(e->e.getKey().size()).thenComparingInt(Map.Entry::getValue))
            .map(Map.Entry::getKey).orElse(List.of());
    }

    private static void addFixed(Path folder,List<Query> goals,Machine raw,List<Declaration> foundation,Facts facts,
                                 List<Integer> macro,LeanVerifier verifier,List<Arm> arms) throws Exception {
        arms.add(fixed(folder,"fixed",goals,raw,foundation,null,List.of(),verifier));
        arms.add(fixed(folder,"facts",goals,raw,foundation,facts,List.of(),verifier));
        arms.add(fixed(folder,"macros",goals,raw,foundation,null,macro,verifier));
    }

    private static Arm fixed(Path folder,String name,List<Query> goals,Machine raw,List<Declaration> base,Facts facts,
                             List<Integer> macro,LeanVerifier verifier) throws Exception {
        long start=System.nanoTime();
        var out=Files.createDirectory(folder.resolve(name));
        var context=new ArrayList<>(base);
        if(facts!=null) context.addAll(facts.declarations());
        if(!macro.isEmpty()) context.add(def("prefixMacro","Word → Word","fun rest => "+word(macro,"rest")));
        var proofs=new ArrayList<Declaration>();
        var rows=new ArrayList<Trial>();
        var m=new Meter();
        for(var q:goals) {
            try {
                int l=G2Universe.run(raw.tables(),q.left(),q.prefix(),m),r=G2Universe.run(raw.tables(),q.right(),q.prefix(),m);
                var closure=pairs(raw.tables(),new Pair(l,r),q.channel(),m);
                String prefix=prefix(q.prefix(),macro);
                boolean candidate=closure.tables()!=null;
                if(candidate) proofs.add(pairQuery(context,raw,q,closure,prefix,facts==null?null:facts.known()));
                rows.add(new Trial(q.id(),candidate?"CANDIDATE":"DISTINGUISHED",l,r,false,candidate&&prefix.contains("prefixMacro")));
            } catch(Limit cap) {
                rows.add(new Trial(q.id(),"CENSORED",-1,-1,false,false));
            }
        }
        var batch=audit(verifier,out.resolve("native"),context,proofs);
        return commitArm(out,name,goals,start,m,batch,rows,List.of(),facts==null?0:facts.audit().auditNanos());
    }

    private static Arm transfer(Path folder,String arm,List<Query> goals,Machine raw,List<Concept> chain,
                                LeanVerifier verifier) throws Exception {
        long start=System.nanoTime();
        var out=Files.createDirectory(folder.resolve(arm));
        var proof=new ArrayList<Declaration>();
        var rows=new ArrayList<Trial>();
        var m=new Meter();
        boolean available=!chain.isEmpty()&&chain.stream().allMatch(Concept::admitted);
        var context=available?chain.getLast().context():List.<Declaration>of();
        var links=chain.stream().filter(Concept::admitted).map(Concept::link).toList();
        for(var q:goals) {
            if(!available) {
                rows.add(new Trial(q.id(),"NO_ADMITTED_CONCEPT",-1,-1,false,false));
                continue;
            }
            try {
                int l=G2Universe.run(raw.tables(),q.left(),q.prefix(),m),r=G2Universe.run(raw.tables(),q.right(),q.prefix(),m);
                int cl=l,cr=r;
                for(var concept:chain) {
                    m.tick();cl=concept.candidate().code()[cl];
                    m.tick();cr=concept.candidate().code()[cr];
                }
                boolean candidate=cl==cr;
                if(candidate) proof.add(query(raw,q,links,word(q.prefix(),"Word.nil"),cl));
                rows.add(new Trial(q.id(),candidate?"CANDIDATE":"DISTINGUISHED_OR_SEPARATED",l,r,candidate&&l!=r,false));
            } catch(Limit cap) {
                rows.add(new Trial(q.id(),"CENSORED",-1,-1,false,false));
            }
        }
        var batch=audit(verifier,out.resolve("native"),context,proof);
        return commitArm(out,arm,goals,start,m,batch,rows,chain,0);
    }

    private static Arm commitArm(Path out,String name,List<Query> goals,long start,Meter m,Batch batch,List<Trial> rows,
                                 List<Concept> chain,long sharedAudit) throws Exception {
        boolean verified=batch.status().equals("VERIFIED");
        var outcomes=rows.stream().map(r->r.status().equals("CANDIDATE")?new Trial(r.query(),
            verified?"VERIFIED":batch.status(),r.rawLeft(),r.rawRight(),verified&&r.semanticUse(),verified&&r.macroUsed()):r).toList();
        var ready=chain.stream().filter(Concept::admitted).toList();
        var result=new Arm(name,goals.getFirst().round(),m.spent+chain.stream().mapToInt(c->c.candidate().work()).sum(),
            System.nanoTime()-start+chain.stream().mapToLong(Concept::wallNanos).sum()+sharedAudit,
            batch.bytes()+ready.stream().mapToLong(c->c.receipt().bytes()).sum(),
            batch.auditNanos()+sharedAudit+ready.stream().mapToLong(c->c.receipt().auditNanos()).sum(),outcomes,batch.status(),
            ready.size()>1?ready.getFirst().receipt().digest():null,ready.isEmpty()?null:ready.getLast().receipt().digest(),
            ready.isEmpty()?0:ready.getLast().machine().tables().size());
        Storage015.commit(out.resolve("arm.json"),result);
        return result;
    }

    private static Arm find(List<Arm> arms,String name,int round) {
        return arms.stream().filter(a->a.name().equals(name)&&a.round()==round).findFirst().orElseThrow();
    }

    private static void decision(Path out,List<WorldReport> reports) throws Exception {
        var feasible=new ArrayList<Long>();var impact=new ArrayList<Long>();
        for(var world:reports) {
            var arms=world.arms();
            var evolve=find(arms,"evolving",2);
            var fixed=find(arms,"fixed",2);
            var noParent=find(arms,"withheld",2);
            var symbolic=find(arms,"exact",2);
            if(world.first()>1&&world.first()<world.raw()&&world.second()>1&&world.second()<world.first()
                &&find(arms,"evolving",1).used()&&evolve.used()) {
                feasible.add(world.seed());
                boolean improvement=dominates(evolve,fixed)&&dominates(evolve,noParent)&&dominates(evolve,symbolic);
                if(improvement) impact.add(world.seed());
            }
        }
        Storage015.commit(out.resolve("decision.json"),Map.of("feasibilityWorlds",feasible,"amplificationWorlds",impact,
            "cycleQualified",feasible.size()>=2,"amplificationQualified",impact.size()>=2,
            "trainingOpened",false,"historicalReservesOpened",false));
    }

    private static boolean dominates(Arm a,Arm b) {
        if(!a.coverage().containsAll(b.coverage())) return false;
        return a.solved()>b.solved()||a.solved()>0&&a.work()<=.8*b.work()&&a.wallNanos()<=.8*b.wallNanos();
    }

    private Genesis2Study() {}
}
