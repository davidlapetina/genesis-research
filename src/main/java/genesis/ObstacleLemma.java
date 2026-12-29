package genesis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static genesis.Typed.*;

/** Original bounded synthesis inspired by LFind (Sivaraman et al. 2022, §§2–4),
 * CCLemma (Kurashige et al. 2024, §§2.3 and 4), and Hipster proof mode (Johansson et al. 2014, §3).
 * The fixed prover supplies reachable terms. This module proposes equations without extending proof search.
 */
final class ObstacleLemma {
    record Proposal(String method, Statement statement) {}
    record Stream(List<Proposal> candidates, int considered) {}
    private record Scope(List<Integer> sorts, Equality equation) {}

    static Stream propose(Context context, ProofObstacle obstacle, int cap) {
        var identity = new ResearchIdentity(context);
        var out = new LinkedHashMap<String, Proposal>();
        var scopes = new LinkedHashSet<Scope>();
        for (var frame : obstacle.frames()) {
            if (!frame.disposition().equals("UNRESOLVED") || frame.residual() == null) continue;
            scopes.add(new Scope(frame.goal().sorts(), frame.residual()));
            scopes.add(new Scope(frame.goal().sorts(), frame.goal().goal()));
        }
        scopes.add(new Scope(obstacle.target().sorts(), obstacle.target().goal()));
        int considered = 0;
        for (var scope : scopes) {
            var equation = scope.equation();
            var common = new LinkedHashSet<>(subterms(equation.left()));
            common.retainAll(subterms(equation.right()));
            for (Term term : common) {
                if (term instanceof Variable) continue;
                var sorts = new ArrayList<>(scope.sorts());
                sorts.add(context.type(term, scope.sorts()));
                var fresh = new Variable(sorts.size() - 1);
                var generalized = new Equality(replace(equation.left(), term, fresh), replace(equation.right(), term, fresh));
                add(out, identity, "shared-subterm-generalization", compact(generalized, sorts));
                considered++;
            }
            if (equation.left() instanceof Apply && equation.right() instanceof Apply
                && equation.left().getClass() == equation.right().getClass()) {
                var sorts = new ArrayList<>(scope.sorts());
                var substitutions = new LinkedHashMap<Equality,Variable>();
                Term commonPattern = antiUnify(context, equation.left(), equation.right(), scope.sorts(), sorts, substitutions);
                if (commonPattern != null && !(commonPattern instanceof Variable) && substitutions.size() <= 2) {
                    for (var pair : substitutions.keySet()) {
                        add(out, identity, "typed-anti-unification-gap", compact(pair, scope.sorts()));
                        considered++;
                    }
                }
            }
            var left = subterms(equation.left()).stream().limit(12).toList();
            var right = subterms(equation.right()).stream().limit(12).toList();
            for (Term a : left) for (Term b : right) {
                if (!(a instanceof Apply || b instanceof Apply) || a.equals(b)
                    || context.type(a, scope.sorts()) != context.type(b, scope.sorts())) continue;
                add(out, identity, "reachable-connector", compact(new Equality(a, b), scope.sorts()));
                considered++;
            }
        }
        // Round-robin structural classes so failed speculative candidates do not erase other mechanisms.
        var groups = new LinkedHashMap<String,List<Proposal>>();
        for (var item : out.values()) groups.computeIfAbsent(item.method(), ignored -> new ArrayList<>()).add(item);
        var selected = new ArrayList<Proposal>();
        int depth = groups.values().stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < depth && selected.size() < cap; i++) {
            for (var group : groups.values()) if (i < group.size() && selected.size() < cap) selected.add(group.get(i));
        }
        return new Stream(List.copyOf(selected), considered);
    }

    private static void add(Map<String,Proposal> out, ResearchIdentity identity, String method, Statement st) {
        if (st.sorts().isEmpty() || st.sorts().size() > 2 || nodes(st.goal()) > 22 || out.size() >= 256) return;
        out.putIfAbsent(identity.target(st), new Proposal(method, st));
    }

    static boolean instance(Statement pattern, Statement proposal, Context context) {
        if (!pattern.premises().isEmpty() || !proposal.premises().isEmpty()) return false;
        var eq = proposal.goal();
        return match(pattern, eq, proposal.sorts(), context)
            || match(pattern, new Equality(eq.right(), eq.left()), proposal.sorts(), context);
    }

    private static boolean match(Statement pattern, Equality actual, List<Integer> locals, Context context) {
        var binders = new HashMap<Integer,Term>();
        return TypedProofSearch.bind(pattern.goal().left(), actual.left(), binders)
            && TypedProofSearch.bind(pattern.goal().right(), actual.right(), binders)
            && binders.size() == pattern.sorts().size()
            && binders.entrySet().stream().allMatch(e -> context.type(e.getValue(), locals) == pattern.sorts().get(e.getKey()));
    }

    private static Term antiUnify(Context context, Term a, Term b, List<Integer> locals, List<Integer> generalized,
                                  Map<Equality,Variable> gaps) {
        if (a.equals(b)) return a;
        if (context.type(a, locals) != context.type(b, locals)) return null;
        if ((a instanceof Apply x && b instanceof Apply y && x.function() == y.function())
            || (a instanceof Constructor p && b instanceof Constructor q && p.sort() == q.sort() && p.ordinal() == q.ordinal())) {
            var arguments = new ArrayList<Term>();
            for (int i = 0; i < children(a).size(); i++) {
                Term t = antiUnify(context, children(a).get(i), children(b).get(i), locals, generalized, gaps);
                if (t == null) return null;
                arguments.add(t);
            }
            return withChildren(a, arguments);
        }
        return gaps.computeIfAbsent(new Equality(a, b), ignored -> {
            generalized.add(context.type(a, locals));
            return new Variable(generalized.size() - 1);
        });
    }

    private static Term replace(Term value, Term before, Term after) {
        if (value.equals(before)) return after;
        return withChildren(value, children(value).stream().map(t -> replace(t, before, after)).toList());
    }

    static List<Term> subterms(Term root) {
        var result = new LinkedHashSet<Term>();
        append(root, result);
        return new ArrayList<>(result);
    }

    private static void append(Term term, LinkedHashSet<Term> out) {
        if (out.add(term)) children(term).forEach(t -> append(t, out));
    }

    static Statement compact(Equality eq, List<Integer> locals) {
        var used = new TreeSet<Integer>();
        for (Term side : List.of(eq.left(), eq.right())) for (Term t : subterms(side)) {
            if (t instanceof Variable v) used.add(v.index());
        }
        var binders = new HashMap<Integer,Term>();
        var sorts = new ArrayList<Integer>();
        for (int id : used) {
            binders.put(id, new Variable(sorts.size()));
            sorts.add(locals.get(id));
        }
        return new Statement(sorts, substitute(eq, binders), List.of(), 0);
    }

    private ObstacleLemma() {}
}
