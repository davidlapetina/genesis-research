package genesis;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

final class Syntax {
    enum Variable { X, Y, Z, A, P, R, K, W, H }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "node")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Zero.class, name = "zero"),
        @JsonSubTypes.Type(value = Var.class, name = "variable"),
        @JsonSubTypes.Type(value = Succ.class, name = "successor"),
        @JsonSubTypes.Type(value = Call.class, name = "call")
    })
    sealed interface Term permits Zero, Var, Succ, Call {
        default int size() {
            return switch (this) {
                case Succ(var child) -> 1 + child.size();
                case Call(var id, var left, var right) -> 1 + left.size() + right.size();
                default -> 1;
            };
        }

        default Term substitute(Map<Variable, Term> bindings) {
            return switch (this) {
                case Var(var v) -> bindings.getOrDefault(v, this);
                case Succ(var child) -> new Succ(child.substitute(bindings));
                case Call(var id, var left, var right) ->
                    new Call(id, left.substitute(bindings), right.substitute(bindings));
                case Zero ignored -> this;
            };
        }

        default EnumSet<Variable> variables() {
            var result = EnumSet.noneOf(Variable.class);
            switch (this) {
                case Var(var variable) -> result.add(variable);
                case Succ(var child) -> result.addAll(child.variables());
                case Call(var id, var left, var right) -> {
                    result.addAll(left.variables());
                    result.addAll(right.variables());
                }
                case Zero ignored -> { }
            }
            return result;
        }

        default String key(Map<Variable, Integer> binders, IntFunction<String> symbol) {
            return switch (this) {
                case Zero ignored -> "0";
                case Var(var v) -> "v" + binders.computeIfAbsent(v, ignored -> binders.size());
                case Succ(var child) -> "s(" + child.key(binders, symbol) + ")";
                case Call(var id, var left, var right) ->
                    symbol.apply(id) + "(" + left.key(binders, symbol) + "," + right.key(binders, symbol) + ")";
            };
        }
    }

    record Zero() implements Term {}
    record Var(Variable variable) implements Term {}
    record Succ(Term child) implements Term {}
    record Call(int id, Term left, Term right) implements Term {
        Call {
            if (id < 1) throw new IllegalArgumentException("Invalid definition ID");
        }
    }

    record Definition(int id, Term base, Term step) {}

    record Equation(Term left, Term right) {
        List<Variable> binders() {
            var variables = left.variables();
            variables.addAll(right.variables());
            return new ArrayList<>(variables);
        }

        Equation substitute(Variable variable, Term value) {
            var binding = Map.of(variable, value);
            return new Equation(left.substitute(binding), right.substitute(binding));
        }

        String canonical() {
            return canonical(id -> "f" + id);
        }

        String canonical(IntFunction<String> symbol) {
            String forward = key(left, right, symbol);
            String reverse = key(right, left, symbol);
            return forward.compareTo(reverse) <= 0 ? forward : reverse;
        }

        private static String key(Term left, Term right, IntFunction<String> symbol) {
            var binders = new EnumMap<Variable, Integer>(Variable.class);
            return left.key(binders, symbol) + "=" + right.key(binders, symbol);
        }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "node")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Refl.class, name = "reflexivity"),
        @JsonSubTypes.Type(value = Compute.class, name = "definitionalEquality"),
        @JsonSubTypes.Type(value = Trans.class, name = "transitivity"),
        @JsonSubTypes.Type(value = Symm.class, name = "symmetry"),
        @JsonSubTypes.Type(value = Congr.class, name = "congruence"),
        @JsonSubTypes.Type(value = Lemma.class, name = "verifiedLemma"),
        @JsonSubTypes.Type(value = ConceptLemma.class, name = "verifiedConceptLemma"),
        @JsonSubTypes.Type(value = Hypothesis.class, name = "inductionHypothesis"),
        @JsonSubTypes.Type(value = Induction.class, name = "induction")
    })
    sealed interface Proof permits Refl, Compute, Trans, Symm, Congr, Lemma, ConceptLemma, Hypothesis, Induction {}
    record Refl(Term term) implements Proof {}
    record Compute(Equation equation) implements Proof {}
    record Trans(Proof first, Proof second) implements Proof {}
    record Symm(Proof proof) implements Proof {}
    record Congr(Term context, Proof proof) implements Proof {}
    record Lemma(int id, List<Term> arguments) implements Proof {
        Lemma {
            if (id < 1) throw new IllegalArgumentException("Invalid theorem ID");
            arguments = List.copyOf(arguments);
        }
    }
    record ConceptLemma(int id, List<Term> arguments) implements Proof {
        ConceptLemma {
            if (id < 1) throw new IllegalArgumentException("Invalid concept ID");
            arguments = List.copyOf(arguments);
        }
    }
    record Hypothesis() implements Proof {}
    record Induction(Equation equation, Variable variable, Proof base, Proof step) implements Proof {}
    record Theorem(int id, Equation equation, Proof proof) {}

    private Syntax() {}
}
