package genesis;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;

/** Typed control operators over proof states. Inspired by BliStrTune and TacMiner. */
final class StrategyLanguage023 {
    enum Code {
        STOP(0,1), NORMALIZE(0,1), INDUCT(0,4), GENERALIZE(0,4), THEOREM(0,4), BRIDGE(0,4),
        WITNESS(0,4), AUXILIARY(0,4), THEN(2,1), CHOICE(2,1), WHEN(2,4), REPEAT(1,4), DESCEND(1,4), CALL(0,1);
        final int arity;
        final int parameters;
        Code(int arity,int parameters) { this.arity=arity;this.parameters=parameters; }
    }
    record Node(Code code,int argument,String address,List<Node> children) {
        Node {
            children=List.copyOf(children);
            if(code==null||children.size()!=code.arity||argument<0||argument>=code.parameters||
                (code==Code.CALL)!=(address!=null)||address!=null&&!address.matches("[0-9a-f]{24}"))
                throw new IllegalArgumentException("Invalid strategy instruction");
        }
        int size() { return 1+children.stream().mapToInt(Node::size).sum(); }
        boolean contains(Code opcode) { return code==opcode||children.stream().anyMatch(n->n.contains(opcode)); }
        String id() { return Experiment.digest(toString()).substring(0,24); }
    }
    record Event(Action action,String outcome,int work,int pendingBefore,int pendingAfter) {}
    record Result(String status,int instructions,int work,long nanos,List<String> calls,List<Event> actions,
                  LeanVerifier.Outcome audit,String certificate,List<String> acquiredDependencies,
                  boolean fallback,int verificationAttempts,int modelCalls) {}

    static Node op(Code code,int arg,Node... children) { return new Node(code,arg,null,List.of(children)); }
    static Node call(Node target) { return new Node(Code.CALL,0,target.id(),List.of()); }
    static Node sequence(List<Node> nodes) {
        if(nodes.isEmpty()) return op(Code.STOP,0);
        Node state=nodes.getLast();
        for(int i=nodes.size()-2;i>=0;i--) state=op(Code.THEN,0,nodes.get(i),state);
        return state;
    }

    private static final java.lang.reflect.Method VERIFY=verifierMethod();
    private static java.lang.reflect.Method verifierMethod() {
        try {
            var method=ExperienceSearch022.class.getDeclaredMethod("verify",AgentEnvironment021.class,Path.class,LeanVerifier.class,long.class);
            method.setAccessible(true);
            return method;
        } catch(ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
    }

    static Result execute(Node node,Spec spec,Goal goal,List<Induction019.Fact> known,Map<String,Node> library,
                          Path output,LeanVerifier verifier,int millis) throws Exception {
        var vm=new Machine(spec,goal,known,library,output,verifier,millis);
        Files.createDirectories(output);
        String status="UNRESOLVED";
        LeanVerifier.Outcome audit=null;
        String certificate=null;
        var dependencies=new ArrayList<String>();
        if(vm.run(node,0)&&vm.env.focus()==null&&vm.remaining()>0) {
            var folder=Files.createTempDirectory(Files.createDirectories(output),"proof-").resolve("audit");
            if(vm.remaining()>0) {
                try { audit=(LeanVerifier.Outcome)VERIFY.invoke(null,vm.env,folder,verifier,vm.remaining()); }
                catch(InvocationTargetException failure) { throw new IllegalStateException("Pinned verifier failed",failure.getCause()); }
                certificate=folder.resolve("Candidate.lean").toString();
                if(audit.decision().status()==LeanVerifier.Status.VERIFIED&&vm.remaining()>0) {
                    status="VERIFIED";
                    for(var fact:vm.env.observe().learned())
                        if(audit.decision().dependencies().contains(fact.id())) dependencies.add(fact.id());
                }
            }
        }
        if(!status.equals("VERIFIED")&&(vm.remaining()==0||vm.instructions>=96)) status="CENSORED";
        return new Result(status,vm.instructions,vm.work,System.nanoTime()-vm.start,List.copyOf(vm.calls),List.copyOf(vm.actions),
            audit,certificate,List.copyOf(dependencies),false,audit==null?0:1,0);
    }

    private static final class Machine {
        final long start=System.nanoTime();
        final long deadline;
        final AgentEnvironment021 env;
        final Map<String,Node> library;
        final Path path;
        final LeanVerifier verifier;
        final List<String> calls=new ArrayList<>();
        final List<Event> actions=new ArrayList<>();
        int instructions,work,auxiliaries;
        Machine(Spec spec,Goal goal,List<Induction019.Fact> known,Map<String,Node> library,Path path,LeanVerifier verifier,int millis) {
            this.env=new AgentEnvironment021(spec,goal,known);
            this.library=library;
            this.path=path;
            this.verifier=verifier;
            deadline=start+millis*1_000_000L;
        }
        long remaining() { return Math.max(0,(deadline-System.nanoTime())/1_000_000L); }

        boolean run(Node n,int depth) throws Exception {
            if(env.focus()==null) return true;
            if(remaining()==0||instructions>=96||depth>=24) return false;
            instructions++;
            return switch(n.code()) {
                case STOP -> true;
                case THEN -> run(n.children().getFirst(),depth+1)&&run(n.children().getLast(),depth+1);
                case CHOICE -> choice(n,depth);
                case WHEN -> run(n.children().get(test(n.argument())?0:1),depth+1);
                case REPEAT,DESCEND -> repeat(n,depth);
                case CALL -> {
                    var target=library.get(n.address());
                    if(target==null) yield false;
                    calls.add(n.address());
                    yield run(target,depth+1);
                }
                default -> primitive(n);
            };
        }

        boolean choice(Node n,int depth) throws Exception {
            var checkpoint=env.checkpoint();
            if(run(n.children().getFirst(),depth+1)&&!env.checkpoint().equals(checkpoint)) return true;
            env.restore(checkpoint);
            return run(n.children().getLast(),depth+1);
        }

        boolean repeat(Node n,int depth) throws Exception {
            boolean changed=false;
            for(int i=0;i<2+n.argument()*2&&env.focus()!=null&&remaining()>0;i++) {
                var before=env.checkpoint();
                int prior=env.focus().id();
                if(!run(n.children().getFirst(),depth+1)||env.checkpoint().equals(before)) {
                    env.restore(before);
                    break;
                }
                changed=true;
                if(n.code()==Code.DESCEND&&env.observe().pending().stream().anyMatch(g->g.id()==prior)) break;
            }
            return changed;
        }

        boolean test(int test) {
            var current=env.focus();
            return switch(test) {
                case 0 -> current.witness()!=null;
                case 1 -> !current.hypotheses().isEmpty()||!env.library().isEmpty();
                case 2 -> current.depth()>0;
                default -> env.observe().pending().size()>1;
            };
        }

        boolean primitive(Node node) throws Exception {
            var focus=env.focus();
            var kind=Kind.valueOf(node.code()==Code.AUXILIARY?"INVENT":node.code().name());
            if(kind==Kind.NORMALIZE) return attempt(Action.simple(kind,0));
            if(kind==Kind.INVENT) {
                if(auxiliaries>0||remaining()<160||focus.witness()!=null) return false;
                var alternatives=auxiliaryGoals(env);
                if(alternatives.isEmpty()) return false;
                auxiliaries++;
                var candidate=alternatives.get(Math.min(node.argument(),alternatives.size()-1));
                return attempt(new Action(kind,0,null,candidate));
            }
            if(kind==Kind.BRIDGE||kind==Kind.WITNESS) {
                var options=terms(env,kind);
                if(options.isEmpty()) return false;
                return attempt(new Action(kind,0,options.get(Math.min(node.argument(),options.size()-1)),null));
            }
            var slots=new ArrayList<>(env.legalActions().stream().filter(a->a.kind()==kind).findFirst().map(Legal::slots).orElse(List.of()));
            if(slots.isEmpty()) return false;
            if(kind==Kind.THEOREM&&node.argument()==3) {
                for(var slot:slots) if(remaining()>0&&attempt(Action.simple(kind,slot))) return true;
                return false;
            }
            if(kind!=Kind.THEOREM&&node.argument()==3) {
                slots.sort(Comparator.comparingInt(slot->focus.scope().get(slot).sort()==env.spec().focus()?0:1));
                return attempt(Action.simple(kind,slots.getFirst()));
            }
            return attempt(Action.simple(kind,slots.get(Math.min(node.argument(),slots.size()-1))));
        }

        private boolean attempt(Action action) throws Exception {
            if(remaining()==0||actions.size()>=64) return false;
            int before=env.observe().pending().size();
            var move=env.step(action,path,verifier);
            work+=move.work();
            actions.add(new Event(action,move.outcome(),move.work(),before,env.observe().pending().size()));
            return move.admitted();
        }
    }

    private static List<Term> terms(AgentEnvironment021 env,Kind kind) {
        var focus=env.focus();
        var scope=scope(focus.scope());
        var sort=kind==Kind.WITNESS?focus.witness():env.spec().sort(focus.equation().left(),scope);
        if(sort==null) return List.of();
        var found=new LinkedHashSet<Term>();
        AgentSearch021.symbolic(env).stream().filter(a->a.kind()==kind).map(Action::term).forEach(found::add);
        children(focus.equation().left(),found);
        children(focus.equation().right(),found);
        return found.stream().filter(t->!t.contains("w")&&env.spec().sort(t,scope)==sort)
            .filter(t->kind==Kind.WITNESS||!t.equals(focus.equation().left())&&!t.equals(focus.equation().right())).limit(12).toList();
    }

    private static List<Goal> auxiliaryGoals(AgentEnvironment021 env) {
        var focused=env.focus();
        var scope=scope(focused.scope());
        var a=new LinkedHashSet<Term>();
        var b=new LinkedHashSet<Term>();
        children(focused.equation().left(),a);children(focused.equation().right(),b);
        var scopeMap=new java.util.LinkedHashMap<String,Term>();
        scope.keySet().forEach(name->scopeMap.put(name,t("x"+scopeMap.size())));
        var found=new ArrayList<Goal>();
        for(var l:a) for(var r:b) {
            if(l.equals(r)||l.args().isEmpty()||r.args().isEmpty()||env.spec().sort(l,scope)!=env.spec().sort(r,scope)) continue;
            var goal=new Goal(List.copyOf(scope.values()),null,List.of(),new Eq(substitute(l,scopeMap),substitute(r,scopeMap)));
            if(!goal.key().equals(env.observe().original().key())&&!found.contains(goal)) found.add(goal);
        }
        found.sort(Comparator.comparingInt(x->x.conclusion().size()));
        return found.stream().limit(12).toList();
    }

    private static void children(Term t,LinkedHashSet<Term> out) {
        if(!out.add(t)) return;
        for(var child:t.args()) children(child,out);
    }
}
