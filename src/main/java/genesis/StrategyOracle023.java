package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;

/** The proof-backed feasibility oracle never reaches synthesis or proof search. */
final class StrategyOracle023 {
    record Rewrite(String name,Term left,Term right,List<String> parameters) {}
    private record Reduced(Term term,String proof) {}

    static Rewrite rule(String name,Goal goal) {
        var bindings=new LinkedHashMap<String,Term>();
        environment(goal.binders()).keySet().forEach(x->bindings.put(x,t("$"+x)));
        return new Rewrite(name,substitute(goal.conclusion().left(),bindings),substitute(goal.conclusion().right(),bindings),
            bindings.values().stream().map(Term::name).toList());
    }

    static Rewrite rule(String name,Term left,Term right) {
        var vars=new LinkedHashSet<String>();
        vars(left,vars);
        return new Rewrite(name,left,right,List.copyOf(vars));
    }

    static String induction(Spec spec,Goal goal,List<Rewrite> global) throws Exception {
        var env=new AgentEnvironment021(spec,goal,List.of());
        if(!env.step(Action.simple(Kind.INDUCT,0)).admitted()) throw new IllegalStateException("Feasibility induction rejected");
        var initial=env.checkpoint();
        var fragments=new LinkedHashMap<>(initial.fragments());
        for(var branch:initial.pending()) {
            var rules=new ArrayList<Rewrite>();
            for(var h:branch.hypotheses()) rules.add(new Rewrite(h.name(),h.conclusion().left(),h.conclusion().right(),List.of()));
            rules.addAll(global);
            var left=reduce(branch.equation().left(),rules);
            var right=reduce(branch.equation().right(),rules);
            if(!left.term().equals(right.term())) throw new IllegalStateException("Unproved feasibility equation for "+goal.lean()+
                " residual "+left.term().lean()+" = "+right.term().lean());
            fragments.put(branch.id(),"(Eq.trans "+left.proof()+" (Eq.symm "+right.proof()+"))");
        }
        env.restore(new State(initial.original(),List.of(),fragments,initial.next(),initial.learned(),initial.actions(),
            initial.work(),initial.definitionHash()));
        return env.certificate();
    }

    private static Reduced reduce(Term input,List<Rewrite> rules) {
        var current=new Reduced(input,"(Eq.refl "+input.lean()+")");
        var seen=new HashSet<Term>();
        seen.add(input);
        for(int i=0;i<512;i++) {
            var next=step(current.term(),rules,0);
            if(next==null||!seen.add(next.term())) break;
            current=new Reduced(next.term(),"(Eq.trans "+current.proof()+" "+next.proof()+")");
        }
        return current;
    }

    private static Reduced step(Term current,List<Rewrite> rules,int depth) {
        for(var r:rules) {
            var assignment=new HashMap<String,Term>();
            if(!match(r.left(),current,assignment)||!assignment.keySet().containsAll(r.parameters())) continue;
            var result=substitute(r.right(),assignment);
            if(result.equals(current)) continue;
            var arguments=r.parameters().stream().map(x->assignment.get(x).lean()).toList();
            return new Reduced(result,arguments.isEmpty()?r.name():"("+r.name()+" "+String.join(" ",arguments)+")");
        }
        for(int i=0;i<current.args().size();i++) {
            var inner=step(current.args().get(i),rules,depth+1);
            if(inner==null) continue;
            var args=new ArrayList<>(current.args());
            String hole="oracleBound"+depth;
            args.set(i,t(hole));
            var context="(fun "+hole+" => "+new Term(current.name(),args).lean()+")";
            args.set(i,inner.term());
            return new Reduced(new Term(current.name(),args),"(congrArg "+context+" "+inner.proof()+")");
        }
        return null;
    }

    private static void vars(Term t,LinkedHashSet<String> out) {
        if(t.name().startsWith("$")) out.add(t.name());
        for(var child:t.args()) vars(child,out);
    }
}
