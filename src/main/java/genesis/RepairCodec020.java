package genesis;

import java.util.ArrayList;
import java.util.List;

import static genesis.Territory018.*;

/** A bounded, typed proof-language codec. Operation IDs are local slots, never global learned names. */
final class RepairCodec020 {
    static final int VOCABULARY=112, CAP=192;
    static final int REPAIR_TASK=1, TRANSITION_TASK=2, LEMMA=3, TYPES_END=4, PREMISE=5, CONCLUSION=6, END=7,
        STRATEGY=8, FOCUS=9, SYMBOL_SIGNATURE=10, ARGUMENTS_END=11, PREDICTION=12, CONTEXT_END=13,
        VERIFIED=14, EXHAUSTED=15, UNRESOLVED=16, INDETERMINATE=17, DEFINITION=18;
    private static final int SORT=24, BOUND=32, GENERALIZED=40, OP=48;
    record Action(String kind,Goal lemma) {}
    record Example(String task,String lineage,String mechanism,List<Integer> context,List<Integer> target) {}

    static List<Integer> lemma(Spec spec,Goal goal) {
        spec.check(goal);
        if(goal.witness()!=null) throw new IllegalArgumentException("Witness syntax needs a separate action grammar");
        var out=new ArrayList<Integer>();
        out.add(LEMMA);
        for(var type:goal.binders()) out.add(SORT+type.ordinal());
        out.add(TYPES_END);
        for(var premise:goal.premises()) {
            out.add(PREMISE);
            term(spec,premise.left(),out); term(spec,premise.right(),out);
        }
        out.add(CONCLUSION);
        term(spec,goal.conclusion().left(),out); term(spec,goal.conclusion().right(),out);
        out.add(END);
        return List.copyOf(out);
    }

    static Action decode(Spec spec,List<Integer> program) {
        if(program.isEmpty()||program.size()>90) throw new IllegalArgumentException("Unsupported repair length");
        var reader=new Reader(spec,program);
        if(reader.take(STRATEGY)) {
            reader.need(END);
            reader.done();
            return new Action("REVERSE_INDUCTION",null);
        }
        reader.need(LEMMA);
        var binders=new ArrayList<Sort>();
        while(!reader.take(TYPES_END)) {
            int n=reader.next()-SORT;
            if(n<0||n>=Sort.values().length||binders.size()>=6) throw new IllegalArgumentException("Invalid quantifier");
            binders.add(Sort.values()[n]);
        }
        var premises=new ArrayList<Eq>();
        while(reader.take(PREMISE)) {
            if(premises.size()>=4) throw new IllegalArgumentException("Too many premises");
            premises.add(new Eq(reader.term(binders,0),reader.term(binders,0)));
        }
        reader.need(CONCLUSION);
        var conclusion=new Eq(reader.term(binders,0),reader.term(binders,0));
        reader.need(END);
        reader.done();
        var result=new Goal(binders,null,premises,conclusion);
        spec.check(result);
        return new Action("LEMMA",result);
    }

    static List<Example> example(Spec spec,Factory020.Trial row) {
        var repair=row.result();
        if(!repair.disposition().equals("USEFUL")||repair.state()==null||repair.proposedRepair()==null) return List.of();
        var context=new ArrayList<Integer>();
        context.add(REPAIR_TASK);
        context.addAll(lemma(spec,row.candidate().goal()));
        var focused=repair.state().tree().stream().filter(n->n.status().equals("OPEN"))
            .max(java.util.Comparator.comparingInt(ProofWire019.Focus::depth)).orElse(repair.state().tree().getFirst());
        context.add(FOCUS);
        for(var type:focused.scope()) context.add(SORT+type.ordinal());
        context.add(TYPES_END);
        node(focused.residual().left(),context); node(focused.residual().right(),context);
        for(var symbol:repair.state().symbols()) {
            if(context.size()>105) break;
            context.add(SYMBOL_SIGNATURE); context.add(OP+symbol.slot()); context.add(SORT+symbol.output().ordinal());
            symbol.parameters().forEach(type->context.add(SORT+type.ordinal()));
            context.add(ARGUMENTS_END);
        }
        context.add(CONTEXT_END);
        var output=lemma(spec,repair.proposedRepair());
        decode(spec,output);
        var rows=new ArrayList<Example>();
        if(context.size()+output.size()<=CAP)
            rows.add(new Example("repair",row.world().id(),row.candidate().mechanism(),List.copyOf(context),output));
        var after=repair.restored();
        var state=new ArrayList<Integer>();
        state.add(PREDICTION); state.add(switch(after.status()) {
            case "VERIFIED"->VERIFIED; case "RESOURCE_EXHAUSTED"->EXHAUSTED; case "UNRESOLVED"->UNRESOLVED; default->INDETERMINATE;
        });
        if(!after.branches().isEmpty()) {
            var root=after.branches().getFirst().reduced();
            Term left=root.left(),right=root.right();
            term(spec,left,state);term(spec,right,state);
        }
        state.add(END);
        context.set(0,TRANSITION_TASK);
        context.addAll(output);
        context.add(CONTEXT_END);
        if(context.size()+state.size()<=CAP)
            rows.add(new Example("transition",row.world().id(),row.candidate().mechanism(),List.copyOf(context),List.copyOf(state)));
        return List.copyOf(rows);
    }

    private static void node(ProofWire019.Node n,List<Integer> out) {
        int base=switch(n.kind()) {
            case "SYMBOL"->OP;
            case "BOUND"->BOUND;
            case "GENERALIZED"->GENERALIZED;
            default->throw new IllegalArgumentException("Unknown wire node");
        };
        out.add(base+n.slot());
        for(var child:n.children()) node(child,out);
    }
    private static void term(Spec spec,Term t,List<Integer> out) {
        if(t.args().isEmpty()&&t.name().matches("x[0-7]")) {
            out.add(BOUND+t.name().charAt(1)-'0');return;
        }
        var symbol=spec.lookup(t.name());
        out.add(OP+spec.ops().indexOf(symbol));
        for(var child:t.args()) term(spec,child,out);
    }
    private static final class Reader {
        final Spec spec;
        final List<Integer> data;
        int offset;
        Reader(Spec spec,List<Integer> data) { this.spec=spec;this.data=data; }
        boolean take(int token) {
            if(offset<data.size()&&data.get(offset)==token) { offset++;return true; }
            return false;
        }
        void need(int token) { if(!take(token)) throw new IllegalArgumentException("Repair token was out of grammar"); }
        int next() { if(offset>=data.size()) throw new IllegalArgumentException("Incomplete repair"); return data.get(offset++); }
        void done() { if(offset!=data.size()) throw new IllegalArgumentException("Trailing repair tokens"); }
        Term term(List<Sort> scope,int depth) {
            if(depth>10) throw new IllegalArgumentException("Repair depth exceeded");
            int token=next();
            if(token>=BOUND&&token<GENERALIZED) {
                if(token-BOUND>=scope.size()) throw new IllegalArgumentException("Out-of-scope repair variable");
                return t("x"+(token-BOUND));
            }
            int slot=token-OP;
            if(slot<0||slot>=spec.ops().size()) throw new IllegalArgumentException("Unknown repair symbol");
            var specOp=spec.ops().get(slot);
            var args=new ArrayList<Term>();
            for(int i=0;i<specOp.in().size();i++) args.add(term(scope,depth+1));
            return new Term(specOp.name(),args);
        }
    }
    private RepairCodec020() {}
}
