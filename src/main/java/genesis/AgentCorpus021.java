package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/** Forward derivations, replayed through the same interactive environment used by the policy. */
final class AgentCorpus021 {
    record Position(Obligation before,Action action,Obligation after,boolean closed,int work,List<Legal> legal) {}
    record Example(ProofFirst021.World world,int slot,String mechanism,Goal goal,List<Induction019.Fact> available,
                   List<Position> trace,String certificate,String digest,LeanVerifier.Decision audit) {}
    record Material(ProofFirst021.World world,String foundation,List<Example> examples,List<String> discarded) {}
    private record Trace(ProofFirst021.Recipe recipe,List<Position> positions,String body) {}
    private record Planned(int slot,Trace trace,List<Induction019.Fact> available,Declaration declaration) {}

    static void collect(Path run) throws Exception {
        var commitment=run.resolve("cohorts.json");
        var reserve=run.resolve("reserve.json");
        var chosen=new ArrayList<ProofFirst021.World>();
        var sealed=new ArrayList<ProofFirst021.World>();
        var definitions=new HashSet<String>();
        for(int stage=0;stage<4;stage++) {
            String role=List.of("train","validation","development","sealed").get(stage);
            int perFamily=stage==0?25:3;
            for(var family:ProofFirst021.FAMILIES) {
                int enrolled=0;
                for(int seed=211001+1000*stage;seed<212001+1000*stage && enrolled<perFamily;seed++) {
                    var w=ProofFirst021.world(role,family,seed);
                    var spec=ProofFirst021.make(w).spec();
                    var key=Experiment.digest(spec.basis().stream().map(Declaration::source).reduce("",String::concat));
                    if(!definitions.add(key)) continue;
                    if(stage==3) sealed.add(w); else chosen.add(w);
                    enrolled++;
                }
                if(enrolled!=perFamily) throw new IllegalStateException("Insufficient independent definition programs");
            }
        }
        Study017.commitOrCompare(commitment,chosen);
        if(!Files.exists(reserve)) Storage015.commit(reserve,sealed);
        Study017.commitOrCompare(run.resolve("registration.json"),Map.of("protocol",Agent021.REGISTRATION,
            "cohorts",Curriculum.sha(commitment),"reserve",Curriculum.sha(reserve),"reserveOpened",false));
        var index=run.resolve("corpus.json");
        if(Files.exists(index)) return;
        var verifier=ObservationStudy.verifier();
        var home=Files.createDirectories(run.resolve("worlds"));
        var result=new ArrayList<Material>();
        try(var workers=Executors.newFixedThreadPool(4)) {
            var jobs=new ArrayList<java.util.concurrent.Future<Material>>();
            for(var w:chosen) jobs.add(workers.submit(()->make(home,w,verifier)));
            for(var job:jobs) result.add(job.get());
        }
        var masks=new HashSet<String>();
        var statementAcrossRoles=new java.util.HashMap<String,String>();
        var clean=new ArrayList<Material>();
        for(var world:result) {
            var rows=new ArrayList<Example>();
            for(var e:world.examples()) {
                String usedKey=e.goal().conclusion().left().contains("frontA")||e.goal().conclusion().right().contains("frontA")?
                    world.foundation()+"/"+Lineage019.canonical(e.goal()):Lineage019.canonical(e.goal());
                String prior=statementAcrossRoles.putIfAbsent(usedKey,world.world().split());
                if(prior!=null && !prior.equals(world.world().split())) continue;
                if(masks.add(world.world().split()+"/"+usedKey)) rows.add(e);
            }
            clean.add(new Material(world.world(),world.foundation(),List.copyOf(rows),world.discarded()));
        }
        Storage015.commit(index,clean);
        System.out.printf("%d definition programs, %d verified roots%n",clean.size(),clean.stream().mapToInt(w->w.examples().size()).sum());
    }

    private static Material make(Path home,ProofFirst021.World w,LeanVerifier v) throws Exception {
        var out=Files.createDirectories(home.resolve(w.split()+"-"+w.family()+"-"+w.seed()));
        var record=out.resolve("world.json");
        if(Files.exists(record)) {
            var old=JsonFiles.JSON.readValue(record.toFile(),Material.class);
            for(var row:old.examples()) Factory012.check(Path.of(row.certificate()),row.digest());
            return old;
        }
        var program=ProofFirst021.make(w);
        var spec=program.spec();
        var first=program.recipes().getFirst();
        var primary=derive(spec,first,List.of());
        if(primary==null) throw new IllegalStateException("Cannot construct primary proof for "+w);
        String primaryName="agentPrimary";
        var root=declaration(primaryName,primary);
        var checked=Native015.check(v,out.resolve("primary"),spec.basis(),List.of(root),8000);
        var source=out.resolve("primary/Candidate.lean").toString();
        var receipt=checked.roots().get(root.name());
        var fact=new Induction019.Fact(root.name(),first.goal(),
            new Declaration(root.name(),root.kind(),root.source(),receipt),source,checked.batch().sourceSha256());
        var examples=new ArrayList<Example>();
        examples.add(new Example(w,0,first.mechanism(),first.goal(),List.of(),primary.positions(),source,checked.batch().sourceSha256(),receipt));
        var discarded=new ArrayList<String>();
        var combined=new ArrayList<Declaration>(spec.basis());
        combined.add(fact.declaration());
        var plans=new ArrayList<Planned>();
        for(int i=1;i<program.recipes().size();i++) {
            var recipe=program.recipes().get(i);
            boolean needs=recipe.first().startsWith("LIBRARY");
            var facts=needs?List.of(fact):List.<Induction019.Fact>of();
            var trace=derive(spec,recipe,facts);
            if(trace==null) { discarded.add(recipe.mechanism()); continue; }
            plans.add(new Planned(i,trace,facts,declaration("agentExercise"+i,trace)));
        }
        if(!plans.isEmpty()) {
            var audited=Native015.check(v,out.resolve("extensions"),combined,plans.stream().map(Planned::declaration).toList(),8000);
            for(var p:plans) {
                var trace=p.trace();
                var audit=audited.roots().get(p.declaration().name());
                if(p.available().isEmpty()&&audit.dependencies().contains(fact.id()))
                    throw new IllegalStateException("Unregistered teacher dependency");
                examples.add(new Example(w,p.slot(),trace.recipe().mechanism(),trace.recipe().goal(),p.available(),trace.positions(),
                    out.resolve("extensions/Candidate.lean").toString(),audited.batch().sourceSha256(),audit));
            }
        }
        var material=new Material(w,Experiment.digest(spec.basis().stream().map(Declaration::source).reduce("",String::concat)),
            List.copyOf(examples),List.copyOf(discarded));
        Storage015.commit(record,material);
        return material;
    }
    private static Declaration declaration(String name,Trace trace) {
        return new Declaration("Genesis."+name,"theorem","theorem "+name+" : "+trace.recipe().goal().lean()+" := "+trace.body(),null);
    }

    private static Trace derive(Spec spec,ProofFirst021.Recipe recipe,List<Induction019.Fact> context) throws Exception {
        var env=new AgentEnvironment021(spec,recipe.goal(),context);
        var trace=new ArrayList<Position>();
        var first=switch(recipe.first()) {
            case "INDUCT" -> Action.simple(Kind.INDUCT,0);
            case "GENERALIZE" -> Action.simple(Kind.GENERALIZE,0);
            case "BRIDGE" -> new Action(Kind.BRIDGE,0,recipe.bridge(),null);
            case "WITNESS","LIBRARY_WITNESS" -> new Action(Kind.WITNESS,0,recipe.witness(),null);
            case "LIBRARY_THEOREM" -> Action.simple(Kind.THEOREM,0);
            default -> throw new IllegalArgumentException("Invalid construction plan");
        };
        if(!record(env,first,trace)) return null;
        while(env.focus()!=null&&trace.size()<16) {
            var g=env.focus();
            if(recipe.first().equals("BRIDGE")) {
                if(!record(env,Action.simple(Kind.THEOREM,trace.size()-1),trace)) return null;
                continue;
            }
            if(record(env,Action.simple(Kind.NORMALIZE,0),trace)) continue;
            int candidate=-1;
            for(int i=0;i<g.scope().size();i++) {
                var b=g.scope().get(i);
                if(b.sort()==Sort.U && (g.equation().left().contains(b.name())||g.equation().right().contains(b.name()))) {
                    candidate=i;break;
                }
            }
            if(candidate<0||!record(env,Action.simple(Kind.INDUCT,candidate),trace)) return null;
        }
        if(env.focus()!=null) return null;
        return new Trace(recipe,List.copyOf(trace),env.certificate());
    }
    private static boolean record(AgentEnvironment021 env,Action action,List<Position> history) throws Exception {
        var legal=env.legalActions();
        var outcome=env.step(action);
        if(!outcome.admitted()) return false;
        history.add(new Position(outcome.before(),action,outcome.after(),outcome.complete(),outcome.work(),legal));
        return true;
    }
    private AgentCorpus021() {}
}
