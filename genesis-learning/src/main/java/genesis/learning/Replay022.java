package genesis.learning;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * One supervised replay comparison drawing on Ross et al. (AISTATS 2011), Anthony et al.
 * (NeurIPS 2017), and Jiang et al. (ICML 2021). The learning-progress signal is audited
 * proof completion on training-side probes.
 */
public final class Replay022 {
    private static final Path PARENT=Path.of("runs/v021-agent/model/step-128.bin");
    private static final List<String> ARMS=List.of("teacher","experience","adaptive");
    private record Row(String task,String family,String mechanism,int[] tokens,int proofStart,String split) {
        Transformer012.Example example() { return new Transformer012.Example(tokens,proofStart,family,mechanism,0,split); }
        String group() { return family+"/"+mechanism; }
        String bin() { return task+"/"+(tokens.length-proofStart)+"/"+tokens.length; }
    }
    private record Point(int step,int verified,long labels,double averageLoss,String sha256,String checkpoint) {}

    public static void main(String[] args) throws Exception {
        var run=Path.of(args[0]);
        switch(args[1]) {
            case "controls" -> controls(run);
            case "run" -> run(run);
            case "final" -> evaluate(run);
            default -> throw new IllegalArgumentException("Expected controls, run or final");
        }
    }

    private static Object invoke(String name,Class<?>[] signature,Object... args) throws Exception {
        try {
            return Class.forName("genesis.Experience022").getMethod(name,signature).invoke(null,args);
        } catch(java.lang.reflect.InvocationTargetException problem) {
            if(problem.getCause() instanceof Exception failure) throw failure;
            throw new IllegalStateException(problem.getCause());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String,Integer> assess(Path run,String role,String arm,long seed,String tag,Function<int[],float[]> model) throws Exception {
        return (Map<String,Integer>)invoke("assess",new Class<?>[]{Path.class,String.class,String.class,long.class,String.class,Function.class},
            run,role,arm,seed,tag,model);
    }

    private static boolean acquire(Path run,Function<int[],float[]> model) throws Exception {
        return (boolean)invoke("acquire",new Class<?>[]{Path.class,Function.class},run,model);
    }

    private static void challenges(Path run,Function<int[],float[]> model,Map<String,Integer> competence) throws Exception {
        invoke("challenges",new Class<?>[]{Path.class,Function.class,Map.class},run,model,competence);
    }

    public static void run(Path run) throws Exception {
        try(var frozen=parent(false);var pred=frozen.prediction()) {
            var model=(Function<int[],float[]>)pred::next;
            controls(run,model);
            if(!acquire(run,model)) { System.out.println("Acquisition gate closed");return; }
            var probe=assess(run,"probe","neural",31,"frozen",model);
            challenges(run,model,probe);
            fit(run,probe);
        }
    }

    public static void controls(Path run) throws Exception {
        try(var frozen=parent(false);var pred=frozen.prediction()) {
            controls(run,pred::next);
        }
    }

    private static void controls(Path run,Function<int[],float[]> model) throws Exception {
        for(long seed:new long[]{31,83,149}) {
            control(run,"random",seed,"random-"+seed,null);
            control(run,"random-hybrid",seed,"random-hybrid-"+seed,null);
        }
        control(run,"symbolic",31,"symbolic",null);
        control(run,"neural",31,"neural",model);
        control(run,"neural-hybrid",31,"neural-hybrid",model);
    }

    private static void control(Path run,String arm,long seed,String tag,Function<int[],float[]> model) throws Exception {
        if(!Files.exists(run.resolve("comparisons/control").resolve(tag).resolve("trials.json")))
            assess(run,"control",arm,seed,tag,model);
    }

    private static Transformer012 parent(boolean reset) throws Exception {
        var model=new Transformer012(124,64,2,215771L);
        try {
            model.load(PARENT);
            if(reset) resetOptimizer(model);
            return model;
        } catch(Exception failure) { model.close();throw failure; }
    }

    private static void resetOptimizer(Transformer012 model) throws Exception {
        var updates=Transformer012.class.getDeclaredField("updates");
        updates.setAccessible(true);
        updates.setLong(model,0);
        var parameters=Transformer012.class.getDeclaredField("parameters");
        parameters.setAccessible(true);
        for(var parameter:(Iterable<?>)parameters.get(model)) for(var name:List.of("first","second")) {
            var accessor=parameter.getClass().getDeclaredMethod(name);
            accessor.setAccessible(true);
            Arrays.fill((float[])accessor.invoke(parameter),0);
        }
    }

    private static List<Row> rows(Path file) throws Exception {
        return List.of(Data.JSON.readValue(file.toFile(),Row[].class));
    }

    private static Map<String,List<Row>> bins(List<Row> rows) {
        var result=new TreeMap<String,List<Row>>();
        for(var row:rows) result.computeIfAbsent(row.bin(),key->new ArrayList<>()).add(row);
        return result;
    }

    private static void fit(Path run,Map<String,Integer> baseline) throws Exception {
        var history=rows(Path.of("runs/v021-agent/training.json")).stream()
            .collect(java.util.stream.Collectors.groupingBy(Row::family,TreeMap::new,java.util.stream.Collectors.toList()));
        var historicalFamilies=new ArrayList<>(history.values());
        Data.require(historicalFamilies.size()==4,"Incomplete historical family replay");
        var agent=bins(rows(run.resolve("agent-experience.json")));
        var teacher=bins(rows(run.resolve("teacher-experience.json")));
        var common=agent.keySet().stream().filter(teacher::containsKey).toList();
        Data.require(!common.isEmpty(),"No matched treatment lengths");
        var schedule=new ArrayList<String>();
        var random=new Random(227139);
        var weightedBins=new ArrayList<String>();
        for(var bin:common) for(int i=0;i<Math.min(agent.get(bin).size(),teacher.get(bin).size());i++) weightedBins.add(bin);
        for(int i=0;i<384;i++) schedule.add(weightedBins.get(random.nextInt(weightedBins.size())));
        Fit014.save(run.resolve("matched-treatment-bins.json"),schedule);
        for(var arm:ARMS) {
            var source=arm.equals("teacher")?teacher:agent;
            var out=Files.createDirectories(run.resolve("models").resolve(arm));
            if(Files.exists(out.resolve("selected.json"))) continue;
            try(var model=parent(true)) {
                var historyRandom=new Random(22271);
                var treatmentRandom=new Random(22277);
                var points=new ArrayList<Point>();
                var distinct=new java.util.HashSet<String>();
                var weights=new TreeMap<String,Double>();
                if(arm.equals("adaptive")) for(var list:agent.values()) for(var row:list) {
                    int solved=baseline.getOrDefault(row.group(),0);
                    weights.put(row.group(),solved==0?1.5:solved<3?2.0:0.75);
                }
                Map<String,Integer> previous=baseline;
                long labels=0, inputTokens=0, attentionPositions=0;
                double losses=0;
                for(int step=1;step<=96;step++) {
                    var batch=new ArrayList<Transformer012.Example>();
                    for(int i=0;i<4;i++) {
                        var family=historicalFamilies.get(i);
                        batch.add(family.get(historyRandom.nextInt(family.size())).example());
                        var candidate=source.get(schedule.get(4*(step-1)+i));
                        var row=choose(candidate,weights,treatmentRandom);
                        batch.add(row.example());
                        distinct.add(Arrays.toString(row.tokens()));
                    }
                    for(var row:batch) {
                        labels+=row.sequence().length-row.proofStart();
                        inputTokens+=row.sequence().length;
                    }
                    int padded=batch.stream().mapToInt(example->example.sequence().length-1).max().orElseThrow();
                    attentionPositions+=8L*padded*padded;
                    losses+=model.trainProofTargets(batch);
                    if(step%32!=0) continue;
                    var weightsPath=out.resolve("step-"+step+".bin");
                    if(!Files.exists(weightsPath)) model.save(weightsPath);
                    else {
                        var replay=Files.createTempDirectory(out,"resume-check-").resolve("weights.bin");
                        model.save(replay);
                        Data.require(Data.sha(replay).equals(Data.sha(weightsPath)),"Replay drift");
                        Files.delete(replay);Files.delete(replay.getParent());
                    }
                    try(var pred=model.prediction()) {
                        var score=assess(run,"validation","neural",31,arm+"-"+step,pred::next);
                        points.add(new Point(step,score.get("total"),labels,losses/step,Data.sha(weightsPath),weightsPath.getFileName().toString()));
                        if(arm.equals("adaptive")&&step<96) {
                            var current=assess(run,"probe","neural",31,arm+"-"+step,pred::next);
                            for(var entry:weights.entrySet()) {
                                int delta=current.getOrDefault(entry.getKey(),0)-previous.getOrDefault(entry.getKey(),0);
                                int solved=current.getOrDefault(entry.getKey(),0);
                                entry.setValue(Math.max(.5,Math.min(3,entry.getValue()+.65*delta+(solved==0?.25:0))));
                            }
                            previous=current;
                            Fit014.save(out.resolve("curriculum-"+step+".json"),weights);
                        }
                    }
                    Fit014.save(out.resolve("progress.json"),points);
                }
                var best=points.stream().max(java.util.Comparator.comparingInt(Point::verified).thenComparingInt(p->-p.step())).orElseThrow();
                Fit014.save(out.resolve("exposure.json"),Map.of("distinctTreatmentSequences",distinct.size(),"replaySamples",384,
                    "treatmentSamples",384,"targetTokens",labels,"inputTokens",inputTokens,"paddedAttentionPositions",attentionPositions,
                    "optimizerUpdates",model.updates()));
                Fit014.save(out.resolve("selected.json"),best);
            }
        }
        var commitments=new TreeMap<String,String>();
        for(var arm:ARMS) commitments.put(arm,Data.sha(run.resolve("models").resolve(arm).resolve("selected.json")));
        Fit014.save(run.resolve("frozen-selections.json"),commitments);
    }

    private static Row choose(List<Row> rows,Map<String,Double> weights,Random random) {
        double remaining=random.nextDouble()*rows.stream().mapToDouble(r->1+weights.getOrDefault(r.group(),0.0)).sum();
        for(var row:rows) {
            remaining-=1+weights.getOrDefault(row.group(),0.0);
            if(remaining<=0) return row;
        }
        return rows.getLast();
    }

    public static void evaluate(Path run) throws Exception {
        var commitments=Data.JSON.readTree(run.resolve("frozen-selections.json").toFile());
        for(var arm:ARMS) Data.require(Data.sha(run.resolve("models").resolve(arm).resolve("selected.json")).equals(commitments.required(arm).asText()),
            "Selection commitment mismatch");
        try(var frozen=parent(false);var pred=frozen.prediction()) {
            assess(run,"assessment","neural",31,"frozen",pred::next);
            assess(run,"assessment","neural-hybrid",31,"frozen-hybrid",pred::next);
            assess(run,"retention","neural",31,"frozen",pred::next);
            invoke("unplanted",new Class<?>[]{Path.class,Function.class},run,(Function<int[],float[]>)pred::next);
            assess(run,"unplanted-assessment","neural",31,"frozen",pred::next);
        }
        assess(run,"assessment","symbolic",31,"symbolic",null);
        for(long seed:new long[]{31,83,149}) {
            assess(run,"assessment","random",seed,"random-"+seed,null);
            assess(run,"assessment","random-hybrid",seed,"random-hybrid-"+seed,null);
        }
        for(var arm:ARMS) {
            var folder=run.resolve("models").resolve(arm);
            var point=Data.JSON.readValue(folder.resolve("selected.json").toFile(),Point.class);
            var weights=folder.resolve(point.checkpoint());
            Data.require(Data.sha(weights).equals(point.sha256()),"Frozen weights mismatch");
            try(var model=parent(false)) {
                model.load(weights);
                try(var pred=model.prediction()) {
                    assess(run,"assessment","neural",31,arm,pred::next);
                    assess(run,"retention","neural",31,arm,pred::next);
                    assess(run,"unplanted-assessment","neural",31,arm,pred::next);
                }
            }
        }
        invoke("skeptic",new Class<?>[]{Path.class},run);
    }

    private Replay022() {}
}
