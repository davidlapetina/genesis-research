package genesis;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static genesis.Typed.*;

/** Finite fingerprints are construction heuristics. The caller verifies admitted definitions in Lean. */
final class BehaviorOperation {
    record Sample(String panel, List<Term> inputs, Term output) {}
    record Interaction(int previous, int compared, int different) {}
    record Descriptor(int complete, int unknown, int distinctOutputs, int repeatedOutputs, int changedSizes,
                      int totalOutputNodes, List<Integer> argumentComparisons, List<Integer> argumentChanges,
                      Map<String,Integer> constructorForms, Map<String,Integer> inputDepths,
                      Map<String,Integer> distinctOutputsByConstructor, Map<String,Integer> distinctOutputsByDepth) {}
    record Fingerprint(List<Integer> inputSorts, int outputSort, List<Sample> samples, Descriptor descriptor,
                       List<Interaction> interactions, int work) {}
    record Candidate(String key, Operation operation, Fingerprint fingerprint, int novelty, boolean structuralNew) {}

    static Fingerprint measure(Context context, int id, Operation op, ObservationFrontier.Panel panel, int work) {
        var budget = new ObservationalTerms.Budget(work, () -> false);
        var evaluator = new ObservationalEvaluator(context, 40, 96, 4096, budget);
        var samples = new ArrayList<Sample>();
        var panels = List.of(panel.discovery(), panel.challenge());
        var args = java.util.stream.IntStream.range(0, op.inputs().size()).mapToObj(i -> (Term) new Variable(i)).toList();
        for (int p = 0; p < panels.size(); p++) {
            for (var input : panels.get(p)) {
                var result = evaluator.evaluate(new Apply(id, args), input);
                samples.add(new Sample(p == 0 ? "discovery" : "challenge", input, result == null ? null : result.term()));
            }
        }
        var interactions = new ArrayList<Interaction>();
        if (op.inputs().equals(List.of(op.output()))) {
            for (var entry : context.operations.entrySet()) {
                if (entry.getKey() == id || !entry.getValue().inputs().equals(op.inputs())
                    || entry.getValue().output() != op.output()) continue;
                int compared = 0, different = 0;
                for (var input : panel.discovery()) {
                    var left = evaluator.evaluate(Parametric.call(id, Parametric.call(entry.getKey(), new Variable(0))), input);
                    var right = evaluator.evaluate(Parametric.call(entry.getKey(), Parametric.call(id, new Variable(0))), input);
                    if (left != null && right != null) {
                        compared++;
                        if (!left.equals(right)) different++;
                    }
                }
                interactions.add(new Interaction(entry.getKey(), compared, different));
            }
        }
        return new Fingerprint(op.inputs(), op.output(), List.copyOf(samples), describe(samples, op.inputs().size()),
            List.copyOf(interactions), budget.work());
    }

    private static Descriptor describe(List<Sample> samples, int arity) {
        var valid = samples.stream().filter(s -> s.output() != null).toList();
        var forms = new TreeMap<String,Integer>();
        var depths = new TreeMap<String,Integer>();
        var formValues = new TreeMap<String,HashSet<Term>>();
        var depthValues = new TreeMap<String,HashSet<Term>>();
        var comparisons = new ArrayList<Integer>();
        var changes = new ArrayList<Integer>();
        int sizeChanges = 0, outputNodes = 0;
        for (var sample : valid) {
            String form = sample.inputs().stream().map(t -> ((Constructor) t).ordinal()).toList().toString();
            String depth = sample.inputs().stream().map(ObservationFrontier::depth).toList().toString();
            forms.merge(form, 1, Integer::sum);
            depths.merge(depth, 1, Integer::sum);
            formValues.computeIfAbsent(form, unused -> new HashSet<>()).add(sample.output());
            depthValues.computeIfAbsent(depth, unused -> new HashSet<>()).add(sample.output());
            int nodes = nodes(sample.output());
            outputNodes += nodes;
            if (nodes != nodes(sample.inputs().getFirst())) sizeChanges++;
        }
        for (int arg = 0; arg < arity; arg++) {
            int compared = 0, changed = 0;
            for (int i = 0; i < valid.size(); i++) for (int j = i + 1; j < valid.size(); j++) {
                var a = valid.get(i);
                var b = valid.get(j);
                if (a.inputs().get(arg).equals(b.inputs().get(arg))) continue;
                boolean same = true;
                for (int k = 0; k < arity; k++) if (k != arg && !a.inputs().get(k).equals(b.inputs().get(k))) same = false;
                if (!same) continue;
                compared++;
                if (!a.output().equals(b.output())) changed++;
            }
            comparisons.add(compared);
            changes.add(changed);
        }
        int distinct = (int) valid.stream().map(Sample::output).distinct().count();
        var byForm = new TreeMap<String,Integer>();
        var byDepth = new TreeMap<String,Integer>();
        formValues.forEach((key, values) -> byForm.put(key, values.size()));
        depthValues.forEach((key, values) -> byDepth.put(key, values.size()));
        return new Descriptor(valid.size(), samples.size() - valid.size(), distinct, valid.size() - distinct,
            sizeChanges, outputNodes, comparisons, changes, forms, depths, byForm, byDepth);
    }

    static int novelty(Fingerprint target, List<Fingerprint> existing) {
        var discovery = target.samples().stream().filter(s -> s.panel().equals("discovery")).toList();
        if (discovery.isEmpty() || discovery.stream().anyMatch(s -> s.output() == null)) return -1;
        int distance = discovery.size();
        for (var other : existing) {
            if (!target.inputSorts().equals(other.inputSorts()) || target.outputSort() != other.outputSort()) continue;
            var old = other.samples().stream().filter(s -> s.panel().equals("discovery")).toList();
            if (!old.stream().map(Sample::inputs).toList().equals(discovery.stream().map(Sample::inputs).toList())
                || old.stream().anyMatch(s -> s.output() == null)) continue;
            int different = 0;
            for (int i = 0; i < old.size(); i++) if (!old.get(i).output().equals(discovery.get(i).output())) different++;
            distance = Math.min(distance, different);
        }
        return distance;
    }

    static List<Operation> propose(Context context, int slot, long seed, int count) {
        var baseline = ObservationLineage.base(context, slot, seed);
        var options = new ArrayList<Operation>();
        options.add(baseline);
        var branchPools = new ArrayList<List<Term>>();
        for (var fields : baseline.signature()) {
            var terms = ObservationalTerms.enumerate(context, branchSorts(baseline, fields),
                new ObservationalTerms.Limits(5, 3, 2, 220, 12), new ObservationalTerms.Budget(3500, () -> false), true);
            branchPools.add(terms.terms().stream().filter(t -> t.sort() == baseline.output() && (t.variables() & 1) == 0)
                .map(ObservationalTerms.Entry::term).toList());
        }
        var rng = new Random(seed ^ ((long) slot << 23));
        for (int i = 1; i < count; i++) {
            var branches = new ArrayList<>(baseline.branches());
            for (int j = 0; j < branches.size(); j++) {
                var pool = branchPools.get(j);
                if (!pool.isEmpty() && (j + i) % 3 != 0) branches.set(j, pool.get(rng.nextInt(pool.size())));
            }
            options.add(new Operation(baseline.inputs(), baseline.output(), baseline.signature(), branches, null));
        }
        return List.copyOf(options);
    }

    private BehaviorOperation() {}
}
