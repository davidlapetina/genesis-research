package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;

/** Independently calibrated model-call frontier. */
public final class Frontier017 {
    static final String REGISTRATION = "040b94632583d4b84597735fbba7cd4e8e8e556fb6ab24954744edaf994c5f9d";
    record Trial(String id, String lineage, String outcome, int calls, int inspections, long nanos, String certificate,
                 String digest, long nativeNanos) {}
    record Candidate(Policy013.Goal goal, Interactive013.Trace trace, int calls, long wall) {}
    static final class Limit extends RuntimeException {
        Limit() { super("Model-call budget", null, false, false); }
    }

    public static void main(String[] args) throws Exception {
        Study017.registration();
        Factory012.check(Path.of("V017_FRONTIER_PROTOCOL.md"),REGISTRATION);
        var run = Path.of(args[0]).toRealPath();
        var out = Files.createDirectories(run.resolve("frontier"));
        if (Files.exists(out.resolve("cohort.json"))) return;
        var seen = new HashSet<String>();
        var archive = Study017.read(run.resolve("dataset.json"));
        for (var shard : archive.required("shards"))
            for (var row : Panel016.rows(Path.of(shard.required("rows").asText()),shard.required("digest").asText()))
                seen.add(untag(row.required("key").asText()));
        var old = new HashSet<String>();
        Panel016.historical(old);
        old.stream().map(Frontier017::untag).forEach(seen::add);
        for (var home : List.of(run, Study017.PRIOR)) {
            var scope = Study017.read(home.resolve("policy/registration.json")).required("panels");
            for (var panel : scope.properties()) {
                var file = home.resolve("policy/" + panel.getKey() + ".json");
                Factory012.check(file, panel.getValue().asText());
                for (var goal : Study017.read(file)) seen.add(untag(goal.required("key").asText()));
            }
        }
        var tags = new TreeMap<String,String>();
        for (String part : List.of("calibration", "evaluate")) {
            int lines = part.equals("calibration") ? 8 : 24;
            int units = part.equals("calibration") ? 3 : 4;
            int seed = part.equals("calibration") ? 173101 : 173203;
            var docket = new ArrayList<Policy013.Goal>();
            var verifier = ObservationStudy.verifier();
            for (int site = 0; site < lines; site++) {
                String label = part + "-" + site;
                var directory = Files.createDirectories(out.resolve(label));
                var env = site % 2 == 0 ? "fold" : "mixed";
                var world = Math.floorMod(seed + site * 17, env.equals("fold") ? 48 : 64);
                var basis = Factory013.basis(env,world);
                var fold = env.equals("fold") ? Factory012.foldWorld(world) : null;
                var basisFile = directory.resolve("basis.json");
                Study017.commitOrCompare(basisFile,basis);
                var digest = Curriculum.sha(basisFile);
                var roots = new ArrayList<LeanVerifier.Declaration>();
                var trials = new ArrayList<Policy013.Goal>();
                var random = new Random(seed + site * 1013L);
                for (int n = 0; n < 4096 && trials.size() < units; n++) {
                    int mode = env.equals("fold") ? List.of(1,3,4,7).get(n % 4) : 8 + n % 4;
                    var row = Factory013.draw(basis,fold,random,5,mode,false);
                    if (row == null || !seen.add(untag(row.key()))) continue;
                    roots.add(Holes017.nativeDeclaration(1_730_000 + trials.size(),row.candidate().goal(),row.proof()));
                    trials.add(new Policy013.Goal(Experiment.digest(label + row.key()), row.key(),label,trials.size(),-1,5,env,
                        run.relativize(basisFile).toString(), digest,row.candidate().goal(),row.context(),false));
                }
                if (trials.size() != units) throw new IllegalStateException("Insufficient frontier targets " + label);
                var checked = Native015.check(verifier,directory.resolve("teacher-only"),basis.declarations().stream()
                    .map(p -> Factory012.lean(p,null)).toList(),roots,90_000);
                for (var root : roots) Holes017.require(checked.roots().get(root.name()));
                docket.addAll(trials);
            }
            var file = out.resolve(part+".json");
            Study017.commitOrCompare(file,docket);
            tags.put(part,Curriculum.sha(file));
        }
        Study017.commitOrCompare(out.resolve("cohort.json"),Map.of("protocol",REGISTRATION,"panels",tags,"dataset",Curriculum.sha(run.resolve("dataset.json"))));
    }

    public static void evaluate(Path run, String label, Function<int[],float[]> score) throws Exception {
        Factory012.check(Path.of("V017_FRONTIER_PROTOCOL.md"),REGISTRATION);
        var out = run.resolve("frontier");
        var enrollment = Study017.read(out.resolve("cohort.json"));
        var gate = out.resolve("allowance.json");
        if (label.equals("frozen-0") && !Files.exists(gate)) {
            var data = assess(run,out,"calibration","calibration",104,score,enrollment);
            var proposed = List.of(8,16,24,32,48,64,80);
            int cap = proposed.stream().min(Comparator.comparingDouble(n -> Math.abs(fraction(data,n) - .45))).orElseThrow();
            var portion = fraction(data,cap);
            Study017.commitOrCompare(gate,Map.of("cap",cap,"calibrationRate",portion,
                "qualifiedCalibration",portion >= .10 && portion <= .75,
                "calibrationDigest",Curriculum.sha(out.resolve("calibration-trials/trials.json")),
                "cohort",Curriculum.sha(out.resolve("cohort.json"))));
        }
        var chosen = Study017.read(gate);
        Factory012.check(out.resolve("cohort.json"),chosen.required("cohort").asText());
        assess(run,out,"evaluate",label,chosen.required("cap").asInt(),score,enrollment);
    }

    private static double fraction(List<Trial> data, int cap) {
        return data.stream().filter(t -> t.outcome().equals("VERIFIED") && t.calls() <= cap).count() / (double)data.size();
    }

    private static List<Trial> assess(Path run, Path out, String part, String label, int cap, Function<int[],float[]> model,
                                      com.fasterxml.jackson.databind.JsonNode enrollment) throws Exception {
        var file = out.resolve(part + ".json");
        Factory012.check(file,enrollment.required("panels").required(part).asText());
        var directory = Files.createDirectories(out.resolve(label+"-trials"));
        var groups = new TreeMap<String,List<Policy013.Goal>>();
        for (var goal : JsonFiles.JSON.readValue(file.toFile(),Policy013.Goal[].class))
            groups.computeIfAbsent(goal.lineage(),k -> new ArrayList<>()).add(goal);
        var all = new ArrayList<Trial>();
        var verifier = ObservationStudy.verifier();
        for (var group : groups.entrySet()) {
            var docket = Files.createDirectories(directory.resolve(group.getKey()));
            var ledger = docket.resolve("trials.json");
            if (Files.exists(ledger)) { all.addAll(List.of(JsonFiles.JSON.readValue(ledger.toFile(),Trial[].class))); continue; }
            var first = group.getValue().getFirst();
            Factory012.check(run.resolve(first.basisFile()),first.basisHash());
            var basis = JsonFiles.JSON.readValue(run.resolve(first.basisFile()).toFile(),Factory013.Basis.class);
            var proposed = new ArrayList<Candidate>();
            var roots = new ArrayList<LeanVerifier.Declaration>();
            for (var goal : group.getValue()) {
                int[] calls = {0};
                long start = System.nanoTime();
                Interactive013.Trace trace = null;
                try {
                    trace = Interactive013.prove(basis,goal.proposition(),goal.context(),Interactive013.Mode.WIDTH_LIMITED, tokens -> {
                        if (calls[0] == cap) throw new Limit();
                        calls[0]++;
                        return model.apply(tokens);
                    }, Long.parseUnsignedLong(goal.id().substring(0,15),16),1800);
                } catch (Limit stopped) {
                    // The native inference counter is strict even if the decoder has more branches queued.
                }
                if (trace != null && trace.proof() != null)
                    roots.add(Holes017.nativeDeclaration(1_731_000+proposed.size(),goal.proposition(),trace.proof()));
                proposed.add(new Candidate(goal,trace,calls[0],System.nanoTime()-start));
            }
            var nativeFolder = docket.resolve("native");
            var checked = roots.isEmpty() ? null : Native015.check(verifier,nativeFolder,basis.declarations().stream()
                .map(p -> Factory012.lean(p,null)).toList(),roots,90_000);
            var rows = new ArrayList<Trial>();
            for (int i = 0; i < proposed.size(); i++) {
                var c = proposed.get(i);
                boolean solved = c.trace() != null && c.trace().proof() != null;
                if (solved) Holes017.require(checked.roots().get("Genesis.c" + (1_731_000+i)));
                rows.add(new Trial(c.goal().id(),c.goal().lineage(),solved ? "VERIFIED" : c.trace() == null ?
                    "CALL_CENSORED" : c.trace().status(), c.calls(),c.trace() == null ? -1 : c.trace().inspections(),c.wall(),
                    solved ? run.relativize(nativeFolder.resolve("Candidate.lean")).toString() : "",
                    solved ? checked.batch().sourceSha256() : "",solved ? checked.batch().verifierNanos() : 0));
            }
            Storage015.commit(ledger,rows);
            all.addAll(rows);
        }
        Storage015.commit(directory.resolve("trials.json"),all);
        return all;
    }

    private static String untag(String key) { return key.substring(key.indexOf('/')+1); }
    private Frontier017() {}
}
