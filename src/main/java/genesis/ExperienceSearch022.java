package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;

/**
 * Wall-bounded proof portfolios inspired by Xu et al. (JAIR 2008).
 * The fallback uses the same symbolic engine for random and learned proposals.
 */
final class ExperienceSearch022 {
    record Visit(State before,Action action,Transition transition,State after,boolean fallback) {}
    record Result(String status,List<Visit> proof,List<Visit> visits,int forwards,int work,int fallback,
                  long nanos,List<LeanVerifier.Outcome> audits,List<String> certificates) {}
    record ScopedProof(Goal goal,LeanVerifier.Outcome audit,String certificate) {}
    record Trial(ProofFirst021.World world,int slot,String mechanism,Goal goal,Result result) {}
    private record Node(State state,List<Visit> proof,double priority,int ordinal) {}
    private static final java.lang.reflect.Method PROPOSALS=proposals();

    private static java.lang.reflect.Method proposals() {
        try {
            var method=AgentSearch021.class.getDeclaredMethod("neural",AgentEnvironment021.class,Function.class,int[].class);
            method.setAccessible(true);
            return method;
        } catch(ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }

    private static final class BudgetEnd extends RuntimeException {}
    private static final class Budget {
        private final long deadline;
        private final Function<int[],float[]> model;
        int forwards;
        Budget(long start,int millis,Function<int[],float[]> model) {
            deadline=start+millis*1_000_000L;
            this.model=model;
        }
        long remaining() { return Math.max(0,(deadline-System.nanoTime())/1_000_000); }
        float[] predict(int[] tokens) {
            if(remaining()==0) throw new BudgetEnd();
            forwards++;
            return model.apply(tokens);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Action> neural(AgentEnvironment021 env,Budget budget) throws Exception {
        try {
            return (List<Action>)PROPOSALS.invoke(null,env,(Function<int[],float[]>)budget::predict,new int[]{0});
        } catch(java.lang.reflect.InvocationTargetException e) {
            if(e.getCause() instanceof BudgetEnd stop) throw stop;
            throw new IllegalStateException("Frozen neural proposal failed",e.getCause());
        }
    }

    private static List<Action> admissible(AgentEnvironment021 env) {
        var actions=new LinkedHashSet<>(AgentSearch021.symbolic(env));
        for(var legal:env.legalActions()) {
            switch(legal.kind()) {
                case NORMALIZE, INDUCT, GENERALIZE, THEOREM -> {
                    for(int slot:legal.slots()) actions.add(Action.simple(legal.kind(),slot));
                }
                case WITNESS, BRIDGE -> {
                    var focus=env.focus();
                    var sort=legal.kind()==Kind.WITNESS?focus.witness():env.spec().sort(focus.equation().left(),scope(focus.scope()));
                    for(var binding:focus.scope()) if(binding.sort()==sort)
                        actions.add(new Action(legal.kind(),0,t(binding.name()),null));
                }
                case INVENT -> { }
            }
        }
        return new ArrayList<>(actions);
    }

    private static List<Action> choices(AgentEnvironment021 env,String arm,Random random,Budget budget) throws Exception {
        if(arm.startsWith("neural")) return neural(env,budget);
        if(arm.equals("symbolic")) return AgentSearch021.symbolic(env);
        var choices=admissible(env);
        Collections.shuffle(choices,random);
        return choices;
    }

    static Result search(Spec spec,Goal goal,List<Induction019.Fact> known,String arm,Function<int[],float[]> model,
                         Path path,LeanVerifier verifier,long seed,int duration,Action forced) throws Exception {
        long start=System.nanoTime();
        var budget=new Budget(start,duration,model);
        var env=new AgentEnvironment021(spec,goal,known);
        var random=new Random(seed);
        var visits=new ArrayList<Visit>();
        var audits=new ArrayList<LeanVerifier.Outcome>();
        var certificates=new ArrayList<String>();
        var seen=new HashSet<String>();
        var queue=new PriorityQueue<Node>(Comparator.comparingDouble(Node::priority).reversed().thenComparingInt(Node::ordinal));
        queue.add(new Node(env.checkpoint(),List.of(),0,0));
        int work=0,fallback=0,serial=0;
        boolean invention=false;
        boolean fullTrace=arm.equals("neural-acquisition")||forced!=null;
        try {
            while(!queue.isEmpty()&&budget.remaining()>0) {
                var node=queue.remove();
                env.restore(node.state());
                if(node.proof().size()>=12||!seen.add(env.observe().pending()+"/"+env.library().stream().map(Induction019.Fact::digest).toList())) continue;
                boolean atForcedRoot=forced!=null&&node.proof().isEmpty();
                var proposals=new ArrayList<>(atForcedRoot?List.of(forced):choices(env,arm,random,budget).stream().limit(5).toList());
                int primary=proposals.size();
                if(!atForcedRoot&&arm.endsWith("-hybrid")) AgentSearch021.symbolic(env).stream().filter(a->!proposals.contains(a)).limit(3).toList().forEach(proposals::add);
                for(int i=0;i<proposals.size()&&budget.remaining()>0;i++) {
                    var action=proposals.get(i);
                    if(action.kind()==Kind.INVENT) {
                        // The unchanged invention tool has its own five-second limit; use it in the separate auxiliary probe.
                        if(invention||!arm.equals("neural-acquisition")||budget.remaining()<1000) continue;
                        invention=true;
                    }
                    env.restore(node.state());
                    boolean usedFallback=i>=primary;
                    if(usedFallback) fallback++;
                    var transition=env.step(action,path,verifier);
                    work+=transition.work();
                    var visit=new Visit(node.state(),action,transition,env.checkpoint(),usedFallback);
                    if(fullTrace) visits.add(visit);
                    else visits.add(new Visit(null,action,new Transition(transition.admitted(),transition.complete(),
                        transition.outcome(),transition.work(),null,null),null,usedFallback));
                    if(!transition.admitted()) continue;
                    var proof=new ArrayList<>(node.proof());proof.add(visit);
                    if(!transition.complete()) {
                        queue.add(new Node(env.checkpoint(),List.copyOf(proof),node.priority()+0.8-i*1.25,++serial));
                        continue;
                    }
                    if(budget.remaining()==0) break;
                    var check=Files.createTempDirectory(Files.createDirectories(path),"terminal-").resolve("audit");
                    var audit=verify(env,check,verifier,budget.remaining());
                    audits.add(audit);
                    certificates.add(check.resolve("Candidate.lean").toString());
                    if(audit.decision().status()==LeanVerifier.Status.VERIFIED&&budget.remaining()>0)
                        return new Result("VERIFIED",List.copyOf(proof),List.copyOf(visits),budget.forwards,work,fallback,System.nanoTime()-start,List.copyOf(audits),List.copyOf(certificates));
                }
            }
        } catch(BudgetEnd ignored) {
            // A time limit is a search outcome, not a proof of falsity.
        }
        return new Result(budget.remaining()==0?"RESOURCE_CENSORED":"UNRESOLVED",List.of(),List.copyOf(visits),
            budget.forwards,work,fallback,System.nanoTime()-start,List.copyOf(audits),List.copyOf(certificates));
    }

    static ScopedProof verifyIntermediate(Spec spec,List<Induction019.Fact> known,Result result,Path path,LeanVerifier verifier) throws Exception {
        for(var visit:result.visits()) {
            var transition=visit.transition();
            var before=transition.before();
            if(!transition.admitted()||transition.complete()||before==null||before.depth()==0||
                before.witness()!=null||before.equation().left().equals(before.equation().right())||
                before.hypotheses().stream().anyMatch(h->!h.parameters().isEmpty()||!h.premises().isEmpty()))
                continue;
            var fragment=visit.after().fragments().get(before.id());
            if(fragment==null||fragment.indexOf('#')>=0) continue;
            var aliases=new java.util.HashMap<String,Term>();
            for(int i=0;i<before.scope().size();i++) aliases.put(before.scope().get(i).name(),t("x"+i));
            var premises=before.hypotheses().stream().map(h->rename(h.conclusion(),aliases)).toList();
            var lemma=new Goal(before.scope().stream().map(Binding::sort).toList(),null,premises,rename(before.equation(),aliases));
            spec.check(lemma);
            var binders=new ArrayList<>(before.scope().stream().map(Binding::name).toList());
            binders.addAll(before.hypotheses().stream().map(Hypothesis::name).toList());
            String body=binders.isEmpty()?fragment:"fun "+String.join(" ",binders)+" => "+fragment;
            var library=new ArrayList<>(known);
            library.addAll(visit.after().learned());
            var basis=basis(spec,library);
            var check=Files.createTempDirectory(Files.createDirectories(path),"local-").resolve("audit");
            var audit=verifier.verify(check,basis.stream().map(LeanVerifier.Declaration::source).toList(),
                basis.stream().map(LeanVerifier.Declaration::name).toList(),"Genesis.experienceIntermediate","theorem",
                "theorem experienceIntermediate : "+lemma.lean()+" := "+body,1600);
            return new ScopedProof(lemma,audit,check.resolve("Candidate.lean").toString());
        }
        return null;
    }

    private static Eq rename(Eq equation,Map<String,Term> aliases) {
        return new Eq(substitute(equation.left(),aliases),substitute(equation.right(),aliases));
    }

    private static LeanVerifier.Outcome verify(AgentEnvironment021 env,Path path,LeanVerifier verifier,long remaining) throws Exception {
        var basis=basis(env.spec(),env.library());
        return verifier.verify(path,basis.stream().map(LeanVerifier.Declaration::source).toList(),
            basis.stream().map(LeanVerifier.Declaration::name).toList(),"Genesis.experienceResult","theorem",
            "theorem experienceResult : "+env.observe().original().lean()+" := "+env.certificate(),remaining);
    }

    private static List<LeanVerifier.Declaration> basis(Spec spec,List<Induction019.Fact> knowledge) throws Exception {
        var basis=new ArrayList<>(spec.basis());
        for(var fact:knowledge) {
            Factory012.check(Path.of(fact.source()),fact.digest());
            var d=fact.declaration();
            if(d.recorded().status()!=LeanVerifier.Status.VERIFIED||
                !Files.readString(Path.of(fact.source())).contains(LeanEmitter.section(List.of(d.source()))))
                throw new IllegalStateException("Invalid interactive theorem provenance");
            basis.add(d);
        }
        return List.copyOf(basis);
    }

    static Map<String,Integer> assess(Path run,List<AgentCorpus021.Material> worlds,String role,String arm,long seed,String tag,
                                      Function<int[],float[]> model) throws Exception {
        var verifier=ObservationStudy.verifier();
        var root=Files.createDirectories(run.resolve("comparisons").resolve(role).resolve(tag));
        var index=root.resolve("trials.json");
        var trials=new ArrayList<Trial>();
        if(Files.exists(index)) trials.addAll(List.of(JsonFiles.JSON.readValue(index.toFile(),Trial[].class)));
        else {
            for(var world:worlds) for(var e:world.examples()) {
                var path=Files.createDirectories(root.resolve(world.world().family()+"-"+world.world().seed()+"-"+e.slot()));
                var row=path.resolve("trial.json");
                if(Files.exists(row)) { trials.add(JsonFiles.JSON.readValue(row.toFile(),Trial.class));continue; }
                var spec=ProofFirst021.make(world.world()).spec();
                var result=search(spec,e.goal(),e.available(),arm,model,path,verifier,seed+31L*world.world().seed()+e.slot(),1600,null);
                var trial=new Trial(world.world(),e.slot(),e.mechanism(),e.goal(),result);
                Storage015.commit(row,trial);
                trials.add(trial);
            }
            Storage015.commit(index,trials);
        }
        var counts=new TreeMap<String,Integer>();
        counts.put("total",0);
        for(var row:trials) if(row.result().status().equals("VERIFIED")) {
            counts.merge("total",1,Integer::sum);
            counts.merge(row.world().family()+"/"+row.mechanism(),1,Integer::sum);
        }
        System.out.printf("%s/%s: %d/%d verified%n",role,tag,counts.get("total"),trials.size());
        return counts;
    }

    static List<Action> alternatives(Spec spec,Goal goal,List<Induction019.Fact> known,
                                     Function<int[],float[]> model) throws Exception {
        var env=new AgentEnvironment021(spec,goal,known);
        return neural(env,new Budget(System.nanoTime(),1600,model)).stream().filter(a->a.kind()!=Kind.INVENT).limit(3).toList();
    }
}
