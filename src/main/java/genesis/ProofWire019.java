package genesis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;

/** Typed, vocabulary-independent representation for a future DJL repair policy. */
final class ProofWire019 {
    record Symbol(int slot,String identity,String displayName,Sort output,List<Sort> parameters,
                  boolean constructor,List<Rule> equations) {}
    record Node(String kind,int slot,Sort type,List<Node> children) {}
    record Equation(Node left,Node right) {}
    record Focus(int id,int parent,int depth,List<Sort> scope,List<Sort> generalizedScope,Equation goal,List<Equation> premises,
                 List<Equation> induction,Equation residual,String status) {}
    record Prior(String id,List<Sort> scope,List<Equation> premises,Equation conclusion) {}
    record Attempt(String diagnosis,String action,int branch,String observedOutcome) {}
    record Input(List<Symbol> symbols,List<Focus> tree,List<Prior> knowledge,List<Attempt> previousAttempts) {}

    static Input encode(Spec spec,Induction019.Answer attempt,List<Induction019.Fact> knowledge,List<Attempt> history) {
        var index=new LinkedHashMap<String,Symbol>();
        for(var op:spec.ops()) {
            var definitions=spec.rules().stream().filter(r->r.lhs().name().equals(op.name())).toList();
            var signature=op.out()+"/"+op.in()+"/"+op.constructor();
            var source=spec.basis().stream().filter(d->d.name().equals("Genesis."+op.name()))
                .map(LeanVerifier.Declaration::source).findFirst().orElse(op.name());
            index.put(op.name(),new Symbol(index.size(),Experiment.digest(signature+"/"+source),op.name(),op.out(),op.in(),
                op.constructor(),definitions));
        }
        var tree=new ArrayList<Focus>();
        for(var b:attempt.branches()) {
            var names=b.goal().scope().keySet().stream().sorted().toList();
            var typed=b.goal().scope();
            var hypotheses=new ArrayList<Equation>();
            var lexical=new LinkedHashMap<>(typed);
            for(int parent=b.parent();parent>=0;) {
                var enclosing=attempt.branches().get(parent);
                enclosing.goal().scope().forEach(lexical::putIfAbsent);
                parent=enclosing.parent();
            }
            var generalized=lexical.keySet().stream().sorted().filter(v->b.goal().inductionHypotheses().stream()
                .anyMatch(h->h.left().contains("$"+v)||h.right().contains("$"+v))).toList();
            var mapped=new LinkedHashMap<>(typed);
            var order=new ArrayList<>(names);
            for(String variable:generalized) { mapped.put("$"+variable,lexical.get(variable)); order.add("$"+variable); }
            for(var h:b.goal().inductionHypotheses()) {
                hypotheses.add(equation(h,mapped,order,index));
            }
            tree.add(new Focus(b.id(),b.parent(),b.depth(),names.stream().map(typed::get).toList(),generalized.stream().map(lexical::get).toList(),
                equation(b.goal().equation(),typed,names,index),
                b.goal().premises().stream().map(p->equation(p,typed,names,index)).toList(),
                hypotheses,equation(b.reduced(),typed,names,index),b.disposition()));
        }
        var store=new ArrayList<Prior>();
        for(var fact:knowledge) {
            var goal=fact.goal();
            var scope=environment(goal.binders());
            var names=List.copyOf(scope.keySet());
            store.add(new Prior(fact.id(),goal.binders(),goal.premises().stream().map(p->equation(p,scope,names,index)).toList(),
                equation(goal.conclusion(),scope,names,index)));
        }
        return new Input(List.copyOf(index.values()),List.copyOf(tree),List.copyOf(store),List.copyOf(history));
    }
    private static Equation equation(Eq e,Map<String,Sort> scope,List<String> names,Map<String,Symbol> index) {
        return new Equation(node(e.left(),scope,names,index),node(e.right(),scope,names,index));
    }
    private static Node node(Term t,Map<String,Sort> scope,List<String> names,Map<String,Symbol> index) {
        if(scope.containsKey(t.name())) return new Node(t.name().startsWith("$")?"GENERALIZED":"BOUND",
            names.indexOf(t.name()),scope.get(t.name()),List.of());
        var symbol=index.get(t.name());
        if(symbol==null) throw new IllegalArgumentException("Unscoped wire term: "+t.name());
        return new Node("SYMBOL",symbol.slot(),symbol.output(),t.args().stream().map(n->node(n,scope,names,index)).toList());
    }
    private ProofWire019() {}
}
