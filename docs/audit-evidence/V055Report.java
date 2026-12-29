package genesis;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class V055Report {
    public static void main(String[] args) throws Exception {
        Path campaign=Path.of(args[0]), output=Path.of(args[1]);
        var finalPath=campaign.resolve("final-continuation/final.json");
        var result=read(finalPath);
        var runs=result.required("runs");
        var counters=new TreeMap<String,int[]>();
        var byGroup=new TreeMap<Integer,Map<String,Integer>>();
        var byDifficulty=new TreeMap<Integer,Map<String,Integer>>();
        var examples=new ArrayList<Object>();
        for(var row:runs) {
            String method=row.required("method").asText();
            var counts=counters.computeIfAbsent(method,key->new int[5]);
            boolean passed=row.required("outcome").asText().equals("VERIFIED");
            int difficulty=row.required("difficulty").asInt(),group=row.required("group").asInt();
            counts[0]++;
            if(passed)counts[1]++;
            if(row.required("steps").asInt()>=0){counts[2]++;counts[3]+=row.required("steps").asInt();}
            counts[4]+=row.required("nativeSubmissions").asInt();
            byGroup.computeIfAbsent(group,k->new TreeMap<>()).merge(method,passed?1:0,Integer::sum);
            byDifficulty.computeIfAbsent(difficulty,k->new TreeMap<>()).merge(method,passed?1:0,Integer::sum);
            if(!passed || !method.equals("typed") || examples.size()>=4)continue;
            String root=row.required("proofRoot").asText();
            Path arm=finalPath.getParent().resolve("typed-"+group);
            var batch=read(arm.resolve("receipts-"+group+".json"));
            var audit=batch.required("roots").required(root);
            Path proof=arm.resolve("exercises-"+group).resolve("Candidate.lean");
            Curriculum.require(audit.required("status").asText().equals("VERIFIED")
                && Curriculum.sha(proof).equals(batch.required("batch").required("sourceSha256").asText()),"Invalid displayed receipt");
            String source=Files.readString(proof);
            int start=source.indexOf("theorem "+root.substring("Genesis.".length())+" ");
            int end=source.indexOf("end Genesis",start);
            examples.add(Map.of("task",row.required("task").asText(),"root",root,"source",proof.toString(),
                "statementAndProof",source.substring(start,end).strip(),"audit",audit,
                "referenceLeanChecked",true,"origin","Curriculum exercise, typed model action proposals"));
        }
        var summary=new TreeMap<String,Object>();
        counters.forEach((name, v)->summary.put(name,Map.of("starts",v[0],"verified",v[1],"measuredStepRuns",v[2],
            "proofActions",v[3],"nativeSubmissions",v[4])));
        var development=read(campaign.resolve("development/qualification.json"));
        var model=read(campaign.resolve("model/curve.json"));
        var bridge=read(output.resolve("bridge/results.json"));
        var transfer=read(output.resolve("transfer-audit.json"));
        var view=Map.of("track","B · mathematical transfer","development",development.required("metrics"),
            "summary",summary,"byGroup",byGroup,"byDifficulty",byDifficulty,"curve",model,"examples",examples,
            "bridge",bridge,"exposure",transfer,"productionPromotion",false);
        JsonFiles.write(output.resolve("observatory-input.json"),Map.of("curriculumLearning",view));
        JsonFiles.write(output.resolve("benchmark-summary.json"),view);
    }

    private static JsonNode read(Path path) throws Exception { return JsonFiles.JSON.readTree(path.toFile()); }
}
