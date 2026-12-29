package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static genesis.Induction019.Fact;

/** Independent native rechecks of already recorded counterfactual and negative evidence. */
final class Audit020 {
    record Recheck(String program,int slot,String removed,List<String> removedDescendants,
                   String originalReduced,LeanVerifier.Checked dependency,Repair019.Proof restored,boolean dependencyUsed) {}
    record Counterexample(String program,int sourceSlot,Theory018.Resolution result) {}
    record CriticControl(String program,int slot,Repair019.Episode episode,String restoredRoot,
                         Repair019.Proof rootOnly) {}

    static void run(Path root) throws Exception {
        var path=Files.createDirectories(root.resolve("independent-audit"));
        if(Files.exists(path.resolve("rechecks.json"))&&Files.exists(path.resolve("counterexamples.json"))) return;
        var verifier=ObservationStudy.verifier();
        var effects=new ArrayList<Recheck>();
        var counterexamples=new ArrayList<Counterexample>();
        var counts=new HashMap<String,Integer>();
        for(int campaign=1;campaign<=2;campaign++) {
            var file=root.resolve("campaign-"+campaign).resolve("campaign.json");
            var data=JsonFiles.JSON.readValue(file.toFile(),Factory020.Campaign.class);
            for(var lineage:data.lineages()) {
                var world=lineage.world();
                var spec=World020.spec(world.territory(),world.program());
                var library=lineage.attempts().stream().map(s->s.result().fact()).filter(java.util.Objects::nonNull).toList();
                for(int slot=0;slot<lineage.trials().size();slot++) {
                    var row=lineage.trials().get(slot);
                    var e=row.result();
                    if(e.withheld().isEmpty()) continue;
                    var removed=library.stream().filter(f->e.withheld().contains(f.id())).toList();
                    var lemma=removed.stream().filter(f->f.declaration().recorded().dependencies().stream()
                        .noneMatch(e.withheld()::contains)).findFirst().orElseThrow();
                    var expected=library.stream().filter(f->f.id().equals(lemma.id()) ||
                        f.declaration().recorded().dependencies().contains(lemma.id())).map(Fact::id).toList();
                    if(!expected.equals(e.withheld()) || !library.stream().filter(f->!expected.contains(f.id()))
                        .map(Fact::id).toList().equals(e.retained()))
                        throw new IllegalStateException("Changed dependency cut");
                    Factory012.check(Path.of(e.teacher().source()),e.teacher().audit().sourceSha256());
                    if(!e.teacher().fact().goal().equals(row.candidate().goal()) ||
                        !e.reduced().branches().getFirst().goal().equation().equals(row.candidate().goal().conclusion()))
                        throw new IllegalStateException("Counterfactual target changed");
                    var docket=Files.createDirectories(path.resolve(world.id()+"-"+slot));
                    var context=new ArrayList<>(spec.basis());
                    for(var f:library) if(lemma.declaration().recorded().dependencies().contains(f.id()))
                        context.add(f.declaration());
                    var check=Native015.check(verifier,docket.resolve("standalone"),context,List.of(lemma.declaration()),4000);
                    var restored=Repair019.proof(docket,spec,row.candidate().goal(),verifier,library,Repair019.CAP,false);
                    effects.add(new Recheck(world.id(),slot,lemma.id(),expected.stream().filter(s->!s.equals(lemma.id())).toList(),
                        e.reduced().status(),check,restored,restored.dependencies().contains(lemma.id())));
                }
                for(int i=0;i<lineage.attempts().size();i++) {
                    if(counts.getOrDefault(world.territory(),0)>=2) break;
                    var sample=lineage.attempts().get(i);
                    if(sample.result().fact()!=null ||
                        !Critic019.screen(spec,sample.goal(),new Induction019.Meter(20)).status().equals("FINITE_COUNTEREXAMPLE")) continue;
                    var docket=path.resolve("negative-"+world.id()+"-"+i);
                    var observed=Theory018.research(spec,sample.goal(),docket,verifier,new ArrayList<>(),"direct",false,200551L);
                    counterexamples.add(new Counterexample(world.id(),i,observed));
                    counts.merge(world.territory(),1,Integer::sum);
                }
            }
        }
        Storage015.commit(path.resolve("rechecks.json"),effects);
        Storage015.commit(path.resolve("counterexamples.json"),counterexamples);
    }

    static void criticControl(Path root) throws Exception {
        var path=Files.createDirectories(root.resolve("independent-audit").resolve("critic-control"));
        if(Files.exists(path.resolve("full-controls.json"))) return;
        var verifier=ObservationStudy.verifier();
        var trials=new ArrayList<CriticControl>();
        for(int campaign=1;campaign<=2;campaign++) {
            var data=JsonFiles.JSON.readValue(root.resolve("campaign-"+campaign).resolve("campaign.json").toFile(),Factory020.Campaign.class);
            for(var lineage:data.lineages()) for(int slot=0;slot<lineage.trials().size();slot++) {
                var row=lineage.trials().get(slot);
                var e=row.result();
                if(!e.disposition().equals("USEFUL")) continue;
                var all=lineage.attempts().stream().map(s->s.result().fact()).filter(java.util.Objects::nonNull).toList();
                var library=all.stream().filter(f->e.retained().contains(f.id())).toList();
                var rootFact=all.stream().filter(f->e.withheld().contains(f.id()) &&
                    f.declaration().recorded().dependencies().stream().noneMatch(e.withheld()::contains)).findFirst().orElseThrow();
                var rootOnly=all.stream().filter(f->f.id().equals(rootFact.id())||e.retained().contains(f.id())).toList();
                var world=lineage.world();
                var spec=World020.spec(world.territory(),world.program());
                var episode=Repair019.episode(path.resolve(world.id()+"-"+slot),spec,
                    row.candidate().goal(),verifier,library,List.of(),"critic-withheld");
                var docket=Files.createDirectories(path.resolve(world.id()+"-"+slot+"-root-only"));
                var rootProof=Repair019.proof(docket,spec,row.candidate().goal(),verifier,rootOnly,Repair019.CAP,false);
                trials.add(new CriticControl(world.id(),slot,episode,rootFact.id(),rootProof));
            }
        }
        Storage015.commit(path.resolve("full-controls.json"),trials);
    }
    private Audit020() {}
}
