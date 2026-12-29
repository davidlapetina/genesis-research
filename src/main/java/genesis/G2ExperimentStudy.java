package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static genesis.G2ExperimentTerms.*;
import static genesis.G2ExperimentProof.*;
import static genesis.LeanVerifier.Declaration;

/** Model-free causal experiment on which observations change later mathematical certification. */
public final class G2ExperimentStudy {
    private static final Path PROTOCOL=Path.of("GENESIS2_EXPERIMENTATION_PROTOCOL.md");
    private static final int EVAL_CAP=180_000,NATIVE_CAP=180;
    private static final long STUDY_NANOS=300_000_000_000L;
    record Observation(long assignment,boolean actual,int candidatesBefore,int rejected,int rawNodes,int predictionNodes,
                       long nanos,Hypothesis firstRejected) {}
    record DecisionProbe(long assignment,int predictedTrue,int predictedFalse,int scoredNodes) {}
    record Certificate(Hypothesis hypothesis,Plan plan,Receipt receipt) {
        boolean verified() { return receipt!=null&&receipt.verified(); }
    }
    record Utility(boolean useful,int rawNodes,int representedNodes,long rawNanos,long representedNanos,
                   String transferStatus,long transferNanos,long transferBytes,String source) {}
    record Arm(String name,List<Observation> observations,List<DecisionProbe> choices,int evaluationNodes,int predictionNodes,int observationNodes,
               int symbolicOperations,long symbolicNanos,int symbolicResolved,int symbolicEquivalent,int survivors,
               long enumerated,boolean exhausted,String runStatus,long wallNanos,List<Certificate> certificates,Utility utility) {
        boolean useful() { return utility!=null&&utility.useful(); }
    }
    record Subsequent(String access,DecisionProbe choice,Observation observation,List<Certificate> certificates,
                      int totalVisits,boolean hasCompactCertificate) {}
    record WorldResult(long seed,int width,String generator,int sourceNodes,int declaredSupport,int candidates,
                       Map<String,Long> kinds,long constructionNanos,List<Arm> arms,String sourceForFollowup,
                       List<Subsequent> followup,Receipt counterexample) {}
    private record Symbolic(List<Hypothesis> equivalent,int resolved,int work,long nanos) {}

    private final LeanVerifier verifier;
    private final long deadline=System.nanoTime()+STUDY_NANOS;
    private int submissions;

    private G2ExperimentStudy(LeanVerifier verifier) { this.verifier=verifier; }

    public static void main(String[] args) throws Exception {
        if(args.length!=3) throw new IllegalArgumentException("Expected mode, output directory and protocol digest");
        Factory012.check(PROTOCOL,args[2]);
        var out=Files.createDirectory(Path.of(args[1]));
        var study=new G2ExperimentStudy(ObservationStudy.verifier());
        if(args[0].equals("fixture")) { study.fixture(out);return; }
        if(!args[0].equals("run")) throw new IllegalArgumentException(args[0]);
        var decks=new ArrayList<Docket>();
        var durations=new ArrayList<Long>();
        int[] widths={7,9,28,32,36,40};
        for(int i=0;i<widths.length;i++) {
            long start=System.nanoTime();
            decks.add(docket(210301L+i,widths[i],i%2==0));
            durations.add(System.nanoTime()-start);
        }
        Storage015.commit(out.resolve("docket.json"),decks);
        var results=new ArrayList<WorldResult>();
        for(int i=0;i<decks.size();i++) results.add(study.world(out,decks.get(i),durations.get(i)));
        Storage015.commit(out.resolve("study.json"),results);
        study.summarize(out,results);
    }

    private void fixture(Path out) throws Exception {
        var a=variable(0);var b=variable(1);
        var formula=gate(Op.OR,a,gate(Op.AND,a,b));
        var h=new Hypothesis("fixture",a,formula.size()-a.size());
        var proof=certify(out.resolve("engineering-positive"),formula,h,2);
        if(!proof.verified()) throw new IllegalStateException("Independent proof fixture did not verify");
        take();
        var neg=verify(out.resolve("engineering-negative"),verifier,basis(),refutation(formula,b,2,1));
        if(!neg.verified()) throw new IllegalStateException("Counterexample fixture did not verify");
    }

    private WorldResult world(Path out,Docket d,long construction) throws Exception {
        var w=d.world();
        var bank=d.proposals();
        var root=Files.createDirectory(out.resolve("world-"+w.seed()));
        var arms=new ArrayList<Arm>();
        arms.add(arm(root,d,"no-observation",null));
        for(int index=0;index<4;index++) arms.add(arm(root,d,"counterfactual-"+index,d.pool().get(index)));
        for(var name:List.of("uniform","disagreement","symbolic","rewrite","exhaustive")) arms.add(arm(root,d,name,null));
        Receipt counter=null;
        for(var arm:arms) {
            var match=arm.observations().stream().filter(o->o.firstRejected()!=null).findFirst();
            if(match.isEmpty()) continue;
            var o=match.orElseThrow();
            if(canSubmit()) {
                take();
                counter=verify(root.resolve("counterexample"),verifier,basis(),
                    refutation(w.expression(),o.firstRejected().expression(),w.width(),o.assignment()));
            }
            break;
        }
        var chosen=arms.stream().filter(a->a.name().equals("disagreement")&&a.useful()).findFirst()
            .or(()->arms.stream().filter(a->a.name().equals("symbolic")&&a.useful()).findFirst());
        var later=new ArrayList<Subsequent>();
        if(chosen.isPresent()) {
            var source=chosen.orElseThrow().certificates().stream().filter(Certificate::verified).findFirst().orElseThrow();
            Factory012.check(Path.of(source.receipt().source()),source.receipt().audit().sourceSha256());
            later.add(subsequent(root,d,"withheld",w.expression()));
            later.add(subsequent(root,d,"restored",source.hypothesis().expression()));
        }
        var kinds=new LinkedHashMap<String,Long>();
        for(var h:bank) kinds.merge(h.kind(),1L,Long::sum);
        int support=(int)w.expression().nodes().stream().filter(e->e.op()==Op.VARIABLE).count();
        var result=new WorldResult(w.seed(),w.width(),w.generator(),w.expression().size(),support,bank.size(),kinds,
            construction,arms,chosen.map(Arm::name).orElse(null),later,counter);
        Storage015.commit(root.resolve("world.json"),result);
        System.out.printf("%d %s width %d, choices useful %s, uniform %s active %s symbolic %s%n",w.seed(),w.generator(),w.width(),
            arms.subList(1,5).stream().map(Arm::useful).toList(),find(arms,"uniform").useful(),
            find(arms,"disagreement").useful(),find(arms,"symbolic").useful());
        return result;
    }

    private Arm arm(Path root,Docket d,String name,Long forced) throws Exception {
        var out=Files.createDirectory(root.resolve(name));
        long start=System.nanoTime();
        var w=d.world();
        var alive=new ArrayList<>(d.proposals());
        var meter=new Counter(EVAL_CAP);
        var trace=new ArrayList<Observation>();
        var choices=new ArrayList<DecisionProbe>();
        var seen=new LinkedHashSet<Long>();
        int prediction=0,raw=0;
        long enumerated=0;
        var symbolic=new Symbolic(List.of(),0,0,0);
        String status="COMPLETE";
        try {
            if(forced!=null) {
                for(long assignment:List.of(forced,d.pool().get(4))) {
                    var q=observe(alive,assignment,meter,w.expression());
                    trace.add(q);prediction+=q.predictionNodes();raw+=q.rawNodes();
                }
            } else if(name.equals("uniform")||name.equals("disagreement")) {
                for(int i=0;i<8;i++) {
                    if(alive.isEmpty()) break;
                    long assignment;
                    if(name.equals("uniform")) assignment=d.pool().get(i);
                    else {
                        var probe=select(alive,d.pool(),seen,meter,null,null);
                        choices.add(probe);prediction+=probe.scoredNodes();
                        assignment=probe.assignment();
                    }
                    var q=observe(alive,assignment,meter,w.expression());
                    trace.add(q);prediction+=q.predictionNodes();raw+=q.rawNodes();
                    seen.add(assignment);
                }
            } else if(name.equals("exhaustive")) {
                long universe=1L<<w.width();
                while(enumerated<universe&&!alive.isEmpty()) {
                    var q=observe(alive,enumerated,meter,w.expression());
                    // Preserve individual informative eliminations and bounded resource use.
                    if(q.rejected()>0) trace.add(q);
                    prediction+=q.predictionNodes();raw+=q.rawNodes();
                    enumerated++;
                }
            } else if(name.equals("symbolic")) {
                symbolic=symbolic(w,alive);
                alive=new ArrayList<>(symbolic.equivalent());
            } else if(name.equals("rewrite")) {
                var reduced=reduce(w.expression());
                alive=new ArrayList<>(List.of(new Hypothesis("normalization",reduced,w.expression().size()-reduced.size())));
            }
        } catch(Limit cap) {
            status="WORK_CENSORED";
        }
        var certificates=certQueue(out,w.expression(),alive,w.width());
        var winner=certificates.stream().filter(Certificate::verified).findFirst().orElse(null);
        var utility=winner==null?null:utility(out,d,winner);
        var row=new Arm(name,trace,choices,meter.n,prediction,raw,symbolic.work(),symbolic.nanos(),symbolic.resolved(),
            symbolic.equivalent().size(),alive.size(),enumerated,enumerated==(1L<<w.width()),status,
            System.nanoTime()-start,certificates,utility);
        Storage015.commit(out.resolve("arm.json"),row);
        return row;
    }

    private static Observation observe(List<Hypothesis> alive,long assignment,Counter m,Expr actual) {
        long start=System.nanoTime();
        int before=m.n;
        boolean truth=actual.eval(assignment,m);
        int raw=m.n-before;int n=alive.size();
        var eliminated=new ArrayList<Hypothesis>();
        for(var h:alive) if(h.expression().eval(assignment,m)!=truth) eliminated.add(h);
        alive.removeAll(eliminated);
        return new Observation(assignment,truth,n,eliminated.size(),raw,m.n-before-raw,
            System.nanoTime()-start,eliminated.isEmpty()?null:eliminated.getFirst());
    }

    /** Balanced committee disagreement, following the active-learning distinction in Settles (2009). */
    private static DecisionProbe select(List<Hypothesis> candidates,List<Long> menu,LinkedHashSet<Long> seen,
                                        Counter m,Expr old,Expr prior) {
        int start=m.n,best=-1,yes=0;
        long selected=-1;
        var inputs=candidates.stream().map(h->prior==null?h.expression():h.expression().replace(old,prior)).toList();
        for(long a:menu.stream().filter(x->!seen.contains(x)).limit(8).toList()) {
            int highs=0;
            try {
                for(var input:inputs) if(input.eval(a,m)) highs++;
            } catch(Limit cap) {
                if(selected==-1) throw cap;
                break;
            }
            int balance=Math.min(highs,inputs.size()-highs);
            if(balance>best) { best=balance;selected=a;yes=highs; }
        }
        if(selected<0) throw new IllegalStateException("No inspectable experiments");
        return new DecisionProbe(selected,yes,inputs.size()-yes,m.n-start);
    }

    private static Symbolic symbolic(World w,List<Hypothesis> hypotheses) {
        long start=System.nanoTime();
        var natural=IntStream.range(0,w.width()).boxed().toList();
        var occurrence=new LinkedHashSet<Integer>();
        for(var e:w.expression().nodes()) if(e.op()==Op.VARIABLE) occurrence.add(e.index());
        occurrence.addAll(natural);
        var labels=new LinkedHashMap<Hypothesis,Boolean>();
        int work=0;
        for(var order:List.of(natural,List.copyOf(occurrence))) {
            var budget=new Counter(EVAL_CAP/2);
            var diagram=new Diagram(order,budget);
            try {
                int root=diagram.compile(w.expression());
                for(var h:hypotheses) {
                    if(labels.containsKey(h)) continue;
                    int alt=diagram.compile(h.expression());
                    boolean equivalent=root==alt;
                    if(!equivalent) {
                        long a=diagram.separate(root,alt);
                        if(w.expression().eval(a,budget)==h.expression().eval(a,budget))
                            throw new IllegalStateException("Decision diagram returned an invalid counterexample");
                    }
                    labels.put(h,equivalent);
                }
            } catch(Limit cap) {
                // A diagram resource limit cannot decide equivalence.
            }
            work+=budget.n;
        }
        return new Symbolic(hypotheses.stream().filter(h->Boolean.TRUE.equals(labels.get(h))).toList(),
            labels.size(),work,System.nanoTime()-start);
    }

    private List<Certificate> certQueue(Path root,Expr raw,List<Hypothesis> alive,int width) throws Exception {
        var results=new ArrayList<Certificate>();
        var queue=alive.stream().filter(x->x.savings()*5>=raw.size()).limit(2).toList();
        if(queue.size()<2) {
            var extended=new ArrayList<>(queue);
            alive.stream().filter(h->!h.expression().equals(raw)&&!extended.contains(h))
                .limit(2-extended.size()).forEach(extended::add);
            queue=extended;
        }
        for(var h:queue) {
            var result=certify(root.resolve("certificate-"+results.size()),raw,h,width);
            results.add(result);
            if(result.verified()) break;
        }
        return List.copyOf(results);
    }

    private Certificate certify(Path out,Expr raw,Hypothesis h,int width) throws Exception {
        Files.createDirectory(out);
        var plan=plan(raw,h.expression(),width);
        Receipt receipt=null;
        if(plan.term()!=null&&canSubmit()) {
            take();
            receipt=verify(out.resolve("native"),verifier,basis(),theorem("acquiredConcept",width,raw,h.expression(),plan.term()));
        }
        var result=new Certificate(h,plan,receipt);
        Storage015.commit(out.resolve("plan.json"),result);
        return result;
    }

    private Utility utility(Path out,Docket d,Certificate certified) throws Exception {
        var w=d.world();
        var idea=certified.hypothesis().expression();
        Factory012.check(Path.of(certified.receipt().source()),certified.receipt().audit().sourceSha256());
        var context=new ArrayList<>(basis());
        var original=theorem("acquiredConcept",w.width(),w.expression(),idea,certified.plan().term());
        context.add(original);
        var candidates=new ArrayList<Declaration>();
        var raw=new Counter(EVAL_CAP);var improved=new Counter(EVAL_CAP);
        long rawNanos=0,improvedNanos=0;
        for(var wrap:d.followup()) {
            var l=wrap.apply(w.expression());var r=wrap.apply(idea);
            long start=System.nanoTime();
            boolean a=l.demand(wrap.assignment(),raw,new java.util.HashMap<>());
            rawNanos+=System.nanoTime()-start;
            start=System.nanoTime();
            boolean b=r.demand(wrap.assignment(),improved,new java.util.HashMap<>());
            improvedNanos+=System.nanoTime()-start;
            if(a!=b) throw new IllegalStateException("Certificate disagrees with executable representation");
            var term=lambda(w.width(),"(congrArg "+wrap.context()+" "+applied("acquiredConcept",w.width())+")");
            candidates.add(theorem("downstream"+candidates.size(),w.width(),l,r,term));
        }
        if(!canSubmit()) return new Utility(false,raw.n,improved.n,rawNanos,improvedNanos,"NATIVE_LIMIT",0,0,null);
        take();
        long start=System.nanoTime();
        var path=out.resolve("transport");
        try {
            var batch=verifier.checkExercises(path,context,candidates,3000);
            Storage015.commit(path.resolve("receipt.json"),batch);
            return new Utility(improved.n*5<=raw.n*4,raw.n,improved.n,rawNanos,improvedNanos,"VERIFIED",
                System.nanoTime()-start,Files.size(path.resolve("Candidate.lean")),path.toString());
        } catch(java.io.IOException rejected) {
            Storage015.commit(out.resolve("transport-failure.json"),Map.of("error",rejected.getMessage()));
            return new Utility(false,raw.n,improved.n,rawNanos,improvedNanos,"UNKNOWN_OR_REJECTED",System.nanoTime()-start,
                0,path.toString());
        }
    }

    private Subsequent subsequent(Path root,Docket d,String access,Expr representation) throws Exception {
        var folder=Files.createDirectory(root.resolve("subsequent-"+access));
        var original=d.world().expression();
        var wrap=d.followup().getFirst();
        var raw=wrap.apply(original);
        var presented=wrap.apply(representation);
        var candidates=new ArrayList<>(d.subsequent());
        var evaluated=candidates.stream().map(h->new Hypothesis(h.kind(),h.expression().replace(original,representation),h.savings()))
            .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        var m=new Counter(10_000);
        DecisionProbe choice=null;Observation observation=null;List<Certificate> certs=List.of();
        try {
            choice=select(candidates,d.subsequentPool(),new LinkedHashSet<>(),m,original,representation);
            observation=observe(evaluated,choice.assignment(),m,presented);
            var alive=new LinkedHashSet<>(evaluated);
            var survivors=candidates.stream().filter(h->alive.contains(new Hypothesis(h.kind(),
                h.expression().replace(original,representation),h.savings()))).toList();
            certs=certQueue(folder,raw,survivors,d.world().width());
        } catch(Limit cap) {
            // Missing observations are censored and cannot support an efficiency claim.
        }
        var result=new Subsequent(access,choice,observation,certs,m.n,certs.stream()
            .anyMatch(c->c.verified()&&c.hypothesis().savings()*5>=raw.size()));
        Storage015.commit(folder.resolve("subsequent.json"),result);
        return result;
    }

    private boolean canSubmit() { return submissions<NATIVE_CAP&&System.nanoTime()<deadline; }
    private void take() {
        if(!canSubmit()) throw new IllegalStateException("Native study limit reached");
        submissions++;
    }
    private static Arm find(List<Arm> rows,String name) {
        return rows.stream().filter(a->a.name().equals(name)).findFirst().orElseThrow();
    }

    private void summarize(Path out,List<WorldResult> records) throws Exception {
        var high=records.stream().filter(r->r.width()>=28).toList();
        var actionable=new ArrayList<Long>();
        var activeWins=new ArrayList<Long>();
        var activeLosses=new ArrayList<Long>();
        boolean symbolicCovers=true;
        for(var w:high) {
            var sections=w.arms().stream().filter(a->a.name().startsWith("counterfactual")).toList();
            boolean gain=sections.stream().allMatch(a->a.observations().size()==2&&a.runStatus().equals("COMPLETE"))&&
                sections.stream().anyMatch(Arm::useful)&&sections.stream().anyMatch(a->!a.useful());
            if(gain) actionable.add(w.seed());
            boolean a=find(w.arms(),"disagreement").useful(),u=find(w.arms(),"uniform").useful();
            boolean s=find(w.arms(),"symbolic").useful()||find(w.arms(),"rewrite").useful();
            if(a&&!u) activeWins.add(w.seed());
            if(!a&&u) activeLosses.add(w.seed());
            if(!s&&w.arms().stream().anyMatch(Arm::useful)) symbolicCovers=false;
        }
        Storage015.commit(out.resolve("decision.json"),Map.of("actionableWorlds",actionable,"activeWins",activeWins,
            "activeLosses",activeLosses,"symbolicCoversAllUsefulWorlds",symbolicCovers,"nativeSubmissions",submissions,
            "opportunityQualified",actionable.size()>=2,"policyQualified",actionable.size()>=2&&
                activeWins.size()-activeLosses.size()>=2&&!symbolicCovers,"trainingOpened",false,"historicalReservesOpened",false));
    }
}
