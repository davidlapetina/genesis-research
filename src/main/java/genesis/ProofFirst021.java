package genesis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/** Constructor algebras and forward proof plans generated together. */
final class ProofFirst021 {
    record World(String split,String family,int seed,int a,int b,int c) {}
    record Recipe(String mechanism,Goal goal,Term witness,Term bridge,String first) {}
    record Program(Spec spec,List<Recipe> recipes) {}
    private record Case(Term pattern,Term value) {}
    static final List<String> FAMILIES=List.of("unary","list-fold","tree-fold","tree-map");

    static World world(String split,String family,int seed) {
        var random=new java.util.Random(seed*8909L+782391);
        return new World(split,family,seed,1+random.nextInt(4),1+random.nextInt(5),1+random.nextInt(4));
    }

    static Program make(World w) {
        var territory=w.family().equals("unary")?"arithmetic":w.family().equals("list-fold")?"lists":"trees";
        var builder=new Build(Territory018.spec(territory));
        builder.add(new Declaration("Genesis.WU","inductive","inductive WU (p : U → Prop) : Prop where\n  | intro : (x : U) → p x → WU p",null));
        var recipes=new ArrayList<Recipe>();
        var u=t("U.z"); var x=t("x0"); var n=t("x1");
        if(w.family().equals("unary")) {
            int a=w.a(), b=w.b(), c=w.c();
            for(String name:List.of("frontA","frontB")) {
                var base=s(name.equals("frontA")?a:a+c,u);
                var p=t("$p"); var r=t("$r");
                builder.function(name,Sort.U,List.of(Sort.U),"fun a => U.rec "+base.lean()+
                    " (fun _ r => "+plain(s(b,r))+") a",
                    List.of(new Case(t(name,u),base),new Case(t(name,t("U.s",p)),s(b,t(name,p)))));
            }
            recipes.add(new Recipe("unary-homomorphism",new Goal(List.of(Sort.U),null,List.of(),
                new Eq(s(c,t("frontA",x)),t("frontB",x))),null,null,"INDUCT"));
            var witness=s(b,x);
            var rhs=s(b,t("frontA",x));
            for(int i=1;i<b;i++) rhs=s(b,rhs);
            recipes.add(new Recipe("recursive-witness",new Goal(List.of(Sort.U),Sort.U,List.of(),
                new Eq(t("frontA",t("w")),rhs)),witness,null,"WITNESS"));
        } else if(w.family().endsWith("fold")) {
            var carrier=w.family().equals("list-fold")?Sort.Seq:Sort.Tree;
            for(String name:List.of("frontA","frontB")) {
                var h=t("$h");var p=t("$p"); var q=t("$q");var k=t("$k");
                var parameter=s(w.a(),k);
                var base=name.equals("frontA")?t("plus",parameter,u):parameter;
                var bumped=advance(w,k);
                if(carrier==Sort.Seq) {
                    var leaf=t("Seq.nil");
                    var branch=t("Seq.cons",h,p);
                    builder.function(name,Sort.U,List.of(carrier,Sort.U),
                        "fun a => Seq.rec (fun k => "+plain(base)+") (fun _ _ r k => (r "+plain(bumped)+")) a",
                        List.of(new Case(t(name,leaf,k),base),new Case(t(name,branch,k),t(name,p,bumped))));
                } else {
                    var leaf=t("Tree.leaf",h);
                    var branch=t("Tree.fork",p,q);
                    String rec=w.seed()%2==0?"r (l "+plain(bumped)+")":"l (r "+plain(bumped)+")";
                    var branchTerm=w.seed()%2==0?t(name,q,t(name,p,bumped)):t(name,p,t(name,q,bumped));
                    builder.function(name,Sort.U,List.of(carrier,Sort.U),
                        "fun a => Tree.rec (fun _ k => "+plain(base)+") (fun _ _ l r k => "+rec+") a",
                        List.of(new Case(t(name,leaf,k),base),new Case(t(name,branch,k),branchTerm)));
                }
            }
            var left=t("frontA",x,n);var right=t("frontB",x,n);
            recipes.add(new Recipe("nested-"+w.family(),new Goal(List.of(carrier,Sort.U),null,List.of(),
                new Eq(left,right)),null,null,"GENERALIZE"));
            recipes.add(new Recipe("known-accumulator-"+w.family(),new Goal(List.of(carrier),null,List.of(),
                new Eq(t("frontA",x,s(w.c(),u)),t("frontB",x,s(w.c(),u)))),null,null,"LIBRARY_THEOREM"));
            recipes.add(new Recipe("accumulator-witness",new Goal(List.of(carrier,Sort.U),Sort.U,List.of(),
                new Eq(t("frontA",x,t("w")),t("frontB",x,advance(w,n)))),advance(w,n),null,"LIBRARY_WITNESS"));
        } else {
            var h=t("$h");var a=t("$a");var b=t("$b");
            for(String name:List.of("frontA","frontB")) {
                var value=t("Tree.leaf",s(w.a()+w.c(),h));
                var raw=t("$l");var other=t("$r");
                var tree=forkPattern(w,raw,other);
                if(name.equals("frontB")) tree=mirrorShape(tree);
                var branch=substitute(tree,Map.of("$l",t(name,a),"$r",t(name,b)));
                builder.function(name,Sort.Tree,List.of(Sort.Tree),
                    "fun x => Tree.rec (fun h => "+plain(value)+") (fun _ _ l r => "+plain(tree)+") x",
                    List.of(new Case(t(name,t("Tree.leaf",h)),value),new Case(t(name,t("Tree.fork",a,b)),branch)));
            }
            recipes.add(new Recipe("two-hypothesis-tree",new Goal(List.of(Sort.Tree),null,List.of(),
                new Eq(t("mirror",t("frontA",x)),t("frontB",x))),null,null,"INDUCT"));
        }
        var focus=territory.equals("arithmetic")?Sort.U:territory.equals("lists")?Sort.Seq:Sort.Tree;
        var a=context(focus,t("x0"),w.a());var b=context(focus,t("x1"),w.b());var c=context(focus,t("x2"),w.c());
        recipes.add(new Recipe("conditional-composition",new Goal(List.of(focus,focus,focus),null,
            List.of(new Eq(a,b),new Eq(b,c)),new Eq(a,c)),null,b,"BRIDGE"));
        return new Program(builder.finish(),List.copyOf(recipes));
    }
    private static Term advance(World w,Term k) {
        var bumped=s(w.b(),k);
        return (w.seed()%3)==0?t("plus",s(w.c(),t("U.z")),bumped):bumped;
    }
    private static Term forkPattern(World w,Term a,Term b) {
        var result=t("Tree.fork",w.seed()%2==0?a:b,w.seed()%2==0?b:a);
        for(int i=1;i<w.b();i++) result=t("Tree.fork",result,i%2==0?a:b);
        for(int i=1;i<w.c();i++) result=t("Tree.fork",i%2==0?b:a,result);
        return result;
    }
    private static Term mirrorShape(Term term) {
        if(!term.name().equals("Tree.fork")) return term;
        return t("Tree.fork",mirrorShape(term.args().get(1)),mirrorShape(term.args().getFirst()));
    }
    private static Term context(Sort sort,Term arg,int amount) {
        return switch(sort) {
            case U -> s(amount,arg);
            case Seq -> {
                for(int i=0;i<amount;i++) arg=t("Seq.cons",s(i,t("U.z")),arg);
                yield arg;
            }
            case Tree -> {
                for(int i=0;i<amount;i++) arg=t("Tree.fork",arg,t("Tree.leaf",s(i,t("U.z"))));
                yield arg;
            }
            default -> arg;
        };
    }
    static Term s(int n,Term x) {
        for(int i=0;i<n;i++) x=t("U.s",x);
        return x;
    }
    private static String plain(Term t) {
        return t.map(x->x.name().startsWith("$")?Territory018.t(x.name().substring(1)):x).lean();
    }

    private static final class Build {
        final Spec original;
        final List<Op> ops;
        final List<Declaration> basis;
        final List<Rule> rules;
        Build(Spec original) {
            this.original=original;this.ops=new ArrayList<>(original.ops());this.basis=new ArrayList<>(original.basis());this.rules=new ArrayList<>(original.rules());
        }
        void add(Declaration d) { basis.add(d); }
        void function(String name,Sort out,List<Sort> in,String body,List<Case> equations) {
            ops.add(new Op(name,out,in,false));
            add(new Declaration("Genesis."+name,"definition","noncomputable def "+name+" : "+
                String.join(" → ",in.stream().map(Enum::name).toList())+" → "+out+" := "+body,null));
            for(var c:equations) {
                var typed=new LinkedHashMap<String,Sort>();
                bind(c.pattern(),out,typed);
                var bindings=new LinkedHashMap<String,Term>();
                typed.keySet().forEach(x->bindings.put(x,t("x"+bindings.size())));
                String id="compute"+rules.size();
                var eq=new Eq(substitute(c.pattern(),bindings),substitute(c.value(),bindings));
                add(new Declaration("Genesis."+id,"theorem","theorem "+id+" "+variables(List.copyOf(typed.values()))+
                    " : "+eq.lean()+" := rfl",null));
                rules.add(new Rule(c.pattern(),c.value()));
            }
        }
        void bind(Term t,Sort s,Map<String,Sort> out) {
            if(t.name().startsWith("$")) { out.putIfAbsent(t.name(),s);return; }
            var op=ops.stream().filter(x->x.name().equals(t.name())).findFirst().orElseThrow();
            for(int i=0;i<t.args().size();i++) bind(t.args().get(i),op.in().get(i),out);
        }
        Spec finish() {return new Spec(original.name(),original.focus(),List.copyOf(ops),List.copyOf(basis),List.copyOf(rules));}
    }
    private ProofFirst021() {}
}
