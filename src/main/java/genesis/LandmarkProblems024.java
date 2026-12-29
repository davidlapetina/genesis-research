package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import static genesis.Territory018.*;
import static genesis.LeanVerifier.Declaration;

/** Prospective proof-backed targets. Only the feasibility stage constructs teacher declarations. */
final class LandmarkProblems024 {
    record Problem(StrategyProblems023.World world,int horizon,Goal goal,int referenceLandmarks,boolean alternative) {
        String id() { return world.id()+"-h"+horizon; }
    }
    private record Example(Problem p,String proof,String alternative) {}

    static void prepare(Path root) throws Exception {
        var seen=new HashSet<String>();
        for(var role:List.of("source","calibration","assessment"))
            for(var p:StrategyProblems023.read(Path.of("runs/v023-strategies"),role))
                seen.add(digest(StrategyProblems023.spec(p.world())));
        var panels=new ArrayList<StrategyProblems023.World>();
        var recipes=new ArrayList<StrategyProblems023.World>();
        for(var family:List.of("sequence","tree")) {
            enroll(family,"prospective",241001,4,seen,panels);
            enroll(family,"reserve",242001,2,seen,recipes);
        }
        Study017.commitOrCompare(root.resolve("prospective-commitment.json"),panels);
        Study017.commitOrCompare(root.resolve("reserve-commitment.json"),recipes);
        var verifier=ObservationStudy.verifier();
        var out=Files.createDirectories(root.resolve("prospective-feasibility"));
        var result=new ArrayList<Problem>();
        try(var workers=Executors.newFixedThreadPool(3)) {
            var pending=new ArrayList<java.util.concurrent.Future<List<Problem>>>();
            for(var world:panels) pending.add(workers.submit(()->qualify(world,out,verifier)));
            for(var item:pending) result.addAll(item.get());
        }
        Study017.commitOrCompare(root.resolve("prospective.json"),result);
        Study017.commitOrCompare(root.resolve("prospective-hashes.json"),Map.of("protocol",Curriculum.sha(Path.of("V024_PROSPECTIVE_REGISTRATION.md")),
            "targets",Curriculum.sha(root.resolve("prospective.json")),"reserveCommitment",Curriculum.sha(root.resolve("reserve-commitment.json"))));
        System.out.printf("Prospective qualification: %d Lean-certified targets, %d independent definitions%n",result.size(),panels.size());
    }

    private static void enroll(String family,String role,int start,int count,HashSet<String> seen,List<StrategyProblems023.World> target) {
        for(int seed=start,found=0;found<count;seed++) {
            var rng=new java.util.Random(524287L*seed+family.hashCode());
            int a=1+rng.nextInt(8),b=1+rng.nextInt(8);
            var world=new StrategyProblems023.World(role,family,seed,a,b);
            if(!seen.add(digest(StrategyProblems023.spec(world)))) continue;
            target.add(world);found++;
        }
    }

    static List<Problem> read(Path root) throws Exception {
        var file=root.resolve("prospective.json");
        Factory012.check(file,Study017.read(root.resolve("prospective-hashes.json")).required("targets").asText());
        return List.of(JsonFiles.JSON.readValue(file.toFile(),Problem[].class));
    }

    private static String digest(Spec spec) {
        return Experiment.digest(spec.basis().stream().map(Declaration::source).reduce("",String::concat));
    }

    private static List<Problem> qualify(StrategyProblems023.World world,Path path,LeanVerifier verifier) throws Exception {
        var spec=StrategyProblems023.spec(world);
        var scope=List.of(spec.focus());
        var x=t("x0");var y=t("x1");
        var nested=t("stratA",t("stratB",x));
        var fused=t("stratC",x);
        var assembly=new Feasibility(spec);
        assembly.induce("fusion",goal(scope,nested,fused));
        boolean tree=spec.focus()==Sort.Tree;
        String wrapper=tree?"mirror":"rev";
        var first=goal(scope,t(wrapper,nested),t(wrapper,fused));
        var example1=new Example(new Problem(world,1,first,1,false),"fun x0 => congrArg "+wrapper+" (fusion x0)",null);
        Example example2,example3;
        if(!tree) {
            for(String suffix:List.of("A","B","C")) assembly.induce("combine"+suffix,distribution("strat"+suffix));
            var arg=t("cat",x,y);
            var second=goal(List.of(Sort.Seq,Sort.Seq),t("stratA",t("stratB",arg)),t("cat",fused,t("stratC",y)));
            example2=new Example(new Problem(world,2,second,2,true),
                "fun x0 x1 => Eq.trans (fusion (cat x0 x1)) (combineC x0 x1)",
                "fun x0 x1 => Eq.trans (congrArg stratA (combineB x0 x1)) (Eq.trans (combineA (stratB x0) (stratB x1)) "+
                "(Eq.trans (congrArg (fun z => cat z (stratA (stratB x1))) (fusion x0)) (congrArg (cat (stratC x0)) (fusion x1))))");
            assembly.induce("reverseC",goal(scope,t("rev",fused),t("stratC",t("rev",x))));
            var third=goal(List.of(Sort.Seq,Sort.Seq),t("rev",t("stratA",t("stratB",arg))),t("stratC",t("rev",arg)));
            example3=new Example(new Problem(world,3,third,3,false),
                "fun x0 x1 => Eq.trans (congrArg rev (fusion (cat x0 x1))) (reverseC (cat x0 x1))",null);
        } else {
            for(String suffix:List.of("A","B","C")) {
                String op="strat"+suffix;
                assembly.induce("reflect"+suffix,goal(scope,t("mirror",t(op,x)),t(op,t("mirror",x))));
            }
            var second=goal(scope,t("mirror",nested),t("stratC",t("mirror",x)));
            example2=new Example(new Problem(world,2,second,2,true),
                "fun x0 => Eq.trans (congrArg mirror (fusion x0)) (reflectC x0)",
                "fun x0 => Eq.trans (reflectA (stratB x0)) (Eq.trans (congrArg stratA (reflectB x0)) (fusion (mirror x0)))");
            assembly.induce("combineC",distribution("seqstratC"));
            assembly.induce("flattenC",goal(scope,t("flatten",fused),t("seqstratC",t("flatten",x))));
            assembly.induce("reverseC",goal(List.of(Sort.Seq),t("rev",t("seqstratC",x)),t("seqstratC",t("rev",x))));
            var third=goal(scope,t("rev",t("flatten",t("stratA",t("stratB",t("mirror",x))))),
                t("seqstratC",t("rev",t("flatten",t("mirror",x)))));
            example3=new Example(new Problem(world,3,third,4,false),
                "fun x0 => Eq.trans (congrArg (fun z => rev (flatten z)) (fusion (mirror x0))) "+
                "(Eq.trans (congrArg rev (flattenC (mirror x0))) (reverseC (flatten (mirror x0))))",null);
        }
        var entries=List.of(example1,example2,example3);
        for(var e:entries) {
            assembly.add("qualifiedH"+e.p().horizon(),e.p().goal(),e.proof());
            if(e.alternative()!=null) assembly.add("alternativeH"+e.p().horizon(),e.p().goal(),e.alternative());
        }
        Native015.check(verifier,path.resolve(world.id()),assembly.declarations,List.of(),8000);
        return entries.stream().map(Example::p).toList();
    }

    private static Goal distribution(String f) {
        var a=t("x0");var b=t("x1");
        return goal(List.of(Sort.Seq,Sort.Seq),t(f,t("cat",a,b)),t("cat",t(f,a),t(f,b)));
    }

    private static Goal goal(List<Sort> scope,Term a,Term b) { return new Goal(scope,null,List.of(),new Eq(a,b)); }

    private static final class Feasibility {
        final Spec spec;
        final ArrayList<Declaration> declarations;
        final ArrayList<StrategyOracle023.Rewrite> equations=new ArrayList<>();
        Feasibility(Spec spec) {
            this.spec=spec;this.declarations=new ArrayList<>(spec.basis());
            for(int i=0;i<spec.rules().size();i++) {
                var r=spec.rules().get(i);
                equations.add(StrategyOracle023.rule("compute"+i,r.lhs(),r.rhs()));
            }
        }
        void induce(String name,Goal goal) throws Exception {
            add(name,goal,StrategyOracle023.induction(spec,goal,equations));
            equations.add(StrategyOracle023.rule(name,goal));
        }
        void add(String name,Goal goal,String proof) {
            declarations.add(new Declaration("Genesis."+name,"theorem","theorem "+name+" : "+goal.lean()+" := "+proof,null));
        }
    }
}
