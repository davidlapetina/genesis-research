package genesis;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static genesis.Territory018.*;

/** Quarantined access to reference declarations for retrospective interventions only. */
final class LandmarkForensics024 {
    private static final Path PRIOR=Path.of("runs/v023-strategies");
    private static final Pattern REFERENCE=Pattern.compile("\\boracle[A-Za-z]+\\b");
    static final int WALL=6000;

    record Reference(String name,Goal goal,LeanVerifier.Declaration declaration,List<String> parents) {}
    record Unordered(List<LandmarkProof024.Attempt> attempts,LandmarkProof024.Attempt finalProof,long nanos) {}
    record Ablation(String removed,List<String> excluded,LandmarkProof024.Attempt attempt) {}
    record Case(StrategyProblems023.Problem problem,List<Reference> necessary,LeanVerifier.Checked replay,
                ExperienceSearch022.Result standard,ExperienceSearch022.Result extended,ExperienceSearch022.Result suppliedLegacy,
                LandmarkProof024.Attempt suppliedExecutor,Unordered statements,LandmarkGraph024.Result decomposition,
                List<Ablation> withholding) {}

    static void run(Path root) throws Exception {
        var index=root.resolve("forensics.json");
        if(Files.exists(index)) return;
        var verifier=ObservationStudy.verifier();
        var targets=StrategyProblems023.read(PRIOR,"assessment").stream().filter(p->p.slot()==2).toList();
        if(targets.size()!=12) throw new IllegalStateException("Expected 12 retrospective cases");
        var rows=new ArrayList<Case>();
        for(var problem:targets) {
            var path=Files.createDirectories(root.resolve("retrospective").resolve(problem.id()));
            var record=path.resolve("case.json");
            var row=Files.exists(record)?JsonFiles.JSON.readValue(record.toFile(),Case.class):diagnose(path,problem,verifier);
            if(!Files.exists(record)) Storage015.commit(record,row);
            rows.add(row);
            System.out.printf("%s standard %s, extended %s, supplied %s/%s, statements %s, plan %s%n",
                problem.id(),row.standard().status(),row.extended().status(),row.suppliedLegacy().status(),row.suppliedExecutor().status(),
                row.statements().finalProof().status(),row.decomposition().status());
        }
        Storage015.commit(index,rows);
        long improved=rows.stream().filter(r->r.decomposition().status().equals("VERIFIED")).count();
        long extended=rows.stream().filter(r->r.extended().status().equals("VERIFIED")).count();
        long gained=rows.stream().filter(r->r.decomposition().status().equals("VERIFIED")&&!r.extended().status().equals("VERIFIED")).count();
        long lost=rows.stream().filter(r->!r.decomposition().status().equals("VERIFIED")&&r.extended().status().equals("VERIFIED")).count();
        Study017.commitOrCompare(root.resolve("planning-gate.json"),Map.of("qualified",gained-lost>=3,"decomposition",improved,
            "extended",extended,"pairedGain",gained,"pairedLoss",lost));
    }

    private static Case diagnose(Path output,StrategyProblems023.Problem problem,LeanVerifier verifier) throws Exception {
        var spec=StrategyProblems023.spec(problem.world());
        var proof=reference(problem);
        var all=new ArrayList<>(spec.basis());
        for(var entry:proof) all.add(entry.declaration());
        var referencePath=output.resolve("reference-replay");
        var replay=Native015.check(verifier,referencePath,all,List.of(),WALL);
        var necessary=ancestors(proof,"oracleTarget");
        var facts=new ArrayList<Induction019.Fact>();
        var replaySource=referencePath.resolve("Candidate.lean").toString();
        for(var node:necessary) facts.add(new Induction019.Fact(node.declaration().name(),node.goal(),
            node.declaration(),replaySource,replay.batch().sourceSha256()));
        var standard=portfolio(output.resolve("ordinary"),problem,spec,List.of(),verifier,1200);
        var extended=portfolio(output.resolve("extended"),problem,spec,List.of(),verifier,WALL);
        var suppliedLegacy=portfolio(output.resolve("verified-auxiliary-legacy"),problem,spec,facts,verifier,WALL);
        var supplied=LandmarkProof024.prove(output.resolve("verified-auxiliary-executor"),spec,problem.goal(),facts,verifier,deadline(),48000);
        var statements=unordered(output.resolve("statements"),spec,problem.goal(),necessary,verifier);
        var nodes=new ArrayList<LandmarkGraph024.Node>();
        for(var node:proof) if(necessary.contains(node)||node.name().equals("oracleTarget")) {
            nodes.add(new LandmarkGraph024.Node(node.name(),node.goal(),
                List.of(new LandmarkGraph024.Plan("oracle-dependencies",node.parents()))));
        }
        var plan=LandmarkGraph024.execute(output.resolve("decomposition"),spec,nodes,"oracleTarget",verifier,deadline(),true);
        var ablations=new ArrayList<Ablation>();
        for(int i=0;i<necessary.size();i++) {
            var removed=necessary.get(i);
            var excluded=new LinkedHashMap<String,Reference>();
            excluded.put(removed.name(),removed);
            for(var node:necessary) if(node.parents().stream().anyMatch(excluded::containsKey)) excluded.put(node.name(),node);
            var retained=facts.stream().filter(f->!excluded.containsKey(f.id().substring("Genesis.".length()))).toList();
            var attempt=LandmarkProof024.prove(output.resolve("withholding").resolve(removed.name()),spec,problem.goal(),retained,
                verifier,deadline(),48000);
            ablations.add(new Ablation(removed.name(),List.copyOf(excluded.keySet()),attempt));
        }
        return new Case(problem,necessary,replay,standard,extended,suppliedLegacy,supplied,statements,plan,ablations);
    }

    private static Unordered unordered(Path out,Spec spec,Goal goal,List<Reference> reference,LeanVerifier verifier) throws Exception {
        long start=System.nanoTime(),deadline=deadline();
        var pending=new ArrayList<>(reference.stream().sorted(java.util.Comparator.comparing(n->Experiment.digest(n.goal().lean()))).toList());
        var verified=new ArrayList<Induction019.Fact>();
        var attempts=new ArrayList<LandmarkProof024.Attempt>();
        boolean progress=true;
        while(progress&&!pending.isEmpty()&&System.nanoTime()<deadline) {
            progress=false;
            for(var n:List.copyOf(pending)) {
                if(System.nanoTime()>=deadline) break;
                var result=LandmarkProof024.prove(out.resolve("candidate-"+attempts.size()),spec,n.goal(),verified,verifier,deadline,48000);
                attempts.add(result);
                if(result.fact()!=null) { pending.remove(n);verified.add(result.fact());progress=true; }
            }
        }
        var finalProof=LandmarkProof024.prove(out.resolve("target"),spec,goal,verified,verifier,deadline,48000);
        return new Unordered(List.copyOf(attempts),finalProof,System.nanoTime()-start);
    }

    static ExperienceSearch022.Result portfolio(Path path,StrategyProblems023.Problem p,Spec spec,List<Induction019.Fact> facts,
                                                LeanVerifier verifier,int millis) throws Exception {
        return ExperienceSearch022.search(spec,p.goal(),facts,"random-hybrid",null,path,verifier,83L+p.world().seed(),millis,null);
    }

    private static List<Reference> ancestors(List<Reference> all,String target) {
        var needed=new HashSet<String>();
        needed.add(target);
        for(var node:all.reversed()) if(needed.contains(node.name())) needed.addAll(node.parents());
        return all.stream().filter(node->!node.name().equals(target)&&needed.contains(node.name())).toList();
    }

    private static List<Reference> reference(StrategyProblems023.Problem problem) throws Exception {
        var archive=PRIOR.resolve("isolated-feasibility/assessment-"+problem.world().id()+"-explicit");
        var expected=JsonFiles.JSON.readValue(archive.resolve("audit.json").toFile(),LeanVerifier.Checked.class);
        Factory012.check(archive.resolve("Candidate.lean"),expected.batch().sourceSha256());
        String source=Files.readString(archive.resolve("Candidate.lean"));
        var model=StrategyProblems023.class.getDeclaredMethod("material",StrategyProblems023.World.class);
        model.setAccessible(true);
        var material=model.invoke(null,problem.world());
        Method plans=material.getClass().getDeclaredMethod("oracle");
        plans.setAccessible(true);
        var byName=new LinkedHashMap<String,Goal>();
        for(var item:(List<?>)plans.invoke(material)) {
            var name=item.getClass().getDeclaredMethod("name");name.setAccessible(true);
            var goal=item.getClass().getDeclaredMethod("goal");goal.setAccessible(true);
            byName.put((String)name.invoke(item),(Goal)goal.invoke(item));
        }
        if(!problem.goal().equals(byName.get("oracleTarget"))) throw new IllegalStateException("Archived target mismatch");
        var method=StrategyProblems023.class.getDeclaredMethod("certificates",material.getClass());
        method.setAccessible(true);
        var seen=new HashSet<String>();
        var result=new ArrayList<Reference>();
        for(var item:(List<?>)method.invoke(null,material)) {
            var original=(LeanVerifier.Declaration)item;
            if(!source.contains(LeanEmitter.section(List.of(original.source())))) throw new IllegalStateException("Reference term changed");
            String name=original.name().substring("Genesis.".length());
            var body=original.source().substring(original.source().indexOf(" := "));
            var parents=REFERENCE.matcher(body).results().map(java.util.regex.MatchResult::group).distinct().toList();
            if(!seen.containsAll(parents)) throw new IllegalStateException("Unexpected reference edge");
            seen.add(name);
            var audit=expected.roots().get(original.name());
            if(audit.status()!=LeanVerifier.Status.VERIFIED) throw new IllegalStateException("Reference was not verified");
            result.add(new Reference(name,byName.get(name),new LeanVerifier.Declaration(original.name(),
                original.kind(),original.source(),audit),parents));
        }
        return List.copyOf(result);
    }

    static long deadline() { return System.nanoTime()+WALL*1_000_000L; }
}
