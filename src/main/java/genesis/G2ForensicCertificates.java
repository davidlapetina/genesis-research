package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static genesis.G2ExperimentTerms.*;
import static genesis.G2ExperimentProof.*;

final class G2ForensicCertificates {
    private static final Path PROTOCOL=Path.of("GENESIS2_FINAL_FORENSIC_PROTOCOL.md");
    private static final int CAP=180_000, STEP_CAP=10_000;

    record Case(long seed,int width,int ordinal,Expr original,Hypothesis hypothesis,List<Wrapped> workload,
                long originalConstructionNanos,int originalSplitNodes,int historicalSymbolicOperations,
                long historicalSymbolicNanos) {}
    record Compiled(String status,String term,List<LeanVerifier.Declaration> shared,int operations,int nodes,int values,
                    int certificates,long nanos) {}
    record Attempt(String order,String status,int operations,int nodes,int values,int certificates,long constructionNanos,
                   long verificationNanos,long proofBytes,long sourceBytes,long inclusiveNanos,Receipt receipt) {}
    record Utility(int rawVisits,int reducedVisits,boolean thresholdReached) {}
    record Row(long seed,int width,int ordinal,int oldSplitNodes,long oldArchivedNanos,Plan splitReplay,List<Attempt> attempts,
               int fromNodes,int toNodes,Utility certifiedUtility) {}

    public static void main(String[] args) throws Exception {
        if(args.length!=3) throw new IllegalArgumentException("Expected output, opened archive and protocol digest");
        Factory012.check(PROTOCOL,args[2]);
        var out=Files.createDirectory(Path.of(args[0]));
        var archive=Path.of(args[1]);
        var cases=cases(archive);
        Storage015.commit(out.resolve("docket.json"),cases);
        var verifier=ObservationStudy.verifier();
        var rows=new ArrayList<Row>();
        for(var c:cases) {
            var directory=Files.createDirectory(out.resolve(c.seed()+"-"+c.ordinal()));
            var split=plan(c.original(),c.hypothesis().expression(),c.width());
            var attempts=new ArrayList<Attempt>();
            for(var order:List.of("natural","syntax-first"))
                attempts.add(run(directory,c,order,verifier));
            boolean accepted=attempts.stream().anyMatch(a->a.status().equals("VERIFIED"));
            var result=new Row(c.seed(),c.width(),c.ordinal(),c.originalSplitNodes(),c.originalConstructionNanos(),split,
                attempts,c.original().size(),c.hypothesis().expression().size(),accepted?utility(c):null);
            Storage015.commit(directory.resolve("row.json"),result);
            rows.add(result);
            System.out.printf("%d/%d split %s, diagram %s, workload %s%n",c.seed(),c.ordinal(),split.method(),
                attempts.stream().map(Attempt::status).toList(),result.certifiedUtility());
        }
        Storage015.commit(out.resolve("result.json"),rows);
    }

    private static List<Case> cases(Path archive) throws Exception {
        var worldRows=Study017.read(archive.resolve("run/study.json"));
        var dockets=JsonFiles.JSON.readValue(archive.resolve("run/docket.json").toFile(),Docket[].class);
        var cases=new ArrayList<Case>();
        for(var w:worldRows) {
            long seed=w.required("seed").asLong();
            var d=java.util.Arrays.stream(dockets).filter(x->x.world().seed()==seed).findFirst().orElseThrow();
            for(var arm:w.required("arms")) if(arm.required("name").asText().equals("symbolic")) {
                int i=0;
                for(var cert:arm.required("certificates")) {
                    int ordinal=i++;
                    var p=cert.required("plan");
                    if(!p.required("method").asText().equals("censored")||!cert.required("receipt").isNull()) continue;
                    var h=JsonFiles.JSON.treeToValue(cert.required("hypothesis"),Hypothesis.class);
                    if(!d.proposals().contains(h)) throw new IllegalStateException("Proposal is outside the frozen docket");
                    cases.add(new Case(seed,d.world().width(),ordinal,d.world().expression(),h,d.followup(),
                        p.required("constructionNanos").asLong(),p.required("splitNodes").asInt(),
                        arm.required("symbolicOperations").asInt(),arm.required("symbolicNanos").asLong()));
                }
            }
        }
        if(cases.size()!=5) throw new IllegalStateException("Unexpected forensic docket");
        return List.copyOf(cases);
    }

    private static Attempt run(Path directory,Case c,String order,LeanVerifier verifier) throws Exception {
        long start=System.nanoTime();
        var compiler=new Compiler(order(c,order));
        var result=compiler.compile(c);
        Receipt receipt=null;
        if(result.term()!=null) {
            var context=new ArrayList<>(basis());
            context.add(G2Lean.def("forensicMux","TrialBit → TrialBit → TrialBit → TrialBit",
                "fun x a b => TrialBit.rec a b x"));
            context.add(G2Lean.thm("forensicCases",
                "∀ (x : TrialBit) (f g : TrialBit → TrialBit), f TrialBit.lo = g TrialBit.lo → f TrialBit.hi = g TrialBit.hi → f x = g x",
                "fun x f g lo hi => TrialBit.rec (motive := fun v => f v = g v) lo hi x"));
            context.add(G2Lean.thm("forensicIdentity","∀ x : TrialBit, x = forensicMux x TrialBit.lo TrialBit.hi",
                "fun x => TrialBit.rec (motive := fun v => v = forensicMux v TrialBit.lo TrialBit.hi) rfl rfl x"));
            context.addAll(result.shared());
            receipt=verify(directory.resolve(order),verifier,context,
                theorem("forensicEquality",c.width(),c.original(),c.hypothesis().expression(),result.term()));
        }
        return new Attempt(order,receipt==null?result.status():receipt.audit().decision().status().name(),result.operations(),
            result.nodes(),result.values(),result.certificates(),result.nanos(),receipt==null?0:receipt.nativeNanos(),
            result.term()==null?0:result.term().getBytes(java.nio.charset.StandardCharsets.UTF_8).length+
                result.shared().stream().mapToLong(d->d.source().getBytes(java.nio.charset.StandardCharsets.UTF_8).length).sum(),
            receipt==null?0:receipt.sourceBytes(),System.nanoTime()-start,receipt);
    }

    private static List<Integer> order(Case c,String mode) {
        var indices=new LinkedHashSet<Integer>();
        if(mode.equals("syntax-first")) for(var e:c.original().nodes()) if(e.op()==Op.VARIABLE) indices.add(e.index());
        IntStream.range(0,c.width()).forEach(indices::add);
        return List.copyOf(indices);
    }

    private static Utility utility(Case c) {
        var raw=new Counter(Integer.MAX_VALUE);
        var compressed=new Counter(Integer.MAX_VALUE);
        for(var task:c.workload()) {
            boolean a=task.apply(c.original()).demand(task.assignment(),raw,new HashMap<>());
            boolean b=task.apply(c.hypothesis().expression()).demand(task.assignment(),compressed,new HashMap<>());
            if(a!=b) throw new IllegalStateException("Verified circuit disagrees under executable semantics");
        }
        return new Utility(raw.n,compressed.n,compressed.n*5<=raw.n*4);
    }

    private static final class Compiler {
        record Value(String expression,String proof,int root) {}
        final Counter work=new Counter(CAP);
        final Counter emitted=new Counter(STEP_CAP);
        final Diagram engine;
        final Map<Integer,String> nodes=new HashMap<>();
        final Map<Diagram.Apply,String> laws=new LinkedHashMap<>();
        final Map<Expr,Value> values=new HashMap<>();
        final ArrayList<LeanVerifier.Declaration> body=new ArrayList<>();
        private static final String ENV="ForensicIndex → TrialBit";

        Compiler(List<Integer> order) {
            engine=new Diagram(order,work);
            var enumeration=IntStream.range(0,order.size()).mapToObj(i->"  | k"+i).toList();
            body.add(new LeanVerifier.Declaration("Genesis.ForensicIndex","inductive",
                "inductive ForensicIndex : Type where\n"+String.join("\n",enumeration),null));
        }

        Compiled compile(Case c) {
            long start=System.nanoTime();
            try {
                int a=engine.compile(c.original()),b=engine.compile(c.hypothesis().expression());
                if(a!=b) return result("DIAGRAMS_DISAGREE",null,start);
                var l=expression(c.original());
                var r=expression(c.hypothesis().expression());
                var variables=IntStream.range(0,c.width()).mapToObj(i->"x"+i).toList();
                String environment="(fun i => ForensicIndex.rec (motive := fun _ => TrialBit) "+String.join(" ",variables)+" i)";
                String left=l.proof().replace(" env)"," "+environment+")");
                String right=r.proof().replace(" env)"," "+environment+")");
                var term=lambda(c.width(),call("Eq.trans",left,call("Eq.symm",right)));
                return result("CONSTRUCTED",term,start);
            } catch(Limit cap) {
                return result("CONSTRUCTION_CENSORED",null,start);
            }
        }

        private Compiled result(String status,String term,long start) {
            return new Compiled(status,term,List.copyOf(body),work.n,engine.nodes.size()-2,values.size()+nodes.size(),
                laws.size()+values.size(),System.nanoTime()-start);
        }

        private Value expression(Expr e) {
            var old=values.get(e);
            if(old!=null) return old;
            int id=engine.compiled.get(e);
            String v,node=reference(id),cert;
            if(e.left()==null) {
                v=e.op()==Op.VARIABLE?input(e.index()):e.lean();
                cert=call(e.op()==Op.VARIABLE?"forensicIdentity":"Eq.refl",v);
            } else {
                var a=expression(e.left());
                String proof,value;
                if(e.right()==null) {
                    value=call("trialNot",a.expression());
                    proof=call("congrArg","trialNot",a.proof());
                    cert=call("Eq.trans",proof,law(e.op(),a.root(),0));
                } else {
                    var b=expression(e.right());
                    var op=symbol(e.op());
                    value=call(op,a.expression(),b.expression());
                    var first=call("congrArg","(fun v => "+call(op,"v",b.expression())+")",a.proof());
                    var second=call("congrArg",call(op,reference(a.root())),b.proof());
                    proof=call("Eq.trans",first,second);
                    cert=call("Eq.trans",proof,law(e.op(),a.root(),b.root()));
                }
                String name="e"+values.size();
                append(G2Lean.def(name,"("+ENV+") → TrialBit","fun env => "+value));
                v=call(name,"env");
            }
            String name="c"+values.size();
            append(G2Lean.thm(name,"∀ env : "+ENV+", "+v+" = "+node,"fun env => "+cert));
            var result=new Value(v,call(name,"env"),id);
            values.put(e,result);
            return result;
        }

        private String law(Op op,int a,int b) {
            if(a<2&&b<2) return "rfl";
            var key=new Diagram.Apply(op,a,b);
            var prior=laws.get(key);
            if(prior!=null) return call(prior,"env");
            int result=engine.memo.get(key);
            var l=engine.nodes.get(a);
            var r=engine.nodes.get(b);
            int top=Math.min(l.rank(),r.rank());
            int a0=l.rank()==top?l.low():a,a1=l.rank()==top?l.high():a;
            int b0=r.rank()==top?r.low():b,b1=r.rank()==top?r.high():b;
            var lo=law(op,a0,b0);var hi=law(op,a1,b1);
            String type=apply(op,reference(a),reference(b))+" = "+reference(result);
            String f="(fun v => "+apply(op,branch(a,top),branch(b,top))+")";
            String g="(fun v => "+branch(result,top)+")";
            String name="p"+laws.size();
            append(G2Lean.thm(name,"∀ env : "+ENV+", "+type,"fun env => "+
                call("forensicCases",input(engine.order.get(top)),f,g,lo,hi)));
            laws.put(key,name);
            return call(name,"env");
        }

        private String branch(int id,int rank) {
            var node=engine.nodes.get(id);
            if(node.rank()!=rank) return reference(id);
            return call("forensicMux","v",reference(node.low()),reference(node.high()));
        }

        private String reference(int id) {
            if(id<2) return id==0?"TrialBit.lo":"TrialBit.hi";
            var old=nodes.get(id);
            if(old!=null) return call(old,"env");
            var node=engine.nodes.get(id);
            String value=call("forensicMux",input(engine.order.get(node.rank())),reference(node.low()),reference(node.high()));
            String name="d"+id;
            append(G2Lean.def(name,"("+ENV+") → TrialBit","fun env => "+value));
            nodes.put(id,name);
            return call(name,"env");
        }

        private static String input(int index) { return call("env","ForensicIndex.k"+index); }
        private void append(LeanVerifier.Declaration declaration) { emitted.tick();body.add(declaration); }
        private static String apply(Op op,String a,String b) {
            return op==Op.NOT?call("trialNot",a):call(symbol(op),a,b);
        }
    }

    private static String call(String name,String... args) { return "("+name+" "+String.join(" ",args)+")"; }

    private G2ForensicCertificates() {}
}
