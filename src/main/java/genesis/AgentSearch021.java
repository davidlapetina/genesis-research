package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.function.Function;

import static genesis.AgentEnvironment021.*;
import static genesis.AgentTokens021.*;
import static genesis.Territory018.*;

/** Bounded backtracking over the shared typed action executor. */
final class AgentSearch021 {
    record Decision(Action action,boolean admitted,String outcome,int work,int depth) {}
    record Result(String status,int expansions,int admitted,int modelCalls,int symbolicFallback,int work,
                  long nanos,List<Action> successfulPath,List<Decision> decisions,LeanVerifier.Outcome audit,String source) {}
    private record Node(State snapshot,List<Action> path,double priority,long serial) {}
    private record Choice(Action action,boolean fallback) {}

    static Result search(Spec spec,Goal goal,List<Induction019.Fact> known,String arm,Function<int[],float[]> model,
                         Path path,LeanVerifier verifier,long seed) throws Exception {
        Files.createDirectories(path);
        long start=System.nanoTime();
        var env=new AgentEnvironment021(spec,goal,known);
        var random=new Random(seed);
        var ledger=new ArrayList<Decision>();
        var seen=new HashSet<String>();
        var queue=new PriorityQueue<Node>(Comparator.comparingDouble(Node::priority).reversed().thenComparingLong(Node::serial));
        queue.add(new Node(env.checkpoint(),List.of(),0,0));
        int calls[]={0}, admitted=0, fallback=0, work=0;
        long serial=1;
        var attempts=new ArrayList<LeanVerifier.Outcome>();
        while(!queue.isEmpty()&&ledger.size()<24&&System.nanoTime()-start<5_000_000_000L) {
            var n=queue.remove();
            env.restore(n.snapshot());
            var signature=env.observe().pending().toString()+"/"+env.library().stream().map(Induction019.Fact::id).toList();
            if(n.path().size()>=16||!seen.add(signature)) continue;
            List<Choice> choices;
            if(arm.equals("symbolic")) choices=symbolic(env).stream().map(a->new Choice(a,false)).toList();
            else if(arm.equals("random")) {
                var moves=new ArrayList<>(symbolic(env));
                java.util.Collections.shuffle(moves,random);
                choices=moves.stream().map(a->new Choice(a,false)).toList();
            } else {
                var proposals=new ArrayList<>(neural(env,model,calls).stream().map(a->new Choice(a,false)).toList());
                if(arm.equals("hybrid")) {
                    var existing=proposals.stream().map(Choice::action).toList();
                    symbolic(env).stream().filter(a->!existing.contains(a)).limit(3).map(a->new Choice(a,true)).forEach(proposals::add);
                }
                choices=proposals;
            }
            int ordinal=0;
            for(var move:choices.stream().limit(arm.equals("hybrid")?6:5).toList()) {
                if(ledger.size()>=24||System.nanoTime()-start>=5_000_000_000L) break;
                if(move.action().kind()==Kind.INVENT&&ledger.stream().anyMatch(x->x.action().kind()==Kind.INVENT)) continue;
                env.restore(n.snapshot());
                if(move.fallback()) fallback++;
                var result=env.step(move.action(),path,verifier);
                work+=result.work();
                ledger.add(new Decision(move.action(),result.admitted(),result.outcome(),result.work(),n.path().size()));
                if(result.admitted()) {
                    admitted++;
                    var history=new ArrayList<>(n.path());
                    history.add(move.action());
                    if(result.complete()) {
                        var proofFolder=Files.createTempDirectory(path,"terminal-");
                        var proof=env.verify(proofFolder,verifier,"interactiveResult");
                        attempts.add(proof);
                        if(proof.decision().status()==LeanVerifier.Status.VERIFIED) {
                            String source;
                            try(var files=Files.walk(proofFolder)) {
                                source=files.filter(p->p.getFileName().toString().equals("Candidate.lean")).findFirst().orElseThrow().toString();
                            }
                            return new Result("VERIFIED",ledger.size(),admitted,calls[0],fallback,work,
                                System.nanoTime()-start,List.copyOf(history),List.copyOf(ledger),proof,source);
                        }
                    } else {
                        double priority=n.priority()+0.8-ordinal*1.25;
                        queue.add(new Node(env.checkpoint(),List.copyOf(history),priority,serial++));
                    }
                }
                ordinal++;
            }
        }
        var status=ledger.size()>=24||System.nanoTime()-start>=5_000_000_000L?"RESOURCE_CENSORED":"UNRESOLVED";
        return new Result(status,ledger.size(),admitted,calls[0],fallback,work,System.nanoTime()-start,List.of(),
            List.copyOf(ledger),attempts.isEmpty()?null:attempts.getLast(),null);
    }

    static List<Action> symbolic(AgentEnvironment021 env) {
        var g=env.focus();
        if(g==null) return List.of();
        var allowed=env.legalActions();
        var moves=new LinkedHashSet<Action>();
        if(g.witness()!=null) {
            var terms=new LinkedHashSet<Term>();
            parts(g.equation().right(),terms);
            for(var b:g.scope()) if(b.sort()==g.witness()) {
                for(int i=1;i<=5;i++) terms.add(ProofFirst021.s(i,t(b.name())));
                terms.add(t(b.name()));
            }
            for(var t:terms) try {
                if(!t.contains("w")&&env.spec().sort(t,scope(g.scope()))==g.witness()) moves.add(new Action(Kind.WITNESS,0,t,null));
            } catch(IllegalArgumentException notInScope) {
                // Inapplicable observed terms are not candidates.
            }
            return List.copyOf(moves);
        }
        var exact=allowed.stream().filter(a->a.kind()==Kind.THEOREM).findFirst();
        if(exact.isPresent()) for(int slot:exact.orElseThrow().slots()) {
            var checkpoint=env.checkpoint();
            try {
                if(env.step(Action.simple(Kind.THEOREM,slot)).admitted()) moves.add(Action.simple(Kind.THEOREM,slot));
            } catch(Exception problem) { throw new IllegalStateException(problem); }
            finally {env.restore(checkpoint);}
        }
        for(var a:g.hypotheses()) for(var b:g.hypotheses()) {
            var left=g.equation().left();var right=g.equation().right();
            var middle=other(a.conclusion(),left);
            if(middle!=null && right.equals(other(b.conclusion(),middle)) && !middle.equals(left)&&!middle.equals(right))
                moves.add(new Action(Kind.BRIDGE,0,middle,null));
        }
        if(g.depth()==0 && g.hypotheses().isEmpty()) {
            for(var a:allowed) if(a.kind()==Kind.GENERALIZE||a.kind()==Kind.INDUCT)
                for(int i:a.slots()) if(g.scope().get(i).sort()!=Sort.U) moves.add(Action.simple(a.kind(),i));
        }
        moves.add(Action.simple(Kind.NORMALIZE,0));
        for(var kind:List.of(Kind.INDUCT,Kind.GENERALIZE)) for(var a:allowed) if(a.kind()==kind)
            for(int i:a.slots()) moves.add(Action.simple(kind,i));
        return List.copyOf(moves);
    }
    private static Term other(Eq eq,Term t) {
        if(eq.left().equals(t)) return eq.right();
        if(eq.right().equals(t)) return eq.left();
        return null;
    }
    private static void parts(Term term,LinkedHashSet<Term> found) {
        if(found.add(term)) term.args().forEach(x->parts(x,found));
    }

    private static List<Action> neural(AgentEnvironment021 env,Function<int[],float[]> model,int[] calls) {
        if(model==null || calls[0]>=256) return List.of();
        var g=env.focus();
        var prompt=input(env,ACTION);
        var logits=forward(model,prompt,calls);
        var ranked=new ArrayList<>(env.legalActions());
        ranked.sort(Comparator.comparingDouble((Legal a)->logits[a.kind().ordinal()+1]).reversed());
        var result=new LinkedHashSet<Action>();
        for(var legal:ranked) {
            if(calls[0]>=256) break;
            var kind=legal.kind();
            var prefix=new ArrayList<>(prompt);
            prefix.add(kind.ordinal()+1);
            if(kind==Kind.NORMALIZE) result.add(Action.simple(kind,0));
            else if(kind==Kind.INDUCT||kind==Kind.GENERALIZE||kind==Kind.THEOREM) {
                int base=kind==Kind.THEOREM?THM:VAR;
                var scores=forward(model,prefix,calls);
                legal.slots().stream().filter(i->base+i<VOCAB).sorted(Comparator.comparingDouble((Integer i)->scores[base+i]).reversed())
                    .limit(2).forEach(i->result.add(Action.simple(kind,i)));
            } else if(kind==Kind.BRIDGE||kind==Kind.WITNESS) {
                Sort s=kind==Kind.WITNESS?g.witness():env.spec().sort(g.equation().left(),scope(g.scope()));
                Term t=generate(env.spec(),g.scope(),s,prefix,model,calls,0);
                if(t!=null) result.add(new Action(kind,0,t,null));
            } else if(kind==Kind.INVENT&&ranked.indexOf(legal)<=1&&g.witness()==null) {
                Sort s=env.spec().sort(g.equation().left(),scope(g.scope()));
                var sorts=g.scope().stream().map(Binding::sort).limit(4).toList();
                var vars=environment(sorts).entrySet().stream().map(b->new Binding(b.getKey(),b.getValue())).toList();
                for(var type:sorts) prefix.add(SORT+type.ordinal());
                prefix.add(TYPES_END);prefix.add(EQUALS);
                var a=generate(env.spec(),vars,s,prefix,model,calls,0);
                var b=generate(env.spec(),vars,s,prefix,model,calls,0);
                if(a!=null&&b!=null&&!a.equals(b)) result.add(new Action(kind,0,null,new Goal(sorts,null,List.of(),new Eq(a,b))));
            }
            if(result.size()>=5) break;
        }
        return List.copyOf(result);
    }

    private static float[] forward(Function<int[],float[]> model,List<Integer> prompt,int[] count) {
        if(prompt.size()>=CAP||count[0]>=256) return new float[VOCAB];
        count[0]++;
        return model.apply(array(prompt));
    }
    static Goal conjecture(Spec spec,Sort sort,Function<int[],float[]> model,long seed) {
        var scope=List.of(new Binding("x0",sort),new Binding("x1",sort));
        var ground=new Obligation(0,new Eq(t("x0"),t("x1")),scope,List.of(),null,0);
        var prefix=new ArrayList<>(input(spec,ground,ACTION,0,0));
        prefix.add(Kind.INVENT.ordinal()+1);
        prefix.add(SORT+sort.ordinal());
        prefix.add(SORT+sort.ordinal());
        prefix.add(TYPES_END);
        prefix.add(EQUALS);
        var rng=new Random(seed);
        int[] calls={0};
        var a=generate(spec,scope,sort,prefix,model,calls,0,rng);
        var b=generate(spec,scope,sort,prefix,model,calls,0,rng);
        return a==null||b==null?null:new Goal(List.of(sort,sort),null,List.of(),new Eq(a,b));
    }

    private static Term generate(Spec spec,List<Binding> scope,Sort required,List<Integer> prefix,Function<int[],float[]> model,int[] count,int depth) {
        return generate(spec,scope,required,prefix,model,count,depth,null);
    }
    private static Term generate(Spec spec,List<Binding> scope,Sort required,List<Integer> prefix,Function<int[],float[]> model,int[] count,int depth,Random sampling) {
        if(prefix.size()>=CAP-1||count[0]>=256) return null;
        var scores=forward(model,prefix,count).clone();
        if(sampling!=null) for(int i=0;i<scores.length;i++) scores[i]-=(float)(1.2*Math.log(-Math.log(1.0-sampling.nextDouble())));
        int selected=-1;
        for(int i=0;i<scope.size();i++) if(scope.get(i).sort()==required&&(selected<0||scores[VAR+i]>scores[selected]))
            selected=VAR+i;
        for(int i=0;i<spec.ops().size();i++) {
            var op=spec.ops().get(i);
            if(op.out()!=required||(depth>=3&&!op.in().isEmpty())) continue;
            if(selected<0||scores[OP+i]>scores[selected]) selected=OP+i;
        }
        if(selected<0) return null;
        prefix.add(selected);
        if(selected<OP) return t(scope.get(selected-VAR).name());
        var op=spec.ops().get(selected-OP);
        var args=new ArrayList<Term>();
        for(var type:op.in()) {
            var child=generate(spec,scope,type,prefix,model,count,depth+1,sampling);
            if(child==null) return null;
            args.add(child);
        }
        return new Term(op.name(),args);
    }
    private AgentSearch021() {}
}
