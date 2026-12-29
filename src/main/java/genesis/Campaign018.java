package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import static genesis.Territory018.*;
import static genesis.Theory018.*;

/** Committed cohorts, paired withholding and isolated external projects. */
public final class Campaign018 {
    static final String REGISTRATION = "31b3c68aeb498b988fa320e734eaf17beb3888178efe3f8d2c9b5772033c9be3";
    static final List<String> ARMS = List.of("direct","matched","explore","directed","withheld");

    public static void main(String[] args) throws Exception {
        if(args.length<2) throw new IllegalArgumentException("Expected RUN and campaign, submit, challenge, or serve");
        var home = Files.createDirectories(Path.of(args[0])).toRealPath();
        Factory012.check(Path.of("V018_RESEARCH_PROTOCOL.md"),REGISTRATION);
        switch(args[1]) {
            case "campaign" -> run(home);
            case "submit" -> print(project(home,args[2],args[3],null));
            case "challenge" -> print(project(home,args[2],null,Long.parseLong(args[3])));
            case "serve" -> TheoryLab018.serve(home,Integer.parseInt(args[2]));
            default -> throw new IllegalArgumentException("Unknown theory action");
        }
    }

    record Project(String id,String provenance,String territory,Long seed,Goal goal) {}
    static String prepare(Path home,String area,String input,Long seed) throws Exception {
        var spec=spec(area);
        var goal=input==null?raw(spec,seed):parse(spec,input);
        String provenance=input==null?"endogenous":"external";
        String id=Experiment.digest(provenance+"/"+area+"/"+goal.lean()+"/"+seed).substring(0,24);
        var folder=Files.createDirectories(home.resolve(provenance).resolve(id));
        var project=new Project(id,provenance,area,seed,goal);
        var committed=folder.resolve("problem.json");
        if(Files.exists(committed)) {
            if(!JsonFiles.JSON.readValue(committed.toFile(),Project.class).equals(project)) throw new IllegalStateException("Project commitment changed");
        } else Storage015.commit(committed,project);
        return provenance+"/"+id;
    }
    static Path folder(Path home,String id) {
        if(!id.matches("(external|endogenous)/[0-9a-f]{24}")) throw new IllegalArgumentException("Invalid project");
        return home.resolve(id);
    }
    static Resolution solve(Path home,String id) throws Exception {
        var directory=folder(home,id);
        var project=JsonFiles.JSON.readValue(directory.resolve("problem.json").toFile(),Project.class);
        var spec=spec(project.territory());
        var docket=directory.resolve("research");
        var verifier=ObservationStudy.verifier();
        if(project.provenance().equals("external")) {
            try(var channel=FileChannel.open(directory.resolve("project.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
                var lock=channel.tryLock()) {
                if(lock==null) throw new IllegalStateException("External project is already running");
                return research(spec,project.goal(),docket,verifier,new ArrayList<>(),"directed",false,180113);
            }
        }
        var library=Files.createDirectories(home.resolve("endogenous").resolve("libraries"));
        try(var channel=FileChannel.open(library.resolve(project.territory()+".lock"),
            StandardOpenOption.CREATE,StandardOpenOption.WRITE); var lock=channel.tryLock()) {
            if(lock==null) throw new IllegalStateException("Territory library is already in use");
            var ledger=library.resolve(project.territory()+".json");
            var memory=readFacts(ledger);
            var snapshot=directory.resolve("starting-knowledge.json");
            if(!Files.exists(snapshot)) Storage015.commit(snapshot,memory);
            var visible=readFacts(snapshot);
            var result=research(spec,project.goal(),docket,verifier,visible,"directed",true,project.seed());
            for(var attempt:result.attempts()) admit(docket,attempt,memory);
            Storage015.commit(ledger,memory);
            return result;
        }
    }

    private static ArrayList<Fact> readFacts(Path archive) throws Exception {
        return Files.exists(archive)?new ArrayList<>(List.of(JsonFiles.JSON.readValue(archive.toFile(),Fact[].class))):new ArrayList<>();
    }
    private static Resolution project(Path home,String area,String input,Long seed) throws Exception {
        return solve(home,prepare(home,area,input,seed));
    }

    private static void run(Path home) throws Exception {
        var commitments=new ArrayList<Schedule>();
        for(String territory:NAMES) {
            var spec=spec(territory);
            var prior=new LinkedHashSet<String>();
            for(long seed:List.of(180113L,180307L,180308L,180309L)) {
                var acquisition=sample(spec,seed,0,4,prior);
                var challenges=new ArrayList<>(sample(spec,seed,1,4,prior));
                for(int retry=0;retry<24;retry++) {
                    var raw=raw(spec,seed+retry);
                    if(prior.add(raw.key())) { challenges.add(raw); break; }
                }
                commitments.add(new Schedule(territory,seed,acquisition,challenges));
            }
        }
        var frozen=home.resolve("cohorts.json");
        if(Files.exists(frozen)) {
            var old=List.of(JsonFiles.JSON.readValue(frozen.toFile(),Schedule[].class));
            if(!old.equals(commitments)) throw new IllegalStateException("Cohort changed");
        } else Storage015.commit(frozen,commitments);
        var nativeVerifier=ObservationStudy.verifier();
        var qualification=Files.createDirectories(home.resolve("definitions"));
        for(String territory:NAMES) {
            var signature=spec(territory);
            var docket=Native015.check(nativeVerifier,qualification.resolve(territory),signature.basis(),List.of(),TIMEOUT);
            System.out.printf("%s foundation: %d audited declarations%n",territory,docket.roots().size());
        }
        var all = new ArrayList<Row>();
        try(var workers=Executors.newFixedThreadPool(3)) {
            var jobs=new ArrayList<java.util.concurrent.Future<List<Row>>>();
            for(var schedule:commitments) jobs.add(workers.submit(()->trajectory(home,schedule,nativeVerifier)));
            for(var job:jobs) all.addAll(job.get());
        }
        var output=home.resolve("outcomes.json");
        if(!Files.exists(output)) Storage015.commit(output,all);
        System.out.printf("%d registered outcomes%n",all.size());
    }

    private static List<Goal> sample(Spec spec,long seed,int stage,int count,LinkedHashSet<String> prior) {
        var rows=new ArrayList<Goal>();
        for(var goal:harvest(spec,seed,stage,250)) {
            if(prior.add(goal.key())) rows.add(goal);
            if(rows.size()==count) break;
        }
        return List.copyOf(rows);
    }

    private static List<Row> trajectory(Path home,Schedule shape,LeanVerifier verifier) throws Exception {
        var spec=spec(shape.territory());
        var base=Files.createDirectories(home.resolve("trajectories").resolve(shape.territory()).resolve(""+shape.seed()));
        var rows=new ArrayList<Row>();
        var memory=new ArrayList<Fact>();
        for(int i=0;i<shape.acquisition().size();i++) {
            var goal=shape.acquisition().get(i);
            var docket=base.resolve("acquisition").resolve(""+i);
            var result=research(spec,goal,docket,verifier,memory,"direct",false,shape.seed()+i);
            for(var attempt:result.attempts()) admit(docket,attempt,memory);
            rows.add(new Row(shape.territory(),shape.seed(),"shared","acquisition",i,result));
        }
        var snapshot=List.copyOf(memory);
        var arms=shape.seed()==180113?List.of("direct"):ARMS;
        for(var arm:arms) {
            memory=new ArrayList<>(snapshot);
            for(int i=0;i<shape.challenges().size();i++) {
                var docket=base.resolve(arm).resolve(""+i);
                var goal=shape.challenges().get(i);
                boolean retain=arm.equals("directed") || arm.equals("explore");
                var visible=retain?memory:new ArrayList<Fact>();
                var result=research(spec,goal,docket,verifier,visible,arm,retain,shape.seed()+i);
                if(retain) for(var attempt:result.attempts()) admit(docket,attempt,memory);
                rows.add(new Row(shape.territory(),shape.seed(),arm,"challenge",i,result));
            }
        }
        System.out.printf("%s trajectory %d: %d logged outcomes%n",shape.territory(),shape.seed(),rows.size());
        return rows;
    }
    private static void print(Object value) throws Exception {
        System.out.println(JsonFiles.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(value));
    }

    private Campaign018() {}
}
