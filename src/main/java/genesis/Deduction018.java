package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;

/** Explicit first-order equality certificates, including induction hypotheses and audited rewrites. */
final class Deduction018 {
    private static final int REWRITES=54;
    private static final int MAX_TEXT=120000;
    record Rewrite(Term from,Term to,List<String> parameters,String reference,boolean reversed) {}
    record Step(Term term,String proof) {}

    static String prove(Spec spec,Goal goal,List<Theory018.Fact> facts) {
        var rules=new ArrayList<Rewrite>();
        for(int i=0;i<spec.rules().size();i++) {
            var rule=spec.rules().get(i);
            var variables=new LinkedHashSet<String>();
            variables(rule.lhs(),variables);
            rules.add(new Rewrite(rule.lhs(),rule.rhs(),List.copyOf(variables),"compute"+i,false));
        }
        for(var f:facts.reversed().stream().limit(12).toList()) {
            if(f.goal().key().equals(goal.key()) || f.goal().witness()!=null || !f.goal().premises().isEmpty()) continue;
            var parameters=List.copyOf(environment(f.goal().binders()).keySet());
            rules.add(direction(f.goal().conclusion(),parameters,f.id()));
        }
        var vars=List.copyOf(environment(goal.binders()).keySet());
        var proof=close(spec,goal,rules);
        if(proof!=null) return lambda(vars,proof);
        if(goal.witness()!=null) return null;
        if(goal.binders().size()<=4 && !vars.isEmpty() && goal.binders().stream().allMatch(s->s==Sort.Bit))
            return finite(goal,rules,vars,0);
        if(!goal.premises().isEmpty()) return null;
        for(int i=0;i<vars.size();i++) {
            var individual=induction(spec,goal,rules,vars,i,false);
            if(individual!=null) return individual;
            var generalized=induction(spec,goal,rules,vars,i,true);
            if(generalized!=null) return generalized;
        }
        return null;
    }

    private static String finite(Goal original,List<Rewrite> rules,List<String> vars,int slot) {
        if(slot==vars.size()) return equality(original,rules);
        var x=vars.get(slot);
        var low=finite(replace(original,x,t("Bit.lo")),rules,vars,slot+1);
        var high=finite(replace(original,x,t("Bit.hi")),rules,vars,slot+1);
        if(low==null || high==null) return null;
        String suffix=original.conclusion().lean();
        for(var premise:original.premises().reversed()) suffix="("+premise.lean()+") → "+suffix;
        String body="(Bit.rec (motive := fun "+x+" => "+suffix+") ("+low+") ("+high+") "+x+")";
        return slot==0?lambda(vars,body):body;
    }

    private static String induction(Spec spec,Goal goal,List<Rewrite> rules,List<String> vars,int slot,boolean generalize) {
        String x=vars.get(slot);
        Sort sort=goal.binders().get(slot);
        var extra=generalize?vars.stream().filter(v->!v.equals(x)).toList():List.<String>of();
        var cases=new ArrayList<String>();
        for(var ctor:spec.constructors(sort)) {
            var fields=java.util.stream.IntStream.range(0,ctor.in().size()).mapToObj(i->"indField"+i).toList();
            var arguments=fields.stream().map(Territory018::t).toList();
            var branch=new ArrayList<>(fields);
            var branchRules=new ArrayList<>(rules);
            for(int j=0;j<ctor.in().size();j++) {
                if(ctor.in().get(j)!=sort) continue;
                String ih="indHyp"+j;
                branch.add(ih);
                var inductionHypothesis=replace(goal,x,arguments.get(j)).conclusion();
                branchRules.add(direction(inductionHypothesis,extra,ih));
            }
            branch.addAll(extra);
            var instantiated=replace(goal,x,new Term(ctor.name(),arguments));
            var proof=equality(instantiated,branchRules);
            if(proof==null) return null;
            cases.add("("+lambda(branch,proof)+")");
        }
        var binders=new ArrayList<String>();
        for(String q:extra) binders.add("("+q+" : "+goal.binders().get(vars.indexOf(q))+")");
        String motive="(motive := fun "+x+" => "+(binders.isEmpty()?"":"∀ "+String.join(" ",binders)+", ")+goal.conclusion().lean()+")";
        String supplied=extra.isEmpty()?"":" "+String.join(" ",extra);
        return lambda(vars,"("+sort+".rec "+motive+" "+String.join(" ",cases)+" "+x+supplied+")");
    }

    private static Goal replace(Goal goal,String variable,Term term) {
        var binds=Map.of(variable,term);
        return new Goal(goal.binders(),goal.witness(),goal.premises().stream().map(p->replace(p,binds)).toList(),
            replace(goal.conclusion(),binds));
    }
    private static Eq replace(Eq eq,Map<String,Term> bindings) {
        return new Eq(substitute(eq.left(),bindings),substitute(eq.right(),bindings));
    }
    private static String close(Spec spec,Goal goal,List<Rewrite> rules) {
        if(goal.witness()==null) return equality(goal,rules);
        for(var witness:Theory018.terms(spec,goal.binders(),goal.witness(),6,20)) {
            var e=replace(goal.conclusion(),Map.of("w",witness));
            var inner=normalize(e,premised(goal,rules));
            if(inner!=null) return lambda(hypNames(goal),"(WU.intro "+witness.lean()+" ("+inner+"))");
        }
        return null;
    }
    private static String equality(Goal goal,List<Rewrite> rules) {
        var core=normalize(goal.conclusion(),premised(goal,rules));
        return core==null?null:lambda(hypNames(goal),core);
    }
    private static ArrayList<Rewrite> premised(Goal goal,List<Rewrite> rules) {
        var available=new ArrayList<>(rules);
        for(int i=0;i<goal.premises().size();i++) available.add(direction(goal.premises().get(i),List.of(),"h"+i));
        return available;
    }
    private static List<String> hypNames(Goal goal) {
        return java.util.stream.IntStream.range(0,goal.premises().size()).mapToObj(i->"h"+i).toList();
    }

    private static Rewrite direction(Eq eq,List<String> variables,String name) {
        boolean reverse=eq.left().size()<eq.right().size();
        return new Rewrite(pattern(reverse?eq.right():eq.left(),variables),pattern(reverse?eq.left():eq.right(),variables),
            variables.stream().map(s->"$"+s).toList(),name,reverse);
    }
    private static Term pattern(Term term,List<String> params) {
        return term.map(x->params.contains(x.name())?t("$"+x.name()):x);
    }
    private static void variables(Term term,LinkedHashSet<String> found) {
        if(term.name().startsWith("$")) found.add(term.name());
        term.args().forEach(x->variables(x,found));
    }
    private static String lambda(List<String> variables,String body) {
        return variables.isEmpty()?body:"fun "+String.join(" ",variables)+" => "+body;
    }
    private static String normalize(Eq goal,List<Rewrite> rules) {
        if(goal.left().equals(goal.right())) return "(Eq.refl "+goal.left().lean()+")";
        var a=reduce(goal.left(),rules);
        var b=reduce(goal.right(),rules);
        if(!a.term().equals(b.term())) return null;
        if(a.proof().isEmpty()) return "(Eq.symm "+b.proof()+")";
        if(b.proof().isEmpty()) return a.proof();
        return "(Eq.trans "+a.proof()+" (Eq.symm "+b.proof()+"))";
    }
    private static Step reduce(Term start,List<Rewrite> rules) {
        var term=start;
        String proof="";
        var visited=new LinkedHashSet<Term>();
        visited.add(term);
        for(int i=0;i<REWRITES;i++) {
            var next=step(term,rules,0);
            if(next==null || next.term().size()>150 || !visited.add(next.term())) break;
            proof=proof.isEmpty()?next.proof():"(Eq.trans "+proof+" "+next.proof()+")";
            term=next.term();
            if(proof.length()>=MAX_TEXT) break;
        }
        return new Step(term,proof);
    }
    private static Step step(Term current,List<Rewrite> rules,int depth) {
        for(int i=0;i<current.args().size();i++) {
            var sub=step(current.args().get(i),rules,depth+1);
            if(sub==null) continue;
            var arguments=new ArrayList<>(current.args());
            String hole="cong"+depth;
            arguments.set(i,t(hole));
            var motive=new Term(current.name(),arguments);
            arguments.set(i,sub.term());
            return new Step(new Term(current.name(),arguments),"(congrArg (fun "+hole+" => "+motive.lean()+") "+sub.proof()+")");
        }
        for(var rule:rules) {
            var bound=new HashMap<String,Term>();
            if(!match(rule.from(),current,bound) || !bound.keySet().containsAll(rule.parameters())) continue;
            var result=substitute(rule.to(),bound);
            if(result.equals(current)) continue;
            String eq=rule.reference()+(rule.parameters().isEmpty()?"":" "+String.join(" ",
                rule.parameters().stream().map(v->bound.get(v).lean()).toList()));
            if(!rule.parameters().isEmpty()) eq="("+eq+")";
            return new Step(result,rule.reversed()?"(Eq.symm "+eq+")":eq);
        }
        return null;
    }
    private Deduction018() {}
}
