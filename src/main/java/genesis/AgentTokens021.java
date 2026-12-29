package genesis;

import java.util.ArrayList;
import java.util.List;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;

/** Local operation and binder slots keep the policy vocabulary independent of theorem names. */
final class AgentTokens021 {
    static final int VOCAB=124, CAP=192;
    static final int ACTION=8, SUCCESSOR=9, VALUE=10, END=11, FOCUS=12, PREMISE=13, TYPES_END=14,
        EXISTS=15, EQUALS=16, HISTORY=17, TRUE=18, FALSE=19, CLOSED=20, OPEN=21, SCOPE=22;
    static final int VAR=24, THM=40, SORT=56, OP=64;

    static List<Integer> input(AgentEnvironment021 env,int mode) {
        return input(env.spec(),env.focus(),mode,env.observe().actions(),env.library().size());
    }

    static List<Integer> input(Spec spec,Obligation goal,int mode,int steps,int facts) {
        var ids=new ArrayList<Integer>();
        ids.add(mode);
        ids.add(HISTORY);
        ids.add(THM+Math.min(steps,10));
        ids.add(THM+Math.min(facts,10));
        if(goal==null) { ids.add(CLOSED); return ids; }
        ids.add(FOCUS);
        ids.add(THM+goal.depth());
        ids.add(SCOPE);
        for(var b:goal.scope()) ids.add(SORT+b.sort().ordinal());
        ids.add(TYPES_END);
        if(goal.witness()!=null) { ids.add(EXISTS);ids.add(SORT+goal.witness().ordinal()); }
        encodeEq(spec,goal,goal.equation(),ids);
        for(var h:goal.hypotheses()) {
            if(ids.size()>125) break;
            var extra=new ArrayList<>(goal.scope());
            for(var p:h.parameters()) if(extra.stream().noneMatch(b->b.name().equals(p.name()))) extra.add(p);
            var view=new Obligation(goal.id(),h.conclusion(),extra,List.of(),null,goal.depth());
            ids.add(PREMISE);
            for(var p:h.parameters()) ids.add(SORT+p.sort().ordinal());
            ids.add(TYPES_END);
            encodeEq(spec,view,h.conclusion(),ids);
        }
        ids.add(END);
        return List.copyOf(ids);
    }

    static List<Integer> action(Spec spec,Obligation state,Action action) {
        var ids=new ArrayList<Integer>();
        ids.add(action.kind().ordinal()+1);
        switch(action.kind()) {
            case INDUCT,GENERALIZE -> ids.add(VAR+action.slot());
            case THEOREM -> ids.add(THM+action.slot());
            case BRIDGE,WITNESS -> encode(spec,state,action.term(),ids);
            case INVENT -> {
                var aux=action.conjecture();
                var bindings=environment(aux.binders()).entrySet().stream().map(e->new Binding(e.getKey(),e.getValue())).toList();
                var scoped=new Obligation(0,aux.conclusion(),bindings,List.of(),null,0);
                for(var b:bindings) ids.add(SORT+b.sort().ordinal());
                ids.add(TYPES_END);
                for(var premise:aux.premises()) { ids.add(PREMISE);encodeEq(spec,scoped,premise,ids); }
                encodeEq(spec,scoped,aux.conclusion(),ids);
            }
            case NORMALIZE -> {}
        }
        ids.add(END);
        return List.copyOf(ids);
    }

    static List<Integer> successor(Spec spec,Obligation focus) {
        if(focus==null) return List.of(CLOSED,END);
        var ids=new ArrayList<>(List.of(OPEN,THM+focus.depth(),SCOPE));
        for(var b:focus.scope()) ids.add(SORT+b.sort().ordinal());
        ids.add(TYPES_END);
        encodeEq(spec,focus,focus.equation(),ids);
        ids.add(END);
        return List.copyOf(ids);
    }

    static void encodeEq(Spec spec,Obligation goal,Eq e,List<Integer> output) {
        output.add(EQUALS);encode(spec,goal,e.left(),output);encode(spec,goal,e.right(),output);
    }
    static void encode(Spec spec,Obligation goal,Term expr,List<Integer> output) {
        for(int i=0;i<goal.scope().size();i++) if(goal.scope().get(i).name().equals(expr.name())) {
            output.add(VAR+i);return;
        }
        if(expr.name().equals("w")) { output.add(EXISTS);return; }
        var op=spec.lookup(expr.name());
        output.add(OP+spec.ops().indexOf(op));
        expr.args().forEach(x->encode(spec,goal,x,output));
    }
    static int[] array(List<Integer> row) { return row.stream().mapToInt(Integer::intValue).toArray(); }
    private AgentTokens021() {}
}
