package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Preregistered offline constructive study. UseFor (Kasriel et al., §2) motivates later-use
 * interventions; the outcome here is a checker-approved proof at an explicit search cap. */
public final class Theory08 {
    private static final int CAP=320, EPOCHS=5;
    private static final long MILLIS=4000;
    private static final List<Integer> LOCALS=List.of(100,100);
    private static final ObservationPlan.Generation GENERATION=new ObservationPlan.Generation(
        7,4,3,2,480,12,26000,24,80,900,45000,3,14,4,8,6,56,8,3000);

    record Family(long seed,String role,List<String> lower,List<String> upper) {}
    record Target(String lane,Statement equation,Proposition logical) {}
    record Epoch(List<Target> targets,List<List<Term>> panel,long generationNanos) {}
    record World(Family family,List<TypedStudy.Admission> basis,List<String> operationKeys,List<Epoch> epochs) {}
    record Seal(String engine,String profile,String foundation,String auditor,String lean,Map<Long,String> worlds) {}
    record Receipt(String status,int work,long searchNanos,long nativeNanos,String certificate,
                   LeanVerifier.Outcome audit,ConstructiveSearch.Result result,String equalityMethod,ProofObstacle obstacle) {
        boolean checked() { return status.equals("VERIFIED"); }
    }
    record Replay(String removed,Receipt outcome,long restoreNanos) {}
    record Turn(String key,String lane,Target statement,Receipt trial,Receipt withoutProcedure,Replay withholding,
                TheoryGeneration.Observation empirical,Receipt auxiliary,Receipt afterAuxiliary,long elapsedNanos) {}
    record Entry(int epoch,TheoryGeneration.ConceptCandidate concept,LeanVerifier.Outcome conceptAudit,
                 List<Turn> turns,List<ConstructiveSearch.WitnessPattern> procedures,long extractionNanos,
                 long recoveryNanos,long elapsedNanos) {}
    record Trajectory(long family,String arm,String mode,List<Entry> epochs,long elapsedNanos) {}

    public static void main(String[] args) throws Exception {
        if(args.length<3) throw new IllegalArgumentException("Theory08 prepare OUTPUT PROFILE | run OUTPUT PREPARED SEED ARM MODE");
        switch(args[0]) {
            case "prepare" -> prepare(Path.of(args[1]),Path.of(args[2]));
            case "run" -> run(Path.of(args[1]),Path.of(args[2]),Long.parseLong(args[3]),args[4],args[5]);
            default -> throw new IllegalArgumentException("Unknown theory action");
        }
    }

    private static void prepare(Path output,Path profile) throws Exception {
        var specs=List.of(Curriculum071.read(profile,Family[].class));
        if (specs.size()!=6||specs.stream().map(Family::seed).distinct().count()!=6) throw new IOException("Registration requires six construction families");
        Files.createDirectory(output);
        Files.copy(profile,output.resolve("profile.json"));
        var verifier=ObservationStudy.verifier();
        var hashes=new LinkedHashMap<Long,String>();
        var seen=new HashSet<String>();
        for (var family:specs) {
            var dir=Files.createDirectory(output.resolve(Long.toString(family.seed())));
            var corpus=new Corpus(verifier);
            var basis=new ArrayList<TypedStudy.Admission>();
            admit(dir,corpus,basis,100,ObservationLineage.carrier(family.lower(),U));
            admit(dir,corpus,basis,101,ObservationLineage.carrier(family.upper(),100));
            for(int i=0;i<ObservationLineage.BASE_OPERATIONS;i++) {
                admit(dir,corpus,basis,110+i,ObservationLineage.base(new Context(corpus.concepts()),i,family.seed()));
            }
            admit(dir,corpus,basis,120,ObservationLineage.compose(new Context(corpus.concepts()),0,family.seed()));
            var context=new Context(corpus.concepts());
            var identity=new ResearchIdentity(context);
            var opKeys=context.operations.keySet().stream().map(identity::symbol).toList();
            for(var key:opKeys) if(!seen.add(key)) throw new IOException("Normalized operation ancestry collides across registered families");
            var epochs=new ArrayList<Epoch>();
            var targetsSeen=new HashSet<String>();
            for(int epoch=0;epoch<EPOCHS;epoch++) {
                long start=System.nanoTime(), seed=family.seed()+70991L*epoch;
                var surface=ObservationFrontier.generate("B",context,LOCALS,seed,GENERATION,true);
                JsonFiles.write(dir.resolve("surface-"+epoch+".json"),surface);
                var ordered=new ArrayList<>(surface.candidates());
                java.util.Collections.shuffle(ordered,new Random(seed));
                var goals=new ArrayList<Target>();
                var offers=ordered.stream().filter(c->c.status().startsWith("PLAUSIBLE") && c.nodes()>3&&!c.operations().isEmpty())
                    .filter(c->targetsSeen.add(c.key())).limit(2).toList();
                for(var row:offers) goals.add(new Target("common",row.statement(),null));
                goals.add(new Target("conditional",null,TheoryGeneration.conditional(context,100,seed,epoch%2==0)));
                if(!offers.isEmpty()) {
                    var some=TheoryGeneration.existential(context,offers.getFirst().statement(),seed);
                    goals.add(new Target("witness",null,some));
                    goals.add(new Target("combined",null,new Both(TheoryGeneration.conditional(context,100,seed+1,epoch%2!=0),some)));
                }
                var panel=new ArrayList<>(surface.inputs().discovery());
                panel.addAll(surface.inputs().challenge());
                epochs.add(new Epoch(goals,panel,System.nanoTime()-start));
            }
            var path=dir.resolve("world.json");
            JsonFiles.write(path,new World(family,basis,opKeys,epochs));
            hashes.put(family.seed(),Curriculum.sha(path));
        }
        JsonFiles.write(output.resolve("seal.json"),new Seal(Experiment.engineHash(),Curriculum.sha(profile),
            Curriculum.sha(Path.of("lean/Foundation.lean")),Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")),
            verifier.binaryHash(),hashes));
    }

    private static void run(Path output,Path prepared,long seed,String arm,String mode) throws Exception {
        var verifier=ObservationStudy.verifier();
        var world=sealedWorld(prepared,seed,verifier);
        if(!List.of("A","B","C","D").contains(arm)||!List.of("fixed","autonomous").contains(mode)) throw new IOException("Unregistered arm");
        boolean accumulates=arm.equals("C")||arm.equals("D");
        Files.createDirectory(output);
        var bank=new ArrayList<>(world.basis());
        var retained=new HashMap<ConstructiveSearch.WitnessPattern,Integer>();
        var preferences=new ArrayList<ConstructiveSearch.WitnessPattern>();
        var epochs=new ArrayList<Entry>();
        var seen=new HashSet<String>();
        long trajectory=System.nanoTime();
        for(int epoch=0;epoch<EPOCHS;epoch++) {
            long beginning=System.nanoTime();
            var dir=Files.createDirectory(output.resolve("epoch-"+epoch));
            var corpus=LemmaFeasibility.restore(bank,verifier,dir.resolve("prefix"));
            long recovery=System.nanoTime()-beginning;
            var initial=List.copyOf(bank);
            var planned=world.epochs().get(epoch);
            TheoryGeneration.ConceptCandidate concept=null;
            LeanVerifier.Outcome conceptAudit=null;
            int base=880000+epoch*20;
            var goals=new ArrayList<>(planned.targets());
            if(accumulates) {
                var scope=new Scope(corpus.concepts());
                concept=TheoryGeneration.concept(scope,LOCALS,planned.panel(),seed+epoch);
                if(concept.definition()!=null) {
                    conceptAudit=admit(dir,corpus,bank,base,concept.definition());
                    if(mode.equals("autonomous")&&conceptAudit.decision().status()==LeanVerifier.Status.VERIFIED) {
                        goals.removeIf(g->g.lane().equals("combined"));
                        goals.add(new Target("concept",null,TheoryGeneration.conceptConsequence(base,concept.definition(),new Scope(corpus.concepts()))));
                    }
                }
            }
            var turns=new ArrayList<Turn>();
            long extraction=0;
            for(int i=0;i<goals.size();i++) {
                var target=goals.get(i);
                long start=System.nanoTime();
                var scope=new Scope(corpus.concepts());
                var identity=new ResearchIdentity(scope.typed);
                String key=target.equation()!=null?identity.target(target.equation())
                    :Constructive.key(target.logical(),id->scope.definitions.containsKey(id)
                        ?Constructive.key(scope.definitions.get(id),Integer::toString):identity.symbol(id));
                var goalPath=Files.createDirectory(dir.resolve("target-"+i));
                var trialCorpus=corpus.forkVerifiedPrefix();
                int id=base+1+i;
                long deadline=start+MILLIS*1_000_000;
                var trial=!seen.add(key)?empty("REPEATED_TARGET"):attempt(goalPath.resolve("main"),trialCorpus,target,id,
                    !arm.equals("A"),CAP,deadline,preferences);
                Receipt baseline=null,auxiliary=null,retry=null;
                Replay withholding=null;
                TheoryGeneration.Observation empirical=null;
                if(target.logical()!=null&&trial.result()!=null) {
                    if(arm.equals("D")&&!preferences.isEmpty()&&trial.result().branches()>0) {
                        baseline=attempt(goalPath.resolve("procedure-disabled"),corpus.forkVerifiedPrefix(),target,id,true,
                            CAP,Curriculum071.deadlineMillis(MILLIS),List.of());
                    }
                    var sample=counterexample(target.logical(),planned.panel(),scope);
                    if(sample!=null) empirical=sample;
                }
                if(accumulates && trial.checked()) {
                    withholding=withhold(goalPath,verifier,initial,bank,trial,target,id,preferences);
                    bank.add(new TypedStudy.Admission(trialCorpus.concepts().getLast(),trial.audit().decision()));
                    corpus=trialCorpus;
                    JsonFiles.write(dir.resolve("checkpoint.json"),bank);
                } else if(accumulates && target.equation()!=null&&trial.status().equals("BOUNDED_UNRESOLVED")
                    &&trial.work()<CAP/2) {
                    var candidate=ObstacleLemma.propose(scope.typed,trial.obstacle(),2).candidates().stream()
                        .filter(p->!ObstacleLemma.instance(p.statement(),target.equation(),scope.typed)
                            && !ObstacleLemma.instance(target.equation(),p.statement(),scope.typed)).findFirst();
                    if(candidate.isPresent()) {
                        var branch=corpus.forkVerifiedPrefix();
                        auxiliary=attempt(goalPath.resolve("invented"),branch,new Target("auxiliary",candidate.get().statement(),null),
                            base+12+i,false,(CAP-trial.work())/2,deadline,List.of());
                        if(auxiliary.checked()) {
                            var helper=branch.concepts().getLast();
                            retry=attempt(goalPath.resolve("retry"),branch,target,id,false,CAP-trial.work()-auxiliary.work(),deadline,List.of());
                            if(retry.checked()&&retry.audit().decision().dependencies().contains("Genesis."+helper.name())) {
                                bank.add(new TypedStudy.Admission(helper,auxiliary.audit().decision()));
                                bank.add(new TypedStudy.Admission(branch.concepts().getLast(),retry.audit().decision()));
                                corpus=branch;
                                JsonFiles.write(dir.resolve("checkpoint.json"),bank);
                            }
                        }
                    }
                }
                long procedureStart=System.nanoTime();
                if(arm.equals("D")&&trial.checked()&&trial.result()!=null) {
                    trial.result().witnesses().stream().filter(ConstructiveSearch.Attempt::branchClosed)
                        .map(ConstructiveSearch.Attempt::pattern).distinct().forEach(pattern->{
                            if(retained.merge(pattern,1,Integer::sum)==2) preferences.add(pattern);
                        });
                }
                extraction+=System.nanoTime()-procedureStart;
                var turn=new Turn(key,target.lane(),target,trial,baseline,withholding,empirical,auxiliary,retry,System.nanoTime()-start);
                JsonFiles.write(goalPath.resolve("turn.json"),turn);
                turns.add(turn);
            }
            JsonFiles.write(dir.resolve("checkpoint.json"),bank);
            var entry=new Entry(epoch,concept,conceptAudit,turns,List.copyOf(preferences),extraction,recovery,System.nanoTime()-beginning);
            JsonFiles.write(dir.resolve("entry.json"),entry);
            epochs.add(entry);
        }
        LemmaFeasibility.restore(bank,verifier,output.resolve("final-recheck"));
        JsonFiles.write(output.resolve("corpus.json"),bank);
        JsonFiles.write(output.resolve("trajectory.json"),new Trajectory(seed,arm,mode,epochs,System.nanoTime()-trajectory));
    }

    private static TheoryGeneration.Observation counterexample(Proposition goal,List<List<Term>> panel,Scope scope) {
        int arity=0;
        while(goal instanceof All a) { goal=a.body(); arity++; }
        var evaluator=new ObservationalEvaluator(scope.typed,20,60,256,new ObservationalTerms.Budget(1200,()->false));
        for(var input:panel) if (input.size()==arity && TheoryGeneration.observe(goal,input,scope,evaluator).equals("FALSE")) {
            return new TheoryGeneration.Observation(input,"SAMPLED_FALSE");
        }
        return null;
    }

    private static Replay withhold(Path dir,LeanVerifier verifier,List<TypedStudy.Admission> initial,
                                   List<TypedStudy.Admission> visible,Receipt checked,Target target,int id,
                                   List<ConstructiveSearch.WitnessPattern> preferences) throws Exception {
        var audited=checked.audit().decision().dependencies();
        var option=initial.stream().filter(p->p.declaration().id()>=880000&&audited.contains("Genesis."+p.declaration().name()))
            .sorted(java.util.Comparator.comparing((TypedStudy.Admission p)->!p.declaration().theorem())).findFirst();
        if(option.isEmpty()) return null;
        var name="Genesis."+option.get().declaration().name();
        var removed=LemmaFeasibility.reverseClosure(visible,name);
        var basis=visible.stream().filter(p->!removed.contains("Genesis."+p.declaration().name())).toList();
        var names=new Scope(basis.stream().map(TypedStudy.Admission::declaration).toList());
        if(target.logical()!=null) {
            try { names.validate(target.logical(),List.of(),0); }
            catch(IllegalArgumentException ex) { return new Replay(name,empty("INEXPRESSIBLE_WITHOUT_CONCEPT"),0); }
        }
        long begin=System.nanoTime();
        var restored=LemmaFeasibility.restore(basis,verifier,dir.resolve("withholding-prefix"));
        long recovery=System.nanoTime()-begin;
        var without=attempt(dir.resolve("withholding"),restored,target,id,true,CAP,
            Curriculum071.deadlineMillis(MILLIS),preferences);
        return new Replay(name,without,recovery);
    }

    private static Receipt attempt(Path path,Corpus corpus,Target target,int id,boolean logic,int cap,long deadline,
                                   List<ConstructiveSearch.WitnessPattern> preferences) throws Exception {
        if(target.logical()!=null&&!logic) return empty("UNSUPPORTED_SYNTAX");
        if(cap<=0 || LemmaFeasibility.spent(deadline)) return empty("RESOURCE_CENSORED");
        long start=System.nanoTime();
        Concept.Shape shape;
        ConstructiveSearch.Result result=null;
        ProofObstacle obstacle=null;
        String method=null;
        int work;
        if(target.logical()!=null) {
            result=new ConstructiveSearch(new Scope(corpus.concepts()),cap,()->LemmaFeasibility.spent(deadline),preferences).prove(target.logical());
            shape=result.certificate()==null?null:new Theorem(target.logical(),result.certificate());
            work=result.work();
        } else {
            var algebra=new Context(corpus.concepts());
            var trace=new ArrayList<TypedProofSearch.TraceEvent>();
            var found=new TypedProofSearch(algebra,cap,()->LemmaFeasibility.spent(deadline),true,trace::add).prove(target.equation());
            if(found.proof()==null) obstacle=ProofObstacle.from(algebra,target.equation(),found,trace,cap);
            shape=found.proof()==null?null:new Claim(target.equation(),found.proof());
            method=found.method();
            work=found.steps();
        }
        long search=System.nanoTime()-start;
        if(shape==null||LemmaFeasibility.spent(deadline)) return new Receipt(
            LemmaFeasibility.spent(deadline)?"RESOURCE_CENSORED":"BOUNDED_UNRESOLVED",work,search,0,null,null,result,method,obstacle);
        long now=System.nanoTime();
        long millis=Math.max(1,(deadline-now)/1_000_000);
        var checked=corpus.submit(new Concept.Proposal(id,shape,List.of()),path,millis);
        return new Receipt(checked.decision().status().name(),work,search,System.nanoTime()-now,
            path.resolve("Candidate.lean").toString(),checked,result,method,obstacle);
    }

    private static Receipt empty(String status) { return new Receipt(status,0,0,0,null,null,null,null,null); }

    private static LeanVerifier.Outcome admit(Path path,Corpus corpus,List<TypedStudy.Admission> bank,
                                              int id,Concept.Shape shape) throws Exception {
        var declaration=new Concept.Proposal(id,shape,List.of());
        var result=corpus.submit(declaration,path.resolve(declaration.name()),MILLIS);
        if(result.decision().status().equals(LeanVerifier.Status.VERIFIED)) {
            bank.add(new TypedStudy.Admission(declaration,result.decision()));
        } else if(!(shape instanceof Definition)) throw new IOException("Registered base definition refused: "+result.decision());
        return result;
    }

    private static World sealedWorld(Path root,long seed,LeanVerifier verifier) throws Exception {
        var seal=Curriculum071.read(root.resolve("seal.json"),Seal.class);
        var path=root.resolve(Long.toString(seed)).resolve("world.json");
        if(!seal.engine().equals(Experiment.engineHash())||!seal.lean().equals(verifier.binaryHash())
            ||!seal.foundation().equals(Curriculum.sha(Path.of("lean/Foundation.lean")))
            ||!seal.auditor().equals(Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")))
            ||!seal.profile().equals(Curriculum.sha(root.resolve("profile.json")))
            ||!Curriculum.sha(path).equals(seal.worlds().get(seed))) throw new IOException("Theory seal changed");
        var world=Curriculum071.read(path,World.class);
        if(!world.family().role().equals("development")) throw new IOException("Reserved outcome: investigation refused");
        return world;
    }

    private Theory08() {}
}
