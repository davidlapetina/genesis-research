package genesis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/** Distinct operation programs and typed observational challenge generation. */
final class Lineage019 {
    record Track(String territory,String partition,int program,String id,String definitionHash) {}
    record Schedule(Track track,List<Goal> goals) {}
    static final List<String> TERRITORIES=List.of("arithmetic","lists","trees");
    static final List<String> PARTITIONS=List.of("acquisition","calibration","validation","evaluation");
    static final String OP="lineageOp";

    static Spec spec(String territory,int program) {
        var base=Territory018.spec(territory);
        var ops=new ArrayList<>(base.ops());
        var basis=new ArrayList<>(base.basis());
        var rules=new ArrayList<>(base.rules());
        var x=t("$x"); var q=t("$q"); var h=t("$h"); var l=t("$l"); var r=t("$r");
        var z=t("U.z"); var nil=t("Seq.nil");
        String source;
        Sort input,parameter,result;
        List<Rule> equations;
        if(territory.equals("arithmetic")) {
            input=parameter=result=Sort.U;
            Term zero=List.of(q,z,t("U.s",q),q).get(program);
            Term body=List.of(t("U.s",t("U.s",r)),t("plus",h,r),t("times",t("U.s",q),t("U.s",r)),
                t("plus",q,t("U.s",r))).get(program);
            source="fun a q => U.rec "+lean(zero)+" (fun h r => "+lean(body)+") a";
            equations=List.of(new Rule(t(OP,z,q),zero),new Rule(t(OP,t("U.s",h),q),rec(body,Map.of("r",t(OP,h,q)))));
        } else if(territory.equals("lists")) {
            input=parameter=result=Sort.Seq;
            Term leaf=List.of(q,nil,q,t("mapS",q)).get(program);
            var head=t("Seq.cons",h,nil);
            Term body=List.of(t("cat",r,head),t("Seq.cons",t("U.s",h),r),t("cat",q,t("Seq.cons",h,r)),
                t("cat",r,t("mapS",head))).get(program);
            source="fun a q => Seq.rec "+lean(leaf)+" (fun h _ r => "+lean(body)+") a";
            equations=List.of(new Rule(t(OP,nil,q),leaf),new Rule(t(OP,t("Seq.cons",h,x),q),rec(body,Map.of("r",t(OP,x,q)))));
        } else {
            input=Sort.Tree; parameter=result=Sort.Seq;
            Term leaf=List.of(t("Seq.cons",h,q),t("cat",q,t("Seq.cons",t("U.s",h),nil)),
                t("cat",q,t("mapS",q)),t("Seq.cons",t("U.s",h),q)).get(program);
            Term body=List.of(t("cat",r,l),t("cat",l,t("rev",r)),t("cat",t("mapS",l),r),t("cat",r,t("cat",q,l))).get(program);
            var a=t("$a"); var b=t("$b");
            source="fun a q => Tree.rec (fun h => "+lean(leaf)+") (fun _ _ l r => "+lean(body)+") a";
            equations=List.of(new Rule(t(OP,t("Tree.leaf",h),q),leaf),new Rule(t(OP,t("Tree.fork",a,b),q),
                rec(body,Map.of("l",t(OP,a,q),"r",t(OP,b,q)))));
        }
        basis.add(new Declaration("Genesis."+OP,"definition",
            "noncomputable def "+OP+" : "+input+" → "+parameter+" → "+result+" := "+source,null));
        ops.add(new Op(OP,result,List.of(input,parameter),false));
        for(var e:equations) {
            var variables=new LinkedHashMap<String,Sort>();
            bind(e.lhs(),result,ops,variables);
            var replacements=new LinkedHashMap<String,Term>();
            for(var key:variables.keySet()) replacements.put(key,t("x"+replacements.size()));
            var eq=new Eq(substitute(e.lhs(),replacements),substitute(e.rhs(),replacements));
            String name="compute"+rules.size();
            basis.add(new Declaration("Genesis."+name,"theorem","theorem "+name+" "+variables(List.copyOf(variables.values()))+
                " : "+eq.lean()+" := rfl",null));
            rules.add(e);
        }
        return new Spec(territory,base.focus(),List.copyOf(ops),List.copyOf(basis),List.copyOf(rules));
    }
    private static String lean(Term t) {
        return t.map(x->x.name().startsWith("$")?Territory018.t(x.name().substring(1)):x).lean();
    }
    private static Term rec(Term body,Map<String,Term> ih) {
        return substitute(body,ih.entrySet().stream().collect(java.util.stream.Collectors.toMap(e->"$"+e.getKey(),Map.Entry::getValue)));
    }
    private static void bind(Term t,Sort s,List<Op> ops,Map<String,Sort> out) {
        if(t.name().startsWith("$")) { out.putIfAbsent(t.name(),s); return; }
        var op=ops.stream().filter(o->o.name().equals(t.name())).findFirst().orElseThrow();
        for(int i=0;i<t.args().size();i++) bind(t.args().get(i),op.in().get(i),ops,out);
    }
    static Track track(String territory,int id) {
        var spec=spec(territory,id);
        var definition=spec.basis().stream().filter(d->d.name().equals("Genesis."+OP)).findFirst().orElseThrow();
        return new Track(territory,PARTITIONS.get(id),id,territory+"-"+id,Experiment.digest(definition.source()));
    }

    static List<Goal> conjectures(Spec spec,long seed,int count,boolean diverse) {
        var random=new Random(seed);
        var pool=new LinkedHashMap<String,Goal>();
        for(int shape=0;shape<3;shape++) {
            var vars=switch(spec.name()) {
                case "arithmetic"-> shape==2?List.of(Sort.U,Sort.U,Sort.U):List.of(Sort.U,Sort.U);
                case "lists"-> shape==2?List.of(Sort.Seq,Sort.Seq,Sort.U):List.of(Sort.Seq,Sort.Seq);
                default-> shape==2?List.of(Sort.Tree,Sort.Tree,Sort.Seq):List.of(Sort.Tree,Sort.Seq);
            };
            var sort=shape==1?Sort.U:spec.name().equals("arithmetic")?Sort.U:Sort.Seq;
            var observations=sample(spec,environment(vars),seed+shape,10);
            var signatures=new LinkedHashMap<List<Term>,List<Term>>();
            var grammar=new Grammar(spec,environment(vars));
            for(int i=0;i<2300;i++) {
                var term=grammar.term(sort,1+i%4,random);
                if(term.size()>21) continue;
                try {
                    var values=observations.stream().map(row->spec.value(substitute(term,row))).toList();
                    var matches=signatures.computeIfAbsent(values,k->new ArrayList<>());
                    if(matches.contains(term)) continue;
                    for(var previous:matches) {
                        if(!term.contains(OP)&&!previous.contains(OP)) continue;
                        if(term.size()+previous.size()<6 || envMissing(environment(vars),term,previous)) continue;
                        if(term.name().equals(previous.name()) && term.args().size()>0 && term.args().equals(previous.args())) continue;
                        var goal=new Goal(vars,null,List.of(),new Eq(term,previous));
                        pool.putIfAbsent(canonical(goal),goal);
                    }
                    if(matches.size()<9) matches.add(term);
                } catch(IllegalArgumentException limited) {
                    // Incomplete sampling supplies no equivalence claim.
                }
            }
        }
        var all=new ArrayList<>(pool.values());
        if(diverse) java.util.Collections.shuffle(all,random);
        else all.sort(Comparator.comparingInt(g->g.conclusion().size()));
        var chosen=new ArrayList<>(all.stream().limit(count).toList());
        if(diverse) chosen.sort(Comparator.comparingInt(g->g.conclusion().size()));
        return List.copyOf(chosen);
    }

    private static boolean envMissing(Map<String,Sort> vars,Term a,Term b) {
        return vars.keySet().stream().anyMatch(x->!a.contains(x)&&!b.contains(x));
    }

    static String canonical(Goal goal) {
        var keys=new ArrayList<String>();
        permutations(goal.binders(),0,new ArrayList<>(),keys,goal);
        return keys.stream().min(String::compareTo).orElse(goal.key());
    }
    private static void permutations(List<Sort> sorts,int slot,List<Integer> order,List<String> keys,Goal goal) {
        if(slot==sorts.size()) {
            var binds=new LinkedHashMap<String,Term>();
            for(int i=0;i<order.size();i++) binds.put("x"+i,t("x"+order.get(i)));
            var p=goal.premises().stream().map(e->new Eq(substitute(e.left(),binds),substitute(e.right(),binds)).key()).sorted().toList();
            keys.add(sorts+"/"+p+"/"+new Eq(substitute(goal.conclusion().left(),binds),substitute(goal.conclusion().right(),binds)).key());
            return;
        }
        for(int i=0;i<sorts.size();i++) {
            if(order.contains(i) || sorts.get(i)!=sorts.get(slot)) continue;
            order.add(i);
            permutations(sorts,slot+1,order,keys,goal);
            order.removeLast();
        }
    }

    static List<Map<String,Term>> sample(Spec spec,Map<String,Sort> scope,long seed,int n) {
        var random=new Random(seed);
        var rows=new ArrayList<Map<String,Term>>();
        for(int i=0;i<n;i++) {
            final int size=i%4;
            var values=new LinkedHashMap<String,Term>();
            scope.forEach((v,s)->values.put(v,ground(spec,s,size,random)));
            rows.add(values);
        }
        return rows;
    }
    private static Term ground(Spec spec,Sort sort,int depth,Random random) {
        var ctors=spec.constructors(sort);
        var ctor=depth==0?ctors.getFirst():ctors.get(random.nextInt(ctors.size()));
        return new Term(ctor.name(),ctor.in().stream().map(s->ground(spec,s,Math.max(0,depth-1),random)).toList());
    }

    private static final class Grammar {
        final Map<Sort,List<Op>> typed=new LinkedHashMap<>();
        Grammar(Spec spec,Map<String,Sort> scope) {
            for(var sort:Sort.values()) {
                var ops=new ArrayList<Op>();
                scope.forEach((v,s)->{if(s==sort) ops.add(new Op(v,s,List.of(),false));});
                spec.ops().stream().filter(o->o.out()==sort).forEach(ops::add);
                typed.put(sort,List.copyOf(ops));
            }
        }
        Term term(Sort sort,int depth,Random random) {
            var candidates=typed.get(sort);
            var choices=depth==0?candidates.stream().filter(o->o.in().isEmpty()).toList():candidates;
            if(choices.isEmpty()) choices=candidates.stream().filter(o->o.constructor()&&o.in().stream().noneMatch(s->s==sort)).toList();
            var op=choices.get(random.nextInt(choices.size()));
            return new Term(op.name(),op.in().stream().map(s->term(s,Math.max(0,depth-1),random)).toList());
        }
    }
    private Lineage019() {}
}
