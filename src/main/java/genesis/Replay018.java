package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static genesis.Theory018.*;

/** Post-outcome audit of explicit theorem ancestry in the matched withholding gains. */
public final class Replay018 {
    public static void main(String[] args) throws Exception {
        var run=Path.of(args[0]).toRealPath();
        var out=Files.createDirectories(run.resolve("dependency-replay"));
        if(Files.exists(out.resolve("outcomes.json"))) return;
        var verifier=ObservationStudy.verifier();
        var gained=Study017.read(run.resolve("analysis.json")).required("collapsedWithholdingGains");
        var graph=Study017.read(run.resolve("knowledge-graph.json"));
        var result=new ArrayList<Map<String,Object>>();
        for(var g:gained) {
            String territory=g.get(0).asText();
            long seed=g.get(1).asLong();
            int slot=g.get(2).asInt();
            var spec=Territory018.spec(territory);
            var baseline=run.resolve("trajectories/"+territory+"/"+seed+"/directed/"+slot);
            var original=JsonFiles.JSON.readValue(baseline.resolve("result.json").toFile(),Resolution.class);
            var deps=new ArrayList<Fact>();
            var proof=graph.valueStream().filter(n -> n.required("territory").asText().equals(territory) &&
                n.required("seed").asLong()==seed && n.required("slot").asInt()==slot &&
                List.of("proof","retry").contains(n.required("role").asText())).findFirst().orElseThrow();
            for(var ref:proof.required("dependencies").properties()) {
                var file=run.resolve(ref.getValue().required("certificate").asText());
                var directory=file.getParent().getParent().getParent();
                var record=JsonFiles.JSON.readValue(directory.resolve("result.json").toFile(),Resolution.class);
                var attempt=record.attempts().stream().filter(a->a.status().equals("VERIFIED") &&
                    directory.resolve(a.source()).resolve("declaration.json").equals(file)).findFirst().orElseThrow();
                admit(directory,attempt,deps);
            }
            var ordered=new ArrayList<Fact>();
            var unplaced=new ArrayList<>(deps);
            while(!unplaced.isEmpty()) {
                var next=unplaced.stream().filter(f->unplaced.stream().noneMatch(p->
                    f.declaration().recorded().dependencies().contains(p.id()))).findFirst().orElseThrow();
                ordered.add(next);
                unplaced.remove(next);
            }
            var home=Files.createDirectories(out.resolve(territory+"-"+seed+"-"+slot));
            var full=research(spec,original.goal(),home.resolve("all"),verifier,ordered,"oracle",false,seed);
            var none=research(spec,original.goal(),home.resolve("none"),verifier,new ArrayList<>(),"oracle",false,seed);
            var removes=new ArrayList<Map<String,Object>>();
            for(var ref:ordered) {
                var kept=ordered.stream().filter(f->!f.id().equals(ref.id()) &&
                    !f.declaration().recorded().dependencies().contains(ref.id())).toList();
                var variant=research(spec,original.goal(),home.resolve("without-"+ref.id()),verifier,
                    new ArrayList<>(kept),"oracle",false,seed);
                removes.add(Map.of("withheld",ref.id(),"result",variant.status(),"remaining",kept.stream().map(Fact::id).toList()));
            }
            result.add(Map.of("territory",territory,"seed",seed,"slot",slot,"all",full.status(),"none",none.status(),
                "leaveOut",removes,"used",full.used()));
        }
        Storage015.commit(out.resolve("outcomes.json"),result);
    }
    private Replay018() {}
}
