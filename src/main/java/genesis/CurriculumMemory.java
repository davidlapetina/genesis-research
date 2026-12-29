package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static genesis.Typed.*;

/** Same target stream, unchanged prover, separate persistent acquisition and direct-only corpora. */
final class CurriculumMemory {
    private static final int CAP=1440;
    record Offer(String mechanism, Statement statement, String outcome, LemmaFeasibility.Trial acquisition,
                 LemmaFeasibility.Trial with, int samples, long filterNanos, long persistenceNanos) {}
    record Turn(String key, String skeleton, Statement target, String path, LemmaFeasibility.Trial direct,
                LemmaFeasibility.Trial portfolio, ProofObstacle obstacle, List<Offer> offers,
                LemmaFeasibility.Trial withheld, LemmaFeasibility.Trial replay, List<Integer> reused, Integer added,
                boolean verified, int work, long elapsedNanos, long recheckNanos) {}
    record Trajectory(int context, String policy, List<Turn> turns, List<TypedStudy.Admission> acquired, long wallNanos) {}

    static void run(Path output, Path prepared, int id) throws Exception {
        var verifier=ObservationStudy.verifier();
        var world=Curriculum071.sealedWorld(prepared,id,verifier);
        Files.createDirectory(output);
        for(String policy:List.of("direct","memory")) {
            var dir=Files.createDirectory(output.resolve(policy));
            JsonFiles.write(dir.resolve("trajectory.json"),execute(dir,world,verifier,policy));
        }
    }

    private static Trajectory execute(Path output,Curriculum071.World world,LeanVerifier verifier,String policy) throws Exception {
        long wall=System.nanoTime();
        var bank=new ArrayList<TypedStudy.Admission>(world.definitions());
        var acquired=new ArrayList<TypedStudy.Admission>();
        var turns=new ArrayList<Turn>();
        for(int i=0;i<world.unplanted().size();i++) {
            var goal=world.unplanted().get(i);
            var dir=Files.createDirectory(output.resolve("target-"+i));
            long recheckStart=System.nanoTime();
            var corpus=LemmaFeasibility.restore(bank,verifier,dir.resolve("prefix"));
            var context=new Context(corpus.concepts());
            long restoreCost=System.nanoTime()-recheckStart;
            long start=System.nanoTime(), deadline=Curriculum071.deadlineMillis(12_000);
            var first=LemmaFeasibility.attempt(corpus,goal.statement(),LemmaFeasibility.TARGET_ID,dir.resolve("direct"),
                Curriculum071.SHORT,deadline,true);
            var direct=first.trial();
            var obstacle=ProofObstacle.from(context,goal.statement(),first.result(),first.events(),Curriculum071.SHORT);
            LemmaFeasibility.Trial portfolio=null, result=direct, withheld=null, replay=null;
            int work=direct.work();
            if(!direct.proved()) {
                int budget=policy.equals("direct")?CAP-work:Curriculum071.SHORT;
                portfolio=Curriculum071.portfolio(corpus,goal.statement(),dir.resolve("portfolio"),budget,deadline);
                result=portfolio;
                work+=portfolio.work();
            }
            var offers=new ArrayList<Offer>();
            Integer added=null;
            var earlier=acquired.stream().map(a->a.declaration().id()).toList();
            var seen=new java.util.HashSet<String>();
            if(!result.proved()&&policy.equals("memory")&&!LemmaFeasibility.spent(deadline)) {
                var identity=new ResearchIdentity(context);
                var stream=ObstacleLemma.propose(context,obstacle,16);
                for(var proposal:stream.candidates()) {
                    long startFilter=System.nanoTime();
                    var lemma=proposal.statement();
                    String key=identity.target(lemma);
                    var samples=new TypedProofSearch.Finite(0,null);
                    String status;
                    if(!seen.add(key)) status="REPEATED_PROPOSAL";
                    else if(goal.key().equals(key)||ObstacleLemma.instance(goal.statement(),lemma,context)
                        ||ObstacleLemma.instance(lemma,goal.statement(),context)) status="TARGET_RESTATEMENT_OR_INSTANCE";
                    else if(context.claims.values().stream().anyMatch(c->ObstacleLemma.instance(c.statement(),lemma,context))) status="EXISTING_INSTANCE";
                    else if(work>=CAP-Curriculum071.SHORT||LemmaFeasibility.spent(deadline)) status="RESOURCE_CENSORED";
                    else {
                        samples=TypedProofSearch.finite(lemma,context,()->LemmaFeasibility.spent(deadline));
                        status=samples.counterexample()!=null?"SAMPLED_COUNTEREXAMPLE":samples.checked()>=2?"SCREENED":"EMPIRICAL_UNKNOWN";
                    }
                    long filter=System.nanoTime()-startFilter, persistence=0;
                    LemmaFeasibility.Trial acquisition=null, with=null;
                    if(status.equals("SCREENED")) {
                        var offer=Files.createDirectory(dir.resolve("offer-"+offers.size()));
                        var branch=corpus.forkVerifiedPrefix();
                        int leaf=9850000+i;
                        int limit=Math.min(Curriculum071.SHORT,CAP-Curriculum071.SHORT-work);
                        acquisition=LemmaFeasibility.attempt(branch,lemma,leaf,offer.resolve("lemma"),limit,deadline,false).trial();
                        work+=acquisition.work();
                        status="ACQUISITION_"+acquisition.status();
                        if(acquisition.proved()) {
                            with=LemmaFeasibility.attempt(branch,goal.statement(),LemmaFeasibility.TARGET_ID,offer.resolve("with"),
                                Curriculum071.SHORT,deadline,false).trial();
                            work+=with.work();
                            status=LemmaFeasibility.usefulness(direct,with,leaf);
                            if(LemmaFeasibility.isUseful(status)) {
                                long now=System.nanoTime();
                                var addition=new TypedStudy.Admission(branch.concepts().getLast(),acquisition.audit().decision());
                                bank.add(addition); acquired.add(addition); added=leaf; result=with;
                                JsonFiles.write(dir.resolve("checkpoint.json"),bank);
                                persistence=System.nanoTime()-now;
                            }
                        }
                    }
                    offers.add(new Offer(proposal.method(),lemma,status,acquisition,with,samples.checked(),filter,persistence));
                    if(added!=null) break;
                }
            }
            final var reached=result;
            var reused=earlier.stream().filter(leaf->LemmaFeasibility.uses(reached,leaf)).toList();
            long elapsed=System.nanoTime()-start;
            if(!reused.isEmpty()) {
                for(int leaf:reused) {
                    var excluded=LemmaFeasibility.reverseClosure(bank,"Genesis.c"+leaf);
                    var reduced=bank.stream().filter(p->!excluded.contains("Genesis."+p.declaration().name())).toList();
                    var replayDir=Files.createDirectory(dir.resolve("withhold-"+leaf));
                    var off=LemmaFeasibility.restore(reduced,verifier,replayDir.resolve("prefix"));
                    withheld=LemmaFeasibility.attempt(off,goal.statement(),LemmaFeasibility.TARGET_ID,replayDir.resolve("target"),
                        Curriculum071.SHORT,Curriculum071.deadlineMillis(6_000),false).trial();
                    var on=LemmaFeasibility.restore(bank,verifier,replayDir.resolve("full"));
                    replay=LemmaFeasibility.attempt(on,goal.statement(),LemmaFeasibility.TARGET_ID,replayDir.resolve("replay"),
                        Curriculum071.SHORT,Curriculum071.deadlineMillis(6_000),false).trial();
                    JsonFiles.write(replayDir.resolve("intervention.json"),java.util.Map.of("removed",excluded.stream().sorted().toList(),
                        "key",goal.key(),"without",withheld,"with",replay,"effect",LemmaFeasibility.usefulness(withheld,replay,leaf)));
                }
            }
            var turn=new Turn(goal.key(),goal.skeleton(),goal.statement(),policy,direct,portfolio,obstacle,offers,withheld,replay,reused,added,
                reached.proved(),work,elapsed,restoreCost);
            JsonFiles.write(dir.resolve("turn.json"),turn);
            turns.add(turn);
        }
        return new Trajectory(world.family().id(),policy,turns,acquired,System.nanoTime()-wall);
    }

    private CurriculumMemory() {}
}
