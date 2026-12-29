package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;

/**
 * Captures learner-visited states as motivated by Ross et al. (AISTATS 2011).
 * The conjecture probe adapts Florensa et al. (ICML 2018) to verified mathematical competence.
 */
final class ExperienceData022 {
    record Encounter(ProofFirst021.World world,int slot,String mechanism,Goal goal,
                     ExperienceSearch022.Result rollout,List<ExperienceSearch022.Result> alternatives,ExperienceSearch022.ScopedProof intermediate) {}
    record Challenge(ProofFirst021.World world,Goal goal,String status,ExperienceSearch022.Result attempt,Theory018.Resolution skeptic) {}

    static boolean acquire(Path run,Function<int[],float[]> model) throws Exception {
        var gate=run.resolve("acquisition-gate.json");
        if(Files.exists(gate)) return Study017.read(gate).required("qualified").asBoolean();
        var verifier=ObservationStudy.verifier();
        var all=new ArrayList<Map<String,Object>>();
        var teacher=new ArrayList<AgentData021.Example>();
        var acquired=new ArrayList<AgentData021.Example>();
        var families=new HashSet<String>();
        var uniqueActions=new HashSet<String>();
        int positive=0, alternatives=0;
        for(var world:Experience022.read(run,"acquisition")) for(var e:world.examples()) {
            var spec=ProofFirst021.make(world.world()).spec();
            var folder=run.resolve("experience").resolve(world.world().family()+"-"+world.world().seed()+"-"+e.slot());
            var record=folder.resolve("encounter.json.gz");
            Encounter row;
            if(Files.exists(record)) {
                try(var in=new java.util.zip.GZIPInputStream(Files.newInputStream(record))) {
                    row=JsonFiles.JSON.readValue(in,Encounter.class);
                }
            }
            else {
                var moves=ExperienceSearch022.alternatives(spec,e.goal(),e.available(),model);
                var rollout=ExperienceSearch022.search(spec,e.goal(),e.available(),"neural-acquisition",model,folder.resolve("rollout"),
                    verifier,22117,2400,null);
                var branches=new ArrayList<ExperienceSearch022.Result>();
                for(int i=0;i<moves.size();i++) branches.add(ExperienceSearch022.search(spec,e.goal(),e.available(),"neural",model,
                    folder.resolve("alternative-"+i),verifier,22117,1600,moves.get(i)));
                var local=ExperienceSearch022.verifyIntermediate(spec,e.available(),rollout,folder.resolve("intermediate"),verifier);
                row=new Encounter(world.world(),e.slot(),e.mechanism(),e.goal(),rollout,List.copyOf(branches),local);
                Files.createDirectories(folder);
                var temp=Files.createTempFile(folder,"encounter-",".gz");
                try(var out=new java.util.zip.GZIPOutputStream(Files.newOutputStream(temp))) {
                    JsonFiles.JSON.writeValue(out,row);
                }
                Files.move(temp,record,java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            }
            all.add(Map.of("family",e.world().family(),"seed",e.world().seed(),"slot",e.slot(),"mechanism",e.mechanism(),
                "trace",record.toString(),"rollout",row.rollout().status(),"alternatives",row.alternatives().stream().map(ExperienceSearch022.Result::status).toList(),
                "intermediate",row.intermediate()==null?"NONE":row.intermediate().audit().decision().status().name()));
            var results=new ArrayList<>(row.alternatives());
            results.addFirst(row.rollout());
            var valid=results.stream().filter(r->r.status().equals("VERIFIED")).toList();
            var rootChoices=new HashSet<Action>();
            if(!valid.isEmpty()) { positive++;families.add(world.world().family()); }
            for(var result:valid) {
                var audit=result.audits().getLast();
                Factory012.check(Path.of(result.certificates().getLast()),audit.sourceSha256());
                if(audit.decision().status()!=LeanVerifier.Status.VERIFIED) throw new IllegalStateException("Missing experience audit");
                rootChoices.add(result.proof().getFirst().action());
                for(var visit:result.proof()) encode(acquired,uniqueActions,spec,e,visit.transition().before(),visit.action(),
                    visit.transition().after(),visit.before().actions(),e.available().size()+visit.before().learned().size());
            }
            if(rootChoices.size()>1) alternatives++;
            int step=0;
            for(var p:e.trace()) encode(teacher,null,spec,e,p.before(),p.action(),p.after(),step++,e.available().size());
        }
        Storage015.commit(run.resolve("encounters.json"),all);
        Storage015.commit(run.resolve("agent-experience.json"),acquired);
        Storage015.commit(run.resolve("teacher-experience.json"),teacher);
        boolean qualified=positive>=12&&families.size()>=3;
        Storage015.commit(gate,Map.of("qualified",qualified,"goals",all.size(),"verifiedGoals",positive,"families",families.stream().sorted().toList(),
            "multipleProductiveFirstActions",alternatives,"experienceSequences",acquired.size(),"teacherSequences",teacher.size()));
        return qualified;
    }

    private static void encode(List<AgentData021.Example> out,HashSet<String> unique,Spec spec,AgentCorpus021.Example e,
                               Obligation before,Action action,Obligation after,int step,int library) {
        var tokens=AgentTokens021.action(spec,before,action);
        var prompt=AgentTokens021.input(spec,before,AgentTokens021.ACTION,step,library);
        append(out,unique,e,"action",prompt,tokens);
        var successor=new ArrayList<>(AgentTokens021.input(spec,before,AgentTokens021.SUCCESSOR,step,library));
        successor.addAll(tokens);
        append(out,unique,e,"successor",successor,AgentTokens021.successor(spec,after));
    }

    private static void append(List<AgentData021.Example> out,HashSet<String> unique,AgentCorpus021.Example e,String task,
                               List<Integer> prompt,List<Integer> target) {
        if(prompt.size()+target.size()>AgentTokens021.CAP||target.isEmpty()) return;
        var full=new ArrayList<>(prompt);
        full.addAll(target);
        if(unique!=null&&!unique.add(full.toString())) return;
        out.add(new AgentData021.Example(task,e.world().family(),e.mechanism(),AgentTokens021.array(full),prompt.size(),"acquisition"));
    }

    static void challenges(Path run,Function<int[],float[]> model,Map<String,Integer> competence) throws Exception {
        var result=run.resolve("unplanted-training-probe.json");
        if(Files.exists(result)) return;
        var verifier=ObservationStudy.verifier();
        var rows=new ArrayList<Challenge>();
        var unique=new HashSet<String>();
        var training=Experience022.read(run,"probe");
        var probes=List.of(JsonFiles.JSON.readValue(run.resolve("comparisons/probe/frozen/trials.json").toFile(),
            ExperienceSearch022.Trial[].class));
        for(var family:ProofFirst021.FAMILIES) {
            var learned=probes.stream().filter(p->p.world().family().equals(family)&&p.result().status().equals("VERIFIED")&&
                p.goal().witness()==null).findFirst().orElse(null);
            var world=learned==null?training.stream().filter(w->w.world().family().equals(family)).findFirst().orElseThrow().world():learned.world();
            var spec=ProofFirst021.make(world).spec();
            int solves=competence.entrySet().stream().filter(e->e.getKey().startsWith(family+"/")).mapToInt(Map.Entry::getValue).sum();
            Goal refuted=null;
            for(int i=0;i<2;i++) {
                long seed=227001L+solves*7+i;
                var proposed=AgentSearch021.conjecture(spec,spec.focus(),model,seed);
                if(learned!=null) {
                    var anchor=learned.goal();
                    var terms=new ArrayList<Term>();
                    var side=refuted==null?anchor.conclusion().left():anchor.conclusion().right();
                    subterms(side,terms);
                    var scope=environment(anchor.binders());
                    var viable=terms.stream().filter(t->spec.sort(t,scope)==spec.focus()&&!t.args().isEmpty()).toList();
                    if(!viable.isEmpty()&&proposed!=null) {
                        var selected=viable.get(Math.floorMod(solves+i,viable.size()));
                        var replacements=new java.util.HashMap<String,Term>();
                        var candidates=scope.entrySet().stream().filter(e->e.getValue()==spec.focus()).map(e->t(e.getKey())).toList();
                        if(!candidates.isEmpty()) {
                            replacements.put("x0",candidates.getFirst());
                            replacements.put("x1",candidates.getLast());
                            proposed=new Goal(anchor.binders(),null,List.of(),new Eq(selected,substitute(proposed.conclusion().right(),replacements)));
                        }
                    }
                }
                if(proposed==null||proposed.conclusion().left().equals(proposed.conclusion().right())||
                    (learned!=null&&Lineage019.canonical(learned.goal()).equals(Lineage019.canonical(proposed)))||
                    !unique.add(family+"/"+Lineage019.canonical(proposed))) {
                    rows.add(new Challenge(world,proposed,"FILTERED",null,null));
                    continue;
                }
                var path=run.resolve("unplanted").resolve(family+"-"+i);
                var attempt=ExperienceSearch022.search(spec,proposed,List.of(),"neural",model,path.resolve("proof"),verifier,seed,1600,null);
                var skeptic=Theory018.research(spec,proposed,path.resolve("skeptic"),verifier,new ArrayList<>(),"direct",false,seed);
                if(attempt.status().equals("VERIFIED")&&skeptic.status().equals("REFUTED"))
                    throw new IllegalStateException("Incompatible audited outcomes");
                if(skeptic.status().equals("REFUTED")) refuted=proposed;
                rows.add(new Challenge(world,proposed,attempt.status().equals("VERIFIED")?"NEURAL_PROOF":skeptic.status(),attempt,skeptic));
            }
        }
        Storage015.commit(result,rows);
    }

    private static void subterms(Term term,List<Term> found) {
        if(found.contains(term)) return;
        found.add(term);
        for(var child:term.args()) subterms(child,found);
    }

}
