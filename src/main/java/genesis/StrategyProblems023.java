package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executors;

import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/** Independently audited, generated recursive definition programs. */
final class StrategyProblems023 {
    record World(String role,String family,int seed,int a,int b) {
        String id() { return family+"-"+seed; }
    }
    record Problem(World world,int slot,String mechanism,Goal goal) {
        String id() { return world.id()+"-"+slot; }
    }
    record Panel(List<Problem> problems,String definitionDigest) {}
    private record Oracle(String name,Goal goal,String composite) {}
    private record Material(Spec spec,List<Problem> problems,List<Oracle> oracle) {}
    static final List<String> FAMILIES=List.of("unary","sequence","tree");
    static final List<String> ROLES=List.of("source","calibration","assessment","reserve");

    static void prepare(Path root) throws Exception {
        var fingerprints=new HashSet<String>();
        var recipes=new LinkedHashMap<String,List<World>>();
        for(int role=0;role<ROLES.size();role++) {
            var name=ROLES.get(role);
            int perFamily=role==2?4:2;
            var worlds=new ArrayList<World>();
            for(var family:FAMILIES) {
                int enrolled=0;
                for(int seed=231001+1000*role;enrolled<perFamily;seed++) {
                    var random=new Random(seed*1234567L+family.hashCode());
                    var world=new World(name,family,seed,1+random.nextInt(8),1+random.nextInt(8));
                    if(!fingerprints.add(digest(material(world).spec()))) continue;
                    worlds.add(world);
                    enrolled++;
                }
            }
            recipes.put(name,List.copyOf(worlds));
            Study017.commitOrCompare(root.resolve(name+"-commitment.json"),worlds);
        }
        var verifier=ObservationStudy.verifier();
        var directory=Files.createDirectories(root.resolve("isolated-feasibility"));
        try(var jobs=Executors.newFixedThreadPool(3)) {
            for(var role:ROLES.subList(0,3)) {
                var visited=new HashSet<String>();
                var pending=new ArrayList<java.util.concurrent.Future<Panel>>();
                for(var world:recipes.get(role)) pending.add(jobs.submit(()->{
                    var program=material(world);
                    var declarations=new ArrayList<>(program.spec().basis());
                    declarations.addAll(certificates(program));
                    Native015.check(verifier,directory.resolve(role+"-"+world.id()+"-explicit"),declarations,List.of(),8000);
                    return new Panel(program.problems(),digest(program.spec()));
                }));
                var panel=new ArrayList<Problem>();
                for(var future:pending) {
                    var p=future.get();
                    for(var row:p.problems()) if(visited.add(p.definitionDigest()+"/"+Lineage019.canonical(row.goal()))) panel.add(row);
                }
                Study017.commitOrCompare(root.resolve(role+".json"),panel);
                System.out.printf("%s: %d verified roots, %d independent definition programs%n",role,panel.size(),recipes.get(role).size());
            }
        }
        var commitment=new LinkedHashMap<String,String>();
        for(var role:ROLES) commitment.put(role+"Recipes",Curriculum.sha(root.resolve(role+"-commitment.json")));
        for(var role:ROLES.subList(0,3)) commitment.put(role+"Targets",Curriculum.sha(root.resolve(role+".json")));
        Study017.commitOrCompare(root.resolve("cohort-hashes.json"),commitment);
    }

    static List<Problem> read(Path root,String role) throws Exception {
        if(role.equals("reserve")) throw new IllegalArgumentException("The reserve contains no open assessment targets");
        var path=root.resolve(role+".json");
        Factory012.check(path,Study017.read(root.resolve("cohort-hashes.json")).required(role+"Targets").asText());
        return List.of(JsonFiles.JSON.readValue(path.toFile(),Problem[].class));
    }

    private static String digest(Spec spec) {
        return Experiment.digest(spec.basis().stream().map(Declaration::source).reduce("",String::concat));
    }

    static Spec spec(World world) { return definitions(world).finish(); }

    private static Builder definitions(World world) {
        var b=new Builder(Territory018.spec(switch(world.family()) {
            case "unary" -> "arithmetic";
            case "sequence" -> "lists";
            case "tree" -> "trees";
            default -> throw new IllegalArgumentException("Unknown recursive definition family");
        }));
        var a="stratA";var c="stratC";var m="stratB";
        var focus=b.base.focus();
        int[] offsets={world.a(),world.b(),focus==Sort.U?world.a()*world.b():world.a()+world.b()};
        var names=List.of(a,m,c);
        for(int i=0;i<names.size();i++) {
            if(focus==Sort.U) b.scale(names.get(i),offsets[i]);
            else {
                b.map(names.get(i),focus,offsets[i]);
                if(focus==Sort.Tree) b.map("seq"+names.get(i),Sort.Seq,offsets[i]);
            }
        }
        return b;
    }

    private static Material material(World world) {
        var b=definitions(world);
        var x=t("x0");var y=t("x1");
        var a="stratA";var c="stratC";var m="stratB";
        var focus=b.base.focus();
        var problems=new ArrayList<Problem>();
        var tools=new ArrayList<Oracle>();
        var fuse=goal(List.of(focus),t(a,t(m,x)),t(c,x));
        problems.add(new Problem(world,0,"recursive-composition",fuse));
        prove(tools,"oracleFusion",fuse,null);
        if(focus==Sort.U) {
            var linear=goal(List.of(Sort.U,Sort.U),t(a,t("plus",x,y)),t("plus",t(a,x),t(a,y)));
            problems.add(new Problem(world,1,"parameter-induction",linear));
            prove(tools,"oracleDistrib",linear,null);
            var zero=t("U.z");
            prove(tools,"oracleRightZero",goal(List.of(Sort.U),t("plus",x,zero),x),null);
            prove(tools,"oracleRightSucc",goal(List.of(Sort.U,Sort.U),t("plus",x,t("U.s",y)),t("U.s",t("plus",x,y))),null);
            prove(tools,"oracleComm",goal(List.of(Sort.U,Sort.U),t("plus",x,y),t("plus",y,x)),null);
            var advanced=goal(List.of(Sort.U,Sort.U),t(a,t("plus",y,t(m,x))),t("plus",t(c,x),t(a,y)));
            problems.add(new Problem(world,2,"multi-stage-auxiliary",advanced));
            prove(tools,"oracleTarget",advanced, "fun x0 x1 => Eq.trans (oracleDistrib x1 (stratB x0)) (Eq.trans (congrArg (plus (stratA x1)) (oracleFusion x0)) (oracleComm (stratA x1) (stratC x0)))");
        } else {
            var seqA=focus==Sort.Seq?a:"seq"+a;
            var seqC=focus==Sort.Seq?c:"seq"+c;
            for(var name:List.of(seqA,seqC)) {
                var cat=goal(List.of(Sort.Seq,Sort.Seq),t(name,t("cat",x,y)),t("cat",t(name,x),t(name,y)));
                prove(tools,"oracleCat"+name,cat,null);
                if(focus==Sort.Seq&&name.equals(seqA)) problems.add(new Problem(world,1,"parameter-induction",cat));
            }
            var rev=goal(List.of(Sort.Seq),t("rev",t(seqC,x)),t(seqC,t("rev",x)));
            prove(tools,"oracleReverse",rev,null);
            if(focus==Sort.Tree) for(var name:List.of(a,c)) {
                var flat=goal(List.of(Sort.Tree),t("flatten",t(name,x)),t("seq"+name,t("flatten",x)));
                prove(tools,"oracleFlat"+name,flat,null);
                if(name.equals(a)) problems.add(new Problem(world,1,"interdependent-recursions",flat));
            }
            var inner=t(a,t(m,x));var wrapped=focus==Sort.Tree?t("flatten",inner):inner;
            var origin=focus==Sort.Tree?t("flatten",x):x;
            var last=goal(List.of(focus),t("rev",wrapped),t(seqC,t("rev",origin)));
            problems.add(new Problem(world,2,"multi-stage-auxiliary",last));
            prove(tools,"oracleTarget",last,focus==Sort.Tree
                ?"fun x0 => Eq.trans (congrArg (fun z => rev (flatten z)) (oracleFusion x0)) (Eq.trans (congrArg rev (oracleFlatstratC x0)) (oracleReverse (flatten x0)))"
                :"fun x0 => Eq.trans (congrArg rev (oracleFusion x0)) (oracleReverse x0)");
        }
        return new Material(b.finish(),List.copyOf(problems),List.copyOf(tools));
    }

    private static Goal goal(List<Sort> scope,Term a,Term b) { return new Goal(scope,null,List.of(),new Eq(a,b)); }
    private static void prove(List<Oracle> out,String name,Goal goal,String plan) {
        out.add(new Oracle(name,goal,plan));
    }

    private static List<Declaration> certificates(Material p) throws Exception {
        var reductions=new ArrayList<StrategyOracle023.Rewrite>();
        var declarations=new ArrayList<Declaration>();
        for(int i=0;i<p.spec().rules().size();i++) {
            var rule=p.spec().rules().get(i);
            reductions.add(StrategyOracle023.rule("compute"+i,rule.lhs(),rule.rhs()));
        }
        for(var item:p.oracle()) {
            String proof=item.composite()==null?StrategyOracle023.induction(p.spec(),item.goal(),reductions):item.composite();
            declarations.add(new Declaration("Genesis."+item.name(),"theorem",
                "theorem "+item.name()+" : "+item.goal().lean()+" := "+proof,null));
            if(!item.name().equals("oracleComm")) reductions.add(StrategyOracle023.rule(item.name(),item.goal()));
        }
        return declarations;
    }

    private static final class Builder {
        final Spec base;
        final List<Op> ops;
        final List<Rule> rules;
        final List<Declaration> declarations;
        Builder(Spec spec) {
            base=spec;ops=new ArrayList<>(spec.ops());rules=new ArrayList<>(spec.rules());declarations=new ArrayList<>(spec.basis());
        }
        void scale(String name,int n) {
            var z=t("U.z");var p=t("$p");
            add(name,Sort.U,"fun x => U.rec U.z (fun _ r => "+ProofFirst021.s(n,t("r")).lean()+") x",
                List.of(new Rule(t(name,z),z),new Rule(t(name,t("U.s",p)),ProofFirst021.s(n,t(name,p)))));
        }
        void map(String name,Sort sort,int n) {
            var h=t("$h");var p=t("$p");var q=t("$q");
            var label=ProofFirst021.s(n,h);
            var body=ProofFirst021.s(n,t("h")).lean();
            if(sort==Sort.Seq) {
                var nil=t("Seq.nil");
                add(name,sort,"fun x => Seq.rec Seq.nil (fun h _ p => Seq.cons "+body+" p) x",
                    List.of(new Rule(t(name,nil),nil),
                        new Rule(t(name,t("Seq.cons",h,p)),t("Seq.cons",label,t(name,p)))));
            } else {
                add(name,sort,"fun x => Tree.rec (fun h => Tree.leaf "+body+") (fun _ _ p q => Tree.fork p q) x",
                    List.of(new Rule(t(name,t("Tree.leaf",h)),t("Tree.leaf",label)),
                        new Rule(t(name,t("Tree.fork",p,q)),t("Tree.fork",t(name,p),t(name,q)))));
            }
        }
        void add(String name,Sort s,String body,List<Rule> cases) {
            ops.add(new Op(name,s,List.of(s),false));
            declarations.add(new Declaration("Genesis."+name,"definition","noncomputable def "+name+" : "+s+" → "+s+" := "+body,null));
            for(var r:cases) {
                var sorts=new LinkedHashMap<String,Sort>();
                vars(r.lhs(),s,sorts);
                var scope=new LinkedHashMap<String,Term>();
                sorts.keySet().forEach(v->scope.put(v,t("x"+scope.size())));
                String tag="compute"+rules.size();
                var eq=new Eq(substitute(r.lhs(),scope),substitute(r.rhs(),scope));
                declarations.add(new Declaration("Genesis."+tag,"theorem","theorem "+tag+" "+variables(List.copyOf(sorts.values()))+
                    " : "+eq.lean()+" := rfl",null));
                rules.add(r);
            }
        }
        void vars(Term t,Sort s,Map<String,Sort> out) {
            if(t.name().startsWith("$")) { out.putIfAbsent(t.name(),s);return; }
            var op=ops.stream().filter(o->o.name().equals(t.name())).findFirst().orElseThrow();
            for(int i=0;i<t.args().size();i++) vars(t.args().get(i),op.in().get(i),out);
        }
        Spec finish() {return new Spec(base.name(),base.focus(),List.copyOf(ops),List.copyOf(declarations),List.copyOf(rules));}
    }
}
