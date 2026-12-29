package genesis;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Verified hindsight, following Poesia et al. (2024). Open search states are never admitted. */
public final class Hindsight092 {
    static List<ExpertCycle092.Capture> harvest(Path run, Path dir, ExpertCycle092.Goal source, Corpus basis,
            ProofSearch091.Result failed, Set<String> occupied, int acceptedLimit) throws Exception {
        var ctx = new Context(basis.concepts());
        var accepted = new ArrayList<ExpertCycle092.Capture>();
        int attempts = 0;
        var cutKeys = new HashSet<String>();
        var paths = failed.trace().stream().map(ProofSearch091.Event::prefix).distinct()
            .sorted(Comparator.comparingInt((List<Token> x) -> x.size()).reversed()).limit(28).toList();
        for (var prefix : paths) {
            var replay = inspect(ctx, source.statement(), prefix, false, true);
            for (var frame : replay.scopedProofs()) {
                if (frame.start() == 0 || frame.end() - frame.start() < 4 || !(frame.scope().goal() instanceof Atom)) continue;
                var closed = close(ctx, source.statement(), prefix, frame);
                if (closed == null || vacuousBinders(closed.goal()) != 0) continue;
                var state = inspect(ctx, closed.goal(), closed.program(), false, false);
                var key = ProofCorpus091.canonical(closed.goal(), ctx);
                if (state.proof() == null || occupied.contains(key) || !cutKeys.add(key) ||
                    !ProofCampaign09.quality(ctx, closed.goal(), state.proof(), closed.program(), false).useful()) continue;
                var target = dir.resolve("hindsight-" + attempts++);
                var audit = ProofCampaign09.verify(basis, closed.goal(), state.proof(), target, 4000);
                String receipt = run.relativize(target.resolve("Candidate.lean")).toString();
                var cut = new ExpertCycle092.Cut(source, key, closed.goal(), closed.program(), frame.scope(),
                    prefix, audit, receipt);
                JsonFiles.write(dir.resolve(target.getFileName() + ".json"), cut);
                if (audit.decision().status() == LeanVerifier.Status.VERIFIED) {
                    var goal = new ExpertCycle092.Goal(source.site(), source.index(), "hindsight", source.band(),
                        "verified-cut", key, closed.goal());
                    occupied.add(key);
                    accepted.add(new ExpertCycle092.Capture(goal, "VERIFIED_FAILED_BRANCH",
                        ExpertCycle092.lesson(goal, ctx, closed.program(), true), receipt, closed.program().size()));
                }
                if (attempts == 2 || accepted.size() == acceptedLimit) return List.copyOf(accepted);
            }
        }
        return accepted;
    }

    private record Closed(Proposition goal, List<Token> program) {}

    private static Closed close(Context ctx, Proposition root, List<Token> prefix, ScopedProof frame) {
        var used = new HashSet<Integer>();
        localReferences(frame.certificate(), used);
        var original = frame.scope().facts();
        var facts = new ArrayList<Proposition>();
        var indices = new HashMap<Integer,Integer>();
        for (int i = 0; i < original.size(); i++) {
            if (!used.contains(i)) continue;
            indices.put(i, facts.size());
            facts.add(original.get(i));
        }
        var program = new ArrayList<>(Collections.nCopies(frame.scope().variables(), Token.ALL));
        program.addAll(Collections.nCopies(facts.size(), Token.ASSUME));
        for (int i = frame.start(); i < frame.end(); i++) {
            var token = prefix.get(i);
            if (token.ordinal() >= Token.I0.ordinal()) {
                var state = inspect(ctx, root, prefix.subList(0, i), false, false);
                if (Set.of("hypothesis", "apply", "split").contains(state.phase())) {
                    int index = token.ordinal() - Token.I0.ordinal();
                    if (index < original.size() && !indices.containsKey(index)) return null;
                    token = Token.index(index < original.size() ? indices.get(index) : index - original.size() + facts.size());
                }
            }
            program.add(token);
        }
        var target = frame.scope().goal();
        for (int i = facts.size() - 1; i >= 0; i--) target = new Implies(facts.get(i), target);
        target = Constructive.close(Collections.nCopies(frame.scope().variables(), Typed.U), target);
        return new Closed(target, List.copyOf(program));
    }

    static int vacuousBinders(Proposition goal) {
        int arity = 0;
        var body = goal;
        while (body instanceof All all) {
            arity++;
            body = all.body();
        }
        var used = new HashSet<Integer>();
        variables(body, used);
        int unused = 0;
        for (int i = 0; i < arity; i++) if (!used.contains(i)) unused++;
        return unused;
    }

    private static void variables(Proposition goal, Set<Integer> used) {
        switch (goal) {
            case Atom atom -> {
                variables(atom.equality().left(), used);
                variables(atom.equality().right(), used);
            }
            case Constructive.Relation relation -> relation.arguments().forEach(term -> variables(term, used));
            case Both both -> {
                variables(both.left(), used);
                variables(both.right(), used);
            }
            case Implies implies -> {
                variables(implies.premise(), used);
                variables(implies.conclusion(), used);
            }
            case All all -> variables(all.body(), used);
            case Some some -> variables(some.body(), used);
        }
    }

    private static void variables(Typed.Term term, Set<Integer> used) {
        if (term instanceof Typed.Variable variable) used.add(variable.index());
        else Typed.children(term).forEach(child -> variables(child, used));
    }

    private static void localReferences(Certificate node, Set<Integer> used) {
        if (node.rule() == Rule.LOCAL) used.add(node.first());
        node.children().forEach(child -> localReferences(child, used));
    }

    /** Audit recorded cuts without inspecting model outcomes or changing any checkpoint. */
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: genesis.Hindsight092 RUN");
        var root = Path.of(args[0]).toRealPath();
        var rows = JsonFiles.JSON.readValue(root.resolve("hindsight-training.json").toFile(), ExpertCycle092.Capture[].class);
        var report = new java.util.ArrayList<java.util.Map<String,Object>>();
        for (var row : rows) {
            int unused = vacuousBinders(row.goal().statement());
            report.add(java.util.Map.of("key", row.goal().key(), "unusedUniversalBinders", unused,
                "qualified", unused == 0, "sourceReceipt", row.receipt()));
        }
        JsonFiles.write(root.resolve("hindsight-qualification.json"), report);
    }

    private Hindsight092() {}
}
