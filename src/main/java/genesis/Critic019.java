package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;

/** Diagnoses proof-state differences and proposes closed, independently checkable repairs. */
final class Critic019 {
    record Proposal(String diagnosis,String intervention,int branch,Goal candidate) {}
    record Screening(String status,Map<String,Term> assignment,int work) {}

    static List<Proposal> propose(Spec spec,Goal original,Induction019.Answer stalled) {
        var proposals=new LinkedHashMap<String,Proposal>();
        var scoped=stalled.branches().stream().filter(b->b.disposition().equals("OPEN"))
            .sorted(Comparator.comparingInt(Induction019.Branch::depth).reversed().thenComparingInt(b->b.reduced().size())).toList();
        if(stalled.exhausted())
            proposals.put("resource",new Proposal("RESOURCE_EXHAUSTED","change induction variable",0,null));
        for(var branch:scoped.stream().limit(12).toList()) {
            var a=branch.reduced();
            var common=new LinkedHashSet<Term>();
            children(a.left(),common);
            var right=new LinkedHashSet<Term>();
            children(a.right(),right);
            common.retainAll(right);
            var scope=new LinkedHashMap<>(branch.goal().scope());
            var premise=branch.goal().premises();
            for(var repeated:common.stream().filter(t->!t.args().isEmpty()).limit(5).toList()) {
                if(repeated.equals(a.left())||repeated.equals(a.right())) continue;
                scope.put("repairFree", spec.sort(repeated,scope));
                var lifted=new Eq(a.left().map(t->t.equals(repeated)?t("repairFree"):t),
                    a.right().map(t->t.equals(repeated)?t("repairFree"):t));
                put(spec,original,proposals,new Proposal("OVER_SPECIFIC_INDUCTION_HYPOTHESIS","generalize common term",
                    branch.id(),close(lifted,premise,scope)));
                scope.remove("repairFree");
            }
            if(a.left().name().equals(a.right().name()) && a.left().args().size()==a.right().args().size()) {
                for(int i=0;i<a.left().args().size();i++) {
                    var child=new Eq(a.left().args().get(i),a.right().args().get(i));
                    if(!child.left().equals(child.right()))
                        put(spec,original,proposals,new Proposal("MISSING_INTERMEDIATE_EQUALITY","bridge matching operator arguments",
                            branch.id(),close(child,premise,scope)));
                }
            }
            if(premise.isEmpty())
                put(spec,original,proposals,new Proposal(branch.depth()==0?"INCOMPATIBLE_EXPRESSION_STRUCTURE":
                    "INSUFFICIENT_INDUCTION_HYPOTHESIS","close and independently prove residual invariant",branch.id(),
                    close(a,List.of(),scope)));
            else
                put(spec,original,proposals,new Proposal("UNRESOLVED_PREMISE","prove a conditional bridge",branch.id(),close(a,premise,scope)));
        }
        return List.copyOf(proposals.values());
    }

    private static void put(Spec spec,Goal goal,Map<String,Proposal> result,Proposal proposal) {
        var candidate=proposal.candidate();
        if(candidate.binders().size()>5 || candidate.conclusion().size()>34 ||
            candidate.conclusion().left().equals(candidate.conclusion().right())) return;
        var key=Lineage019.canonical(candidate);
        if(key.equals(Lineage019.canonical(goal))) return;
        spec.check(candidate);
        result.putIfAbsent(key,proposal);
    }
    private static void children(Term t,LinkedHashSet<Term> out) {
        if(out.add(t)) t.args().forEach(x->children(x,out));
    }
    private static Goal close(Eq e,List<Eq> premises,Map<String,Sort> scope) {
        var bindings=new LinkedHashMap<String,Term>();
        var binders=new ArrayList<Sort>();
        scope.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(bind->{
            String v=bind.getKey();
            if(e.left().contains(v) || e.right().contains(v) ||
                premises.stream().anyMatch(p->p.left().contains(v)||p.right().contains(v))) {
                bindings.put(v,t("x"+binders.size()));
                binders.add(bind.getValue());
            }
        });
        return new Goal(binders,null,premises.stream().map(p->replace(p,bindings)).toList(),replace(e,bindings));
    }
    private static Eq replace(Eq eq,Map<String,Term> bounds) {
        return new Eq(substitute(eq.left(),bounds),substitute(eq.right(),bounds));
    }
    static Screening screen(Spec spec,Goal goal,Induction019.Meter meter) {
        int work=0;
        for(var row:Lineage019.sample(spec,environment(goal.binders()),190043,10)) {
            if(!meter.tick()) return new Screening("RESOURCE_EXHAUSTED",Map.of(),work);
            work++;
            try {
                if(goal.premises().stream().allMatch(p->holds(spec,p,row)) && !holds(spec,goal.conclusion(),row))
                    return new Screening("FINITE_COUNTEREXAMPLE",row,work);
            } catch(IllegalArgumentException limited) {
                // Incomplete Java reduction is neither a proof nor a refutation.
            }
        }
        return new Screening("NO_COUNTEREXAMPLE_IN_SAMPLE",Map.of(),work);
    }
    private static boolean holds(Spec spec,Eq eq,Map<String,Term> values) {
        return spec.value(substitute(eq.left(),values)).equals(spec.value(substitute(eq.right(),values)));
    }
    private Critic019() {}
}
