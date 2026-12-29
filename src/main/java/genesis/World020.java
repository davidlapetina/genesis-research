package genesis;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/** Fresh recursive programs for acquisition and isolated prospective reserves. */
final class World020 {
    record World(String territory,int program,String id,String definitionHash) {}
    static World world(String territory,int program) {
        var spec=spec(territory,program);
        return new World(territory,program,territory+"-factory-"+program,
            Experiment.digest(spec.basis().stream().map(Declaration::source).reduce("",String::concat)));
    }
    static Spec spec(String territory,int mode) {
        var b=Territory018.spec(territory);
        var ops=new ArrayList<>(b.ops());
        var basis=new ArrayList<>(b.basis());
        var rules=new ArrayList<>(b.rules());
        String op=Lineage019.OP;
        var q=t("$q"); var r=t("$r"); var h=t("$h"); var l=t("$l"); var p=t("$p"); var z=t("U.z");
        var nil=t("Seq.nil");
        List<Rule> ext;
        String body;
        Sort a,c;
        if(territory.equals("arithmetic")) {
            a=c=Sort.U;
            var base=List.of(t("U.s",q),q,z,t("U.s",t("U.s",q)),t("plus",q,q),q,z).get(mode);
            var step=List.of(t("plus",t("U.s",h),t("U.s",r)),t("plus",r,t("plus",h,h)),t("plus",t("times",h,q),t("U.s",r)),
                t("plus",t("U.s",q),t("plus",h,r)),t("U.s",t("plus",q,r)),t("times",t("U.s",h),t("U.s",r)),t("plus",t("U.s",h),r)).get(mode);
            body="fun a q => U.rec "+lean(base)+" (fun h r => "+lean(step)+") a";
            ext=List.of(new Rule(t(op,z,q),base),new Rule(t(op,t("U.s",h),q),substitute(step,Map.of("$r",t(op,h,q)))));
        } else if(territory.equals("lists")) {
            a=c=Sort.Seq;
            var head=t("Seq.cons",h,nil);
            var base=List.of(t("mapS",q),q,t("rev",q),nil,t("cat",q,q),t("rev",q),q).get(mode);
            var step=List.of(t("Seq.cons",h,t("rev",r)),t("cat",t("mapS",r),head),t("rev",t("Seq.cons",h,r)),
                t("cat",head,t("cat",q,r)),t("cat",r,t("rev",q)),t("Seq.cons",t("U.s",h),t("rev",r)),t("cat",t("mapS",head),r)).get(mode);
            body="fun a q => Seq.rec "+lean(base)+" (fun h _ r => "+lean(step)+") a";
            ext=List.of(new Rule(t(op,nil,q),base),new Rule(t(op,t("Seq.cons",h,p),q),substitute(step,Map.of("$r",t(op,p,q)))));
        } else if(territory.equals("trees")) {
            a=Sort.Tree;c=Sort.Seq;
            var x=t("$x"); var y=t("$y"); var head=t("Seq.cons",h,nil);
            var base=List.of(t("cat",head,t("rev",q)),t("mapS",t("cat",q,head)),t("rev",t("cat",head,q)),
                t("cat",t("mapS",head),t("mapS",q)),t("cat",q,t("mapS",head)),t("rev",head),t("cat",head,t("mapS",q))).get(mode);
            var step=List.of(t("cat",t("rev",l),r),t("rev",t("cat",l,r)),t("cat",r,t("mapS",l)),
                t("cat",t("mapS",r),t("rev",l)),t("mapS",t("cat",l,r)),t("cat",t("rev",r),t("rev",l)),t("cat",r,t("cat",q,l))).get(mode);
            body="fun a q => Tree.rec (fun h => "+lean(base)+") (fun _ _ l r => "+lean(step)+") a";
            ext=List.of(new Rule(t(op,t("Tree.leaf",h),q),base),
                new Rule(t(op,t("Tree.fork",x,y),q),substitute(step,Map.of("$l",t(op,x,q),"$r",t(op,y,q)))));
        } else throw new IllegalArgumentException("Unknown factory territory");
        ops.add(new Op(op,c,List.of(a,c),false));
        basis.add(new Declaration("Genesis."+op,"definition","noncomputable def "+op+" : "+a+" → "+c+" → "+c+" := "+body,null));
        for(var e:ext) {
            var vars=new LinkedHashMap<String,Sort>();
            bind(e.lhs(),c,ops,vars);
            var bound=new LinkedHashMap<String,Term>();
            for(var key:vars.keySet()) bound.put(key,t("x"+bound.size()));
            var eq=new Eq(substitute(e.lhs(),bound),substitute(e.rhs(),bound));
            String name="compute"+rules.size();
            basis.add(new Declaration("Genesis."+name,"theorem","theorem "+name+" "+variables(List.copyOf(vars.values()))+
                " : "+eq.lean()+" := rfl",null));
            rules.add(e);
        }
        return new Spec(territory,b.focus(),List.copyOf(ops),List.copyOf(basis),List.copyOf(rules));
    }
    private static String lean(Term t) {
        return t.map(x->x.name().startsWith("$")?Territory018.t(x.name().substring(1)):x).lean();
    }
    private static void bind(Term t,Sort s,List<Op> ops,Map<String,Sort> out) {
        if(t.name().startsWith("$")) { out.putIfAbsent(t.name(),s); return; }
        var op=ops.stream().filter(o->o.name().equals(t.name())).findFirst().orElseThrow();
        for(int i=0;i<t.args().size();i++) bind(t.args().get(i),op.in().get(i),ops,out);
    }
    private World020() {}
}
