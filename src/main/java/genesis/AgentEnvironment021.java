package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;

/** Typed interactive equality calculus. Only a pinned Lean receipt can admit a theorem. */
final class AgentEnvironment021 {
    enum Kind { NORMALIZE, INDUCT, GENERALIZE, BRIDGE, THEOREM, INVENT, WITNESS }
    record Action(Kind kind,int slot,Term term,Goal conjecture) {
        static Action simple(Kind kind,int slot) { return new Action(kind,slot,null,null); }
    }
    record Binding(String name,Sort sort) {}
    record Hypothesis(String name,List<Binding> parameters,Eq conclusion,List<Eq> premises) {}
    record Obligation(int id,Eq equation,List<Binding> scope,List<Hypothesis> hypotheses,Sort witness,int depth) {}
    record Legal(Kind kind,List<Integer> slots,String constraints) {}
    record State(Goal original,List<Obligation> pending,Map<Integer,String> fragments,int next,
                 List<Induction019.Fact> learned,int actions,int work,String definitionHash) {}
    record Transition(boolean admitted,boolean complete,String outcome,int work,Obligation before,Obligation after) {}
    private record Rule(Eq pattern,List<String> parameters,List<Eq> premises,String name,boolean reverse) {}
    private record Rewrite(Term term,String proof) {}

    private final Spec spec;
    private State state;
    private final ArrayList<Induction019.Fact> initial;
    private final String fingerprint;

    AgentEnvironment021(Spec spec,Goal goal,List<Induction019.Fact> known) {
        spec.check(goal);
        this.spec=spec;
        this.initial=new ArrayList<>(known);
        this.fingerprint=Experiment.digest(spec.basis().stream().map(LeanVerifier.Declaration::source).reduce("",String::concat)+
            known.stream().map(Induction019.Fact::digest).toList());
        var vars=new ArrayList<Binding>();
        environment(goal.binders()).forEach((v,s)->vars.add(new Binding(v,s)));
        var premises=new ArrayList<Hypothesis>();
        for(int i=0;i<goal.premises().size();i++) premises.add(new Hypothesis("prem"+i,List.of(),goal.premises().get(i),List.of()));
        var root=new Obligation(0,goal.conclusion(),List.copyOf(vars),List.copyOf(premises),goal.witness(),0);
        state=new State(goal,List.of(root),Map.of(),1,List.of(),0,0,fingerprint);
    }
    Spec spec() { return spec; }
    State observe() { return state; }
    Obligation focus() { return state.pending().isEmpty()?null:state.pending().getFirst(); }
    State checkpoint() { return state; }
    List<Induction019.Fact> library() {
        var all=new ArrayList<>(initial);
        all.addAll(state.learned());
        return List.copyOf(all);
    }
    void restore(State saved) {
        if(!saved.definitionHash().equals(fingerprint)||!saved.original().equals(state.original()))
            throw new IllegalArgumentException("Checkpoint belongs to another mathematical problem or library");
        state=saved;
    }

    List<Legal> legalActions() {
        var g=focus();
        if(g==null) return List.of();
        if(g.witness()!=null) return List.of(new Legal(Kind.WITNESS,List.of(),"Construct a term in the active scope"),new Legal(Kind.INVENT,List.of(),"A closed auxiliary proposition"));
        var relevant=new ArrayList<Integer>();
        for(int i=0;i<g.scope().size();i++) {
            var b=g.scope().get(i);
            if(g.depth()<2&&(g.equation().left().contains(b.name())||g.equation().right().contains(b.name())))
                relevant.add(i);
        }
        var allowed=new ArrayList<Legal>();
        allowed.add(new Legal(Kind.NORMALIZE,List.of(),"Declared computations and eligible local hypotheses"));
        if(!relevant.isEmpty()) {
            allowed.add(new Legal(Kind.INDUCT,List.copyOf(relevant),"Up to two nested structural inductions"));
            if(g.scope().size()>1) allowed.add(new Legal(Kind.GENERALIZE,List.copyOf(relevant),"Generalize the other scoped variables"));
        }
        allowed.add(new Legal(Kind.BRIDGE,List.of(),"The supplied expression must have the equality carrier"));
        allowed.add(new Legal(Kind.INVENT,List.of(),"A closed, independently audited auxiliary proposition"));
        if(!library().isEmpty()||!g.hypotheses().isEmpty())
            allowed.add(new Legal(Kind.THEOREM,java.util.stream.IntStream.range(0,g.hypotheses().size()+library().size()).boxed().toList(),
                "The referenced theorem must instantiate to the goal"));
        return List.copyOf(allowed);
    }

    Transition step(Action action) throws Exception { return step(action,null,null); }
    /** Execute a local action without allowing normalization to overrun the caller's work allowance. */
    Transition stepBounded(Action action,int allowance) throws Exception {
        var goal=focus();
        if(allowance<1||action.kind()==Kind.INVENT) return new Transition(false,goal==null,"BUDGET_OR_EXTERNAL_ACTION",0,goal,goal);
        if(action.kind()!=Kind.NORMALIZE||goal==null||goal.witness()!=null) return step(action);
        return normalize(goal,allowance);
    }

    Transition step(Action action,Path journal,LeanVerifier verifier) throws Exception {
        var g=focus();
        if(g==null||legalActions().stream().noneMatch(a->a.kind()==action.kind()&&(a.slots().isEmpty()||a.slots().contains(action.slot()))))
            return new Transition(false,g==null,"ILLEGAL_ACTION",1,g,g);
        if(action.kind()==Kind.INVENT) {
            var goal=action.conjecture();
            if(goal==null||journal==null||verifier==null||goal.witness()!=null) return reject(g,"UNAVAILABLE_INVENTION_CONTEXT",1);
            try { spec.check(goal); } catch(IllegalArgumentException invalid) { return reject(g,"ILL_TYPED_LEMMA",1); }
            if(Lineage019.canonical(goal).equals(Lineage019.canonical(state.original()))||
                library().stream().anyMatch(f->f.goal().key().equals(goal.key()))) return reject(g,"SELF_OR_DUPLICATE_LEMMA",1);
            var outcome=Repair019.proof(journal,spec,goal,verifier,library(),5000,false);
            if(outcome.fact()==null) return reject(g,outcome.status(),Math.max(1,outcome.work()));
            var facts=new ArrayList<>(state.learned());
            facts.add(outcome.fact());
            state=new State(state.original(),state.pending(),state.fragments(),state.next(),List.copyOf(facts),
                state.actions()+1,state.work()+outcome.work(),fingerprint);
            return new Transition(true,false,"VERIFIED_AUXILIARY",outcome.work(),g,g);
        }
        try {
            return switch(action.kind()) {
                case NORMALIZE -> normalize(g);
                case INDUCT,GENERALIZE -> split(g,action.slot(),action.kind()==Kind.GENERALIZE);
                case BRIDGE -> bridge(g,action.term());
                case WITNESS -> witness(g,action.term());
                case THEOREM -> apply(g,action.slot());
                case INVENT -> throw new IllegalStateException("Invention was not dispatched");
            };
        } catch(IllegalArgumentException invalid) {
            return reject(g,"ILL_TYPED_ACTION",1);
        }
    }

    private Transition witness(Obligation g,Term term) {
        if(term==null||spec.sort(term,scope(g.scope()))!=g.witness()) return reject(g,"INVALID_WITNESS",1);
        var child=new Obligation(state.next(),replace(g.equation(),Map.of("w",term)),g.scope(),g.hypotheses(),null,g.depth());
        return install(g,"(WU.intro "+term.lean()+" "+hole(child.id())+")",List.of(child),1);
    }
    private Transition bridge(Obligation g,Term term) {
        if(term==null||spec.sort(term,scope(g.scope()))!=spec.sort(g.equation().left(),scope(g.scope())) ||
            term.equals(g.equation().left())||term.equals(g.equation().right())) return reject(g,"INVALID_BRIDGE",1);
        var a=new Obligation(state.next(),new Eq(g.equation().left(),term),g.scope(),g.hypotheses(),null,g.depth());
        var b=new Obligation(state.next()+1,new Eq(term,g.equation().right()),g.scope(),g.hypotheses(),null,g.depth());
        return install(g,"(Eq.trans "+hole(a.id())+" "+hole(b.id())+")",List.of(a,b),1);
    }
    private Transition apply(Obligation g,int slot) {
        var local=theorems(g);
        var r=local.get(slot);
        var binds=new HashMap<String,Term>();
        boolean swap=false;
        if(!match(r.pattern().left(),g.equation().left(),binds)||!match(r.pattern().right(),g.equation().right(),binds)) {
            binds.clear();
            if(!match(r.pattern().left(),g.equation().right(),binds)||!match(r.pattern().right(),g.equation().left(),binds))
                return reject(g,"THEOREM_NOT_APPLICABLE",1);
            swap=true;
        }
        if(!binds.keySet().containsAll(r.parameters())) return reject(g,"UNBOUND_THEOREM_PARAMETER",1);
        var args=new ArrayList<>(r.parameters().stream().map(k->binds.get(k).lean()).toList());
        var tasks=new ArrayList<Obligation>();
        for(var p:r.premises()) {
            var need=new Obligation(state.next()+tasks.size(),replace(p,binds),g.scope(),g.hypotheses(),null,g.depth());
            args.add(hole(need.id()));
            tasks.add(need);
        }
        String proof=args.isEmpty()?r.name():"("+r.name()+" "+String.join(" ",args)+")";
        if(swap!=r.reverse()) proof="(Eq.symm "+proof+")";
        return install(g,proof,tasks,1);
    }

    private Transition split(Obligation g,int slot,boolean generalize) {
        var x=g.scope().get(slot);
        var extra=generalize?g.scope().stream().filter(v->!v.equals(x)).toList():List.<Binding>of();
        var hidden=new HashSet<String>();
        hidden.add(x.name());
        extra.forEach(b->hidden.add(b.name()));
        var context=g.hypotheses().stream().filter(h->!captures(h,hidden)).toList();
        if(context.size()!=g.hypotheses().size()) return reject(g,"DEPENDENT_HYPOTHESES_REQUIRE_REVERSION",1);
        var tasks=new ArrayList<Obligation>();
        var branches=new ArrayList<String>();
        for(var ctor:spec.constructors(x.sort())) {
            int id=state.next()+tasks.size();
            var fields=new ArrayList<Binding>();
            var args=new ArrayList<String>();
            for(int i=0;i<ctor.in().size();i++) {
                String name="v"+id+"f"+i;
                fields.add(new Binding(name,ctor.in().get(i)));args.add(name);
            }
            var newScope=new ArrayList<>(g.scope().stream().filter(v->!v.equals(x)).toList());
            newScope.addAll(fields);
            var hypotheses=new ArrayList<>(context);
            for(int i=0;i<fields.size();i++) if(fields.get(i).sort()==x.sort()) {
                String ih="v"+id+"h"+i;
                args.add(ih);
                hypotheses.add(new Hypothesis(ih,extra,replace(g.equation(),Map.of(x.name(),t(fields.get(i).name()))),List.of()));
            }
            extra.forEach(b->args.add(b.name()));
            var substituted=replace(g.equation(),Map.of(x.name(),new Term(ctor.name(),fields.stream().map(v->t(v.name())).toList())));
            tasks.add(new Obligation(id,substituted,List.copyOf(newScope),List.copyOf(hypotheses),null,g.depth()+1));
            branches.add("("+lambda(args,hole(id))+")");
        }
        if(branches.isEmpty()) return reject(g,"NO_RECURSOR",1);
        String quantifier=extra.isEmpty()?"":"∀ "+String.join(" ",extra.stream().map(b->"("+b.name()+" : "+b.sort()+")").toList())+", ";
        String supplied=extra.isEmpty()?"":" "+String.join(" ",extra.stream().map(Binding::name).toList());
        var proof="("+x.sort()+".rec (motive := fun "+x.name()+" => "+quantifier+g.equation().lean()+") "+
            String.join(" ",branches)+" "+x.name()+supplied+")";
        return install(g,proof,tasks,1);
    }
    private static boolean captures(Hypothesis h,HashSet<String> hidden) {
        return hidden.stream().filter(x->h.parameters().stream().noneMatch(p->p.name().equals(x)))
            .anyMatch(x->uses(h.conclusion(),x)||h.premises().stream().anyMatch(p->uses(p,x)));
    }
    private static boolean uses(Eq eq,String v) { return eq.left().contains(v)||eq.right().contains(v); }

    private Transition normalize(Obligation g) { return normalize(g,Integer.MAX_VALUE); }

    private Transition normalize(Obligation g,int limit) {
        var rules=theorems(g);
        for(int i=0;i<spec.rules().size();i++) {
            var r=spec.rules().get(i);
            var variables=new java.util.LinkedHashSet<String>();
            variables(r.lhs(),variables);
            rules.add(new Rule(new Eq(r.lhs(),r.rhs()),List.copyOf(variables),List.of(),"compute"+i,false));
        }
        int[] work={0};
        var a=reduce(g.equation().left(),rules,work,limit);
        var b=reduce(g.equation().right(),rules,work,limit);
        if(a.term().equals(b.term())) return install(g,transport(a,b,"(Eq.refl "+a.term().lean()+")"),List.of(),work[0]);
        if(a.term().equals(g.equation().left())&&b.term().equals(g.equation().right())) return reject(g,"NO_REWRITE",work[0]);
        var child=new Obligation(state.next(),new Eq(a.term(),b.term()),g.scope(),g.hypotheses(),null,g.depth());
        return install(g,transport(a,b,hole(child.id())),List.of(child),work[0]);
    }
    private ArrayList<Rule> theorems(Obligation g) {
        var all=new ArrayList<Rule>();
        for(var h:g.hypotheses()) all.add(oriented(h.conclusion(),h.parameters().stream().map(Binding::name).toList(),h.premises(),h.name()));
        for(var f:library())
            if(f.goal().witness()==null) all.add(oriented(f.goal().conclusion(),List.copyOf(environment(f.goal().binders()).keySet()),f.goal().premises(),f.id()));
        return all;
    }
    private static Rule oriented(Eq eq,List<String> names,List<Eq> premises,String name) {
        var substitution=new LinkedHashMap<String,Term>();
        names.forEach(v->substitution.put(v,t("$"+v)));
        Eq typed=replace(eq,substitution);
        boolean reverse=typed.left().size()<typed.right().size();
        return new Rule(reverse?new Eq(typed.right(),typed.left()):typed,names.stream().map(v->"$"+v).toList(),
            premises.stream().map(e->replace(e,substitution)).toList(),name,reverse);
    }
    private static Rewrite reduce(Term term,List<Rule> rules,int[] work,int limit) {
        String proof="";
        var visited=new HashSet<Term>();
        visited.add(term);
        for(int i=0;i<48&&work[0]<Math.min(4000,limit);i++) {
            var next=one(term,rules,work,0,limit);
            if(next==null||next.term().size()>120||!visited.add(next.term())) break;
            proof=proof.isEmpty()?next.proof():"(Eq.trans "+proof+" "+next.proof()+")";
            term=next.term();
        }
        return new Rewrite(term,proof);
    }
    private static Rewrite one(Term term,List<Rule> rules,int[] work,int depth,int limit) {
        if(work[0]>=limit) return null;
        if(++work[0]>4000) return null;
        for(var r:rules) {
            if(!r.premises().isEmpty() || !r.pattern().left().name().startsWith("$")&&!r.pattern().left().name().equals(term.name())) continue;
            var found=new HashMap<String,Term>();
            if(!match(r.pattern().left(),term,found)||!found.keySet().containsAll(r.parameters())) continue;
            var target=substitute(r.pattern().right(),found);
            if(target.equals(term)) continue;
            String proof=r.parameters().isEmpty()?r.name():"("+r.name()+" "+String.join(" ",
                r.parameters().stream().map(v->found.get(v).lean()).toList())+")";
            return new Rewrite(target,r.reverse()?"(Eq.symm "+proof+")":proof);
        }
        for(int i=0;i<term.args().size();i++) {
            var sub=one(term.args().get(i),rules,work,depth+1,limit);
            if(sub==null) continue;
            var args=new ArrayList<>(term.args());
            String hole="cong"+depth;
            args.set(i,t(hole));
            String expression=new Term(term.name(),args).lean();
            args.set(i,sub.term());
            return new Rewrite(new Term(term.name(),args),"(congrArg (fun "+hole+" => "+expression+") "+sub.proof()+")");
        }
        return null;
    }
    private static String transport(Rewrite a,Rewrite b,String middle) {
        if(!a.proof().isEmpty()) middle="(Eq.trans "+a.proof()+" "+middle+")";
        if(!b.proof().isEmpty()) middle="(Eq.trans "+middle+" (Eq.symm "+b.proof()+"))";
        return middle;
    }
    private static void variables(Term t,java.util.Set<String> out) {
        if(t.name().startsWith("$")) out.add(t.name());
        t.args().forEach(x->variables(x,out));
    }
    private Transition reject(Obligation g,String status,int work) {
        return new Transition(false,false,status,Math.max(1,work),g,g);
    }
    private Transition install(Obligation before,String text,List<Obligation> children,int work) {
        var pending=new ArrayList<>(children);
        pending.addAll(state.pending().subList(1,state.pending().size()));
        var fragments=new LinkedHashMap<>(state.fragments());
        fragments.put(before.id(),text);
        int charged=Math.max(1,work);
        state=new State(state.original(),List.copyOf(pending),Map.copyOf(fragments),state.next()+children.size(),
            state.learned(),state.actions()+1,state.work()+charged,fingerprint);
        return new Transition(true,pending.isEmpty(),pending.isEmpty()?"CERTIFICATE_CONSTRUCTED":"PROGRESS",charged,before,focus());
    }
    private static String hole(int id) { return "#"+id+"#"; }
    String certificate() {
        if(!state.pending().isEmpty()) throw new IllegalStateException("Open proof obligations");
        var names=new ArrayList<>(environment(state.original().binders()).keySet());
        for(int i=0;i<state.original().premises().size();i++) names.add("prem"+i);
        var rendered=new HashMap<Integer,String>();
        for(int id=state.next()-1;id>=0;id--) {
            String piece=state.fragments().get(id);
            if(piece==null) throw new IllegalStateException("Uncommitted certificate fragment "+id);
            var cursor=java.util.regex.Pattern.compile("#([0-9]+)#").matcher(piece);
            rendered.put(id,cursor.replaceAll(match->java.util.regex.Matcher.quoteReplacement(rendered.get(Integer.parseInt(match.group(1))))));
        }
        return lambda(names,rendered.get(0));
    }
    LeanVerifier.Outcome verify(Path work,LeanVerifier v,String name) throws Exception {
        Files.createDirectories(work);
        var path=Files.createTempDirectory(work,"native-").resolve("audit");
        var basis=new ArrayList<>(spec.basis());
        for(var f:library()) {
            Factory012.check(Path.of(f.source()),f.digest());
            var d=f.declaration();
            if(d.recorded().status()!=LeanVerifier.Status.VERIFIED ||
                !Files.readString(Path.of(f.source())).contains(LeanEmitter.section(List.of(d.source()))))
                throw new IllegalStateException("Invalid interactive theorem provenance");
            basis.add(d);
        }
        return v.verify(path,basis.stream().map(LeanVerifier.Declaration::source).toList(),
            basis.stream().map(LeanVerifier.Declaration::name).toList(),"Genesis."+name,"theorem",
            "theorem "+name+" : "+state.original().lean()+" := "+certificate(),4000);
    }
    static Map<String,Sort> scope(List<Binding> variables) {
        var env=new LinkedHashMap<String,Sort>();
        variables.forEach(v->env.put(v.name(),v.sort()));
        return env;
    }
    private static Eq replace(Eq eq,Map<String,Term> terms) {
        return new Eq(substitute(eq.left(),terms),substitute(eq.right(),terms));
    }
    private static String lambda(List<String> variables,String body) {
        return variables.isEmpty()?body:"fun "+String.join(" ",variables)+" => "+body;
    }
}
