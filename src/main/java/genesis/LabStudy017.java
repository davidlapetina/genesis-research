package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.Typed.Context;
import static genesis.Typed.Term;

/** Paired laboratory study with fixed models and a frozen memory snapshot. */
public final class LabStudy017 {
    record Exposure(int world, int slot, boolean unplanted, List<Integer> profile, String words, String key) {}
    record Trial(Exposure exposure, String arm, boolean verified, String challenge, Lab017.Event event) {}

    public static void strongest(Path run) throws Exception {
        Lab017.registration();
        var archive = run.resolve("laboratory-comparison");
        var frozen = Study017.read(archive.resolve("freeze.json"));
        Factory012.check(archive.resolve("cohort.json"),frozen.required("cohort").asText());
        var home = Files.createDirectories(archive.resolve("evaluation-optimized"));
        Study017.commitOrCompare(home.resolve("freeze-memory.json"),Map.of("cohort",frozen.required("cohort").asText()));
        var trials = new ArrayList<Trial>();
        var subjects = JsonFiles.JSON.readValue(archive.resolve("cohort.json").toFile(), Exposure[].class);
        for (var exposure : subjects) {
            String id = Lab017.submit(home,new Lab017.Request(exposure.words(),"observers",exposure.profile(),
                new Lab017.Budget(1,2600,128,1800,90_000),"directed",172207L+exposure.world()*17L+exposure.slot()));
            var result = event(home,id,null);
            trials.add(new Trial(exposure,"optimized",result.status().equals("VERIFIED"),"supplemental control",result));
        }
        Storage015.commit(archive.resolve("optimized.json"),trials);
    }

    public static void compare(Path run, Function<int[],float[]> frozen, Function<int[],float[]> trained) throws Exception {
        Lab017.registration();
        var out = Files.createDirectories(run.resolve("laboratory-comparison"));
        var memory = Files.createDirectories(out.resolve("memory-acquisition"));
        var verifier = ObservationStudy.verifier();
        var keys = new HashSet<String>();
        var subjects = new ArrayList<Exposure>();
        var calib = new ArrayList<Trial>();
        var profiles = new HashSet<List<Integer>>();
        for (String part : List.of("train","validate","evaluate","unplanted"))
            for (var item : Study017.read(run.resolve("holes/" + part + "-goals.json")))
                profiles.add(item.required("profile").valueStream().map(n -> n.asInt()).toList());
        var worldRng = new Random(172103);
        for (int site = 0; site < 18; site++) {
            List<Integer> profile;
            do profile = List.of(worldRng.nextInt(7),1+worldRng.nextInt(4),worldRng.nextInt(6),worldRng.nextInt(6));
            while (!profiles.add(profile));
            var basis = Holes017.world(profile);
            var context = new Context(basis.declarations());
            var rng = new Random(172103L + site*311L);
            for (int i = 0; i < 3; i++) {
                Proposition wanted = fresh(context,rng,1,"recursive-depth",List.of(),profile,keys);
                String words = words(basis,wanted);
                var e = new Exposure(site,i,true,profile,words,key(profile,wanted));
                String id = Lab017.submit(memory,new Lab017.Request(words,"observers",profile,
                    new Lab017.Budget(1,2600,128,1800,90_000),"directed",172103L+site*17L+i));
                var event = event(memory,id,trained);
                calib.add(new Trial(e,"acquisition",event.status().equals("VERIFIED"),"calibration",event));
            }
            var eval = new Random(172207L + site*881L);
            var proofs = new ArrayList<LeanVerifier.Declaration>();
            for (int i = 0; i < 6; i++) {
                int count = i % 3 == 2 ? 2 : 1;
                String kind = count == 2 ? "two-stage" : i % 3 == 0 ? "recursive-depth" : "cross-carrier";
                boolean unplanted = i >= 3;
                var terms = new ArrayList<Term>();
                for (int hole = 0; !unplanted && hole < count; hole++) terms.add(Holes017.tree(eval,1+eval.nextInt(4)));
                Proposition wanted = fresh(context,eval,count,kind,terms,profile,keys);
                String words = words(basis,wanted);
                subjects.add(new Exposure(site,i,unplanted,profile,words,key(profile,wanted)));
                if (!unplanted) {
                    var prompt = Words012.context("mixed",profile,wanted);
                    var g = new Holes017.Goal("hidden","laboratory-"+site,kind,profile,wanted,prompt,false);
                    var proof = Holes017.close(g,terms,context,new ArrayList<>(),new Holes017.Meter(2600,128,1800));
                    if (proof == null) throw new IllegalStateException("Lab teacher construction did not close");
                    proofs.add(Holes017.nativeDeclaration(1_721_000+i,wanted,proof));
                }
            }
            var directory = Files.createDirectories(out.resolve("teachers-"+site));
            var checked = Native015.check(verifier,directory.resolve("native"),basis.declarations().stream()
                .map(p -> Factory012.lean(p,null)).toList(),proofs,90_000);
            for (var proof : proofs) Holes017.require(checked.roots().get(proof.name()));
        }
        Study017.commitOrCompare(out.resolve("cohort.json"),subjects);
        // Acquisition trials carry elapsed timings. Keep their first complete record on resume.
        if (!Files.exists(out.resolve("acquisition.json"))) Storage015.commit(out.resolve("acquisition.json"),calib);
        var index = new TreeMap<String,String>();
        var originalStore = memory.resolve("memory");
        if (Files.isDirectory(originalStore)) try (var files = Files.walk(originalStore)) {
            for (var item : files.filter(Files::isRegularFile).filter(p -> !p.getFileName().toString().endsWith(".lock")).sorted().toList())
                index.put(memory.relativize(item).toString(),Curriculum.sha(item));
        }
        Study017.commitOrCompare(out.resolve("freeze.json"),Map.of("protocol",Lab017.REGISTRATION,"cohort",Curriculum.sha(out.resolve("cohort.json")),
            "acquisition",Curriculum.sha(out.resolve("acquisition.json")),"memory",index));
        var trials = new ArrayList<Trial>();
        for (String arm : Lab017.MODES) {
            var home = Files.createDirectories(out.resolve("evaluation-"+arm));
            Study017.commitOrCompare(home.resolve("freeze-memory.json"),Map.of("exposure",Curriculum.sha(out.resolve("freeze.json"))));
            if (arm.equals("memory")) for (var object : index.entrySet()) {
                var old = memory.resolve(object.getKey());
                var path = home.resolve(object.getKey());
                Files.createDirectories(path.getParent());
                if (!Files.exists(path)) Files.copy(old,path);
                Factory012.check(path,object.getValue());
            }
            for (var exposure : subjects) {
                String id = Lab017.submit(home,new Lab017.Request(exposure.words(),"observers",exposure.profile(),
                    new Lab017.Budget(1,2600,128,1800,90_000),arm,172207L+exposure.world()*17L+exposure.slot()));
                var result = event(home,id,arm.equals("neural") ? frozen : trained);
                String challenge = result.status().equals("VERIFIED") ? (result.inspections() <= 650 && result.modelCalls() <= 26 ?
                    "already solvable" : "frontier") : "beyond registered budget";
                trials.add(new Trial(exposure,arm,result.status().equals("VERIFIED"),challenge,result));
            }
        }
        Storage015.commit(out.resolve("results.json"),Map.of("trials",trials,"acquiredMemoryFiles",index.size(),
            "foundationalWeightsFrozen",true,"finalReserveOpened",false,"autonomousCycle",false));
    }

    private static Lab017.Event event(Path home,String id,Function<int[],float[]> model) throws Exception {
        var old = Lab017.events(home,id);
        return old.isEmpty() ? Lab017.advance(home,id,model) : old.getFirst();
    }

    private static Proposition fresh(Context context,Random rng,int holes,String kind,List<Term> terms,List<Integer> profile,
                                     HashSet<String> seen) {
        for (int i = 0; i < 2048; i++) {
            var proposal = Holes017.sample(context,rng,holes,kind,terms);
            if (seen.add(key(profile,proposal))) return proposal;
        }
        throw new IllegalStateException("Could not register a unique goal");
    }

    private static String key(List<Integer> profile,Proposition wanted) { return profile + "/" + Factory012.canonical(wanted); }

    private static String words(Factory013.Basis basis,Proposition p) {
        var prompt = Words012.context("mixed",basis.profile(),p);
        return String.join(" ",prompt.subList(prompt.indexOf("CTX")+1,prompt.size()-1));
    }

    private LabStudy017() {}
}
