package genesis.learning;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Randomly initialized next-token backbone for repair actions and successor-state labels. */
public final class WorldModel020 {
    private static final long SEED=200571;
    private static final int VOCABULARY=112, WIDTH=64, LAYERS=2;

    public static void main(String[] args) throws Exception {
        String mode=args[0];
        if(mode.equals("probe")) {
            try(var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,SEED);
                var predictor=model.prediction()) {
                var logits=predictor.next(new int[]{1,3,24,4,6,32,32,7,13});
                Data.require(logits.length==VOCABULARY,"Unexpected successor predictor shape");
                for(float value:logits) Data.require(Float.isFinite(value),"Nonfinite prediction");
                System.out.printf("{\"parameters\":%d,\"outputs\":%d,\"updates\":%d,\"initialization\":\"random\"}%n",
                    model.count(),logits.length,model.updates());
            }
            return;
        }
        var run=Path.of(args[1]).toRealPath();
        var qualification=Data.read(run.resolve("qualification.json"));
        Data.require(qualification.required("qualified").asBoolean()&&qualification.required("useful").asInt()>=60&&
            qualification.required("lineages").asInt()>=6,"The v0.20 acquisition gate is closed");
        var payload=run.resolve("typed-episodes.json");
        Data.require(Data.sha(payload).equals(qualification.required("payloadSha256").asText()),"Uncommitted repair episodes");
        if(mode.equals("fit")) fit(run,payload);
        else if(mode.equals("generate")) generate(run,Path.of(args[2]));
        else throw new IllegalArgumentException("Expected probe, fit or generate");
    }

    private static void fit(Path run,Path payload) throws Exception {
        var order=new ArrayList<Transformer012.Example>();
        for(var row:Data.read(payload)) {
            var words=new ArrayList<Integer>();
            row.required("context").forEach(n->words.add(n.asInt(-1)));
            int start=words.size();
            row.required("target").forEach(n->words.add(n.asInt(-1)));
            Data.require(start>=2&&start<words.size()&&words.size()<=Transformer012.CAP&&
                words.stream().allMatch(n->n>0&&n<VOCABULARY),"Malformed context and target");
            order.add(new Transformer012.Example(words.stream().mapToInt(Integer::intValue).toArray(),start,
                row.required("lineage").asText(),row.required("mechanism").asText(),0,"factory-"+order.size()));
        }
        Data.require(order.size()>=60,"Insufficient compact examples");
        var output=run.resolve("learning");
        if(Files.exists(output.resolve("manifest.json"))) throw new IllegalStateException("The existing training archive is immutable");
        Files.createDirectories(output);
        var rng=new Random(SEED);
        try(var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,SEED)) {
            long seen=0;
            for(int epoch=0;epoch<8 && model.updates()<768;epoch++) {
                Collections.shuffle(order,rng);
                for(int offset=0;offset<order.size()&&model.updates()<768;offset+=8) {
                    var batch=order.subList(offset,Math.min(order.size(),offset+8));
                    Data.require(Float.isFinite(model.trainProofTargets(batch)),"Nonfinite supervised update");
                    seen+=batch.size();
                }
            }
            var checkpoint=output.resolve("weights.bin");
            model.save(checkpoint);
            Fit014.save(output.resolve("manifest.json"),Map.of("sha256",Data.sha(checkpoint),"corpus",Data.sha(payload),
                "seed",SEED,"examples",order.size(),"exposures",seen,"updates",model.updates(),
                "parameters",model.count(),"scientificStatus","developmental; independent verification required"));
        }
    }

    private static void generate(Path run,Path context) throws Exception {
        var checkpoint=run.resolve("learning/weights.bin");
        var manifest=Data.read(run.resolve("learning/manifest.json"));
        Data.require(Data.sha(checkpoint).equals(manifest.required("sha256").asText())&&
            Data.sha(run.resolve("typed-episodes.json")).equals(manifest.required("corpus").asText()),"Model provenance mismatch");
        var prefix=new ArrayList<Integer>();
        Data.read(context).forEach(n->prefix.add(n.asInt(-1)));
        Data.require(prefix.size()>=2&&prefix.size()<Transformer012.CAP&&prefix.stream().allMatch(n->n>0&&n<VOCABULARY),
            "Malformed prompt");
        var output=new ArrayList<Integer>();
        try(var model=new Transformer012(VOCABULARY,WIDTH,LAYERS,SEED)) {
            model.load(checkpoint);
            try(var prediction=model.prediction()) {
                for(int i=0;i<60&&prefix.size()<Transformer012.CAP;i++) {
                    var logits=prediction.next(prefix.stream().mapToInt(Integer::intValue).toArray());
                    int selected=1;
                    for(int j=2;j<VOCABULARY;j++) if(logits[j]>logits[selected]) selected=j;
                    output.add(selected);prefix.add(selected);
                    if(selected==7) break;
                }
            }
        }
        System.out.println(Data.JSON.writeValueAsString(List.copyOf(output)));
    }
    private WorldModel020() {}
}
