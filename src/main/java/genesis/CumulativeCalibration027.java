package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;

/** Fail-closed feasibility checks for the v0.27 calibration docket. No access to historical or final targets. */
public final class CumulativeCalibration027 {
    private static final int WALL = 12_800;
    private static final Path PROTOCOL = Path.of("V027_PROSPECTIVE_REGISTRATION.md");
    private static final Path CALIBRATION = Path.of("V027_CALIBRATION_REGISTRATION.md");
    private static final List<String> FAMILIES = List.of(
        "unary", "list-fold", "tree-fold", "list-fold", "tree-map", "unary");
    private static final List<String> MECHANISMS = List.of("recursive", "transport", "construction");
    record Entry(int seed, String family, String mechanism, List<Goal> goals, List<String> slots,
                 String programDigest, String structuralClass) {}
    record Probe(String name, int work, boolean admitted, int pending, LeanVerifier.Outcome audit) {}
    record Target(int program, String family, Spec spec, Goal goal) {}
    record Trial(int seed, String family, String algorithm, String target, String status, int work,
                 long wallNanos, long verificationNanos, List<String> audits) {}
    record Score(int cap, String algorithm, int proved, int eligible, double rate, double medianVerificationFraction,
                 List<Trial> trials) {}
    record SearchNode(State state,int depth) {}

    public static void main(String[] args) throws Exception {
        if(args.length!=3) throw new IllegalArgumentException("Expected a fresh run path and both frozen registrations");
        Factory012.check(PROTOCOL,args[1]);
        Factory012.check(CALIBRATION,args[2]);
        Path run=Files.createDirectory(Path.of(args[0]));
        var programs=new ArrayList<ProofFirst021.Program>();
        var roster=new ArrayList<Entry>();
        for(int i=0;i<FAMILIES.size();i++) {
            var world=world(i);
            var program=program(i);
            programs.add(program);
            roster.add(new Entry(world.seed(),world.family(),mechanism(i),program.recipes().stream().map(ProofFirst021.Recipe::goal).toList(),
                program.recipes().stream().map(ProofFirst021.Recipe::mechanism).toList(),
                Experiment.digest(program.spec().basis().toString()),structuralClass(program.spec())));
        }
        Storage015.commit(run.resolve("calibration-commitment.json"),roster);
        Storage015.commit(run.resolve("registration.json"),Map.of("protocol",args[1],"calibration",args[2],
            "roster",Curriculum.sha(run.resolve("calibration-commitment.json"))));
        var verifier=ObservationStudy.verifier();
        var probes=probes(Files.createDirectory(run.resolve("engineering")),verifier);
        Storage015.commit(run.resolve("engineering.json"),probes);
        boolean transitions=probes.get(1).work()<=1 && probes.get(2).pending()==2 &&
            probes.subList(3,6).stream().allMatch(p->p.audit().decision().status()==LeanVerifier.Status.VERIFIED);
        if(!transitions) {
            close(run,"ENGINEERING",List.of("Bounded scoped proof and audit probes did not pass"),0);
            return;
        }

        var issues=new ArrayList<String>();
        if(roster.stream().map(Entry::structuralClass).distinct().count()!=roster.size())
            issues.add("Repeated definition structures after numeric chains are erased");
        var targets=new ArrayList<List<Target>>();
        var feasibility=Files.createDirectory(run.resolve("isolated-feasibility"));
        for(int i=0;i<programs.size();i++) {
            var panel=certify(i,programs.get(i),Files.createDirectory(feasibility.resolve("p"+i)),verifier);
            int index=i;
            var applicable=panel.stream().anyMatch(t->eligible(t.goal(),mechanism(index)));
            if(panel.size()<2||!applicable) issues.add(roster.get(i).seed()+": insufficient eligible calibration coverage for "+mechanism(i));
            targets.add(panel);
        }
        if(!issues.isEmpty()) {
            close(run,"CALIBRATION_ENROLLMENT",issues,0);
            return;
        }

        var controls=Files.createDirectory(run.resolve("calibration-controls"));
        var tuning=targets.subList(0,3).stream().flatMap(List::stream).toList();
        var confirmation=targets.subList(3,6).stream().flatMap(List::stream).toList();
        int attempts=0;
        Score chosen=null;
        for(int cap:List.of(3200,6400,12800)) {
            var alternatives=new ArrayList<Score>();
            for(String algorithm:List.of("direct-first","state-first")) {
                var score=score(controls,algorithm,cap,tuning,verifier);
                alternatives.add(score);
                attempts+=score.eligible();
            }
            var strongest=alternatives.stream().max(java.util.Comparator.comparingInt(Score::proved)
                .thenComparingDouble(s -> -s.medianVerificationFraction())).orElseThrow();
            if(headroom(strongest)) {
                chosen=strongest;
                break;
            }
        }
        if(chosen==null) {
            close(run,"CALIBRATION_TUNING",List.of("No registered allowance gave the strongest calibrated control intermediate coverage and admissible median verification time"),attempts);
            return;
        }
        Storage015.commit(run.resolve("selected-control.json"),Map.of("cap",chosen.cap(),"algorithm",chosen.algorithm()));
        var check=score(controls,chosen.algorithm(),chosen.cap(),confirmation,verifier);
        attempts+=check.eligible();
        var tuningResult=chosen;
        boolean familyHeadroom=MECHANISMS.stream().allMatch(family -> {
            var subset=java.util.stream.Stream.concat(tuningResult.trials().stream(),check.trials().stream())
                .filter(row->row.family().equals(family)).toList();
            return subset.stream().anyMatch(row->row.status().equals("VERIFIED")) &&
                subset.stream().anyMatch(row->!row.status().equals("VERIFIED"));
        });
        if(!headroom(check)||!familyHeadroom) {
            close(run,"CALIBRATION_CONFIRMATION",List.of("Frozen control failed overall or family-level calibration headroom"),attempts);
            return;
        }
        Storage015.commit(run.resolve("calibration-gate.json"),Map.of("qualified",true,"stage","CALIBRATION_CONFIRMED",
            "coverageRuns",attempts,"prospectiveOpened",false,"trainingOpened",false));
    }

    private static boolean headroom(Score result) {
        return result.rate()>=0.25&&result.rate()<=0.70&&result.medianVerificationFraction()<=0.25;
    }

    private static void close(Path run,String stage,List<String> issues,int attempts) throws Exception {
        Storage015.commit(run.resolve("calibration-gate.json"),Map.of("qualified",false,"stage",stage,
            "issues",issues,"coverageRuns",attempts,"prospectiveOpened",false,"trainingOpened",false));
        System.out.printf("%s closed with %d attempts. %s%n",stage,attempts,issues);
    }

    private static ProofFirst021.Program program(int index) {
        if(index!=5) return ProofFirst021.make(world(index));
        var w=world(index);
        var base=StrategyProblems023.spec(new StrategyProblems023.World(w.split(),"unary",w.seed(),w.a(),w.b()));
        var declarations=new ArrayList<>(base.basis());
        declarations.addAll(Territory018.spec("logic").basis().stream().filter(d->d.name().equals("Genesis.WU")).toList());
        var spec=new Spec(base.name(),base.focus(),base.ops(),declarations,base.rules());
        // Forward certificates from the independently generated unary scaling rule.
        var recipes=new ArrayList<ProofFirst021.Recipe>();
        for(int steps:List.of(1,2,3)) {
            var x=t("x0");
            var witness=ProofFirst021.s(steps,x);
            var rhs=ProofFirst021.s(w.a()*steps,t("stratA",x));
            var equation=new Eq(t("stratA",t("w")),rhs);
            recipes.add(new ProofFirst021.Recipe("iterate-computation",
                new Goal(List.of(Sort.U),Sort.U,List.of(),equation),witness,null,"WITNESS"));
        }
        return new ProofFirst021.Program(spec,recipes);
    }

    private static List<Target> certify(int index,ProofFirst021.Program p,Path root,LeanVerifier verifier) throws Exception {
        var goals=new ArrayList<Target>();
        var sources=new ArrayList<Induction019.Fact>();
        var custody=new ArrayList<Map<String,Object>>();
        for(var recipe:p.recipes()) {
            var path=Files.createDirectory(root.resolve("case-"+custody.size()));
            var recipeContext=recipe.first().startsWith("LIBRARY")?sources:List.<Induction019.Fact>of();
            var env=new AgentEnvironment021(p.spec(),recipe.goal(),recipeContext);
            if(!replay(recipe,env)) {
                custody.add(Map.of("status","UNRESOLVED_FEASIBILITY","goal",recipe.goal()));
                continue;
            }
            var declarations=new ArrayList<>(p.spec().basis());
            declarations.addAll(recipeContext.stream().map(Induction019.Fact::declaration).toList());
            String name="certificate"+custody.size();
            String term="theorem "+name+" : "+recipe.goal().lean()+" := "+env.certificate();
            var audit=submit(path.resolve("native"),declarations,name,term,verifier,WALL);
            custody.add(Map.of("goal",recipe.goal(),"receipt",audit));
            if(audit.decision().status()!=LeanVerifier.Status.VERIFIED) continue;
            if(custody.size()==1)
                sources.add(new Induction019.Fact("Genesis."+name,recipe.goal(),
                    new LeanVerifier.Declaration("Genesis."+name,"theorem",term,audit.decision()),
                    path.resolve("native/Candidate.lean").toString(),audit.sourceSha256()));
            if(goals.stream().noneMatch(t->t.goal().key().equals(recipe.goal().key())))
                goals.add(new Target(world(index).seed(),mechanism(index),p.spec(),recipe.goal()));
        }
        Storage015.commit(root.resolve("custody.json"),custody);
        return List.copyOf(goals);
    }

    private static boolean replay(ProofFirst021.Recipe recipe,AgentEnvironment021 env) throws Exception {
        Action first=switch(recipe.first()) {
            case "INDUCT" -> Action.simple(Kind.INDUCT,0);
            case "GENERALIZE" -> Action.simple(Kind.GENERALIZE,0);
            case "BRIDGE" -> new Action(Kind.BRIDGE,0,recipe.bridge(),null);
            case "WITNESS","LIBRARY_WITNESS" -> new Action(Kind.WITNESS,0,recipe.witness(),null);
            case "LIBRARY_THEOREM" -> Action.simple(Kind.THEOREM,0);
            default -> throw new IllegalArgumentException(recipe.first());
        };
        if(!env.stepBounded(first,4096).admitted()) return false;
        int n=0;
        while(env.focus()!=null&&n<16&&env.observe().work()<4096) {
            int remaining=4096-env.observe().work();
            if(recipe.first().equals("BRIDGE")) {
                if(!env.stepBounded(Action.simple(Kind.THEOREM,n++),remaining).admitted()) return false;
                continue;
            }
            n++;
            if(env.stepBounded(Action.simple(Kind.NORMALIZE,0),remaining).admitted()) continue;
            var target=env.focus();
            int slot=-1;
            for(int i=0;i<target.scope().size();i++) {
                var b=target.scope().get(i);
                if(b.sort()==Sort.U&&(target.equation().left().contains(b.name())||target.equation().right().contains(b.name()))) {
                    slot=i;
                    break;
                }
            }
            if(slot<0||!env.stepBounded(Action.simple(Kind.INDUCT,slot),remaining).admitted()) return false;
        }
        return env.focus()==null;
    }

    private static Score score(Path root,String algorithm,int cap,List<Target> targets,LeanVerifier verifier) throws Exception {
        var dir=Files.createDirectory(root.resolve(algorithm+"-"+cap+"-"+targets.getFirst().program()));
        var rows=new ArrayList<Trial>();
        for(int i=0;i<targets.size();i++) rows.add(trial(dir.resolve("target-"+i),algorithm,cap,targets.get(i),verifier));
        var times=rows.stream().filter(r->r.status().equals("VERIFIED")).mapToLong(Trial::verificationNanos).sorted().toArray();
        int proved=times.length;
        double median=proved==0?1:((double)times[proved/2]+times[(proved-1)/2])/2/(cap*1_000_000L);
        var score=new Score(cap,algorithm,proved,targets.size(),(double)proved/targets.size(),median,rows);
        Storage015.commit(dir.resolve("score.json"),score);
        System.out.printf("%s %d ms: %d/%d verified. Median verification fraction %.3f%n",algorithm,cap,proved,targets.size(),median);
        return score;
    }

    private static Trial trial(Path dir,String algorithm,int cap,Target input,LeanVerifier verifier) throws Exception {
        Files.createDirectory(dir);
        long start=System.nanoTime();
        long deadline=start+cap*1_000_000L;
        var audits=new ArrayList<String>();
        var directFirst=algorithm.equals("direct-first");
        var direct=directFirst?LandmarkProof024.proveBounded(dir.resolve("direct"),input.spec(),input.goal(),
            List.of(),verifier,Math.min(deadline,start+cap*500_000L),2048):null;
        var result=direct!=null&&direct.fact()!=null?null:interactive(dir,input,verifier,
            directFirst?deadline:Math.min(deadline,start+cap*500_000L),directFirst?4096-directCost(direct):2048);
        if(!directFirst&&result.fact()==null&&System.nanoTime()<deadline)
            direct=LandmarkProof024.proveBounded(dir.resolve("direct"),input.spec(),input.goal(),
                List.of(),verifier,deadline,4096-result.work());
        boolean verified=(direct!=null&&direct.fact()!=null)||(result!=null&&result.fact()!=null);
        int work=directCost(direct)+(result==null?0:result.work());
        if(work>4096) throw new IllegalStateException("Work allowance exceeded");
        if(direct!=null&&direct.source()!=null) audits.add(direct.source());
        if(result!=null) audits.addAll(result.certificates());
        long end=System.nanoTime();
        String status=end>deadline?"RESOURCE_CENSORED":verified?"VERIFIED":work==4096?"RESOURCE_CENSORED":"UNRESOLVED";
        long verification=(direct==null?0:direct.verificationNanos())+(result==null?0:result.verificationNanos());
        var row=new Trial(input.program(),input.family(),algorithm,input.goal().lean(),status,work,end-start,verification,audits);
        Storage015.commit(dir.resolve("trial.json"),row);
        return row;
    }

    private record Search(int work,LeanVerifier.Outcome fact,long verificationNanos,List<String> certificates) {}

    private static int directCost(LandmarkProof024.Attempt direct) {
        return direct==null?0:direct.ruleTests()+direct.expanded()+direct.inductions();
    }

    private static Search interactive(Path path,Target t,LeanVerifier verifier,long deadline,int cap) throws Exception {
        var env=new AgentEnvironment021(t.spec(),t.goal(),List.of());
        var queue=new ArrayDeque<SearchNode>();
        queue.add(new SearchNode(env.checkpoint(),0));
        var seen=new HashSet<String>();
        var audits=new ArrayList<String>();
        int work=0;
        long verification=0;
        while(!queue.isEmpty()&&work<cap&&System.nanoTime()<deadline) {
            var node=queue.remove();
            work++;
            if(node.depth()>=12||!seen.add(node.state().pending().toString())) continue;
            env.restore(node.state());
            for(var action:actions(env)) {
                if(work>=cap||System.nanoTime()>=deadline) break;
                env.restore(node.state());
                var transition=env.stepBounded(action,cap-work);
                work+=transition.work();
                if(!transition.admitted()) continue;
                if(!transition.complete()) {
                    queue.add(new SearchNode(env.checkpoint(),node.depth()+1));
                    continue;
                }
                long start=System.nanoTime();
                long ms=(deadline-start)/1_000_000;
                if(ms<1) break;
                Path terminal=path.resolve("terminal-"+audits.size());
                var basis=env.spec().basis();
                var audit=submit(terminal,basis,"calibrationResult",
                    "theorem calibrationResult : "+t.goal().lean()+" := "+env.certificate(),verifier,ms);
                verification+=System.nanoTime()-start;
                audits.add(terminal.resolve("Candidate.lean").toString());
                if(audit.decision().status()==LeanVerifier.Status.VERIFIED&&System.nanoTime()<=deadline)
                    return new Search(work,audit,verification,audits);
            }
        }
        return new Search(work,null,verification,audits);
    }

    private static List<Action> actions(AgentEnvironment021 env) {
        var result=new LinkedHashSet<Action>();
        var goal=env.focus();
        if(goal.witness()!=null) {
            result.addAll(AgentSearch021.symbolic(env));
            return List.copyOf(result);
        }
        for(var legal:env.legalActions())
            if(legal.kind()==Kind.THEOREM)
                legal.slots().forEach(slot->result.add(Action.simple(Kind.THEOREM,slot)));
        for(var premise:goal.hypotheses()) {
            var e=premise.conclusion();
            if(e.left().equals(goal.equation().left())) result.add(new Action(Kind.BRIDGE,0,e.right(),null));
            if(e.right().equals(goal.equation().left())) result.add(new Action(Kind.BRIDGE,0,e.left(),null));
        }
        result.add(Action.simple(Kind.NORMALIZE,0));
        for(var legal:env.legalActions())
            if(legal.kind()==Kind.INDUCT||legal.kind()==Kind.GENERALIZE)
                legal.slots().forEach(slot->result.add(Action.simple(legal.kind(),slot)));
        return List.copyOf(result);
    }

    private static String mechanism(int i) { return MECHANISMS.get(i%MECHANISMS.size()); }

    private static ProofFirst021.World world(int i) {
        return ProofFirst021.world("v027-calibration",FAMILIES.get(i),270011+i);
    }

    private static boolean eligible(Goal g,String mechanism) {
        return switch(mechanism) {
            case "recursive" -> g.witness()==null&&g.premises().isEmpty();
            case "transport" -> g.premises().size()>=2;
            case "construction" -> g.witness()!=null;
            default -> throw new IllegalArgumentException(mechanism);
        };
    }

    private static String structuralClass(Spec spec) {
        return Experiment.digest(spec.focus()+"/"+spec.ops()+"/"+spec.rules().stream()
            .map(r->shape(r.lhs())+"="+shape(r.rhs())).toList());
    }

    private static String shape(Term t) {
        if(t.name().equals("U.s")) {
            while(t.name().equals("U.s")) t=t.args().getFirst();
            return "successor-chain("+shape(t)+")";
        }
        return t.name()+"/"+t.args().stream().map(CumulativeCalibration027::shape).toList();
    }

    private static List<Probe> probes(Path path,LeanVerifier verifier) throws Exception {
        var first=ProofFirst021.make(world(0));
        var spec=first.spec();
        var z=t("U.z");
        var probeRule=spec.rules().stream().filter(r->r.lhs().name().equals("frontA")&&r.lhs().args().equals(List.of(z)))
            .findFirst().orElseThrow();
        var normalize=Action.simple(Kind.NORMALIZE,0);
        var small=new AgentEnvironment021(spec,new Goal(List.of(),null,List.of(),new Eq(probeRule.lhs(),probeRule.rhs())),List.of());
        var checkpoint=small.checkpoint();
        var old=small.step(normalize);
        small.restore(checkpoint);
        var capped=small.stepBounded(normalize,1);

        var transport=ProofFirst021.make(world(1));
        var recipe=transport.recipes().stream().filter(r->r.first().equals("BRIDGE")).findFirst().orElseThrow();
        var env=new AgentEnvironment021(transport.spec(),recipe.goal(),List.of());
        var bridge=env.stepBounded(new Action(Kind.BRIDGE,0,recipe.bridge(),null),1);
        var bridgeProbe=probe("bridge",bridge,env,null);
        require(env.stepBounded(Action.simple(Kind.THEOREM,0),1));
        var finish=env.stepBounded(Action.simple(Kind.THEOREM,1),1);
        require(finish);
        var transportProof=probe("scoped-transport",finish,env,verify(path.resolve("transport"),env,verifier));

        var scaling=program(5);
        var witnessRecipe=scaling.recipes().getFirst();
        var constructive=new AgentEnvironment021(scaling.spec(),witnessRecipe.goal(),List.of());
        require(constructive.stepBounded(new Action(Kind.WITNESS,0,witnessRecipe.witness(),null),1));
        var witnessMove=constructive.stepBounded(normalize,4095);
        require(witnessMove);
        var witnessProof=probe("constructed-witness",witnessMove,constructive,verify(path.resolve("witness"),constructive,verifier));
        var recursive=new AgentEnvironment021(spec,first.recipes().getFirst().goal(),List.of());
        var recursiveProof=finishByInduction(path.resolve("recursive"),recursive,verifier);
        return List.of(new Probe("historical-normalize",old.work(),old.admitted(),0,null),
            new Probe("bounded-normalize",capped.work(),capped.admitted(),small.observe().pending().size(),null),
            bridgeProbe,transportProof,witnessProof,recursiveProof);
    }

    private static Probe finishByInduction(Path path,AgentEnvironment021 env,LeanVerifier verifier) throws Exception {
        // This is a feasibility certificate from the calibration recipe, never a search input.
        var transition=env.stepBounded(Action.simple(Kind.INDUCT,0),1);
        require(transition);
        int work=transition.work();
        for(int i=0;i<8&&env.focus()!=null;i++) {
            transition=env.stepBounded(Action.simple(Kind.NORMALIZE,0),4096-work);
            require(transition);
            work+=transition.work();
        }
        if(env.focus()!=null) throw new IllegalStateException("Inductive fixture incomplete");
        return new Probe(path.getFileName().toString(),work,true,0,verify(path,env,verifier));
    }

    private static void require(Transition transition) {
        if(!transition.admitted()) throw new IllegalStateException("Fixture transition failed: "+transition.outcome());
    }

    private static Probe probe(String name,Transition transition,AgentEnvironment021 env,LeanVerifier.Outcome audit) {
        return new Probe(name,transition.work(),transition.admitted(),env.observe().pending().size(),audit);
    }

    private static LeanVerifier.Outcome verify(Path path,AgentEnvironment021 env,LeanVerifier verifier) throws Exception {
        if(env.focus()!=null) throw new IllegalArgumentException("Cannot verify unclosed obligations");
        var basis=env.spec().basis();
        return submit(path,basis,"fixture","theorem fixture : "+env.observe().original().lean()+" := "+env.certificate(),verifier,WALL);
    }

    private static LeanVerifier.Outcome submit(Path path,List<LeanVerifier.Declaration> basis,String name,String source,
                                                LeanVerifier verifier,long millis) throws Exception {
        var result=verifier.verify(path,basis.stream().map(LeanVerifier.Declaration::source).toList(),
            basis.stream().map(LeanVerifier.Declaration::name).toList(),"Genesis."+name,"theorem",source,millis);
        Storage015.commit(path.resolve("outcome.json"),result);
        return result;
    }

    private CumulativeCalibration027() {}
}
