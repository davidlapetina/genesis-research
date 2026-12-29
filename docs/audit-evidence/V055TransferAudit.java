package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import static genesis.Typed.*;

/** Supplemental pre-test audit. It regenerates only statement surfaces, without running test proof search. */
public final class V055TransferAudit {
    public static void main(String[] args) throws Exception {
        Path seal = Path.of(args[0]);
        var p = Curriculum.open(seal);
        var exposure = JsonFiles.JSON.readTree(seal.resolve("exposure.json").toFile());
        int scanned = 0;
        for (var item : exposure.required("roots")) {
            Curriculum.require(Curriculum.sha(Path.of(item.required("path").asText())).equals(item.required("sha256").asText()),
                "Historical exposure input changed");
            scanned++;
        }
        var ancestry = exposure.required("historicalPilotCheckpointAncestry");
        var checkpoints = ancestry.fields();
        int models = 0;
        while (checkpoints.hasNext()) {
            var checkpoint = checkpoints.next();
            var value = checkpoint.getValue();
            Path file = Path.of(value.required("checkpoint").asText());
            Curriculum.require(Curriculum.sha(file).equals(checkpoint.getKey())
                && Curriculum.sha(file.resolveSibling("weights.bin")).equals(value.required("weights").asText())
                && value.required("unresolvedParent").isNull(), "Historical checkpoint or exposure chain changed");
            models++;
        }
        var byRole = new TreeMap<String,TreeSet<String>>();
        var signatures = new TreeMap<String,TreeSet<String>>();
        var collisions = new ArrayList<Map<String,String>>();
        int min = Integer.MAX_VALUE;
        boolean novelCarrierRecipe = false;
        for (String role : List.of("train","validation","test")) {
            byRole.put(role, new TreeSet<>());
            signatures.put(role, new TreeSet<>());
            for (int group : p.plan().groups().get(role)) {
                var world = CurriculumGeneration.world(group);
                var shape = (Data) world.declarations().getFirst().shape();
                String signature = Curriculum.hash(shape.constructors());
                signatures.get(role).add(signature);
                if (role.equals("test") && !signatures.get("train").contains(signature)) novelCarrierRecipe = true;
                for (var r : p.seal().roles().get(role).stream().filter(e -> e.group() == group).toList()) {
                    var x = Curriculum.verifyTarget(p,role,r,world).task();
                    min = Math.min(min,x.premises().size());
                    var normalized = new CurriculumWorld.Task(x.id(), x.group(), x.sorts(), x.premises().stream()
                        .map(eq -> normalize(world.context(), eq)).toList(), normalize(world.context(), x.goal()), x.budget());
                    var reversed = new CurriculumWorld.Task(x.id(), x.group(), x.sorts(), normalized.premises(),
                        new Equality(normalized.goal().right(), normalized.goal().left()), x.budget());
                    var key = List.of(CurriculumGraph.riskFingerprint(normalized,world.context()),
                        CurriculumGraph.riskFingerprint(reversed,world.context())).stream().min(String::compareTo).orElseThrow();
                    for (String earlier : byRole.keySet()) {
                        if (!earlier.equals(role) && byRole.get(earlier).contains(key)) {
                            collisions.add(Map.of("role",role,"priorRole",earlier,"target",r.mathematicalCommitment()));
                        }
                    }
                    byRole.get(role).add(key);
                }
            }
        }
        Curriculum.require(min > exposure.required("maxPremiseCount").asInt(),
            "Insufficient target shape separation from the audited historical target formats");
        var counts = new TreeMap<String,Integer>();
        byRole.forEach((role, values) -> counts.put(role,values.size()));
        JsonFiles.write(Path.of(args[1]), Map.of("checkedRoots",scanned,"checkpointAncestry",models,
            "uniqueNormalizedTargets",counts,"carrierRecipeCounts",signatures,
            "testUsesNovelCarrierRecipe",novelCarrierRecipe,"crossRoleCollisions",collisions,
            "minimumPremises",min,"semanticScope","bounded typed normalization, orientation and carrier-erased alpha risk",
            "finalOutcomesOpened",false));
        Curriculum.require(collisions.isEmpty(), "Unresolved cross-role target collision. Final test remains sealed.");
    }

    private static Equality normalize(Context context, Equality eq) {
        return new Equality(normalize(context,eq.left(),24),normalize(context,eq.right(),24));
    }
    private static Term normalize(Context context, Term t, int budget) {
        if (budget == 0) return t;
        Term normalized = withChildren(t, children(t).stream().map(child -> normalize(context,child,budget-1)).toList());
        Term next = context.reduce(normalized);
        return next.equals(normalized) ? next : normalize(context,next,budget-1);
    }
}
