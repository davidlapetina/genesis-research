package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.ProofProgram09.Token.*;

/** Builds a separate teacher-checked reserve. It has no model or scoring entry point. */
public final class ProofReserve091 {
    private static final Path PROFILE = Path.of("profiles/v091-reserve.json");
    record Goal(String site, int index, int level, String family, String key, Proposition statement) {}
    record Teacher(Goal target, List<Token> tokens, Certificate proof, LeanVerifier.Outcome audit, String certificate) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: genesis.ProofReserve091 RUN");
        var root = Path.of(args[0]).toRealPath();
        var output = Files.createDirectory(root.resolve("scientific-reserve"));
        var profile = JsonFiles.JSON.readTree(PROFILE.toFile());
        Files.copy(PROFILE, output.resolve("profile.json"));
        var seen = new HashSet<>(Arrays.asList(JsonFiles.JSON.readValue(root.resolve("exposure.json").toFile(), String[].class)));
        for (var site : ProofCorpus091.FRESH) {
            for (var row : ProofCampaign09.readRows(root.resolve(site.directory()))) if (row.included()) seen.add(row.key());
        }
        JsonFiles.write(output.resolve("registration.json"), Map.of("profile", Curriculum.sha(PROFILE),
            "exposure", Curriculum.sha(root.resolve("exposure.json")), "developmentPanel", Curriculum.sha(root.resolve("benchmark-panel.json")),
            "frozen", Curriculum.sha(root.resolve("fit/selected.json")), "outcomesOpened", false));
        var verifier = ObservationStudy.verifier();
        var panel = new ArrayList<Goal>();
        var yields = new TreeMap<String,Integer>();
        int timeout = profile.required("teacherVerificationMillis").asInt();
        for (String track : List.of("withinMechanism", "composition")) {
            for (var source : profile.required(track + "Seeds")) {
                long seed = source.asLong();
                var site = track + "-" + seed;
                var directory = Files.createDirectory(output.resolve(site));
                var world = ProofFirst09.world(seed);
                var basis = ProofCampaign09.createBasis(root, directory, verifier, world);
                var context = new Context(basis.concepts());
                var random = new Random(seed ^ 0x91709L);
                int budget = profile.required(track + "AttemptsPerSeed").asInt();
                int retained = 0;
                for (int i = 0; i < budget; i++) {
                    var candidate = ProofFirst09.generate(random, world, track.equals("composition") ? 4 : 1 + i % 5);
                    var derived = track.equals("composition") ? compose(candidate) : candidate;
                    var goal = derived.derivation().goal();
                    var key = ProofCorpus091.canonical(goal, context);
                    if (seen.contains(key)) continue;
                    var program = derived.derivation().program();
                    var proof = inspect(context, goal, program, false, false).proof();
                    if (proof == null) throw new IllegalStateException("Reserved teacher failed typed replay at " + site + "/" + i);
                    if (!ProofCampaign09.quality(context, goal, proof, program, false).useful()) continue;
                    var path = directory.resolve("teacher-" + i);
                    var audit = ProofCampaign09.verify(basis, goal, proof, path, timeout);
                    var target = new Goal(site, i, derived.level(), derived.family(), key, goal);
                    JsonFiles.write(directory.resolve("teacher-" + i + ".json"),
                        new Teacher(target, program, proof, audit, root.relativize(path.resolve("Candidate.lean")).toString()));
                    if (audit.decision().status() == LeanVerifier.Status.VERIFIED) {
                        seen.add(key);
                        panel.add(target);
                        retained++;
                    }
                }
                yields.put(site, retained);
            }
        }
        JsonFiles.write(output.resolve("panel.json"), panel);
        JsonFiles.write(output.resolve("qualification.json"), Map.of("teacherVerified", yields,
            "modelOutcomesOpened", false, "scientificClaimAuthorized", false, "strictTransfer", "UNQUALIFIED",
            "unplanted", "Separate developmental cohort already recorded. Scientific evaluation remains unopened."));
        System.out.println(yields);
    }

    /** Substitute a scoped equality chain for the witness proof's single equality assumption. */
    static ProofFirst09.Candidate compose(ProofFirst09.Candidate candidate) {
        var derivation = candidate.derivation();
        var first = (All)derivation.goal();
        var second = (All)first.body();
        var implication = (Implies)second.body();
        var premise = ((Atom)implication.premise()).equality();
        var intermediate = new Typed.Variable(2);
        var assumptions = new Both(atom(premise.left(), intermediate), atom(intermediate, premise.right()));
        var conclusion = new Implies(assumptions, weaken(implication.conclusion(), 2));
        var goal = Constructive.close(List.of(Typed.U, Typed.U, Typed.U), conclusion);

        var source = derivation.program();
        if (!source.subList(0, 3).equals(List.of(ALL, ALL, ASSUME))
            || !source.subList(source.size() - 2, source.size()).equals(List.of(LOCAL, I0))) {
            throw new IllegalArgumentException("Expected a single scoped equality used by the witness derivation");
        }
        var program = new ArrayList<>(List.of(ALL, ALL, ALL, ASSUME, SPLIT, I0));
        source.subList(3, source.size() - 2).stream().map(token -> token == I2 ? I3 : token).forEach(program::add);
        program.addAll(List.of(TRANS, I2, LOCAL, I1, LOCAL, I2));
        return new ProofFirst09.Candidate(5, "fold-witness-with-conjunctive-chain",
            new ProofFirst09.Derivation(goal, List.copyOf(program)), candidate.witness());
    }

    private ProofReserve091() {}
}
