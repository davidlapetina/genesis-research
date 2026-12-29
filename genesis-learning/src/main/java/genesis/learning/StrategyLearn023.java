package genesis.learning;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/** An independently initialized generator of compositional strategy programs. */
public final class StrategyLearn023 {
    private static final int WIDTH=64, LAYERS=2, VOCABULARY=64;
    private record Row(int[] sequence,int proofStart,String program,String definition) {}

    public static Path fit(Path data,Path home,long seed) throws Exception {
        Files.createDirectories(home);
        Path checkpoint=home.resolve("strategy.bin");
        Path metadata=home.resolve("training.json");
        var rows=List.of(Data.JSON.readValue(data.toFile(),Row[].class));
        if(Files.exists(metadata)) {
            var info=Data.JSON.readTree(metadata.toFile());
            Data.require(info.required("weights").asText().equals(Data.sha(checkpoint))&&
                info.required("dataset").asText().equals(Data.sha(data)),"Strategy generator checkpoint changed");
            return checkpoint;
        }
        var unique=rows.stream().map(Row::definition).distinct().count();
        Data.require(rows.size()>=8&&unique>=3,"Insufficient independent strategy supervision");
        long labels=0,start=System.nanoTime();
        var losses=new ArrayList<Float>();
        var random=new Random(seed*73+23017);
        try(var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,seed)) {
            for(int step=1;step<=128;step++) {
                var batch=new ArrayList<Transformer012.Example>();
                for(int n=0;n<8;n++) {
                    var r=rows.get(random.nextInt(rows.size()));
                    batch.add(new Transformer012.Example(r.sequence(),r.proofStart(),"strategy","typed-program",0,r.program()));
                    labels+=r.sequence().length-r.proofStart();
                }
                var loss=model.trainProofTargets(batch);
                if(step%16==0) losses.add(loss);
            }
            if(Files.exists(checkpoint)) {
                var temp=Files.createTempDirectory(home,"check-").resolve("weights.bin");
                model.save(temp);
                Data.require(Data.sha(temp).equals(Data.sha(checkpoint)),"Resumed strategy weights differ");
            } else model.save(checkpoint);
            Fit014.save(metadata,Map.of("updates",model.updates(),"parameters",model.count(),"seed",seed,"labeledTokens",labels,
                "losses",losses,"dataset",Data.sha(data),"weights",Data.sha(checkpoint),"examples",rows.size(),
                "definitionPrograms",unique,"nanos",System.nanoTime()-start));
        }
        return checkpoint;
    }

    public static Generator open(Path checkpoint,long seed) throws Exception {
        var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,seed);
        try {
            model.load(checkpoint);
            return new Generator(model);
        } catch(Exception failure) { model.close();throw failure; }
    }

    public static final class Generator implements Function<int[],float[]>,AutoCloseable {
        private final Transformer012 model;
        private final Transformer012.Prediction prediction;
        private Generator(Transformer012 model) { this.model=model;prediction=model.prediction(); }
        @Override public float[] apply(int[] tokens) { return prediction.next(tokens); }
        @Override public void close() { prediction.close(); model.close(); }
    }

    private StrategyLearn023() {}
}
