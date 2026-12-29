package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;

/** A bounded, proof-producing meeting search over typed equalities and recursor obligations. */
final class LandmarkProof024 {
    record Attempt(String status,Induction019.Fact fact,LeanVerifier.Outcome audit,String source,
                   int ruleTests,int expanded,int inductions,long searchNanos,long verificationNanos,List<Eq> stalled) {}
    private record Rule(String id,Term from,Term to,List<String> parameters,boolean reverse,boolean computation) {}
    private record Link(Term term,String certificate,int depth) {}

    static final class Budget {
        private final long deadline;
        private final int limit;
        private final boolean allWork;
        int tests,expanded,inductions;
        final List<Eq> stalled=new ArrayList<>();
        Budget(long deadline,int limit) { this(deadline,limit,false); }
        Budget(long deadline,int limit,boolean allWork) {
            this.deadline=deadline;this.limit=limit;this.allWork=allWork;
        }
        boolean open() { return tests+(allWork?expanded+inductions:0)<limit&&remaining()>0; }
        long remaining() { return Math.max(0,(deadline-System.nanoTime())/1_000_000L); }
    }

    static Attempt prove(Path path,Spec spec,Goal goal,List<Induction019.Fact> known,LeanVerifier verifier,
                         long deadline,int ruleLimit) throws Exception {
        return prove(path,spec,goal,known,verifier,deadline,new Budget(deadline,ruleLimit));
    }

    static Attempt proveBounded(Path path,Spec spec,Goal goal,List<Induction019.Fact> known,LeanVerifier verifier,
                                long deadline,int workLimit) throws Exception {
        return prove(path,spec,goal,known,verifier,deadline,new Budget(deadline,workLimit,true));
    }

    private static Attempt prove(Path path,Spec spec,Goal goal,List<Induction019.Fact> known,LeanVerifier verifier,
                                 long deadline,Budget budget) throws Exception {
        long start=System.nanoTime();
        spec.check(goal);
        var all=new ArrayList<Induction019.Fact>();
        for(var f:known) if(!Lineage019.canonical(f.goal()).equals(Lineage019.canonical(goal))) all.add(f);
        String term=build(spec,goal,all,budget);
        long proofNanos=System.nanoTime()-start;
        if(term==null||budget.remaining()==0) return new Attempt(budget.open()?"UNRESOLVED":"CENSORED",null,null,null,
            budget.tests,budget.expanded,budget.inductions,proofNanos,0,List.copyOf(budget.stalled));
        var declarations=new ArrayList<>(spec.basis());
        for(var f:all) {
            Factory012.check(Path.of(f.source()),f.digest());
            var d=f.declaration();
            if(d.recorded().status()!=LeanVerifier.Status.VERIFIED ||
                !Files.readString(Path.of(f.source())).contains(LeanEmitter.section(List.of(d.source()))))
                throw new IllegalStateException("Unauthenticated lemma");
            declarations.add(d);
        }
        var dir=Files.createTempDirectory(Files.createDirectories(path),"proof-").resolve("native");
        var name="landmark"+Experiment.digest(goal.lean()).substring(0,20);
        var source="theorem "+name+" : "+goal.lean()+" := "+term;
        long nativeStart=System.nanoTime();
        var audit=verifier.verify(dir,declarations.stream().map(LeanVerifier.Declaration::source).toList(),
            declarations.stream().map(LeanVerifier.Declaration::name).toList(),"Genesis."+name,"theorem",source,budget.remaining());
        var proofFile=dir.resolve("Candidate.lean").toString();
        Induction019.Fact fact=null;
        if(audit.decision().status()==LeanVerifier.Status.VERIFIED&&budget.remaining()>0)
            fact=new Induction019.Fact("Genesis."+name,goal,new LeanVerifier.Declaration("Genesis."+name,"theorem",source,audit.decision()),
                proofFile,audit.sourceSha256());
        return new Attempt(fact!=null?"VERIFIED":budget.remaining()==0?"CENSORED":audit.decision().status().name(),
            fact,audit,proofFile,budget.tests,budget.expanded,budget.inductions,nativeStart-start,System.nanoTime()-nativeStart,
            List.copyOf(budget.stalled));
    }

    private static String build(Spec spec,Goal goal,List<Induction019.Fact> known,Budget budget) throws Exception {
        var rules=new ArrayList<Rule>();
        for(var fact:known) {
            if(fact.goal().witness()!=null||!fact.goal().premises().isEmpty()) continue;
            rules.add(rule(fact.id(),fact.goal().conclusion(),new ArrayList<>(environment(fact.goal().binders()).keySet()),false));
        }
        return buildWith(spec,goal,rules,budget);
    }

    record Hint(List<Integer> needed,int ruleTests,int expanded) {}

    /** Virtual equalities can suggest dependencies. This path cannot emit an admissible proof. */
    static Hint suggest(Spec spec,Goal goal,List<Goal> possible,long deadline,int maxCost) throws Exception {
        var rules=new ArrayList<Rule>();
        for(int i=0;i<possible.size();i++) {
            var candidate=possible.get(i);
            if(candidate.witness()!=null||!candidate.premises().isEmpty()||
                Lineage019.canonical(candidate).equals(Lineage019.canonical(goal))) continue;
            rules.add(rule("hypotheticalLandmark"+i,candidate.conclusion(),new ArrayList<>(environment(candidate.binders()).keySet()),false));
        }
        var budget=new Budget(deadline,maxCost);
        String expression=buildWith(spec,goal,rules,budget);
        var needed=new LinkedHashSet<Integer>();
        if(expression!=null) {
            var marker=java.util.regex.Pattern.compile("hypotheticalLandmark([0-9]+)");
            marker.matcher(expression).results().map(r->Integer.parseInt(r.group(1))).forEach(needed::add);
        }
        return new Hint(List.copyOf(needed),budget.tests,budget.expanded);
    }

    private static String buildWith(Spec spec,Goal goal,List<Rule> virtual,Budget budget) throws Exception {
        if(goal.witness()!=null) return null;
        var env=new AgentEnvironment021(spec,goal,List.of());
        var rules=new ArrayList<>(virtual);
        for(int i=0;i<spec.rules().size();i++) {
            var r=spec.rules().get(i);
            var variables=new LinkedHashSet<String>();
            variables(r.lhs(),variables);
            rules.add(new Rule("compute"+i,r.lhs(),r.rhs(),List.copyOf(variables),false,true));
        }
        var initial=env.checkpoint();
        var proof=meet(initial.pending().getFirst(),rules,budget,virtual.isEmpty()?10:36);
        if(proof!=null) return close(env,initial,Map.of(0,proof));
        for(var kind:List.of(Kind.INDUCT,Kind.GENERALIZE)) {
            for(int i=0;i<goal.binders().size()&&budget.open();i++) {
                env.restore(initial);
                budget.inductions++;
                if(!env.step(Action.simple(kind,i)).admitted()) continue;
                var state=env.checkpoint();
                var fragments=new LinkedHashMap<>(state.fragments());
                boolean complete=true;
                for(var obligation:state.pending()) {
                    proof=meet(obligation,rules,budget,42);
                    if(proof==null) {
                        if(budget.stalled.size()<8) budget.stalled.add(obligation.equation());
                        complete=false;
                        break;
                    }
                    fragments.put(obligation.id(),proof);
                }
                if(complete) return close(env,state,fragments);
            }
        }
        return null;
    }

    private static String close(AgentEnvironment021 env,State s,Map<Integer,String> fragments) {
        env.restore(new State(s.original(),List.of(),fragments,s.next(),s.learned(),s.actions(),s.work(),s.definitionHash()));
        return env.certificate();
    }

    private static Rule rule(String name,Eq equation,List<String> names,boolean computation) {
        var substitution=new LinkedHashMap<String,Term>();
        for(var v:names) substitution.put(v,t("$"+v));
        return new Rule(name,substitute(equation.left(),substitution),substitute(equation.right(),substitution),
            substitution.values().stream().map(Term::name).toList(),false,computation);
    }

    private static String meet(Obligation goal,List<Rule> global,Budget budget,int cap) {
        var rules=new ArrayList<Rule>();
        for(var h:goal.hypotheses()) if(h.premises().isEmpty())
            rules.add(rule(h.name(),h.conclusion(),h.parameters().stream().map(Binding::name).toList(),false));
        rules.addAll(global);
        var a=start(goal.equation().left());var b=start(goal.equation().right());
        if(a.term().equals(b.term())) return a.certificate();
        // Fast directed reduction preserves the orientation of generating equations.
        var left=greedy(a,rules,budget);
        var right=greedy(b,rules,budget);
        if(left.term().equals(right.term())) return proof(left,right);
        var reversible=new ArrayList<>(rules);
        for(var rule:rules) if(!rule.computation()&&rule.to().size()>1) {
            var present=new LinkedHashSet<String>();
            variables(rule.to(),present);
            if(present.containsAll(rule.parameters()))
                reversible.add(new Rule(rule.id(),rule.to(),rule.from(),rule.parameters(),true,false));
        }
        var originals=List.of(a,b);
        var normal=List.of(left,right);
        var pages=List.of(new HashMap<Term,Link>(),new HashMap<Term,Link>());
        var queues=new ArrayList<PriorityQueue<Link>>();
        for(int side=0;side<2;side++) {
            var target=originals.get(1-side).term();
            var q=new PriorityQueue<Link>(Comparator.comparingInt((Link x)->x.depth()*3+Math.abs(x.term().size()-target.size())+
                (x.term().name().equals(target.name())?0:3)).thenComparing(x->x.term().lean()));
            queues.add(q);
            add(q,pages.get(side),originals.get(side));
            add(q,pages.get(side),normal.get(side));
        }
        for(int i=0;i<cap&&budget.open();i++) {
            int side=queues.get(i%2).isEmpty()?1-i%2:i%2;
            if(queues.get(side).isEmpty()) break;
            var live=queues.get(side).remove();
            var seen=pages.get(side);var other=pages.get(1-side);
            budget.expanded++;
            if(other.containsKey(live.term())) return side==0?proof(live,other.get(live.term())):proof(other.get(live.term()),live);
            if(live.depth()>=10) continue;
            var adjacent=new ArrayList<Link>();
            enumerate(live.term(),reversible,budget,0,adjacent,20);
            for(var change:adjacent) {
                if(seen.containsKey(change.term())) continue;
                var next=join(live,change);
                var neighbor=other.get(next.term());
                if(neighbor!=null) return side==0?proof(next,neighbor):proof(neighbor,next);
                add(queues.get(side),seen,next);
            }
        }
        return null;
    }

    private static Link greedy(Link input,List<Rule> rules,Budget budget) {
        var live=input;
        var seen=new LinkedHashSet<Term>();
        seen.add(live.term());
        for(int i=0;i<128&&budget.open();i++) {
            var adjacent=new ArrayList<Link>();
            enumerate(live.term(),rules,budget,0,adjacent,1);
            if(adjacent.isEmpty()||!seen.add(adjacent.getFirst().term())) break;
            live=join(live,adjacent.getFirst());
        }
        return live;
    }

    private static void enumerate(Term term,List<Rule> rules,Budget budget,int depth,List<Link> out,int cap) {
        if(depth>100||out.size()>=cap||!budget.open()) return;
        for(var r:rules) {
            if(!budget.open()||out.size()>=cap) return;
            budget.tests++;
            if(!r.from().name().startsWith("$")&&!r.from().name().equals(term.name())) continue;
            var values=new HashMap<String,Term>();
            if(!match(r.from(),term,values)||!values.keySet().containsAll(r.parameters())) continue;
            var next=substitute(r.to(),values);
            if(next.equals(term)||next.size()>220) continue;
            var args=r.parameters().stream().map(name->values.get(name).lean()).toList();
            String certificate=args.isEmpty()?r.id():"("+r.id()+" "+String.join(" ",args)+")";
            out.add(new Link(next,r.reverse()?"(Eq.symm "+certificate+")":certificate,1));
        }
        for(int i=0;i<term.args().size()&&out.size()<cap&&budget.open();i++) {
            var nested=new ArrayList<Link>();
            enumerate(term.args().get(i),rules,budget,depth+1,nested,cap-out.size());
            for(var result:nested) {
                var args=new ArrayList<>(term.args());
                String fresh="landmarkBound"+depth;
                args.set(i,t(fresh));
                String context="(fun "+fresh+" => "+new Term(term.name(),args).lean()+")";
                args.set(i,result.term());
                out.add(new Link(new Term(term.name(),args),"(congrArg "+context+" "+result.certificate()+")",1));
            }
        }
    }

    private static void variables(Term t,LinkedHashSet<String> out) {
        if(t.name().startsWith("$")) out.add(t.name());
        for(var a:t.args()) variables(a,out);
    }
    private static Link start(Term term) { return new Link(term,"(Eq.refl "+term.lean()+")",0); }
    private static Link join(Link a,Link b) { return new Link(b.term(),"(Eq.trans "+a.certificate()+" "+b.certificate()+")",a.depth()+1); }
    private static String proof(Link a,Link b) { return "(Eq.trans "+a.certificate()+" (Eq.symm "+b.certificate()+"))"; }
    private static void add(PriorityQueue<Link> q,Map<Term,Link> seen,Link link) {
        if(seen.putIfAbsent(link.term(),link)==null) q.add(link);
    }
}
