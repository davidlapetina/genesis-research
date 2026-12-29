package genesis;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static genesis.Typed.*;

/** Proof-first construction from internal certificates. Compare Trinh et al. (2024), Methods:
 * traceback and dependency differences; Ellis et al. (2023), wake–sleep recombination.
 * Here every composition uses explicit typed congruence/transitivity and has a replayable dependency witness.
 */
final class CurriculumCompositions {
    record Helper(int id, Statement statement, String key, String mechanism) {}
    record Template(String mechanism, String compound, Statement target, Proof proof, Helper hidden, Helper peer,
                    int depth, List<String> operations) {}
    private record Root(int owner, int ordinal, List<Integer> inputs) {
        Term apply(List<Term> parameters) {
            return ordinal < 0 ? new Apply(owner, parameters) : new Constructor(owner, ordinal, parameters);
        }
        String atom() { return ordinal < 0 ? "operation" + inputs.size() : "constructor" + inputs.size(); }
    }
    private record Wrapper(List<Integer> sorts, int position, Term context, String atom) {}

    static List<Template> compose(Context context, List<Helper> library, long seed, int maximum) {
        var roots = new ArrayList<Root>();
        context.operations.forEach((id, op) -> roots.add(new Root(id, -1, op.inputs())));
        context.data.forEach((sort, cs) -> {
            for (int i = 0; i < cs.size(); i++) roots.add(new Root(sort, i, cs.get(i)));
        });
        var identity = new ResearchIdentity(context);
        var lanes = new java.util.TreeMap<String,List<Template>>();
        var seen = new HashSet<String>();
        var random = new java.util.Random(seed);
        var helpers = new ArrayList<>(library);
        java.util.Collections.shuffle(roots, random);
        java.util.Collections.shuffle(helpers, random);
        for (Helper h : helpers) {
            var st = h.statement();
            var eq = st.goal();
            int type = context.type(eq.left(), st.sorts());
            var use = use(h);
            for (var root : roots) {
                for (int i = 0; i < root.inputs().size(); i++) {
                    if (root.inputs().get(i) != type) continue;
                    for (boolean fresh : List.of(false, true)) {
                        if (fresh && (root.inputs().size() == 1 || st.sorts().size() >= 3)) continue;
                        var wrap = wrapper(root, i, st.sorts(), fresh);
                        if (wrap == null) continue;
                        var instantiated = lift(eq, wrap);
                        var proof = new Congruence(type, wrap.position(), wrap.context(), use);
                        String mechanism = fresh ? "parameterized-context" : root.ordinal() < 0 ? "operation-context" : "constructor-context";
                        enqueue(lanes, seen, identity, context, mechanism, wrap.atom(), h, null, wrap.sorts(), instantiated, proof, 1);
                        var left = context.reduce(instantiated.left());
                        var right = context.reduce(instantiated.right());
                        if (!left.equals(instantiated.left()) && !left.equals(instantiated.right())) {
                            enqueue(lanes, seen, identity, context, "one-sided-unfold", wrap.atom(), h, null, wrap.sorts(),
                                new Equality(left, instantiated.right()), new Chain(new Convert(new Equality(left, instantiated.left())), proof), 1);
                        } else if (!right.equals(instantiated.right()) && !right.equals(instantiated.left())) {
                            enqueue(lanes, seen, identity, context, "one-sided-unfold", wrap.atom(), h, null, wrap.sorts(),
                                new Equality(instantiated.left(), right), new Chain(proof, new Convert(new Equality(instantiated.right(), right))), 1);
                        }
                        int outerType = context.type(instantiated.left(), wrap.sorts());
                        // A nested training atom uses an outer constructor. The held B recipe instead uses an operation.
                        for (var outer : roots) {
                            if (outer.ordinal() < 0 || !outer.inputs().contains(outerType)) continue;
                            var nested = wrapper(outer, outer.inputs().indexOf(outerType), wrap.sorts(), false);
                            if (nested == null) continue;
                            var deeper = lift(instantiated, nested);
                            enqueue(lanes, seen, identity, context, "nested-context", wrap.atom()+"/"+nested.atom(), h, null,
                                nested.sorts(), deeper, new Congruence(outerType, nested.position(), nested.context(), proof), 2);
                            break;
                        }
                    }
                }
            }
            for (Helper peer : helpers) {
                if (peer.id() == h.id() || !peer.statement().sorts().equals(st.sorts())) continue;
                var other = peer.statement().goal();
                var left = eq.left();
                var middle = eq.right();
                if (middle.equals(other.left())) {
                    enqueue(lanes, seen, identity, context, "two-lemma-chain", "transitivity", h, peer, st.sorts(),
                        new Equality(left, other.right()), new Chain(use, use(peer)), 0);
                } else if (middle.equals(other.right())) {
                    enqueue(lanes, seen, identity, context, "two-lemma-chain", "transitivity", h, peer, st.sorts(),
                        new Equality(left, other.left()), new Chain(use, new Symmetry(use(peer))), 0);
                }
            }
        }
        var result = new ArrayList<Template>();
        for (var lane : lanes.values()) java.util.Collections.shuffle(lane, random);
        var hiddenUses = new java.util.HashMap<Integer,Integer>();
        int deepest = lanes.values().stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < deepest && result.size() < maximum; i++) {
            for (var lane : lanes.values()) {
                if (i >= lane.size() || result.size() == maximum) continue;
                var item = lane.get(i);
                if (hiddenUses.getOrDefault(item.hidden().id(),0) >= 3) continue;
                result.add(item);
                hiddenUses.merge(item.hidden().id(), 1, Integer::sum);
            }
        }
        return List.copyOf(result);
    }

    private static Wrapper wrapper(Root root, int hole, List<Integer> locals, boolean fresh) {
        var sorts = new ArrayList<>(locals);
        var args = new ArrayList<Term>();
        int freshPosition = fresh ? (hole + 1) % root.inputs().size() : -1;
        if (fresh) sorts.add(root.inputs().get(freshPosition));
        for (int j = 0; j < root.inputs().size(); j++) {
            if (j == hole) args.add(new Variable(sorts.size()));
            else if (j == freshPosition) args.add(new Variable(sorts.size()-1));
            else {
                int slot = sorts.indexOf(root.inputs().get(j));
                if (slot < 0) return null;
                args.add(new Variable(slot));
            }
        }
        return new Wrapper(List.copyOf(sorts), sorts.size(), root.apply(args), root.atom());
    }

    private static Equality lift(Equality eq, Wrapper wrap) {
        return new Equality(substitute(wrap.context(), java.util.Map.of(wrap.position(),eq.left())),
            substitute(wrap.context(), java.util.Map.of(wrap.position(),eq.right())));
    }

    private static Proof use(Helper h) {
        return new Use(h.id(), java.util.stream.IntStream.range(0,h.statement().sorts().size())
            .<Term>mapToObj(Variable::new).toList(), List.of());
    }

    private static void enqueue(java.util.Map<String,List<Template>> lanes, HashSet<String> seen,
                                ResearchIdentity identity, Context context, String mechanism, String atom,
                                Helper hidden, Helper peer, List<Integer> scope, Equality eq, Proof proof, int depth) {
        if (eq.left().equals(eq.right()) || nodes(eq) > 24) return;
        var st = new Statement(scope, eq, List.of(), 0);
        context.validate(new Claim(st, null));
        String key = identity.target(st);
        if (seen.contains(key) || key.equals(hidden.key()) || (peer != null && key.equals(peer.key()))) return;
        if (ObstacleLemma.instance(hidden.statement(),st,context) || ObstacleLemma.instance(st,hidden.statement(),context)) return;
        String lane = mechanism + "/" + hidden.mechanism();
        var candidates = lanes.computeIfAbsent(lane, ignored -> new ArrayList<>());
        if (candidates.size() >= 36) return;
        var lineage = ObservationLineage.operationAncestors(context, st, identity);
        if (lineage.isEmpty()) return;
        seen.add(key);
        candidates.add(new Template(mechanism, atom+"/"+hidden.mechanism(), st, proof, hidden, peer, depth, lineage));
    }

    private CurriculumCompositions() {}
}
