package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;

final class AgentData021 {
    record Example(String task,String family,String mechanism,int[] tokens,int proofStart,String split) {}

    static void export(Path run) throws Exception {
        var data=List.of(JsonFiles.JSON.readValue(run.resolve("corpus.json").toFile(),AgentCorpus021.Material[].class));
        var training=new ArrayList<Example>();
        var validation=new ArrayList<Example>();
        var shapes=new HashSet<String>();
        var families=new HashSet<String>();
        var mechanisms=new HashSet<String>();
        var trainRoots=0;
        var validRoots=0;
        var devRoots=0;
        var transitions=new HashSet<String>();
        for(var world:data) {
            var spec=ProofFirst021.make(world.world()).spec();
            for(var row:world.examples()) {
                if(row.world().split().equals("development")) { devRoots++;continue; }
                Factory012.check(Path.of(row.certificate()),row.digest());
                if(row.audit().status()!=LeanVerifier.Status.VERIFIED || !row.audit().axioms().isEmpty() || !row.audit().forbidden().isEmpty())
                    throw new IllegalStateException("Unverified trajectory");
                boolean fit=row.world().split().equals("train");
                var queue=fit?training:validation;
                if(fit) { trainRoots++;families.add(row.world().family());mechanisms.add(row.mechanism());shapes.add(world.foundation()); }
                else validRoots++;
                int step=0;
                for(var p:row.trace()) {
                    int count=row.available().size();
                    var input=AgentTokens021.input(spec,p.before(),AgentTokens021.ACTION,step,count);
                    var action=AgentTokens021.action(spec,p.before(),p.action());
                    var encoded=write(queue,row,"action",input,action);
                    if(fit&&encoded) transitions.add(input+"/"+action+"/"+AgentTokens021.successor(spec,p.after()));
                    var state=new ArrayList<>(AgentTokens021.input(spec,p.before(),AgentTokens021.SUCCESSOR,step,count));
                    state.addAll(action);
                    write(queue,row,"successor",state,AgentTokens021.successor(spec,p.after()));
                    if(step==0||step==row.trace().size()-1)
                        write(queue,row,"value",AgentTokens021.input(spec,p.before(),AgentTokens021.VALUE,step,count),List.of(AgentTokens021.TRUE,AgentTokens021.END));
                    step++;
                }
                // Value zero is observed noncompletion after a bounded rollout, not a mathematical refutation.
                var env=new AgentEnvironment021(spec,row.goal(),row.available());
                var rng=new Random(row.world().seed()*31L+row.slot());
                var initial=AgentTokens021.input(env,AgentTokens021.VALUE);
                for(int i=0;i<4&&env.focus()!=null;i++) {
                    var choices=AgentSearch021.symbolic(env);
                    if(choices.isEmpty()) break;
                    env.step(choices.get(rng.nextInt(choices.size())));
                }
                if(env.focus()!=null) write(queue,row,"value",initial,List.of(AgentTokens021.FALSE,AgentTokens021.END));
            }
        }
        var fit=run.resolve("training.json");var valid=run.resolve("validation.json");
        if(Files.exists(fit)&&Files.exists(valid)&&Files.exists(run.resolve("data.json"))) {
            var marker=Study017.read(run.resolve("data.json"));
            Factory012.check(fit,marker.required("trainingSha256").asText());
            Factory012.check(valid,marker.required("validationSha256").asText());
            return;
        }
        Storage015.commit(fit,training);
        Storage015.commit(valid,validation);
        var qualified=trainRoots>=60&&shapes.size()>=3&&mechanisms.size()>=2;
        Storage015.commit(run.resolve("data.json"),Map.ofEntries(Map.entry("developmentQualified",qualified),
            Map.entry("trainingRoots",trainRoots),Map.entry("validationRoots",validRoots),Map.entry("developmentRoots",devRoots),
            Map.entry("trainingPrograms",shapes.size()),Map.entry("mechanisms",mechanisms.stream().sorted().toList()),
            Map.entry("families",families.stream().sorted().toList()),Map.entry("distinctStateActionSuccessors",transitions.size()),
            Map.entry("trainingSequences",training.size()),Map.entry("validationSequences",validation.size()),
            Map.entry("trainingSha256",Curriculum.sha(fit)),Map.entry("validationSha256",Curriculum.sha(valid))));
    }
    private static boolean write(List<Example> out,AgentCorpus021.Example row,String task,List<Integer> prefix,List<Integer> target) {
        if(prefix.size()+target.size()>AgentTokens021.CAP||prefix.size()<2) return false;
        var tokens=new ArrayList<>(prefix);tokens.addAll(target);
        out.add(new Example(task,row.world().family(),row.mechanism(),AgentTokens021.array(tokens),prefix.size(),row.world().split()));
        return true;
    }
    private AgentData021() {}
}
