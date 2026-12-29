package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import java.util.zip.GZIPInputStream;

import static genesis.StrategyLanguage023.*;
import static genesis.StrategyProblems023.Problem;

/** Corpus-guided strategy extraction and quality-diversity search, following Stitch and AlphaEvolve in method. */
final class StrategyEvolution023 {
    record SeedMacro(Node node,int support,List<String> evidence) {}
    record Pick(Node node,String origin,List<String> parents,int modelCalls) {}
    record Judgement(Pick proposal,List<Result> attempts,List<String> targets,List<String> solvedFamilies,
                     int verified,long nanos,int logicalWork) {}
    record Generation(String arm,int generation,List<Judgement> attempts,List<String> archive,long elapsedNanos) {}
    record Selection(String arm,List<Node> programs,Map<String,Node> library,List<Generation> evolution,long acquisitionNanos) {}
    record Source(List<SeedMacro> macros,List<StrategyCodec023.Example> training,long nanos) {}
    private record Fitting(Function<int[],float[]> decoder,AutoCloseable resource) implements AutoCloseable {
        @Override public void close() throws Exception { if(resource!=null) resource.close(); }
    }
    private static final List<String> ARMS=List.of("random-programs","static-macros","flat-evolution","neural-evolution","hierarchical");
    private static final int CANDIDATES=8;
    private static final Comparator<Judgement> RANK=Comparator.comparingInt(Judgement::verified).reversed()
        .thenComparing(Comparator.comparingInt((Judgement j)->j.solvedFamilies().size()).reversed())
        .thenComparingInt(Judgement::logicalWork).thenComparingInt(j->j.proposal().node().size())
        .thenComparing(j->j.proposal().node().id());

    static void develop(Path run) throws Exception {
        if(!StrategyStudy023.calibrate(run)) { System.out.println("Calibration gate closed");return; }
        var verifier=ObservationStudy.verifier();
        var source=collect(run,verifier);
        if(source.macros().stream().filter(m->m.node().size()>1).count()<2)
            throw new IllegalStateException("Insufficient independently verified reusable proof sequences");
        var calibration=StrategyProblems023.read(run,"calibration");
        var probes=new ArrayList<Problem>();
        for(var kind:StrategyProblems023.FAMILIES) {
            var family=calibration.stream().filter(p->p.world().family().equals(kind)).toList();
            var first=family.getFirst().world();
            family.stream().filter(p->p.world().equals(first)&&p.slot()!=1).forEach(probes::add);
        }
        Study017.commitOrCompare(run.resolve("fitness-targets.json"),probes);
        for(int seed:new int[]{41,173}) developSeed(run,seed,source,probes,verifier);
        var commitment=new java.util.TreeMap<String,String>();
        for(int seed:new int[]{41,173}) for(var arm:ARMS) {
            var path=run.resolve("development/"+seed+"/"+arm+"/selected.json");
            commitment.put(seed+"/"+arm,Curriculum.sha(path));
        }
        Study017.commitOrCompare(run.resolve("frozen-strategies.json"),commitment);
    }

    private static void developSeed(Path run,int seed,Source source,List<Problem> probes,LeanVerifier verifier) throws Exception {
        var home=Files.createDirectories(run.resolve("development").resolve(Integer.toString(seed)));
        var fitRows=new ArrayList<>(source.training());
        for(var arm:ARMS) {
            var folder=Files.createDirectories(home.resolve(arm));
            var selected=folder.resolve("selected.json");
            Selection result;
            if(Files.exists(selected)) result=JsonFiles.JSON.readValue(selected.toFile(),Selection.class);
            else {
                try(var fitting=arm.equals("neural-evolution")?fit(home,fitRows,seed):new Fitting(null,null)) {
                    result=evolve(folder,arm,seed,source.macros(),probes,verifier,fitting.decoder());
                }
                Storage015.commit(selected,result);
            }
            if(arm.equals("flat-evolution")) for(var generation:result.evolution()) for(var candidate:generation.attempts()) {
                for(int i=0;i<probes.size();i++) if(candidate.attempts().get(i).status().equals("VERIFIED"))
                    fitRows.add(StrategyCodec023.example(probes.get(i),candidate.proposal().node()));
            }
        }
    }

    private static Fitting fit(Path home,List<StrategyCodec023.Example> examples,int seed) throws Exception {
        var dedup=new LinkedHashMap<String,StrategyCodec023.Example>();
        for(var example:examples) dedup.putIfAbsent(example.program()+"/"+example.definition()+"/"+
            java.util.Arrays.toString(example.sequence()),example);
        var dataset=home.resolve("neural-supervision.json");
        Study017.commitOrCompare(dataset,List.copyOf(dedup.values()));
        if(dedup.size()<8||dedup.values().stream().map(StrategyCodec023.Example::definition).distinct().count()<3) {
            Study017.commitOrCompare(home.resolve("neural-gate.json"),Map.of("qualified",false,"examples",dedup.size()));
            return new Fitting(null,null);
        }
        var cls=Class.forName("genesis.learning.StrategyLearn023");
        var checkpoint=(Path)cls.getMethod("fit",Path.class,Path.class,long.class).invoke(null,dataset,home.resolve("neural"),(long)seed);
        var runtime=cls.getMethod("open",Path.class,long.class).invoke(null,checkpoint,(long)seed);
        @SuppressWarnings("unchecked") var model=(Function<int[],float[]>)runtime;
        Study017.commitOrCompare(home.resolve("neural-gate.json"),Map.of("qualified",true,"examples",dedup.size(),
            "weights",Curriculum.sha(checkpoint)));
        return new Fitting(model,(AutoCloseable)runtime);
    }

    private static Selection evolve(Path folder,String arm,int seed,List<SeedMacro> macros,List<Problem> probes,
                                    LeanVerifier verifier,Function<int[],float[]> model) throws Exception {
        long start=System.nanoTime();
        var known=new LinkedHashMap<String,Node>();
        var archive=new LinkedHashMap<String,Judgement>();
        var used=new LinkedHashSet<String>();
        var history=new ArrayList<Generation>();
        int stages=arm.equals("static-macros")?1:3;
        for(int gen=1;gen<=stages;gen++) {
            var out=Files.createDirectories(folder.resolve("generation-"+gen));
            var frozen=out.resolve("population.json");
            var population=new ArrayList<Pick>();
            long selectionStart=System.nanoTime();
            if(Files.exists(frozen)) population.addAll(List.of(JsonFiles.JSON.readValue(frozen.toFile(),Pick[].class)));
            else {
                var rng=new Random(seed*109L+gen*773L+arm.hashCode());
                var parents=new ArrayList<>(archive.values().stream().sorted(RANK).map(j->j.proposal().node()).toList());
                if(parents.isEmpty()) macros.stream().limit(8).map(SeedMacro::node).forEach(parents::add);
                var seen=new LinkedHashSet<>(used);
                for(int i=0;i<160&&population.size()<CANDIDATES;i++) {
                    var probe=probes.get(i%probes.size());
                    var candidate=propose(arm,gen,i,rng,parents,macros,probe,known,model);
                    if(candidate==null) break;
                    if(candidate.node().size()<=31&&!seen.contains(candidate.node().id())) {
                        seen.add(candidate.node().id());
                        population.add(candidate);
                    }
                }
                Storage015.commit(frozen,population);
                Storage015.commit(out.resolve("proposal-cost.json"),Map.of("nanos",System.nanoTime()-selectionStart));
            }
            var completed=new ArrayList<Judgement>();
            for(var candidate:population) {
                used.add(candidate.node().id());
                var dir=Files.createDirectories(out.resolve(candidate.node().id()));
                var file=dir.resolve("judgement.json");
                var record=Files.exists(file)?JsonFiles.JSON.readValue(file.toFile(),Judgement.class):
                    judge(dir,candidate,probes,known,verifier);
                if(!Files.exists(file)) Storage015.commit(file,record);
                completed.add(record);
                if(record.verified()>0) {
                    var node=record.proposal().node();
                    String cell=node.code()+"/"+Math.min(node.size()/4,4)+"/"+record.solvedFamilies();
                    var old=archive.get(cell);
                    if(old==null||RANK.compare(record,old)<0) archive.put(cell,record);
                }
            }
            var stage=new Generation(arm,gen,List.copyOf(completed),
                archive.values().stream().sorted(RANK).map(x->x.proposal().node().id()).toList(),
                completed.stream().mapToLong(Judgement::nanos).sum()+
                    Study017.read(out.resolve("proposal-cost.json")).required("nanos").asLong());
            Study017.commitOrCompare(out.resolve("generation.json"),stage);
            history.add(stage);
            if(arm.equals("hierarchical")) {
                archive.values().stream().sorted(RANK).limit(4).map(j->j.proposal().node()).forEach(n->known.putIfAbsent(n.id(),n));
            }
            if(gen==1&&archive.isEmpty()&&!arm.equals("random-programs")) break;
        }
        var finalists=archive.values().stream().sorted(RANK).map(j->j.proposal().node()).distinct().limit(3).toList();
        if(arm.equals("hierarchical")) {
            var hierarchy=archive.values().stream().filter(j->j.proposal().node().contains(Code.CALL)).min(RANK).orElse(null);
            if(hierarchy!=null&&finalists.stream().noneMatch(n->n.contains(Code.CALL))) {
                var alternative=new ArrayList<Node>();alternative.add(hierarchy.proposal().node());
                finalists.stream().limit(2).forEach(alternative::add);
                finalists=List.copyOf(alternative);
            }
        }
        return new Selection(arm,finalists,Map.copyOf(known),List.copyOf(history),System.nanoTime()-start);
    }

    private static Pick propose(String arm,int gen,int ordinal,Random rng,List<Node> parents,List<SeedMacro> macros,
                                Problem target,Map<String,Node> library,Function<int[],float[]> model) {
        if(arm.equals("static-macros")) {
            if(ordinal>=macros.size()) return null;
            return new Pick(macros.get(ordinal).node(),"authenticated-macro",List.of(),0);
        }
        int[] calls={0};
        if(arm.equals("random-programs")) return new Pick(StrategyCodec023.propose(target,rng,null,calls),"random-grammar",List.of(),0);
        var parent=parents.get(rng.nextInt(parents.size()));
        var other=parents.get(rng.nextInt(parents.size()));
        if(arm.equals("neural-evolution")&&model!=null&&ordinal%4!=3) {
            var proposal=StrategyCodec023.propose(target,rng,model,calls);
            if(ordinal%2==0) return new Pick(proposal,"neural-program",List.of(),calls[0]);
            return new Pick(replaceSubtree(parent,proposal,rng),"neural-subtree",List.of(parent.id()),calls[0]);
        }
        if(arm.equals("hierarchical")&&gen>1&&!library.isEmpty()&&ordinal%4!=3) {
            var candidates=new ArrayList<>(library.values());
            var targetCall=candidates.get(rng.nextInt(candidates.size()));
            var wrapped=call(targetCall);
            var composed=switch(ordinal%3) {
                case 0 -> op(Code.CHOICE,0,wrapped,parent);
                case 1 -> op(Code.THEN,0,wrapped,op(Code.REPEAT,1,other));
                default -> op(Code.WHEN,rng.nextInt(4),wrapped,op(Code.CHOICE,0,parent,other));
            };
            return new Pick(composed,"ancestral-call",List.of(targetCall.id(),parent.id(),other.id()),0);
        }
        return switch(ordinal%8) {
            case 0 -> new Pick(parent,"authenticated-seed",List.of(parent.id()),0);
            case 1 -> new Pick(op(Code.REPEAT,rng.nextInt(4),generalize(parent)), "bounded-repeat",List.of(parent.id()),0);
            case 2 -> new Pick(op(Code.CHOICE,0,parent,other),"recombine-alternatives",List.of(parent.id(),other.id()),0);
            case 3 -> new Pick(op(Code.WHEN,rng.nextInt(4),parent,other),"condition-recombination",List.of(parent.id(),other.id()),0);
            case 4 -> new Pick(replaceSubtree(parent,op(Code.STOP,0),rng),"delete-operation",List.of(parent.id()),0);
            case 5 -> new Pick(op(Code.THEN,0,parent,StrategyCodec023.propose(target,rng,null,calls)),
                "recombine-generated",List.of(parent.id()),0);
            case 6 -> new Pick(replaceSubtree(parent,generalize(other),rng),"generalize-selector",List.of(parent.id(),other.id()),0);
            default -> new Pick(op(Code.DESCEND,rng.nextInt(4),op(Code.CHOICE,0,generalize(parent),
                StrategyCodec023.propose(target,rng,null,calls))),"subgoal-recursion",List.of(parent.id()),0);
        };
    }

    private static Node generalize(Node n) {
        return switch(n.code()) {
            case INDUCT,GENERALIZE,THEOREM -> op(n.code(),3);
            default -> new Node(n.code(),n.argument(),n.address(),n.children().stream().map(StrategyEvolution023::generalize).toList());
        };
    }

    private static Node replaceSubtree(Node parent,Node replacement,Random rng) {
        if(parent.children().isEmpty()||rng.nextInt(5)==0) return replacement;
        var children=new ArrayList<>(parent.children());
        int index=rng.nextInt(children.size());
        children.set(index,replaceSubtree(children.get(index),replacement,rng));
        return new Node(parent.code(),parent.argument(),parent.address(),children);
    }

    private static Judgement judge(Path directory,Pick candidate,List<Problem> probes,Map<String,Node> library,LeanVerifier verifier) throws Exception {
        long start=System.nanoTime();
        var rows=new ArrayList<Result>();
        var families=new LinkedHashSet<String>();
        for(var p:probes) {
            var path=Files.createDirectories(directory.resolve(p.id()));
            var row=path.resolve("trial.json");
            var outcome=Files.exists(row)?JsonFiles.JSON.readValue(row.toFile(),Result.class):
                execute(candidate.node(),StrategyProblems023.spec(p.world()),p.goal(),List.of(),library,path,verifier,1200);
            if(!Files.exists(row)) Storage015.commit(row,outcome);
            if(outcome.status().equals("VERIFIED")) families.add(p.world().family());
            rows.add(outcome);
        }
        return new Judgement(candidate,rows,probes.stream().map(Problem::id).toList(),families.stream().sorted().toList(),
            (int)rows.stream().filter(r->r.status().equals("VERIFIED")).count(),System.nanoTime()-start,
            rows.stream().mapToInt(Result::work).sum());
    }

    private static Source collect(Path run,LeanVerifier verifier) throws Exception {
        var summary=run.resolve("strategy-source.json");
        if(Files.exists(summary)) return JsonFiles.JSON.readValue(summary.toFile(),Source.class);
        long start=System.nanoTime();
        var evidence=new LinkedHashMap<Node,List<String>>();
        var training=new ArrayList<StrategyCodec023.Example>();
        var roots=StrategyProblems023.read(run,"source");
        var outcome=StrategyPortfolio023.assess(run.resolve("source-search"),roots,"random-hybrid",null,Map.of(),verifier);
        for(var row:outcome) if(row.status().equals("VERIFIED")&&row.fallback()!=null) {
            var solved=row.fallback();
            Factory012.check(Path.of(solved.certificates().getLast()),solved.audits().getLast().sourceSha256());
            var node=macro(solved.proof().stream().map(ExperienceSearch022.Visit::action).toList());
            if(node==null) continue;
            evidence.computeIfAbsent(node,key->new ArrayList<>()).add(solved.certificates().getLast());
            int variation=0;
            for(var candidate:List.of(node,op(Code.CHOICE,0,node,op(Code.NORMALIZE,0)),op(Code.REPEAT,1,generalize(node)))) {
                var folder=run.resolve("source-strategy-checks").resolve(row.problem().id()+"-"+variation++);
                Files.createDirectories(folder);
                var record=folder.resolve("trial.json");
                var checked=Files.exists(record)?JsonFiles.JSON.readValue(record.toFile(),Result.class):
                    execute(candidate,StrategyProblems023.spec(row.problem().world()),row.problem().goal(),List.of(),Map.of(),folder,verifier,1200);
                if(!Files.exists(record)) Storage015.commit(record,checked);
                if(checked.status().equals("VERIFIED")) training.add(StrategyCodec023.example(row.problem(),candidate));
            }
        }
        var prior=Path.of("runs/v022-experience");
        var hashes=new HashMap<String,String>();
        try(var lines=Files.lines(prior.resolve("evidence.sha256"))) {
            lines.forEach(line->{if(line.length()>66) hashes.put(line.substring(66),line.substring(0,64));});
        }
        try(var files=Files.walk(prior.resolve("experience"))) {
            for(var file:files.filter(p->p.getFileName().toString().equals("encounter.json.gz")).sorted().toList()) {
                Factory012.check(file,java.util.Objects.requireNonNull(hashes.get(file.toString())));
                try(var stream=new GZIPInputStream(Files.newInputStream(file))) {
                    var episode=JsonFiles.JSON.readTree(stream);
                    var replay=episode.required("rollout");
                    if(!replay.required("status").asText().equals("VERIFIED")) continue;
                    var audits=replay.required("audits");
                    var audit=audits.get(audits.size()-1);
                    var sources=replay.required("certificates");
                    String certificate=sources.get(sources.size()-1).asText();
                    Factory012.check(Path.of(certificate),audit.required("sourceSha256").asText());
                    var steps=new ArrayList<AgentEnvironment021.Action>();
                    for(var visit:replay.required("proof")) steps.add(JsonFiles.JSON.treeToValue(visit.required("action"),AgentEnvironment021.Action.class));
                    var node=macro(steps);
                    if(node!=null) evidence.computeIfAbsent(node,key->new ArrayList<>()).add(certificate);
                }
            }
        }
        var ranked=evidence.entrySet().stream().map(e->new SeedMacro(e.getKey(),e.getValue().size(),List.copyOf(e.getValue())))
            .sorted(Comparator.comparingInt(SeedMacro::support).reversed().thenComparing(m->m.node().id())).toList();
        var source=new Source(ranked,training,System.nanoTime()-start);
        Storage015.commit(summary,source);
        return source;
    }

    private static Node macro(List<AgentEnvironment021.Action> actions) {
        if(actions.size()<2||actions.size()>12||actions.stream().anyMatch(a->a.kind()==AgentEnvironment021.Kind.INVENT)) return null;
        return sequence(actions.stream().map(a->op(Code.valueOf(a.kind().name()),Math.min(3,a.slot()))).toList());
    }

    static void evaluate(Path run) throws Exception {
        var commitment=Study017.read(run.resolve("frozen-strategies.json"));
        var witnesses=StrategyProblems023.read(run,"assessment");
        var verifier=ObservationStudy.verifier();
        for(var arm:List.of("symbolic","random-hybrid","induction"))
            StrategyPortfolio023.assess(run.resolve("assessment-controls").resolve(arm),witnesses,arm,null,Map.of(),verifier);
        for(int seed:new int[]{41,173}) for(var arm:ARMS) {
            var selected=run.resolve("development/"+seed+"/"+arm+"/selected.json");
            Factory012.check(selected,commitment.required(seed+"/"+arm).asText());
            var rule=JsonFiles.JSON.readValue(selected.toFile(),Selection.class);
            var out=run.resolve("assessment").resolve(Integer.toString(seed));
            StrategyPortfolio023.assess(out.resolve(arm),witnesses,arm,rule.programs(),rule.library(),verifier);
            if(arm.equals("hierarchical")) StrategyPortfolio023.assess(out.resolve("hierarchy-withheld"),witnesses,arm,
                rule.programs(),Map.of(),verifier);
        }
    }
}
