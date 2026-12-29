package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Development-only challenge sampler driven by verified frontier yield. */
public final class Challenges017 {
    static final String REGISTRATION = "d593cadfdad034bedef67e97b5fc06820ad0403f5d4eb810cc6c7af3539f8e5c";
    record Observed(int index, int bin, Holes017.Goal goal, String category, String teacher, String teacherHash,
                    String proof, String proofHash, int inspections, int calls, long searchNanos,
                    List<Holes017.Proposal> attempts) {}

    public static void run(Path root, Function<int[],float[]> model) throws Exception {
        Study017.registration();
        Factory012.check(Path.of("V017_ADAPTIVE_CHALLENGES.md"), REGISTRATION);
        var out = Files.createDirectories(root.resolve("challenges"));
        var reserved = new HashSet<List<Integer>>();
        for (String part : List.of("train","validate","evaluate","unplanted"))
            for (var item : Study017.read(root.resolve("holes/"+part+"-goals.json")))
                reserved.add(item.required("profile").valueStream().map(n -> n.asInt()).toList());
        var lab = root.resolve("laboratory-comparison/cohort.json");
        if (Files.exists(lab)) for (var row : Study017.read(lab))
            reserved.add(row.required("profile").valueStream().map(n -> n.asInt()).toList());
        var rng = new Random(172511);
        var profiles = new ArrayList<List<Integer>>();
        while (profiles.size() < 12) {
            var profile = List.of(rng.nextInt(7),1+rng.nextInt(4),rng.nextInt(6),rng.nextInt(6));
            if (reserved.add(profile)) profiles.add(profile);
        }
        Study017.commitOrCompare(out.resolve("profiles.json"),Map.of("protocol",REGISTRATION,"profiles",profiles));
        var verified = ObservationStudy.verifier();
        var history = new ArrayList<Observed>();
        var candidates = new HashSet<String>();
        for (int step = 0; step < 72; step++) {
            var folder = Files.createDirectories(out.resolve("challenge-" + step));
            var event = folder.resolve("event.json");
            var bin = allocate(step,history);
            if (Files.exists(event)) {
                var old = JsonFiles.JSON.readValue(event.toFile(),Observed.class);
                if (old.bin() != bin) throw new IllegalStateException("Adaptive allocation changed");
                Factory012.check(root.resolve(old.teacher()),old.teacherHash());
                if (!old.proof().isEmpty()) Factory012.check(root.resolve(old.proof()),old.proofHash());
                history.add(old);
                candidates.add(key(old.goal().profile(),old.goal().proposition()));
                continue;
            }
            var profile = profiles.get(step%profiles.size());
            var basis = Holes017.world(profile);
            var context = new Context(basis.declarations());
            var draw = new Random(172511L + step*397L);
            String kind = bin == 0 ? "cross-carrier" : bin == 1 ? "recursive-depth" : "two-stage";
            int holes = bin >= 2 ? 2 : 1;
            var hidden = new ArrayList<Term>();
            for (int i = 0; i < holes; i++) hidden.add(Holes017.tree(draw,1+bin));
            Proposition target;
            int attempts = 0;
            do {
                target = Holes017.sample(context,draw,holes,kind,hidden);
                if (++attempts > 32) throw new IllegalStateException("Challenge diversity was exhausted");
            } while (!candidates.add(key(profile,target)));
            var goal = new Holes017.Goal(Experiment.digest(key(profile,target)),"challenge-"+step%12,kind,profile,target,
                Words012.context("mixed",profile,target),false);
            var hiddenProof = Holes017.close(goal,hidden,context,new ArrayList<>(),new Holes017.Meter(2600,128,1800));
            if (hiddenProof == null) throw new IllegalStateException("Hidden developmental teacher did not close");
            var environment = basis.declarations().stream().map(p -> Factory012.lean(p,null)).toList();
            var hiddenRoot = Holes017.nativeDeclaration(1_725_000,target,hiddenProof);
            var teacherDir = folder.resolve("teacher-only");
            var nativeTeacher = Native015.check(verified,teacherDir,environment,List.of(hiddenRoot),90_000);
            Holes017.require(nativeTeacher.roots().get(hiddenRoot.name()));
            var fast = Holes017.solve(goal,basis,"trained",List.of(),model,null,650,32,225,172511L+step);
            var slow = fast.proof() == null ? Holes017.solve(goal,basis,"trained",List.of(),model,null,
                2600,128,1800,172511L+step) : fast;
            String category = fast.proof()!=null ? "already solvable" : slow.proof()!=null ? "frontier" : "beyond allowance";
            String proof = "", hash = "";
            if (slow.proof()!=null) {
                var complete = Holes017.nativeDeclaration(1_725_001,target,slow.proof());
                var docket=folder.resolve("native");
                var checked=Native015.check(verified,docket,environment,List.of(complete),90_000);
                Holes017.require(checked.roots().get(complete.name()));
                proof=root.relativize(docket.resolve("Candidate.lean")).toString();
                hash=checked.batch().sourceSha256();
            }
            var proposals = new ArrayList<>(fast.meter().proposals);
            if (slow != fast) proposals.addAll(slow.meter().proposals);
            var row = new Observed(step,bin,goal,category,root.relativize(teacherDir.resolve("Candidate.lean")).toString(),
                nativeTeacher.batch().sourceSha256(),proof,hash,fast.meter().work+(slow==fast?0:slow.meter().work),
                fast.meter().calls+(slow==fast?0:slow.meter().calls),fast.wall()+(slow==fast?0:slow.wall()),proposals);
            Storage015.commit(event,row);
            history.add(row);
        }
        Storage015.commit(out.resolve("outcomes.json"),history);
    }

    private static String key(List<Integer> profile,Proposition proposition) { return profile+"/"+Factory012.canonical(proposition); }

    private static int allocate(int position,List<Observed> history) {
        if (position%12 < 4) return position%12;
        if (position%12==11) return 3;
        var tried = new int[4];
        var frontier = new int[4];
        for (var row : history) {
            tried[row.bin()]++;
            if (row.category().equals("frontier")) frontier[row.bin()]++;
        }
        int best = 0;
        for (int bin = 1; bin < 4; bin++)
            if ((frontier[bin]+1.0)/(tried[bin]+2.0) > (frontier[best]+1.0)/(tried[best]+2.0)) best = bin;
        return best;
    }

    private Challenges017() {}
}
