package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Separates witness formation from residual obligations; compare Polikarpova et al. (PLDI 2016, §§2–3). */
public final class WitnessResidual081 {
    record Trace(String method,int work,long nanos,boolean cutoff,boolean found,
                 List<TypedProofSearch.TraceEvent> events,InductionSearch.Result portfolio) {}
    record Case(long family,int epoch,int expression,Statement residual,Trace typed,Trace fallback,String status,
                String certificate,LeanVerifier.Outcome audit) {}

    public static void main(String[] args) throws Exception {
        var oracle=Path.of(args[0]);
        var destination=Files.createDirectory(Path.of(args[1]));
        var rows=List.of(Curriculum071.read(oracle,WitnessOracle081.Row[].class));
        var verifier=ObservationStudy.verifier();
        var output=new ArrayList<Case>();
        for(var row:rows) {
            var directory=Files.createDirectory(destination.resolve(row.family()+"-"+row.epoch()));
            var corpus=new Corpus(verifier);
            var baseline=Path.of("runs/v08-theory","prepared",Long.toString(row.family()),"world.json");
            var world=Curriculum071.read(baseline,Theory08.World.class);
            if(!world.family().role().equals("development")||!world.basis().stream().map(TypedStudy.Admission::declaration)
                .toList().equals(row.available())) throw new IllegalArgumentException("Unregistered diagnostic context");
            corpus=LemmaFeasibility.restore(world.basis(),verifier,directory.resolve("prefix"));
            var scope=new Scope(corpus.concepts());
            var obligation=WitnessOracle081.obligation(row.statement());
            for(int index=0;index<row.sources().size();index++) {
                var chosen=row.sources().get(index).term();
                var body=(Both)instantiate(obligation.existential().body(),row.locals().size(),chosen);
                var nonreflexive=(Atom)(index==0?body.right():body.left());
                var statement=new Statement(row.locals(),nonreflexive.equality(),List.of(),0);
                var events=new ArrayList<TypedProofSearch.TraceEvent>();
                long start=System.nanoTime(),deadline=start+4_000_000_000L;
                var direct=new TypedProofSearch(scope.typed,288,()->LemmaFeasibility.spent(deadline),true,events::add).prove(statement);
                var typed=new Trace(direct.method(),direct.steps(),System.nanoTime()-start,direct.steps()>=288
                    ||LemmaFeasibility.spent(deadline),direct.proof()!=null,events,null);
                var proof=direct.proof();
                Trace fallback=null;
                if(proof==null&&!LemmaFeasibility.spent(deadline)) {
                    var proofWorld=new MultiGoalProof(scope.typed,statement,12);
                    var result=InductionSearch.search(proofWorld,proofWorld.initial(),64,960,0);
                    proof=result.proof();
                    fallback=new Trace("multigoal-portfolio",result.work(),result.nanos(),result.cutoff(),
                        proof!=null,List.of(),result);
                }
                var expired=LemmaFeasibility.spent(deadline);
                String status=expired?"WALL_CENSORED":"BOUNDED_UNRESOLVED";
                LeanVerifier.Outcome audit=null;
                String source=null;
                if(proof!=null&&!expired) {
                    var rest=new Certificate(Rule.EQUALITY,0,0,0,List.of(),proof,List.of());
                    var trivial=new Certificate(Rule.EQUALITY,0,0,0,List.of(),new Convert(new Equality(chosen,chosen)),List.of());
                    var pair=index==0?Certificate.step(Rule.CONJUNCTION,0,0,0,trivial,rest)
                        :Certificate.step(Rule.CONJUNCTION,0,0,0,rest,trivial);
                    Certificate witnessed=new Certificate(Rule.WITNESS,0,0,0,List.of(chosen),null,List.of(pair));
                    for(int i=row.locals().size()-1;i>=0;i--) witnessed=Certificate.step(Rule.FORALL,i,0,0,witnessed);
                    var path=directory.resolve("candidate-"+index);
                    audit=corpus.forkVerifiedPrefix().submit(new Concept.Proposal(9861000,
                        new Theorem(row.statement(),witnessed),List.of()),path,4000);
                    status=audit.decision().status().name();
                    source=path.resolve("Candidate.lean").toString();
                }
                var result=new Case(row.family(),row.epoch(),index,statement,typed,fallback,status,source,audit);
                JsonFiles.write(directory.resolve("residual-"+index+".json"),result);
                output.add(result);
            }
        }
        JsonFiles.write(destination.resolve("residuals.json"),output);
    }

    private WitnessResidual081() {}
}
