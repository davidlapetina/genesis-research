package genesis;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Million-root exposure screen and prospective proof-backed model panels. */
public final class Study017 {
    public static final String PROTOCOL = "4897fa79645d5f081438f273acdc6b74527732e4fd14152e540cb35d4c9be8c3";
    static final Path PRIOR = Path.of("runs/v016-amplification");
    static final String ARCHIVE = "458105132b26ee0ebd61d1043e07cfb149f25ec0cec5966f485ebed63cb4dc90";
    private static final Pattern SLOT = Pattern.compile("(M_[HV]|F_I)[0-9]+");
    record Receipt(String goal, String source, String digest, LeanVerifier.Decision audit) {}

    static void registration() throws Exception {
        Factory012.check(Path.of("V017_RESEARCH_PROTOCOL.md"), PROTOCOL);
        Factory012.check(PRIOR.resolve("million-dataset.json"), ARCHIVE);
    }

    public static void main(String[] args) throws Exception {
        registration();
        var run = Files.createDirectories(Path.of(args[0])).toRealPath();
        if (Files.exists(run.resolve("policy/registration.json"))) return;
        var excluded = new HashSet<String>();
        Panel016.historical(excluded);
        var previous = read(PRIOR.resolve("policy/registration.json")).required("panels");
        for (var entry : previous.properties()) {
            var f = PRIOR.resolve("policy/" + entry.getKey() + ".json");
            Factory012.check(f, entry.getValue().asText());
            for (var row : read(f)) excluded.add(row.required("key").asText());
        }
        var canonical = new HashSet<String>();
        for (var previousKey : excluded) canonical.add(untag(previousKey));
        snapshot(run, excluded, canonical);
        reserve(run, canonical);
    }

    private static void snapshot(Path run, HashSet<String> historical, HashSet<String> canonical) throws Exception {
        var old = read(PRIOR.resolve("million-dataset.json"));
        var shards = new ArrayList<Panel016.Shard>();
        var mechanisms = new TreeMap<String,Integer>();
        var depth = new TreeMap<Integer,Integer>();
        var nodes = new TreeMap<Integer,Integer>();
        var predecessors = new TreeMap<Integer,Integer>();
        var skeletons = new HashSet<String>();
        var exact = new HashSet<String>();
        var untagged = new HashSet<String>();
        long proofTokens = 0, targetTokens = 0, dependencyLinks = 0;
        int total = 0, repeatedHoldouts = 0;
        for (var item : old.required("shards")) {
            var row = JsonFiles.JSON.treeToValue(item, Panel016.Shard.class);
            var prior = new HashSet<>(row.omitted());
            var skipped = new ArrayList<>(row.omitted());
            var contents = Panel016.rows(Path.of(row.rows()), row.digest());
            int admitted = 0;
            for (int i = 0; i < contents.size(); i++) {
                if (prior.contains(i)) continue;
                var datum = contents.get(i);
                String key = datum.required("key").asText();
                var audit = datum.required("audit");
                if (!exact.add(key) || !audit.required("status").asText().equals("VERIFIED") ||
                    !audit.required("axioms").isEmpty() || !audit.required("forbidden").isEmpty())
                    throw new IllegalStateException("Root is duplicate or lacks a clean archived receipt");
                if (historical.contains(key)) { skipped.add(i); repeatedHoldouts++; continue; }
                String statement = untag(key);
                untagged.add(statement);
                canonical.add(statement);
                var program = datum.required("program");
                skeletons.add(SLOT.matcher(program.toString()).replaceAll("$1"));
                admitted++;
                proofTokens += program.size() + 1;
                targetTokens += datum.required("context").size() + program.size();
                if (datum.required("context").size() + program.size() > Words012.LIMIT)
                    throw new IllegalStateException("Stored root exceeds model input capacity");
                int refs = (int)audit.required("dependencies").valueStream().map(JsonNode::asText)
                    .filter(n -> n.startsWith("Genesis.c")).count();
                depth.merge(datum.required("binderDepth").asInt(), 1, Integer::sum);
                nodes.merge(datum.required("primitiveSteps").asInt(), 1, Integer::sum);
                predecessors.merge(refs, 1, Integer::sum);
                dependencyLinks += refs;
                mechanisms.merge(row.source() + "/" + row.environment() + "/" + datum.required("mechanism").asText(), 1, Integer::sum);
            }
            if (admitted > 0) shards.add(new Panel016.Shard(row.source(), row.environment(), row.rows(), row.digest(),
                skipped.stream().sorted().toList(), admitted));
            total += admitted;
        }
        if (exact.size() != old.required("roots").asInt()) throw new IllegalStateException("Corrupted prior extent");
        var snapshot = run.resolve("dataset.json");
        var frame = Map.of("protocol", PROTOCOL, "archive", ARCHIVE, "roots", total, "proofTokens", proofTokens,
            "targetTokens", targetTokens, "vocabulary", old.required("vocabulary").asText(),
            "vocabularyDigest", old.required("vocabularyDigest").asText(), "shards", shards);
        commitOrCompare(snapshot, frame);
        var statistics = new TreeMap<String,Object>();
        statistics.put("eligibleRoots", total);
        statistics.put("screenedByExposure", repeatedHoldouts);
        statistics.put("canonicalWorldUntagged", untagged.size());
        statistics.put("scopedProgramSkeletons", skeletons.size());
        statistics.put("binderDepth", depth);
        statistics.put("primitiveNodes", nodes);
        statistics.put("namedDependenciesPerRoot", predecessors);
        statistics.put("namedDependencyLinks", dependencyLinks);
        statistics.put("distribution", mechanisms);
        statistics.put("datasetDigest", Curriculum.sha(snapshot));
        commitOrCompare(run.resolve("corpus-audit.json"), statistics);
    }

    static JsonNode read(Path file) throws Exception { return JsonFiles.JSON.readTree(file.toFile()); }

    static void commitOrCompare(Path file, Object value) throws Exception {
        if (!Files.exists(file)) Storage015.commit(file, value);
        else if (!read(file).equals(JsonFiles.JSON.valueToTree(value)))
            throw new IllegalStateException("Frozen artifact changed: " + file);
    }

    private static String untag(String key) { return key.substring(key.indexOf('/') + 1); }

    private static void reserve(Path run, HashSet<String> seen) throws Exception {
        var folder = Files.createDirectories(run.resolve("policy"));
        var panels = new TreeMap<String,String>();
        var verifier = ObservationStudy.verifier();
        for (String track : List.of("familiar", "hard")) {
            long seed = track.equals("familiar") ? 170373 : 170443;
            var goals = new ArrayList<Policy013.Goal>();
            for (int site = 0; site < 16; site++) {
                var rng = new Random(seed + site * 1009L);
                String env = site % 4 == 0 ? "fold" : "mixed";
                int world = Math.floorMod(site * 13 + (int)seed, env.equals("fold") ? 48 : 64);
                var basis = Factory013.basis(env, world);
                var fold = env.equals("fold") ? Factory012.foldWorld(world) : null;
                String lineage = track + "-" + site;
                var work = Files.createDirectories(folder.resolve(lineage));
                var file = work.resolve("basis.json");
                commitOrCompare(file, basis);
                var roots = new ArrayList<LeanVerifier.Declaration>();
                var group = new ArrayList<Policy013.Goal>();
                for (int draw = 0; draw < 2048 && group.size() < 4; draw++) {
                    int level = track.equals("familiar") ? 2 + rng.nextInt(2) : 5;
                    int mode = track.equals("familiar") ? rng.nextInt(8) :
                        env.equals("mixed") ? 8 + rng.nextInt(4) : List.of(1,3,4,7).get(draw % 4);
                    var candidate = Factory013.draw(basis, fold, rng, level, mode, false);
                    if (candidate == null || !seen.add(untag(candidate.key()))) continue;
                    int index = group.size();
                    var goal = new Policy013.Goal(Experiment.digest(candidate.key()), candidate.key(), lineage, index, -1,
                        level, env, run.relativize(file).toString(), Curriculum.sha(file), candidate.candidate().goal(),
                        candidate.context(), false);
                    group.add(goal);
                    roots.add(Factory012.lean(new Concept.Proposal(1_710_000 + index,
                        new Constructive.Theorem(goal.proposition(), candidate.proof()), List.of()), null));
                }
                if (group.size() != 4) throw new IllegalStateException("Exhausted independent panel seeds: " + lineage);
                var checked = Native015.check(verifier, work.resolve("teacher-only"),
                    basis.declarations().stream().map(p -> Factory012.lean(p, null)).toList(), roots, 90_000);
                var receipts = new ArrayList<Receipt>();
                for (int i = 0; i < roots.size(); i++) {
                    var r = checked.roots().get(roots.get(i).name());
                    if (r == null || r.status() != LeanVerifier.Status.VERIFIED || !r.axioms().isEmpty() || !r.forbidden().isEmpty())
                        throw new IllegalStateException("Unverified panel root");
                    receipts.add(new Receipt(group.get(i).id(), run.relativize(work.resolve("teacher-only/Candidate.lean")).toString(),
                        checked.batch().sourceSha256(), r));
                }
                commitOrCompare(work.resolve("receipts.json"), receipts);
                goals.addAll(group);
            }
            var file = folder.resolve(track + ".json");
            commitOrCompare(file, goals);
            panels.put(track, Curriculum.sha(file));
        }
        commitOrCompare(folder.resolve("registration.json"), Map.of("panels", panels, "protocol", PROTOCOL,
            "dataset", Curriculum.sha(run.resolve("dataset.json")), "historicalReservesOpened", false));
    }

    public static void evaluate(Path run, String label, Function<int[],float[]> model) throws Exception {
        for (String panel : List.of("familiar", "hard"))
            Policy013.run(run, label + "-" + panel, panel, -1, 0, "WIDTH_LIMITED", model, null, 90_000);
    }

    private Study017() {}
}
