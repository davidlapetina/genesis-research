package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Historical fixed-term diagnostic, separating synthesis from proof as in MINIMO's type-directed construction (§3). */
public final class WitnessOracle081 {
    record Obligation(List<Integer> locals,Some existential) {}
    record Receipt(String status,int work,long searchNanos,long nativeNanos,String certificate,LeanVerifier.Outcome audit,
                   ConstructiveSearch.Result result) {
        boolean checked() { return status.equals("VERIFIED"); }
    }
    record Source(Term term,int size,int depth,int menuIndex,String missed,Receipt matched,Receipt extended,
                  TypedProofSearch.Counterexample sampledCounterexample) {}
    record Row(long family,int epoch,String key,Proposition statement,int requiredSort,List<Integer> locals,
               List<Concept.Proposal> available,List<Term> menu,List<ConstructiveSearch.Attempt> attempted,
               int duplicates,int originalWork,long originalSearchNanos,boolean exhausted,List<Source> sources) {}

    public static void main(String[] args) throws Exception {
        var root=Path.of(args[0]);
        var old=Path.of("runs/v08-theory");
        var hashes=LemmaFeasibility.checksums(old.resolve("evidence.sha256"));
        Files.createDirectory(root);
        var verifier=ObservationStudy.verifier();
        var rows=new ArrayList<Row>();
        for(long family:List.of(80811L,80827L,80847L)) {
            var familyDir=Files.createDirectory(root.resolve(Long.toString(family)));
            var worldFile=old.resolve("prepared/"+family+"/world.json");
            var traceFile=old.resolve("trajectories/"+family+"-B-fixed/trajectory.json");
            LemmaFeasibility.validateSource(worldFile,hashes);
            LemmaFeasibility.validateSource(traceFile,hashes);
            var world=Curriculum071.read(worldFile,Theory08.World.class);
            var trajectory=Curriculum071.read(traceFile,Theory08.Trajectory.class);
            if(!world.family().role().equals("development")||trajectory.family()!=family) throw new IOException("Non-development source");
            var context=LemmaFeasibility.restore(world.basis(),verifier,familyDir.resolve("prefix"));
            var scope=new Scope(context.concepts());
            for(var epoch:trajectory.epochs()) for(var turn:epoch.turns()) {
                if(!turn.lane().equals("witness")) continue;
                var directory=Files.createDirectory(familyDir.resolve("epoch-"+epoch.epoch()));
                var goal=turn.statement().logical();
                var obligation=obligation(goal);
                var existential=obligation.existential();
                var menu=ConstructiveSearch.terms(scope.typed,obligation.locals(),existential.sort());
                var attempted=turn.trial().result().witnesses();
                var attemptedTerms=attempted.stream().map(ConstructiveSearch.Attempt::term).toList();
                if(!menu.subList(0,attempted.size()).equals(attemptedTerms)) throw new IOException("Frozen menu replay differs");
                var body=(Both)existential.body();
                var representatives=List.of(((Atom)body.left()).equality().right(),((Atom)body.right()).equality().right());
                var sourceRows=new ArrayList<Source>();
                for(int index=0;index<representatives.size();index++) {
                    var rep=representatives.get(index);
                    int rank=menu.indexOf(rep);
                    boolean typed=scope.typed.type(rep,obligation.locals())==existential.sort();
                    String missed=!typed?"ILL_TYPED":rank>=0?(rank>=12?"MENU_LIMIT":"WORK_LIMIT")
                        :depth(rep)>2?"NESTED_OUTSIDE_SHALLOW_GRAMMAR":"SHALLOW_ARGUMENT_REPRESENTATIVE_OMITTED";
                    var branch=Files.createDirectory(directory.resolve("expression-"+index));
                    var matched=attempt(branch.resolve("matched"),context.forkVerifiedPrefix(),goal,9861000,
                        320,96,4000,explicit(rep));
                    var extended=matched.checked()?null:attempt(branch.resolve("extended"),context.forkVerifiedPrefix(),goal,9861000,
                        960,288,8000,explicit(rep));
                    var instantiated=(Both)instantiate(existential.body(),obligation.locals().size(),rep);
                    long finiteDeadline=Curriculum071.deadlineMillis(1000);
                    TypedProofSearch.Counterexample counterexample=null;
                    for(var atom:List.of((Atom)instantiated.left(),(Atom)instantiated.right())) {
                        var trial=TypedProofSearch.finite(new Statement(obligation.locals(),atom.equality(),List.of(),0),
                            scope.typed,()->LemmaFeasibility.spent(finiteDeadline));
                        if(trial.counterexample()!=null) { counterexample=trial.counterexample(); break; }
                    }
                    sourceRows.add(new Source(rep,Typed.nodes(rep),depth(rep),rank,missed,matched,extended,counterexample));
                }
                var row=new Row(family,epoch.epoch(),turn.key(),goal,existential.sort(),obligation.locals(),context.concepts(),
                    menu,attempted,menu.size()-(int)menu.stream().distinct().count(),turn.trial().work(),turn.trial().searchNanos(),
                    turn.trial().result().exhausted(),sourceRows);
                JsonFiles.write(directory.resolve("row.json"),row);
                rows.add(row);
            }
        }
        if(rows.size()!=14) throw new IOException("Expected all 14 archived targets");
        JsonFiles.write(root.resolve("oracle.json"),rows);
    }

    static Obligation obligation(Proposition goal) {
        var locals=new ArrayList<Integer>();
        while(goal instanceof All all) { locals.add(all.sort()); goal=all.body(); }
        while(goal instanceof Implies implication) goal=implication.conclusion();
        return new Obligation(List.copyOf(locals),(Some)goal);
    }

    static int depth(Term t) {
        return 1+Typed.children(t).stream().mapToInt(WitnessOracle081::depth).max().orElse(0);
    }

    static ConstructiveSearch.WitnessSource explicit(Term term) {
        return (scope,goal,locals,facts,spend)->scope.typed.type(term,locals)==goal.sort()?List.of(term):List.of();
    }

    static Receipt attempt(Path path,Corpus corpus,Proposition goal,int id,int cap,int leaf,long millis,
                           ConstructiveSearch.WitnessSource policy) throws Exception {
        long start=System.nanoTime(),deadline=start+millis*1_000_000;
        var scope=new Scope(corpus.concepts());
        var result=new ConstructiveSearch(scope,cap,()->LemmaFeasibility.spent(deadline),List.of(),policy,leaf).prove(goal);
        long finished=System.nanoTime();
        if(result.certificate()==null||LemmaFeasibility.spent(deadline)) return new Receipt(
            LemmaFeasibility.spent(deadline)?"WALL_CENSORED":"BOUNDED_UNRESOLVED",result.work(),finished-start,0,null,null,result);
        var checked=corpus.submit(new Concept.Proposal(id,new Theorem(goal,result.certificate()),List.of()),path,
            Math.max(1,(deadline-finished)/1_000_000));
        return new Receipt(checked.decision().status().name(),result.work(),finished-start,System.nanoTime()-finished,
            path.resolve("Candidate.lean").toString(),checked,result);
    }

    private WitnessOracle081() {}
}
