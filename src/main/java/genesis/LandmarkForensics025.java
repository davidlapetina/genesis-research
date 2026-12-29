package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static genesis.LandmarkGraph024.*;
import static genesis.Territory018.*;

/** Diagnostic-only reordering of authenticated, previously opened v0.24 graphs. */
public final class LandmarkForensics025 {
    private static final Path PRIOR=Path.of("runs/v024-landmarks");
    private static final long MILLIS=3200;
    private static final int ATTEMPTS=42;
    private static final int RULE_TESTS=48000;
    record Run(boolean reordered,String status,Induction019.Fact root,List<Event> events,int cacheHits,long elapsedNanos) {}
    record Lemma(String name,Goal goal,List<String> required) {}
    record Probe(Lemma lemma,boolean inPool,String graphNode,boolean graphHasRequiredEdge,
                 LandmarkProof024.Attempt alone,LandmarkProof024.Attempt withPrerequisites) {}
    record Case(LandmarkProblems024.Problem problem,String graphId,List<Run> pairedRuns,List<Probe> probes,
                LandmarkProof024.Attempt rebuiltTarget,Run oracleEdge) {}
    private record Entry(Induction019.Fact fact,List<Induction019.Fact> context) {}

    public static void main(String[] args) throws Exception {
        Factory012.check(Path.of("V025_FORENSIC_PROTOCOL.md"),"543c9bca7ed178d57056b72e7454c75c14261b0057e961f5f1eab3a8f558e414");
        var home=Files.createDirectories(Path.of(args[0]));
        var input=PRIOR.resolve("qualified-prospective/bidirectional/trials.json");
        var hashes=new LinkedHashMap<String,String>();
        for(var line:Files.readAllLines(PRIOR.resolve("evidence.sha256"))) hashes.put(line.substring(66),line.substring(0,64));
        check(input,hashes);
        var trials=List.of(JsonFiles.JSON.readValue(input.toFile(),LandmarkCampaign024.Trial[].class)).stream()
            .filter(trial->trial.problem().horizon()==3).toList();
        if(trials.size()!=8||trials.stream().filter(t->t.problem().world().family().equals("tree")).count()!=4)
            throw new IllegalStateException("Unexpected forensic docket");
        var verifier=ObservationStudy.verifier();
        var rows=new ArrayList<Case>();
        for(int i=0;i<trials.size();i++) {
            var trial=trials.get(i);
            var job=Files.createDirectories(home.resolve(trial.problem().id()));
            var record=job.resolve("case.json");
            var row=Files.exists(record)?JsonFiles.JSON.readValue(record.toFile(),Case.class):
                diagnose(job,trial,verifier,hashes,i);
            if(!Files.exists(record)) Storage015.commit(record,row);
            rows.add(row);
            System.out.printf("%s %s rebuilt=%s edge=%s%n",trial.problem().id(),
                row.pairedRuns().stream().map(r->(r.reordered()?"reordered":"archived")+"="+r.status()).toList(),
                row.rebuiltTarget().status(),row.oracleEdge()==null?"not-applicable":row.oracleEdge().status());
        }
        Study017.commitOrCompare(home.resolve("cases.json"),rows);
    }

    private static Case diagnose(Path out,LandmarkCampaign024.Trial trial,LeanVerifier verifier,
                                 Map<String,String> hashes,int ordinal) throws Exception {
        var problem=trial.problem();
        var spec=StrategyProblems023.spec(problem.world());
        var graph=trial.generated().nodes();
        var paired=new ArrayList<Run>();
        for(int repeat=0;repeat<2;repeat++) {
            for(int arm=0;arm<2;arm++) {
                boolean reordered=(ordinal+repeat+arm)%2==1;
                paired.add(new Replay(out.resolve("repeat-"+repeat+"-"+(reordered?"reordered":"archived")),
                    spec,graph,verifier,reordered).run());
            }
        }
        var references=references(problem,hashes);
        var proved=new LinkedHashMap<String,Induction019.Fact>();
        var probes=new ArrayList<Probe>();
        for(var lemma:references) {
            var dir=out.resolve("isolated").resolve(lemma.name());
            var alone=LandmarkProof024.prove(dir.resolve("alone"),spec,lemma.goal(),List.of(),verifier,deadline(),RULE_TESTS);
            var assisted=alone.fact()==null&&!lemma.required().isEmpty()&&proved.keySet().containsAll(lemma.required())?
                LandmarkProof024.prove(dir.resolve("with-prerequisites"),spec,lemma.goal(),
                    lemma.required().stream().map(proved::get).toList(),verifier,deadline(),RULE_TESTS):null;
            var acquired=assisted==null?alone.fact():assisted.fact();
            if(acquired!=null) proved.put(lemma.name(),acquired);
            var hit=node(graph,lemma.goal());
            boolean inPool=trial.hypotheses().candidates().stream().anyMatch(c->matches(c.goal(),lemma.goal()));
            var parents=lemma.required().stream().map(name->references.stream().filter(l->l.name().equals(name)).findFirst().orElseThrow())
                .map(parent->node(graph,parent.goal())).toList();
            boolean hasEdge=hit!=null&&parents.stream().noneMatch(java.util.Objects::isNull)&&
                hit.alternatives().stream().anyMatch(p->p.required().containsAll(parents.stream().map(Node::id).toList()));
            probes.add(new Probe(lemma,inPool,hit==null?null:hit.id(),hasEdge,alone,assisted));
        }
        var combined=LandmarkProof024.prove(out.resolve("rebuilt-target"),spec,problem.goal(),List.copyOf(proved.values()),
            verifier,deadline(),RULE_TESTS);
        var edge=problem.world().family().equals("tree")?missingFlattenEdge(graph,probes):null;
        var patched=edge==null?null:new Replay(out.resolve("oracle-edge"),spec,edge,verifier,true).run();
        return new Case(problem,Experiment.digest(JsonFiles.JSON.writeValueAsString(graph)),List.copyOf(paired),
            List.copyOf(probes),combined,patched);
    }

    private static List<Node> missingFlattenEdge(List<Node> graph,List<Probe> probes) {
        var flatten=probes.stream().filter(p->p.lemma().name().equals("flattenC")).findFirst().orElseThrow();
        var append=probes.stream().filter(p->p.lemma().name().equals("combineC")).findFirst().orElseThrow();
        if(flatten.graphNode()==null||append.graphNode()==null||flatten.graphHasRequiredEdge()) return null;
        return graph.stream().map(node->{
            if(!node.id().equals(flatten.graphNode())) return node;
            var plans=new ArrayList<>(node.alternatives());
            plans.add(new Plan("diagnostic-flatten-prerequisite",List.of(append.graphNode())));
            return new Node(node.id(),node.goal(),plans);
        }).toList();
    }

    private static Node node(List<Node> graph,Goal goal) {
        return graph.stream().filter(n->matches(n.goal(),goal)).findFirst().orElse(null);
    }
    private static boolean matches(Goal a,Goal b) { return Lineage019.canonical(a).equals(Lineage019.canonical(b)); }
    private static long deadline() { return System.nanoTime()+MILLIS*1_000_000L; }

    private static List<Lemma> references(LandmarkProblems024.Problem p,Map<String,String> hashes) throws Exception {
        boolean tree=p.world().family().equals("tree");
        Sort carrier=tree?Sort.Tree:Sort.Seq;
        String map=tree?"seqstratC":"stratC";
        var x=t("x0");var y=t("x1");
        var out=new ArrayList<Lemma>();
        out.add(new Lemma("fusion",goal(List.of(carrier),t("stratA",t("stratB",x)),t("stratC",x)),List.of()));
        out.add(new Lemma("combineC",goal(List.of(Sort.Seq,Sort.Seq),t(map,t("cat",x,y)),t("cat",t(map,x),t(map,y))),List.of()));
        if(tree) out.add(new Lemma("flattenC",goal(List.of(Sort.Tree),t("flatten",t("stratC",x)),t(map,t("flatten",x))),List.of("combineC")));
        out.add(new Lemma("reverseC",goal(List.of(Sort.Seq),t("rev",t(map,x)),t(map,t("rev",x))),List.of("combineC")));
        var directory=PRIOR.resolve("prospective-feasibility").resolve(p.world().id());
        var source=directory.resolve("Candidate.lean");
        var audit=directory.resolve("audit.json");
        check(source,hashes);check(audit,hashes);
        var receipt=JsonFiles.JSON.readValue(audit.toFile(),LeanVerifier.Checked.class);
        Factory012.check(source,receipt.batch().sourceSha256());
        var headers=new HashSet<String>();
        try(var lines=Files.lines(source)) {
            lines.filter(line->line.startsWith("theorem ")).forEach(line->{
                int separator=line.indexOf(" := ");
                if(separator>=0) headers.add(line.substring(0,separator));
            });
        }
        for(var l:out) {
            var decision=receipt.roots().get("Genesis."+l.name());
            if(!headers.contains("theorem "+l.name()+" : "+l.goal().lean())||decision==null||
                decision.status()!=LeanVerifier.Status.VERIFIED||!decision.axioms().isEmpty()||!decision.forbidden().isEmpty()||
                !decision.dependencies().stream().filter(n->out.stream().anyMatch(c->n.equals("Genesis."+c.name()))).toList().equals(
                    l.required().stream().map(n->"Genesis."+n).sorted().toList()))
                throw new IllegalStateException("Reference statement or dependencies changed: "+l.name());
        }
        return List.copyOf(out);
    }

    private static Goal goal(List<Sort> scope,Term a,Term b) { return new Goal(scope,null,List.of(),new Eq(a,b)); }
    private static void check(Path file,Map<String,String> hashes) throws Exception {
        var sha=hashes.get(file.toString());
        if(sha==null) throw new IllegalStateException("File outside authenticated v0.24 manifest: "+file);
        Factory012.check(file,sha);
    }

    private static final class Replay {
        private final Path output;
        private final Spec spec;
        private final Map<String,Node> nodes=new LinkedHashMap<>();
        private final LeanVerifier verifier;
        private final boolean reorder;
        private final long start;
        private final long end;
        private final Map<String,Entry> admitted=new LinkedHashMap<>();
        private final List<Event> events=new ArrayList<>();
        private int serial,hits;

        Replay(Path output,Spec spec,List<Node> graph,LeanVerifier verifier,boolean reorder) {
            this.start=System.nanoTime();
            this.end=start+MILLIS*1_000_000L;
            this.output=output;this.spec=spec;this.verifier=verifier;this.reorder=reorder;
            var canonical=new HashSet<String>();
            for(var n:graph) {
                spec.check(n.goal());
                if(nodes.putIfAbsent(n.id(),n)!=null||!canonical.add(Lineage019.canonical(n.goal())))
                    throw new IllegalArgumentException("Duplicate graph goal");
            }
            validate("target",new HashSet<>(),new HashSet<>());
        }

        private void validate(String id,HashSet<String> active,HashSet<String> done) {
            if(done.contains(id)) return;
            if(!nodes.containsKey(id)||!active.add(id)) throw new IllegalArgumentException("Invalid graph");
            for(var plan:nodes.get(id).alternatives()) for(var need:plan.required()) validate(need,active,done);
            active.remove(id);
            done.add(id);
        }

        Run run() throws Exception {
            var found=resolve("target");
            long elapsed=System.nanoTime()-start;
            var fact=found!=null&&elapsed<=MILLIS*1_000_000L?found.fact():null;
            return new Run(reorder,fact!=null?"VERIFIED":elapsed>=MILLIS*1_000_000L?"CENSORED":"UNRESOLVED",
                fact,List.copyOf(events),hits,elapsed);
        }

        private Entry resolve(String id) throws Exception {
            if(System.nanoTime()>=end||serial>=ATTEMPTS) return null;
            if(admitted.containsKey(id)) { hits++;return admitted.get(id); }
            var node=nodes.get(id);
            var plans=new ArrayList<>(node.alternatives());
            if(reorder) plans.sort(Comparator.comparing(p->p.required().isEmpty()));
            for(var plan:plans) {
                var ordered=new ArrayList<>(plan.required());
                if(reorder) ordered.sort(Comparator.comparingInt(this::dependencyEdges).reversed());
                var children=new LinkedHashMap<String,Entry>();
                for(var prerequisite:ordered) {
                    var proof=resolve(prerequisite);
                    if(proof==null) break;
                    children.put(prerequisite,proof);
                }
                if(children.size()!=plan.required().size()) {
                    events.add(new Event(id,plan.origin(),"PREREQUISITE_UNRESOLVED",ordered,null));
                    continue;
                }
                if(System.nanoTime()>=end||serial>=ATTEMPTS) return null;
                // Keep proof inputs in original edge order, even when execution order differs.
                var context=new LinkedHashMap<String,Induction019.Fact>();
                for(var prerequisite:plan.required()) {
                    var child=children.get(prerequisite);
                    for(var ancestor:child.context()) context.putIfAbsent(ancestor.id(),ancestor);
                    context.putIfAbsent(child.fact().id(),child.fact());
                }
                var facts=List.copyOf(context.values());
                var attempt=LandmarkProof024.prove(output.resolve(id+"-"+serial++),spec,node.goal(),facts,verifier,end,RULE_TESTS);
                events.add(new Event(id,plan.origin(),attempt.status(),ordered,attempt));
                if(attempt.fact()!=null) {
                    var retained=new Entry(attempt.fact(),facts);
                    admitted.put(id,retained);
                    return retained;
                }
            }
            return null;
        }

        private int dependencyEdges(String child) {
            return (int)nodes.get(child).alternatives().stream().filter(p->!p.required().isEmpty()).count();
        }
    }

    private LandmarkForensics025() {}
}
