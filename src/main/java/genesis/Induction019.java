package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;

/** Builds explicit recursor, congruence and conditional rewrite certificates for a shared prover. */
final class Induction019 {
    record Fact(String id,Goal goal,LeanVerifier.Declaration declaration,String source,String digest) {}
    record Obligation(Eq equation,Map<String,Sort> scope,List<Eq> premises,List<Eq> inductionHypotheses) {}
    record Branch(int id,int parent,int depth,String induction,String constructor,Obligation goal,Eq reduced,String disposition) {}
    record Answer(String proof,List<Branch> branches,int work,int depth,boolean exhausted) {}
    private record Rule(Eq pattern,List<String> parameters,List<Eq> premises,String proof,boolean symmetric,boolean induction) {}
    private record Step(Term term,String proof) {}
    private record Checked(String proof,int depth) {}

    static final class Meter {
        final int limit;
        int work;
        Meter(int limit) { this.limit=limit; }
        boolean tick() {
            if(work>=limit) return false;
            work++;
            return true;
        }
    }

    static Answer prove(Spec spec,Goal goal,List<Fact> library,Meter meter) {
        return prove(spec,goal,library,meter,false);
    }

    static Answer prove(Spec spec,Goal goal,List<Fact> library,Meter meter,boolean reverseOrder) {
        spec.check(goal);
        if(goal.witness()!=null) throw new IllegalArgumentException("Expected a scoped equation");
        var rules=new ArrayList<Rule>();
        for(int i=0;i<spec.rules().size();i++) {
            var rule=spec.rules().get(i);
            var symbols=new java.util.LinkedHashSet<String>();
            collect(rule.lhs(),symbols);
            rules.add(new Rule(new Eq(rule.lhs(),rule.rhs()),symbols.stream().filter(s->s.startsWith("$")).toList(),
                List.of(),"compute"+i,false,false));
        }
        for(var f:library.reversed()) {
            if(!f.goal().key().equals(goal.key()) && f.goal().witness()==null)
                rules.add(oriented(f.goal().conclusion(),List.copyOf(environment(f.goal().binders()).keySet()),
                    f.goal().premises(),f.id(),false));
        }
        var trace=new ArrayList<Branch>();
        int start=meter.work;
        var scope=new LinkedHashMap<>(environment(goal.binders()));
        var choices=new LinkedHashMap<>(scope);
        if(reverseOrder) choices=new LinkedHashMap<>(choices.reversed());
        var solved=search(spec,scope,choices,goal.conclusion(),goal.premises(),rules,meter,trace,-1,0,"","");
        return new Answer(solved==null?null:lambda(scope.keySet().stream().toList(),solved.proof()),List.copyOf(trace),
            meter.work-start,solved==null?0:solved.depth(),meter.work>=meter.limit);
    }

    private static Checked search(Spec spec,LinkedHashMap<String,Sort> scope,LinkedHashMap<String,Sort> choices,
                                  Eq target,List<Eq> premises,List<Rule> library,Meter meter,List<Branch> trace,
                                  int parent,int depth,String variable,String ctor) {
        if(!meter.tick()) return null;
        var rules=new ArrayList<>(library);
        var hypotheses=new ArrayList<String>();
        for(int i=0;i<premises.size();i++) {
            String name="local"+depth+"p"+i;
            hypotheses.add(name);
            rules.add(oriented(premises.get(i),List.of(),List.of(),name,false));
        }
        var left=reduce(target.left(),rules,meter,2,false);
        var right=reduce(target.right(),rules,meter,2,false);
        String equality=join(left,right);
        if(equality==null && depth==0) equality=join(reduce(target.left(),rules,meter,2,true),reduce(target.right(),rules,meter,2,true));
        int id=trace.size();
        var obligation=new Obligation(target,Map.copyOf(scope),List.copyOf(premises),
            library.stream().filter(Rule::induction).map(Rule::pattern).toList());
        trace.add(new Branch(id,parent,depth,variable,ctor,obligation,new Eq(left.term(),right.term()),
            equality!=null?"CLOSED_SYMBOLIC":meter.work>=meter.limit?"RESOURCE_EXHAUSTED":"OPEN"));
        if(equality!=null) return new Checked(lambda(hypotheses,equality),depth);
        if(depth>=2) return null;
        var focus=new Eq(left.term(),right.term());
        for(var candidate:choices.entrySet()) {
            if(meter.work>=meter.limit) return null;
            var x=candidate.getKey();
            if(!focus.left().contains(x) && !focus.right().contains(x) &&
                premises.stream().noneMatch(p->p.left().contains(x)||p.right().contains(x))) continue;
            for(boolean generalized:new boolean[]{false,true}) {
                var selected=generalized?choices.keySet().stream().filter(n->!n.equals(x)).toList():List.<String>of();
                if(generalized && selected.isEmpty()) continue;
                var cases=new ArrayList<String>();
                int usedDepth=depth+1;
                for(var c:spec.constructors(candidate.getValue())) {
                    var fields=new ArrayList<String>();
                    var nextScope=new LinkedHashMap<>(scope);
                    nextScope.remove(x);
                    var nextChoices=new LinkedHashMap<>(choices);
                    nextChoices.remove(x);
                    for(int i=0;i<c.in().size();i++) {
                        String field="field"+depth+"a"+i;
                        fields.add(field);
                        nextScope.put(field,c.in().get(i));
                        nextChoices.put(field,c.in().get(i));
                    }
                    var hidden=new HashSet<>(selected);
                    hidden.add(x);
                    var carried=new ArrayList<>(library.stream().filter(r->!captured(r,hidden)).toList());
                    var binders=new ArrayList<>(fields);
                    for(int i=0;i<c.in().size();i++) if(c.in().get(i)==candidate.getValue()) {
                        String ih="ind"+depth+"h"+i;
                        binders.add(ih);
                        var subst=Map.of(x,t(fields.get(i)));
                        carried.add(oriented(replace(focus,subst),selected,
                            premises.stream().map(p->replace(p,subst)).toList(),ih,true));
                    }
                    binders.addAll(selected);
                    var subst=Map.of(x,new Term(c.name(),fields.stream().map(Territory018::t).toList()));
                    var proof=search(spec,nextScope,nextChoices,replace(focus,subst),
                        premises.stream().map(p->replace(p,subst)).toList(),carried,meter,trace,id,depth+1,x,c.name());
                    if(proof==null) break;
                    usedDepth=Math.max(usedDepth,proof.depth());
                    cases.add("("+lambda(binders,proof.proof())+")");
                }
                if(cases.size()!=spec.constructors(candidate.getValue()).size()) continue;
                String motive="(motive := fun "+x+" => "+formula(focus,premises,selected,scope)+")";
                String applied=selected.isEmpty()?"":" "+String.join(" ",selected);
                String inductive="("+candidate.getValue()+".rec "+motive+" "+String.join(" ",cases)+" "+x+applied+")";
                if(left.proof().isEmpty() && right.proof().isEmpty()) return new Checked(inductive,usedDepth);
                String bridge=hypotheses.isEmpty()?inductive:"("+inductive+" "+String.join(" ",hypotheses)+")";
                if(!left.proof().isEmpty()) bridge="(Eq.trans "+left.proof()+" "+bridge+")";
                if(!right.proof().isEmpty()) bridge="(Eq.trans "+bridge+" (Eq.symm "+right.proof()+"))";
                return new Checked(lambda(hypotheses,bridge),usedDepth);
            }
        }
        return null;
    }

    private static boolean captured(Rule r,HashSet<String> hidden) {
        for(var h:hidden) {
            if(r.pattern().left().contains(h)||r.pattern().right().contains(h)) return true;
            if(r.premises().stream().anyMatch(e->e.left().contains(h)||e.right().contains(h))) return true;
        }
        return false;
    }
    private static String formula(Eq goal,List<Eq> premises,List<String> generalized,Map<String,Sort> scope) {
        String text=goal.lean();
        for(var p:premises.reversed()) text="("+p.lean()+") → "+text;
        if(!generalized.isEmpty()) text="∀ "+String.join(" ",generalized.stream().map(x->"("+x+" : "+scope.get(x)+")").toList())+", "+text;
        return text;
    }
    private static String lambda(List<String> variables,String body) {
        return variables.isEmpty()?body:"fun "+String.join(" ",variables)+" => "+body;
    }
    private static Eq replace(Eq eq,Map<String,Term> bindings) {
        return new Eq(substitute(eq.left(),bindings),substitute(eq.right(),bindings));
    }
    private static Rule oriented(Eq eq,List<String> names,List<Eq> premises,String proof,boolean induction) {
        var a=abstractOver(eq.left(),names); var b=abstractOver(eq.right(),names);
        boolean reverse=a.size()<b.size() || a.size()==b.size() && a.lean().compareTo(b.lean())<0;
        return new Rule(reverse?new Eq(b,a):new Eq(a,b),names.stream().map(s->"$"+s).toList(),
            premises.stream().map(p->new Eq(abstractOver(p.left(),names),abstractOver(p.right(),names))).toList(),
            proof,reverse,induction);
    }
    private static Term abstractOver(Term term,List<String> names) {
        return term.map(x->names.contains(x.name())?t("$"+x.name()):x);
    }
    private static void collect(Term term,java.util.Set<String> out) {
        out.add(term.name()); term.args().forEach(x->collect(x,out));
    }
    private static String join(Step left,Step right) {
        if(!left.term().equals(right.term())) return null;
        if(left.proof().isEmpty() && right.proof().isEmpty()) return "(Eq.refl "+left.term().lean()+")";
        if(right.proof().isEmpty()) return left.proof();
        if(left.proof().isEmpty()) return "(Eq.symm "+right.proof()+")";
        return "(Eq.trans "+left.proof()+" (Eq.symm "+right.proof()+"))";
    }
    private static Step reduce(Term start,List<Rule> rules,Meter meter,int conditionalDepth,boolean outer) {
        var term=start;
        String proof="";
        var seen=new HashSet<Term>();
        seen.add(term);
        for(int i=0;i<44;i++) {
            var next=step(term,rules,meter,conditionalDepth,outer,0);
            if(next==null||next.term().size()>100||!seen.add(next.term())) break;
            proof=proof.isEmpty()?next.proof():"(Eq.trans "+proof+" "+next.proof()+")";
            term=next.term();
            if(proof.length()>30000) break;
        }
        return new Step(term,proof);
    }
    private static Step step(Term current,List<Rule> rules,Meter meter,int c,boolean outer,int depth) {
        if(!meter.tick()) return null;
        if(outer) {
            var root=root(current,rules,meter,c,outer);
            if(root!=null) return root;
        }
        for(int i=0;i<current.args().size();i++) {
            var nested=step(current.args().get(i),rules,meter,c,outer,depth+1);
            if(nested==null) continue;
            var children=new ArrayList<>(current.args());
            String hole="cong"+depth;
            children.set(i,t(hole));
            var body=new Term(current.name(),children).lean();
            children.set(i,nested.term());
            return new Step(new Term(current.name(),children),"(congrArg (fun "+hole+" => "+body+") "+nested.proof()+")");
        }
        return outer?null:root(current,rules,meter,c,outer);
    }
    private static Step root(Term term,List<Rule> rules,Meter meter,int c,boolean outer) {
        for(var r:rules) {
            if(!r.pattern().left().name().startsWith("$") && !term.name().equals(r.pattern().left().name())) continue;
            if(!meter.tick()) return null;
            if(c==0 && !r.premises().isEmpty()) continue;
            var bindings=new HashMap<String,Term>();
            if(!match(r.pattern().left(),term,bindings)||!bindings.keySet().containsAll(r.parameters())) continue;
            var result=substitute(r.pattern().right(),bindings);
            if(result.equals(term)) continue;
            var arguments=new ArrayList<>(r.parameters().stream().map(p->bindings.get(p).lean()).toList());
            boolean valid=true;
            for(var premise:r.premises()) {
                var p=replace(premise,bindings);
                var proof=join(reduce(p.left(),rules,meter,c-1,outer),reduce(p.right(),rules,meter,c-1,outer));
                if(proof==null) { valid=false; break; }
                arguments.add("("+proof+")");
            }
            if(!valid) continue;
            String proof=arguments.isEmpty()?r.proof():"("+r.proof()+" "+String.join(" ",arguments)+")";
            return new Step(result,r.symmetric()?"(Eq.symm "+proof+")":proof);
        }
        return null;
    }
    private Induction019() {}
}
