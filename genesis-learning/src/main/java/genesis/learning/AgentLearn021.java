package genesis.learning;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/** Supervised next-action, transition and completion prediction in a newly initialized model. */
public final class AgentLearn021 {
    private static final long SEED=215771L;
    private static final int VOCABULARY=124, WIDTH=64, LAYERS=2;
    record Point(int step,int verified,long labels,long nanos,String file,String sha256,Transformer012.Validation tokenValidation) {}

    public static void main(String[] args) throws Exception {
        var run=Path.of(args[0]).toRealPath();
        var decision=Data.read(run.resolve("data.json"));
        Data.require(decision.required("developmentQualified").asBoolean(),"Insufficient authenticated development trajectories");
        var set=run.resolve("training.json"); var val=run.resolve("validation.json");
        Data.require(Data.sha(set).equals(decision.required("trainingSha256").asText())&&
            Data.sha(val).equals(decision.required("validationSha256").asText()),"Uncommitted training or validation inputs");
        var place=Files.createDirectories(run.resolve("model"));
        switch(args[1]) {
            case "fit" -> fit(run,place,set,val,WIDTH,"step-");
            case "fit-large" -> fit(run,Files.createDirectories(run.resolve("model-larger")),set,val,96,"wide-step-");
            case "assess" -> assessFrozen(run,place,args[2],args[3]);
            case "assess-large" -> {
                var location=run.resolve("model-larger");
                try(var model=new Transformer012(VOCABULARY,96,LAYERS,SEED)) {
                    model.load(selected(location));
                    try(var pred=model.prediction()) { assess(run,"development","trained","wide-frozen",pred::next); }
                }
            }
            case "diagnose" -> diagnose(place,val);
            case "self-play", "knowledge" -> {
                try(var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,SEED)) {
                    model.load(selected(place));
                    try(var pred=model.prediction()) {
                        Class.forName("genesis.Agent021").getMethod(args[1].equals("self-play")?"selfPlay":"knowledge",Path.class,Function.class)
                            .invoke(null,run,(Function<int[],float[]>)pred::next);
                    }
                }
            }
            case "lab" -> {
                var checkpoint=selected(place);
                try(var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,SEED)) {
                    model.load(checkpoint);
                    try(var pred=model.prediction()) {
                        var call=Class.forName("genesis.Agent021").getMethod("serve",Path.class,int.class,Function.class);
                        call.invoke(null,run,Integer.parseInt(args[2]),(Function<int[],float[]>)pred::next);
                        new java.util.concurrent.CountDownLatch(1).await();
                    }
                }
            }
            default -> throw new IllegalArgumentException("Expected fit, assess or lab");
        }
    }

    private static void fit(Path run,Path out,Path source,Path validation,int width,String validationTag) throws Exception {
        var selection=out.resolve("selected.json");
        if(Files.exists(selection)) { selected(out);return; }
        var training=examples(source);
        var val=examples(validation);
        var work=new ArrayList<>(training);
        var rng=new Random(SEED);
        var history=new ArrayList<Point>();
        long labels=0,start=System.nanoTime();
        int cursor=0;
        Collections.shuffle(work,rng);
        try(var model=new Transformer012(VOCABULARY,width,LAYERS,SEED)) {
            for(int step=0;step<=512;step++) {
                if(step==0||step==128||step==256||step==512) {
                    var checkpoint=out.resolve("step-"+step+".bin");
                    if(Files.exists(checkpoint)) {
                        var replay=Files.createTempDirectory(out,"verify-").resolve("weights.bin");
                        model.save(replay);
                        Data.require(Data.sha(checkpoint).equals(Data.sha(replay)),"Weight trajectory differs");
                    } else model.save(checkpoint);
                    int verified;
                    try(var predictor=model.prediction()) {
                        verified=assess(run,"validation","trained",validationTag+step,predictor::next);
                    }
                    var stats=model.validation(val);
                    var point=new Point(step,verified,labels,System.nanoTime()-start,checkpoint.getFileName().toString(),Data.sha(checkpoint),stats);
                    history.add(point);
                    Fit014.save(out.resolve("progress.json"),history);
                    System.out.printf("%d optimizer updates, %d validation proofs, %.4f token loss%n",step,verified,stats.proofLoss());
                }
                if(step==512) break;
                var batch=new ArrayList<Transformer012.Example>();
                for(int i=0;i<8;i++) {
                    if(cursor==work.size()) { Collections.shuffle(work,rng);cursor=0; }
                    var row=work.get(cursor++);
                    labels+=row.sequence().length-row.proofStart();
                    batch.add(row);
                }
                Data.require(Float.isFinite(model.trainProofTargets(batch)),"Nonfinite supervised loss");
            }
            var best=history.stream().max(Comparator.<Point>comparingInt(Point::verified).thenComparingInt(p->-p.step())).orElseThrow();
            Fit014.save(selection,best);
            Fit014.save(out.resolve("identity.json"),Map.of("parameters",model.count(),"vocabulary",VOCABULARY,"seed",SEED,
                "training",Data.sha(source),"validation",Data.sha(validation),"initialization","random","actualUpdates",model.updates(),
                "trainingExamples",training.size(),"validationExamples",val.size()));
        }
    }

    private static List<Transformer012.Example> examples(Path file) throws Exception {
        var out=new ArrayList<Transformer012.Example>();
        for(var row:Data.read(file)) {
            int[] terms=row.required("tokens").valueStream().mapToInt(n->n.asInt(-1)).toArray();
            int split=row.required("proofStart").asInt();
            Data.require(terms.length<=Transformer012.CAP && split>=2&&split<terms.length&&
                java.util.Arrays.stream(terms).allMatch(t->t>0&&t<VOCABULARY),"Malformed trajectory");
            out.add(new Transformer012.Example(terms,split,row.required("family").asText(),row.required("mechanism").asText(),
                0,row.required("task").asText()+"-"+out.size()));
        }
        return out;
    }

    private static Path selected(Path place) throws Exception {
        var selected=Data.JSON.readValue(place.resolve("selected.json").toFile(),Point.class);
        var path=place.resolve(selected.file());
        Data.require(Data.sha(path).equals(selected.sha256()),"Selected checkpoint changed");
        return path;
    }

    private static void assessFrozen(Path run,Path out,String split,String arm) throws Exception {
        try(var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,SEED)) {
            if(!arm.equals("untrained")) model.load(selected(out));
            try(var predictor=model.prediction()) {
                assess(run,split,arm,"frozen",predictor::next);
            }
        }
    }

    private static void diagnose(Path out,Path val) throws Exception {
        var metrics=new java.util.TreeMap<String,Object>();
        var rows=examples(val);
        for(var mode:List.of("untrained","trained")) {
            var tasks=new java.util.TreeMap<String,Object>();
            try(var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,SEED)) {
                if(mode.equals("trained")) model.load(selected(out));
                try(var predictor=model.prediction()) {
                    for(var task:List.of("action","successor","value")) {
                        var group=rows.stream().filter(r->r.id().startsWith(task+"-")).toList();
                        var token=model.validation(group);
                        int matches=0;
                        double squared=0;
                        if(!task.equals("successor")) for(var example:group) {
                            var logits=predictor.next(java.util.Arrays.copyOf(example.sequence(),example.proofStart()));
                            int target=example.sequence()[example.proofStart()];
                            int lower=task.equals("action")?1:18;
                            int upper=task.equals("action")?7:19;
                            int prediction=lower;
                            for(int i=lower+1;i<=upper;i++) if(logits[i]>logits[prediction]) prediction=i;
                            if(prediction==target) matches++;
                            if(task.equals("value")) {
                                double probability=1.0/(1.0+Math.exp(logits[19]-logits[18]));
                                squared+=Math.pow(probability-(target==18?1:0),2);
                            }
                        }
                        tasks.put(task,Map.of("examples",group.size(),"tokenLoss",token.proofLoss(),
                            "correctTokens",token.proofCorrect(),"tokens",token.proofTokens(),"firstDecisionCorrect",matches,
                            "valueBrier",task.equals("value")?squared/Math.max(1,group.size()):0));
                    }
                }
            }
            metrics.put(mode,tasks);
        }
        Fit014.save(out.resolve("diagnostics.json"),metrics);
    }
    private static int assess(Path run,String split,String arm,String tag,Function<int[],float[]> scorer) throws Exception {
        var call=Class.forName("genesis.Agent021").getMethod("assess",Path.class,String.class,String.class,String.class,Function.class);
        try { return (int)call.invoke(null,run,split,arm,tag,scorer); }
        catch(InvocationTargetException problem) {
            if(problem.getCause() instanceof Exception e) throw e;
            throw problem;
        }
    }
    private AgentLearn021() {}
}
