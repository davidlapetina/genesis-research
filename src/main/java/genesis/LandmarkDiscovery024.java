package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;

/** Proposes typed fusion, transport and distribution equations and scopes residual equalities. */
final class LandmarkDiscovery024 {
    record Candidate(String kind,Goal goal,int relevance) {}
    record Pool(List<Candidate> candidates,int considered,int refuted,int sampled,int normalizationLimits) {}

    static Pool collect(Spec spec,Goal original,List<Eq> failed,String direction,long deadline) {
        var direct=new LinkedHashSet<String>();
        names(original.conclusion().left(),direct);
        names(original.conclusion().right(),direct);
        var focus=new LinkedHashSet<>(direct);
        for(var residual:failed) { names(residual.left(),focus);names(residual.right(),focus); }
        var neighborhood=new LinkedHashSet<>(focus);
        for(var rule:spec.rules()) if(focus.contains(rule.lhs().name())) names(rule.rhs(),neighborhood);
        var unary=spec.ops().stream().filter(op->!op.constructor()&&op.in().size()==1).toList();
        var binary=spec.ops().stream().filter(op->!op.constructor()&&op.in().size()==2&&op.in().stream().allMatch(op.out()::equals)).toList();
        var proposed=new LinkedHashMap<String,Candidate>();
        for(var f:unary) for(var g:unary) if(f.in().getFirst()==g.out()) {
            var x=t("x0");var sort=g.in().getFirst();
            var left=t(f.name(),t(g.name(),x));
            for(var h:unary) {
                if(h.in().getFirst()==sort&&h.out()==f.out()&&!f.name().equals(h.name())&&!g.name().equals(h.name()))
                    add(proposed,"fusion",new Goal(List.of(sort),null,List.of(),new Eq(left,t(h.name(),x))),original,direct,neighborhood,direction);
                for(var k:unary) if(k.in().getFirst()==sort&&h.in().getFirst()==k.out()&&h.out()==f.out()) {
                    var right=t(h.name(),t(k.name(),x));
                    add(proposed,"transport",new Goal(List.of(sort),null,List.of(),new Eq(left,right)),original,direct,neighborhood,direction);
                }
            }
        }
        var a=t("x0");var b=t("x1");
        for(var f:unary) for(var op:binary) if(f.in().getFirst()==op.out())
            for(var other:binary) if(f.out()==other.out())
                add(proposed,"distribution",new Goal(List.of(op.out(),op.out()),null,List.of(),
                    new Eq(t(f.name(),t(op.name(),a,b)),t(other.name(),t(f.name(),a),t(f.name(),b)))),
                    original,direct,neighborhood,direction);
        if(!direction.equals("forward")) {
            for(var residual:failed) scopeCandidate(spec,residual,original,direct,neighborhood,proposed,direction);
            peel(spec,original,original.conclusion(),direct,neighborhood,proposed,direction);
        }
        var ordered=new ArrayList<>(proposed.values());
        if(direction.equals("forward")) ordered.sort(Comparator.comparingInt((Candidate c)->c.goal().conclusion().size())
            .thenComparing(c->Experiment.digest(c.goal().lean())));
        else ordered.sort(Comparator.comparingInt(Candidate::relevance).reversed().thenComparing(c->c.goal().conclusion().size())
            .thenComparing(c->c.goal().key()));
        int considered=0,refuted=0,sampled=0,limits=0;
        var result=new ArrayList<Candidate>();
        for(var candidate:ordered) {
            if(System.nanoTime()>=deadline||considered>=420||result.size()>=26) break;
            considered++;
            boolean mismatch=false;
            var equation=candidate.goal().conclusion();
            for(var row:Lineage019.sample(spec,environment(candidate.goal().binders()),240111,12)) {
                if(System.nanoTime()>=deadline) break;
                sampled++;
                try {
                    if(!spec.value(substitute(equation.left(),row)).equals(spec.value(substitute(equation.right(),row)))) {
                        mismatch=true;break;
                    }
                } catch(IllegalArgumentException limited) { limits++; }
            }
            if(mismatch) refuted++; else result.add(candidate);
        }
        return new Pool(List.copyOf(result),considered,refuted,sampled,limits);
    }

    private static void add(Map<String,Candidate> result,String kind,Goal goal,Goal original,LinkedHashSet<String> focus,
                            LinkedHashSet<String> neighborhood,String direction) {
        if(goal.conclusion().left().equals(goal.conclusion().right())||goal.conclusion().size()>45) return;
        var actual=new LinkedHashSet<String>();
        names(goal.conclusion().left(),actual);names(goal.conclusion().right(),actual);
        actual.removeAll(environment(goal.binders()).keySet());
        int direct=0,unseen=0;
        for(var s:actual) {
            if(focus.contains(s)) direct++;
            if(!neighborhood.contains(s)) unseen++;
        }
        if(direction.equals("backward")&&(unseen>0||direct==0)&&!kind.equals("residual")) return;
        String canonical=Lineage019.canonical(goal);
        if(canonical.equals(Lineage019.canonical(original))) return;
        int boost=kind.equals("decomposition")?12:kind.equals("residual")?8:0;
        int score=boost+direct*4-unseen*3;
        result.putIfAbsent(canonical,new Candidate(kind,goal,score));
    }

    private static void peel(Spec spec,Goal original,Eq eq,LinkedHashSet<String> focus,LinkedHashSet<String> neighborhood,
                             Map<String,Candidate> proposed,String direction) {
        if(!eq.left().name().equals(eq.right().name())||eq.left().args().size()!=eq.right().args().size()) return;
        for(int i=0;i<eq.left().args().size();i++) {
            var left=eq.left().args().get(i);var right=eq.right().args().get(i);
            if(left.equals(right)) continue;
            var candidate=new Goal(original.binders(),null,List.of(),new Eq(left,right));
            spec.check(candidate);
            add(proposed,"decomposition",candidate,original,focus,neighborhood,direction);
            peel(spec,original,candidate.conclusion(),focus,neighborhood,proposed,direction);
        }
    }

    private static void scopeCandidate(Spec spec,Eq eq,Goal parent,LinkedHashSet<String> focus,LinkedHashSet<String> neighborhood,
                                       Map<String,Candidate> out,String direction) {
        var known=new HashMap<String,Op>();
        for(var op:spec.ops()) known.put(op.name(),op);
        var left=known.get(eq.left().name());
        var right=known.get(eq.right().name());
        if(left==null&&right==null) return;
        var carrier=left!=null?left.out():right.out();
        var bindings=new LinkedHashMap<String,Sort>();
        if(!infer(eq.left(),carrier,known,bindings)||!infer(eq.right(),carrier,known,bindings)||bindings.size()>4) return;
        var alias=new LinkedHashMap<String,Term>();
        bindings.keySet().forEach(x->alias.put(x,t("x"+alias.size())));
        var goal=new Goal(List.copyOf(bindings.values()),null,List.of(),new Eq(substitute(eq.left(),alias),substitute(eq.right(),alias)));
        spec.check(goal);
        add(out,"residual",goal,parent,focus,neighborhood,direction);
        // Generalize a nonvariable expression occurring identically on both sides.
        var leftParts=new LinkedHashSet<Term>();var rightParts=new LinkedHashSet<Term>();
        subterms(goal.conclusion().left(),leftParts);subterms(goal.conclusion().right(),rightParts);
        leftParts.retainAll(rightParts);
        var local=environment(goal.binders());
        for(var part:leftParts) {
            if(part.args().isEmpty()||local.size()>=4) continue;
            var copy=new ArrayList<>(goal.binders());copy.add(spec.sort(part,local));
            var variable=t("x"+(copy.size()-1));
            var generalized=new Eq(goal.conclusion().left().map(v->v.equals(part)?variable:v),
                goal.conclusion().right().map(v->v.equals(part)?variable:v));
            add(out,"generalized-residual",new Goal(copy,null,List.of(),generalized),parent,focus,neighborhood,direction);
            break;
        }
    }

    private static boolean infer(Term term,Sort type,Map<String,Op> known,Map<String,Sort> variables) {
        var op=known.get(term.name());
        if(op==null) {
            if(!term.args().isEmpty()) return false;
            var previous=variables.putIfAbsent(term.name(),type);
            return previous==null||previous==type;
        }
        if(op.out()!=type||op.in().size()!=term.args().size()) return false;
        for(int i=0;i<op.in().size();i++) if(!infer(term.args().get(i),op.in().get(i),known,variables)) return false;
        return true;
    }

    private static void names(Term t,LinkedHashSet<String> out) {
        out.add(t.name());
        for(var s:t.args()) names(s,out);
    }

    private static void subterms(Term t,LinkedHashSet<Term> out) {
        if(out.add(t)) for(var s:t.args()) subterms(s,out);
    }
}
