package genesis;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Function;

public final class Experience022 {
    static final Path PARENT=Path.of("runs/v021-agent");
    static final String PROTOCOL="3245cd60c604adc850c450cc628b9c3ced8ed6b76e7fb867de7b10b186351cd1";
    static final List<String> ROLES=List.of("control","acquisition","probe","validation","assessment","reserve");
    static final int[] COUNTS={4,8,3,3,6,3};

    public static void main(String[] args) throws Exception {
        Factory012.check(Path.of("V022_RESEARCH_PROTOCOL.md"),PROTOCOL);
        var run=Files.createDirectories(Path.of(args[0]));
        if(!args[1].equals("prepare")) throw new IllegalArgumentException("Expected prepare");
        prepare(run);
    }

    private static void prepare(Path run) throws Exception {
        var old=List.of(JsonFiles.JSON.readValue(PARENT.resolve("corpus.json").toFile(),AgentCorpus021.Material[].class));
        var definitions=new HashSet<String>();
        var statements=new HashSet<String>();
        for(var world:old) {
            definitions.add(world.foundation());
            for(var ex:world.examples()) statements.add(key(world,ex));
        }
        var cohorts=new ArrayList<List<ProofFirst021.World>>();
        for(int i=0;i<ROLES.size();i++) {
            var chosen=new ArrayList<ProofFirst021.World>();
            for(var family:ProofFirst021.FAMILIES) {
                int enrolled=0;
                for(int seed=221001+1000*i;enrolled<COUNTS[i]&&seed<222001+1000*i;seed++) {
                    var world=ProofFirst021.world(ROLES.get(i),family,seed);
                    if(!definitions.add(fingerprint(world))) continue;
                    chosen.add(world);
                    enrolled++;
                }
                if(enrolled!=COUNTS[i]) throw new IllegalStateException("Insufficient independent programs");
            }
            cohorts.add(List.copyOf(chosen));
            Study017.commitOrCompare(run.resolve(ROLES.get(i)+"-commitment.json"),chosen);
        }
        var home=Files.createDirectories(run.resolve("worlds"));
        var verifier=ObservationStudy.verifier();
        try(var workers=Executors.newFixedThreadPool(4)) {
            for(int i=0;i<ROLES.size()-1;i++) {
                var jobs=new ArrayList<java.util.concurrent.Future<AgentCorpus021.Material>>();
                for(var w:cohorts.get(i)) jobs.add(workers.submit(()->make(home,w,verifier)));
                var retained=new ArrayList<AgentCorpus021.Material>();
                for(var job:jobs) {
                    var world=job.get();
                    var unique=world.examples().stream().filter(e->statements.add(key(world,e))).toList();
                    retained.add(new AgentCorpus021.Material(world.world(),world.foundation(),unique,world.discarded()));
                }
                Study017.commitOrCompare(run.resolve(ROLES.get(i)+".json"),retained);
                System.out.printf("%s: %d programs, %d screened verified roots%n",ROLES.get(i),retained.size(),retained.stream().mapToInt(w->w.examples().size()).sum());
            }
        }
    }

    private static String key(AgentCorpus021.Material world,AgentCorpus021.Example e) {
        var eq=e.goal().conclusion();
        return (eq.left().contains("frontA")||eq.right().contains("frontA")?world.foundation()+"/":"")+Lineage019.canonical(e.goal());
    }

    private static String fingerprint(ProofFirst021.World w) {
        return Experiment.digest(ProofFirst021.make(w).spec().basis().stream().map(LeanVerifier.Declaration::source).reduce("",String::concat));
    }

    // Invoke the frozen generator without changing the historical source or executable.
    private static AgentCorpus021.Material make(Path home,ProofFirst021.World w,LeanVerifier v) throws Exception {
        var method=AgentCorpus021.class.getDeclaredMethod("make",Path.class,ProofFirst021.World.class,LeanVerifier.class);
        method.setAccessible(true);
        try { return (AgentCorpus021.Material)method.invoke(null,home,w,v); }
        catch(InvocationTargetException failure) { throw new IllegalStateException("Frozen proof generator failed",failure.getCause()); }
    }

    static List<AgentCorpus021.Material> read(Path run,String role) throws Exception {
        return List.of(JsonFiles.JSON.readValue(run.resolve(role+".json").toFile(),AgentCorpus021.Material[].class));
    }

    public static void unplanted(Path run,Function<int[],float[]> model) throws Exception {
        var panel=run.resolve("unplanted-assessment.json");
        if(Files.exists(panel)) return;
        var definitions=new HashSet<String>();
        for(var world:read(PARENT,"corpus")) definitions.add(world.foundation());
        for(var role:ROLES.subList(0,5)) for(var world:read(run,role)) definitions.add(world.foundation());
        var worlds=new ArrayList<ProofFirst021.World>();
        var candidates=new ArrayList<AgentCorpus021.Material>();
        var filtered=new ArrayList<ProofFirst021.World>();
        var chosen=new HashSet<String>();
        for(var family:ProofFirst021.FAMILIES) {
            int enrolled=0;
            for(int seed=228001;seed<229001&&enrolled<3;seed++) {
                var world=ProofFirst021.world("unplanted-assessment",family,seed);
                var digest=fingerprint(world);
                if(!definitions.add(digest)) continue;
                enrolled++;
                worlds.add(world);
                var spec=ProofFirst021.make(world).spec();
                var goal=AgentSearch021.conjecture(spec,spec.focus(),model,228009L+seed*3L);
                if(goal==null||goal.conclusion().left().equals(goal.conclusion().right())||
                    !chosen.add(family+"/"+Lineage019.canonical(goal))) { filtered.add(world);continue; }
                var e=new AgentCorpus021.Example(world,0,"unplanted",goal,List.of(),List.of(),"","",null);
                candidates.add(new AgentCorpus021.Material(world,digest,List.of(e),List.of()));
            }
            if(enrolled!=3) throw new IllegalStateException("Insufficient prospective unplanted programs");
        }
        Study017.commitOrCompare(run.resolve("unplanted-assessment-commitment.json"),Map.of("protocol",Curriculum.sha(Path.of("V022_UNPLANTED_REGISTRATION.md")),
            "worlds",worlds,"filtered",filtered));
        Storage015.commit(panel,candidates);
    }

    public static void skeptic(Path run) throws Exception {
        var record=run.resolve("unplanted-assessment-skeptic.json");
        if(Files.exists(record)) return;
        var verifier=ObservationStudy.verifier();
        var rows=new ArrayList<Map<String,Object>>();
        for(var world:read(run,"unplanted-assessment")) for(var e:world.examples()) {
            var spec=ProofFirst021.make(world.world()).spec();
            var folder=run.resolve("unplanted-assessment-skeptic").resolve(world.world().family()+"-"+world.world().seed());
            var path=folder.resolve("result.json");
            var result=Files.exists(path)?JsonFiles.JSON.readValue(path.toFile(),Theory018.Resolution.class):
                Theory018.research(spec,e.goal(),folder.resolve("proof"),verifier,new ArrayList<>(),"direct",false,world.world().seed());
            if(!Files.exists(path)) Storage015.commit(path,result);
            rows.add(Map.of("world",world.world(),"result",result));
        }
        Storage015.commit(record,rows);
    }

    public static boolean acquire(Path run,Function<int[],float[]> model) throws Exception {
        return ExperienceData022.acquire(run,model);
    }

    public static void challenges(Path run,Function<int[],float[]> model,Map<String,Integer> competence) throws Exception {
        ExperienceData022.challenges(run,model,competence);
    }

    public static Map<String,Integer> assess(Path run,String role,String arm,long seed,String tag,Function<int[],float[]> model) throws Exception {
        var worlds=role.equals("retention")?read(PARENT,"corpus").stream().filter(w->w.world().split().equals("validation")).toList():read(run,role);
        return ExperienceSearch022.assess(run,worlds,role,arm,seed,tag,model);
    }
}
