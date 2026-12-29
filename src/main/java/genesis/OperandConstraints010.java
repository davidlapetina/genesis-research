package genesis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

import genesis.ProofProgram09.Context;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;
import static genesis.Typed.*;

/** Bounded first-order operand proposals over Genesis terms. Lean remains the independent checker. */
final class OperandConstraints010 implements PlanningDiagnostic010.Resolver {
    private static final int OPTIONS = 12;
    private static final int WORK_PER_CALL = 256;
    private static final int DEPTH = 18;
    private int work;
    private int end;

    @Override public int work() { return work; }

    @Override public List<PlanningDiagnostic010.Forced> resolve(Context context, List<Token> program, Inspection state) {
        end = work + WORK_PER_CALL;
        var scope = state.focused();
        var location = PlanningDiagnostic010.location(program, state);
        String phase = state.phase().split("/", 2)[0];
        var candidates = new LinkedHashSet<Term>();
        Term fixed = null;
        switch (phase) {
            case "instantiate" -> {
                fixed = instantiation(context, location);
                if (fixed != null) candidates.add(fixed);
            }
            case "witness" -> {
                var existential = (Some)scope.goal();
                fixed = witnessEquation(existential.body(), scope.variables());
                if (fixed != null) candidates.add(fixed);
                else {
                    Term ground = zero();
                    for (int i = 0; i < 8; i++) {
                        candidates.add(ground);
                        ground = succ(ground);
                    }
                    for (int i = 0; i < scope.variables(); i++) candidates.add(new Variable(i));
                }
            }
            case "middle", "congruence-context", "conversion-left", "conversion-right" -> {
                var equality = ((Atom)scope.goal()).equality();
                switch (phase) {
                    case "middle" -> {
                        var equations = equations(scope.facts(), context.theorems());
                        neighbors(equality.left(), scope.variables(), equations, candidates, 0);
                        neighbors(equality.right(), scope.variables(), equations, candidates, 0);
                        var left = normalize(context.typed(), equality.left(), 12);
                        var right = normalize(context.typed(), equality.right(), 12);
                        candidates.removeIf(term -> {
                            var reduced = normalize(context.typed(), term, 12);
                            return reduced.equals(left) || reduced.equals(right);
                        });
                    }
                    case "congruence-context" -> contexts(equality.left(), equality.right(), scope.variables(), candidates, 0);
                    default -> {
                        var term = phase.equals("conversion-left") ? equality.left() : equality.right();
                        var normal = normalize(context.typed(), term, 24);
                        candidates.add(normal);
                        candidates.add(term);
                        if (phase.equals("conversion-right") &&
                            location.priorOperand().equals(encode(equality.left(), context.operations(), -1)))
                            candidates.remove(term);
                    }
                }
            }
            default -> { return List.of(); }
        }
        var result = new ArrayList<PlanningDiagnostic010.Forced>();
        boolean hole = phase.equals("congruence-context");
        int variables = scope.variables();
        var sorts = Collections.nCopies(variables + (hole ? 1 : 0), U);
        for (var candidate : candidates) {
            if (result.size() == OPTIONS || !tick()) break;
            if (nodes(candidate) > 24 || mentionsOutside(candidate, sorts.size()) || !encodable(context, candidate)) continue;
            try {
                if (context.typed().type(candidate, sorts) != U) continue;
            } catch (IllegalArgumentException ex) {
                continue;
            }
            var tokens = encode(candidate, context.operations(), hole ? variables : -1);
            if (!state.legal().contains(tokens.getFirst())) continue;
            result.add(new PlanningDiagnostic010.Forced(tokens, candidate.equals(fixed) ? "deterministic-operand" : "symbolic-operand"));
        }
        return List.copyOf(result);
    }

    private boolean tick() {
        if (work >= end) return false;
        work++;
        return true;
    }

    private static boolean encodable(Context context, Term t) {
        return switch (t) {
            case Variable v -> v.index() >= 0 && v.index() <= 5;
            case Constructor c -> c.sort() == U && (c.ordinal() == 0 || c.ordinal() == 1) &&
                c.args().size() == c.ordinal() && c.args().stream().allMatch(x -> encodable(context, x));
            case Apply a -> context.operations().indexOf(a.function()) >= 0 && context.operations().indexOf(a.function()) < 2 &&
                a.args().stream().allMatch(x -> encodable(context, x));
        };
    }

    private Term instantiation(Context context, PlanningDiagnostic010.Location location) {
        if (location.premise() == null || !location.priorOperand().isEmpty()) return null;
        int ref = location.premise().ordinal() - Token.I0.ordinal();
        var focus = location.focus();
        Proposition source = switch (location.rule()) {
            case THEOREM -> context.theorems().get(ref);
            case APPLY -> focus.facts().get(ref);
            default -> null;
        };
        if (!(source instanceof All all) || all.sort() != U || !(focus.goal() instanceof Atom goal)) return null;
        Proposition body = all.body();
        // Implications leave genuine proof obligations. Only their conclusion constrains this operand.
        while (body instanceof Implies implication) body = implication.conclusion();
        if (!(body instanceof Atom pattern)) return null;
        int binder = location.rule() == Token.THEOREM ? 0 : focus.variables();
        var binding = new Binding();
        if (!match(pattern.equality().left(), goal.equality().left(), binder, binding, 0) ||
            !match(pattern.equality().right(), goal.equality().right(), binder, binding, 0)) return null;
        return binding.value;
    }

    private static Term witnessEquation(Proposition body, int binder) {
        if (!(body instanceof Atom atom)) return null;
        var variable = new Variable(binder);
        var eq = atom.equality();
        if (eq.left().equals(variable) && !mentionsOutside(eq.right(), binder)) return eq.right();
        if (eq.right().equals(variable) && !mentionsOutside(eq.left(), binder)) return eq.left();
        return null;
    }

    private static boolean mentionsOutside(Term term, int binder) {
        return term instanceof Variable variable ? variable.index() >= binder :
            children(term).stream().anyMatch(child -> mentionsOutside(child, binder));
    }

    private record Equation(Equality equation, int variable) {}
    private static final class Binding { Term value; }

    private static List<Equation> equations(List<Proposition> locals, List<Proposition> library) {
        var result = new ArrayList<Equation>();
        for (var fact : locals) {
            if (fact instanceof Atom atom) result.add(new Equation(atom.equality(), -1));
        }
        for (var fact : library) {
            if (fact instanceof Atom atom) result.add(new Equation(atom.equality(), -1));
            if (fact instanceof All all && all.sort() == U && all.body() instanceof Atom atom)
                result.add(new Equation(atom.equality(), 0));
        }
        return result;
    }

    private void neighbors(Term term, int variables, List<Equation> equations, LinkedHashSet<Term> result, int depth) {
        if (!tick() || depth >= DEPTH || result.size() >= OPTIONS * 2) return;
        for (var equation : equations) {
            var eq = equation.equation();
            addRewrite(term, eq.left(), eq.right(), equation.variable(), variables, result);
            addRewrite(term, eq.right(), eq.left(), equation.variable(), variables, result);
        }
        var args = children(term);
        for (int i = 0; i < args.size() && work < end && result.size() < OPTIONS * 2; i++) {
            var replacements = new LinkedHashSet<Term>();
            neighbors(args.get(i), variables, equations, replacements, depth + 1);
            for (var replacement : replacements) {
                var copy = new ArrayList<>(args);
                copy.set(i, replacement);
                result.add(withChildren(term, copy));
            }
        }
    }

    private void addRewrite(Term in, Term pattern, Term rhs, int binder, int variables, LinkedHashSet<Term> output) {
        var binding = new Binding();
        if (!match(pattern, in, binder, binding, 0)) return;
        if (binder >= 0 && binding.value == null) return;
        var out = binder < 0 ? rhs : substitute(rhs, java.util.Map.of(binder, binding.value));
        if (!out.equals(in) && !mentionsOutside(out, variables) && output.size() < OPTIONS * 2) output.add(out);
    }

    private boolean match(Term pattern, Term term, int binder, Binding binding, int depth) {
        if (!tick() || depth >= DEPTH) return false;
        if (pattern instanceof Variable variable && variable.index() == binder) {
            if (binding.value == null) binding.value = term;
            return binding.value.equals(term);
        }
        if (!head(pattern, term)) return false;
        var left = children(pattern);
        var right = children(term);
        for (int i = 0; i < left.size(); i++)
            if (!match(left.get(i), right.get(i), binder, binding, depth + 1)) return false;
        return true;
    }

    private void contexts(Term left, Term right, int binder, LinkedHashSet<Term> output, int depth) {
        if (!tick() || depth >= DEPTH || left.equals(right) || !head(left, right)) return;
        var l = children(left);
        var r = children(right);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).equals(r.get(i))) continue;
            var replacements = new LinkedHashSet<Term>();
            replacements.add(new Variable(binder));
            contexts(l.get(i), r.get(i), binder, replacements, depth + 1);
            boolean compatible = true;
            for (int other = 0; other < l.size(); other++) {
                if (other != i && !l.get(other).equals(r.get(other)) &&
                    !(l.get(i).equals(l.get(other)) && r.get(i).equals(r.get(other)))) compatible = false;
            }
            if (!compatible) continue;
            for (var replacement : replacements) {
                var copy = new ArrayList<>(l);
                copy.set(i, replacement);
                for (int other = 0; other < l.size(); other++) if (!l.get(other).equals(r.get(other))) copy.set(other, replacement);
                output.add(withChildren(left, copy));
            }
            break;
        }
    }

    private static boolean head(Term a, Term b) {
        return children(a).size() == children(b).size() && withChildren(a, List.of()).equals(withChildren(b, List.of()));
    }
}
