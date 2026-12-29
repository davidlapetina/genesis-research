package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

final class Qualification020 {
    record Decision(boolean qualified,int useful,int lineages,Map<String,Integer> carriers,Map<String,Integer> mechanisms,
                    long activeMillis,double usefulPerHour,int compactExamples,String payloadSha256,List<String> evidence) {}

    static Decision assess(Path root) throws Exception {
        var compact=new ArrayList<RepairCodec020.Example>();
        var mechanisms=new LinkedHashMap<String,Integer>();
        var carriers=new LinkedHashMap<String,Integer>();
        var programs=new LinkedHashSet<String>();
        var cases=new LinkedHashSet<String>();
        var sources=new ArrayList<String>();
        long millis=0;
        for(int campaign=1;campaign<=2;campaign++) {
            var file=root.resolve("campaign-"+campaign).resolve("campaign.json");
            var data=JsonFiles.JSON.readValue(file.toFile(),Factory020.Campaign.class);
            sources.add(Curriculum.sha(file));
            millis+=data.millis();
            for(var line:data.lineages()) for(var row:line.trials()) {
                var e=row.result();
                if(!e.disposition().equals("USEFUL")) continue;
                if(e.lemmaReceipt()==null || e.restored().fact()==null || e.reduced().fact()!=null ||
                    !e.restored().dependencies().contains(e.teacher().dependencies().stream()
                        .filter(e.withheld()::contains).filter(e.restored().dependencies()::contains).findFirst().orElse("")))
                    throw new IllegalStateException("Mismatched intervention evidence");
                Factory012.check(Path.of(e.restored().source()),e.restored().audit().sourceSha256());
                var key=row.world().definitionHash()+"/"+Lineage019.canonical(row.candidate().goal());
                if(!cases.add(key)) continue;
                carriers.merge(row.world().territory(),1,Integer::sum);
                mechanisms.merge(row.candidate().mechanism(),1,Integer::sum);
                programs.add(row.world().id());
                compact.addAll(RepairCodec020.example(World020.spec(row.world().territory(),row.world().program()),row));
            }
        }
        double rate=cases.size()*3600000d/Math.max(1,millis);
        long adequateCarriers=carriers.values().stream().filter(n->n>=3).count();
        long adequateMechanisms=mechanisms.values().stream().filter(n->n>=3).count();
        boolean qualified=cases.size()>=60 && programs.size()>=6 && adequateCarriers>=2 && adequateMechanisms>=2 && rate>=20;
        var payload=root.resolve("typed-episodes.json");
        if(Files.exists(payload)) Study017.commitOrCompare(payload,compact);
        else Storage015.commit(payload,compact);
        var decision=new Decision(qualified,cases.size(),programs.size(),carriers,mechanisms,millis,rate,compact.size(),
            Curriculum.sha(payload),List.copyOf(sources));
        var index=root.resolve("qualification.json");
        if(Files.exists(index)) {
            if(!JsonFiles.JSON.readValue(index.toFile(),Decision.class).equals(decision))
                throw new IllegalStateException("The qualification evidence changed");
        } else Storage015.commit(index,decision);
        return decision;
    }
    private Qualification020() {}
}
