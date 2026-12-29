package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static genesis.Typed.*;

/** Genesis withholding study, drawing on Kasriel et al. (2025), Usefulness-Driven Learning of Formal Mathematics.
 * The same symbolic prover attempts each target, with an isolated verified lemma as the only treatment.
 */
public final class ConfirmationExperience {
    record Demonstration(int family, String key, String certificate, List<GenerativeGrammar.Row> rows) {}
    record Trial(boolean verified, int work, LeanVerifier.Outcome audit) {}
    record Probe(int family, String target, String lemma, Trial withheld, Trial included, boolean enables, boolean savesWork) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected study directory");
        var root = Path.of(args[0]);
        var sealed = root.resolve("prepared");
        var plan = read(sealed.resolve("plan.json"), GenerativeStudy.Plan.class);
        var seal = read(sealed.resolve("seal.json"), GenerativeStudy.Seal.class);
        var limits = read(sealed.resolve("reference.json"), ObservationPlan.class).generation();
        var output = Files.createDirectory(root.resolve("experience"));
        var verifier = ObservationStudy.verifier();
        var sources = new TreeMap<String,String>();
        track(sources, sealed.resolve("seal.json"));
        track(sources, root.resolve("genesis.jar"));
        if (!seal.engine().equals(sources.get(root.resolve("genesis.jar").toString()))
            || !seal.nativeBinary().equals(verifier.binaryHash())
            || !seal.foundation().equals(Curriculum.sha(Path.of("lean/Foundation.lean")))
            || !seal.auditor().equals(Curriculum.sha(Path.of("lean/StructuralAuditV2.lean")))) {
            throw new IllegalStateException("Changed study trust boundary");
        }
        var parent = Path.of("runs/v065-generation/updated/decoder.weights");
        track(sources, parent);
        track(sources, parent.resolveSibling("fit.json"));
        var all = new ArrayList<Demonstration>();
        var useful = new ArrayList<Demonstration>();
        var probes = new ArrayList<Probe>();
        var exposure = new TreeSet<String>();
        for (var family : plan.families()) {
            if (!family.role().equals("adapt")) continue;
            var worldFile = sealed.resolve("family-" + family.id() + "/world.json");
            var directory = root.resolve("episodes/" + family.id() + "/D");
            var path = directory.resolve("results.json");
            var result = read(path, GenerativeStudy.Results.class);
            if (!result.role().equals("adapt") || !result.policy().equals("D") || !result.checkpoint().equals(Curriculum.sha(parent))
                || !result.snapshot().equals(seal.worlds().get(family.id())) || !result.snapshot().equals(Curriculum.sha(worldFile))) {
                throw new IllegalStateException("Unregistered experience");
            }
            track(sources, path);
            track(sources, worldFile);
            var world = read(worldFile, GenerativeStudy.World.class);
            var corpus = new Corpus(verifier);
            corpus.recheck(world.declarations().stream().map(d -> new Corpus.Saved(null, null, d.declaration(), d.audit())).toList(),
                output.resolve("prefix-" + family.id()), 8000);
            var context = new Context(corpus.concepts());
            var demonstrations = new TreeMap<Integer,Demonstration>();
            var candidates = new TreeMap<Integer,TypedStudy.Admission>();
            for (var admitted : result.discoveries()) candidates.put(admitted.declaration().id(), admitted);
            for (int i = 0; i < result.attempts().size(); i++) {
                var attempt = result.attempts().get(i);
                if (attempt.key() != null) exposure.add(attempt.key());
                if (attempt.epoch() != 0 || !attempt.outcome().equals("USEFUL_VERIFIED")) continue;
                var candidate = candidates.get(9200000 + i);
                var proof = directory.resolve(attempt.nativeSource()).resolve("Candidate.lean");
                if (candidate == null || attempt.verification().decision().status() != LeanVerifier.Status.VERIFIED
                    || !Curriculum.sha(proof).equals(attempt.verification().sourceSha256())) throw new IllegalStateException("Unverified label");
                track(sources, proof);
                var replay = new GenerativeGrammar(context, limits);
                attempt.trace().forEach(replay::advance);
                if (!replay.statement().equals(attempt.statement())
                    || !((Claim) candidate.declaration().shape()).statement().equals(attempt.statement())) {
                    throw new IllegalStateException("Construction trace mismatch");
                }
                var rows = new GenerativeGrammar(context, limits).demonstration(attempt.statement(), 1);
                var demo = new Demonstration(family.id(), attempt.key(), proof.toString(), rows);
                all.add(demo);
                demonstrations.put(9200000 + i, demo);
            }
            var evaluated = new HashSet<Integer>();
            int count = 0;
            for (var downstream : result.attempts()) {
                if (count >= 3) break;
                if (downstream.epoch() != 1 || !downstream.outcome().equals("USEFUL_VERIFIED")) continue;
                for (String dependency : downstream.verification().decision().dependencies()) {
                    if (!dependency.startsWith("Genesis.c92")) continue;
                    int id = Integer.parseInt(dependency.substring("Genesis.c".length()));
                    var demonstration = demonstrations.get(id);
                    if (demonstration == null || !evaluated.add(id)) continue;
                    var pair = Files.createDirectory(output.resolve("pair-" + family.id() + "-" + count++));
                    var treatment = corpus.forkVerifiedPrefix();
                    var admission = treatment.submit(candidates.get(id).declaration(), pair.resolve("lemma"), 8000);
                    if (admission.decision().status() != LeanVerifier.Status.VERIFIED) throw new IllegalStateException("Lemma recheck failed");
                    var absent = trial(corpus.forkVerifiedPrefix(), downstream.statement(), pair.resolve("withheld"));
                    var present = trial(treatment, downstream.statement(), pair.resolve("included"));
                    boolean uses = present.verified() && present.audit().decision().dependencies().contains(dependency);
                    boolean enables = uses && !absent.verified();
                    boolean savesWork = uses && absent.verified() && present.work() * 5 <= absent.work() * 4;
                    if (enables || savesWork) useful.add(demonstration);
                    probes.add(new Probe(family.id(), downstream.key(), demonstration.key(), absent, present, enables, savesWork));
                    break;
                }
            }
        }
        JsonFiles.write(output.resolve("probes.json"), probes);
        JsonFiles.write(output.resolve("inventory.json"), Map.of("all", inventory(all), "useful", inventory(useful)));
        track(sources, output.resolve("probes.json"));
        track(sources, output.resolve("inventory.json"));
        boolean eligible = useful.size() >= 4 && useful.stream().map(Demonstration::family).distinct().count() >= 2;
        dataset(output.resolve("all"), all, sources, exposure);
        if (eligible) {
            dataset(output.resolve("useful"), useful, sources, exposure);
            var control = new ArrayList<>(all);
            java.util.Collections.shuffle(control, new java.util.Random(plan.modelSeed()));
            dataset(output.resolve("matched"), control.subList(0, useful.size()), sources, exposure);
        }
        JsonFiles.write(output.resolve("selection.json"), Map.of("usefulEligible", eligible, "primary", eligible ? "useful" : "all",
            "allExamples", all.size(), "usefulExamples", useful.size(), "probes", probes.size(),
            "policy", "audited-reuse-plus-paired-enabling-or-20-percent-work-saved"));
    }

    private static Trial trial(Corpus corpus, Statement goal, Path path) throws Exception {
        var proof = new TypedProofSearch(new Context(corpus.concepts()), 384, () -> false, true).prove(goal);
        if (proof.proof() == null) return new Trial(false, proof.steps(), null);
        var audit = corpus.submit(new Concept.Proposal(9500000, new Claim(goal, proof.proof()), List.of()), path, 8000);
        if (audit.decision().status() != LeanVerifier.Status.VERIFIED) throw new IllegalStateException("Probe verification failed");
        return new Trial(true, proof.steps(), audit);
    }

    private static List<Map<String,Object>> inventory(List<Demonstration> examples) {
        return examples.stream().map(d -> Map.<String,Object>of("family", d.family(), "key", d.key(), "certificate", d.certificate())).toList();
    }

    private static void dataset(Path output, List<Demonstration> examples, Map<String,String> sources, TreeSet<String> exposure) throws Exception {
        Files.createDirectory(output);
        var rows = output.resolve("rows.json");
        JsonFiles.atomic(rows, JsonFiles.JSON.writeValueAsBytes(examples.stream().flatMap(d -> d.rows().stream()).toList()));
        JsonFiles.write(output.resolve("manifest.json"), Map.of("phase", "adapt", "rowsSha", Curriculum.sha(rows),
            "contexts", examples.stream().map(Demonstration::family).distinct().count(), "examples", examples.size(), "sources", sources));
        JsonFiles.write(output.resolve("inventory.json"), inventory(examples));
        JsonFiles.write(output.resolve("exposed-targets.json"), exposure);
    }

    private static void track(Map<String,String> sources, Path file) throws Exception { sources.put(file.toString(), Curriculum.sha(file)); }

    private static <T> T read(Path file, Class<T> type) throws Exception { return JsonFiles.JSON.readValue(file.toFile(), type); }

    private ConfirmationExperience() {}
}
