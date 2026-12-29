package genesis;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public final class V055ContinueTest {
    private static final Pattern HEADERS = Pattern.compile("(?m)^theorem (c[0-9]+) (.*) :=$");

    public static void main(String[] args) throws Exception {
        Path campaign = Path.of(args[0]), output = Path.of(args[1]), learner = Path.of(args[2]);
        Path seal = campaign.resolve("seal"), partial = campaign.resolve("evaluation"), model = campaign.resolve("model");
        var p = Curriculum.open(seal);
        var frozen = JsonFiles.JSON.readTree(model.resolve("frozen.json").toFile());
        String modelHash = Curriculum.sha(model.resolve("frozen.json"));
        Curriculum.require(Files.readString(seal.resolve("final-test.spent")).equals(modelHash)
            && frozen.required("learner").asText().equals(Curriculum.sha(learner))
            && !Files.exists(partial.resolve("final.json"))
            && Files.readString(partial.resolve("model-stderr.log")).contains("File too large")
            && noProducedResult(partial.resolve("linear-61")), "The interrupted evaluation is not eligible for continuation");
        var authorization = campaign.resolve("qualification/authorization.json");
        Curriculum.require(frozen.required("authorization").asText().equals(Curriculum.sha(authorization)),
            "Frozen training authorization changed");
        for (String arm : List.of("linear","typed")) Curriculum.require(
            frozen.required(arm).asText().equals(Curriculum.sha(model.resolve(arm + ".weights"))), "Frozen weights changed");
        Files.createDirectory(output);
        try (var marker = FileChannel.open(seal.resolve("final-test.continuation"),
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            marker.write(java.nio.ByteBuffer.wrap(modelHash.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            marker.force(true);
        }
        var records = new ArrayList<Curriculum.Rollout>();
        var timing = new ArrayList<Object>();
        var targets = new ArrayList<Object>();
        try (var scorer = new Scorer(learner,model,output)) {
            for (int group : p.plan().groups().get("test")) {
                var world = CurriculumGeneration.world(group);
                var env = new CurriculumWorld(world.context());
                boolean already = group == 61;
                if (!already) Curriculum.verifyContext(p,output,world,group);
                var tasks = new ArrayList<CurriculumGeneration.Exercise>();
                var references = new ArrayList<LeanVerifier.Declaration>();
                int[] ids = {8_000_000 + group*120_000 + (already ? 50_000 : 0)};
                var earlierReference = already ? existing(partial, group) : Map.<String,String>of();
                for (var entry : p.seal().roles().get("test").stream().filter(r -> r.group() == group).toList()) {
                    var x = Curriculum.verifyTarget(p,"test",entry,world);
                    tasks.add(x);
                    String witness = already ? earlierReference.get(header(x.task())) : Curriculum.add(references,ids,x.task(),
                        CurriculumGeneration.reference(x,env));
                    Curriculum.require(witness != null, "Missing committed test reference");
                    targets.add(Map.of("task",x.task(),"reference",witness,"difficulty",x.witness().size()-1));
                }
                if (!already) Curriculum.certify(p,output,world,references,group);
                for (String method : List.of("random","symbolic","linear","typed")) {
                    if (already && List.of("random","symbolic").contains(method)) {
                        var roots = existing(partial.resolve(method + "-" + group),group);
                        var used = new java.util.HashSet<String>();
                        for (var x : tasks) {
                            String witness = roots.get(header(x.task()));
                            if (witness != null) used.add(witness);
                            records.add(new Curriculum.Rollout(method,x.task().id(),group,witness == null ? "UNRESOLVED" : "VERIFIED",
                                -1,witness == null ? 0 : 1,-1,witness == null ? "" : witness,x.witness().size()-1,-1,-1));
                        }
                        Curriculum.require(used.size() == roots.size(),"Unrecognized committed proof");
                        timing.add(Map.of("method",method,"group",group,"totalNanos",-1,"nativeNanos",-1,
                            "rootAdmissions",used.size(),"artifact","prior-evaluation/" + method + "-" + group));
                        continue;
                    }
                    var claims = new ArrayList<LeanVerifier.Declaration>();
                    Path verification = Files.createDirectory(output.resolve(method + "-" + group));
                    long start = System.nanoTime();
                    var routes = new ArrayList<Curriculum.Rollout>();
                    for (var x : tasks) {
                        var result = Curriculum.run(x.task(),world,env,p.plan(),method,scorer::choose,claims,ids);
                        routes.add(new Curriculum.Rollout(method,result.task(),group,result.outcome(),result.steps(),
                            result.nativeSubmissions(),result.policyNanos(),result.proofRoot(),x.witness().size()-1,
                            result.theoremUse(),result.congruenceDepth()));
                    }
                    var result = Curriculum.certify(p,verification,world,claims,group);
                    JsonFiles.write(verification.resolve("routes.json"),routes);
                    records.addAll(routes);
                    timing.add(Map.of("method",method,"group",group,"totalNanos",System.nanoTime()-start,
                        "nativeNanos",result.batch().verifierNanos(),"rootAdmissions",claims.size(),
                        "artifact",method+"-"+group));
                }
            }
        }
        Curriculum.require(records.size() == 4*p.seal().roles().get("test").size(),"Incomplete continuation");
        JsonFiles.write(output.resolve("final.json"),Map.of("track","B_TRANSFER","frozen",modelHash,
            "runs",records,"timing",timing,"tasks",targets,"promotionAuthority",false,
            "continuationOf",partial.toString(),"originalResultsRecovered",16));
        System.out.println(JsonFiles.JSON.writeValueAsString(Map.of("track","B_TRANSFER","attempts",records.size())));
    }

    private static boolean noProducedResult(Path folder) throws Exception {
        try (var paths = Files.list(folder)) { return paths.findAny().isEmpty(); }
    }

    private static String header(CurriculumWorld.Task task) {
        var proposal = new Concept.Proposal(0,new Typed.Claim(task.statement(),
            new Typed.Convert(task.goal())),List.of());
        var matcher = HEADERS.matcher(Concept.lean(proposal));
        if (!matcher.find()) throw new IllegalStateException("No target header");
        return matcher.group(2);
    }

    private static Map<String,String> existing(Path parent, int group) throws Exception {
        var checked = JsonFiles.JSON.readValue(parent.resolve("receipts-" + group + ".json").toFile(),
            LeanVerifier.Checked.class);
        Path path = parent.resolve("exercises-" + group).resolve("Candidate.lean");
        Curriculum.require(checked.batch().sourceSha256().equals(Curriculum.sha(path)), "Committed input hash changed");
        var result = new TreeMap<String,String>();
        var matcher = HEADERS.matcher(Files.readString(path));
        while (matcher.find()) {
            String name = "Genesis." + matcher.group(1);
            if (Integer.parseInt(matcher.group(1).substring(1)) < 8_000_000) continue;
            var decision = checked.roots().get(name);
            Curriculum.require(decision != null && decision.status() == LeanVerifier.Status.VERIFIED
                && decision.axioms().isEmpty() && decision.forbidden().isEmpty(),"Committed native proof is invalid");
            Curriculum.require(result.putIfAbsent(matcher.group(2),name) == null, "Ambiguous committed target");
        }
        return result;
    }

    private static final class Scorer implements AutoCloseable {
        private final Process process;
        private final BufferedWriter send;
        private final BufferedReader receive;
        Scorer(Path jar,Path model,Path output) throws IOException {
            process = new ProcessBuilder("java","-Xmx256m","-jar",jar.toAbsolutePath().toString(),"curriculum-score",
                model.toAbsolutePath().toString()).redirectError(output.resolve("model-stderr.log").toFile()).start();
            send = process.outputWriter();
            receive = process.inputReader();
        }
        int choose(String method,CurriculumGraph.Graph graph) throws Exception {
            send.write(JsonFiles.JSON.writeValueAsString(Map.of("method",method,"input",graph)));
            send.newLine();
            send.flush();
            String reply = receive.readLine();
            if (reply == null) throw new IOException("Scorer exited before completing an action");
            return JsonFiles.JSON.readTree(reply).required("action").asInt();
        }
        @Override public void close() throws Exception {
            try {
                send.close();
                if (!process.waitFor(10,TimeUnit.SECONDS) || process.exitValue() != 0) throw new IOException("Scorer did not close");
            } finally {
                if (process.isAlive()) process.destroyForcibly();
                receive.close();
            }
        }
    }
}
