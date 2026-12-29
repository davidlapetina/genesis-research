package genesis;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Typed proof-DAG fragment with explicit equality, predicate transport and witness construction. */
final class Deduction016 {
    record Term(String name, Term argument) {
        static Term variable(String name) { return new Term(name, null); }
        Term under(String function) { return new Term(function, this); }
        String lean() { return argument == null ? name : "(" + name + " " + argument.lean() + ")"; }
        int depth() { return argument == null ? 0 : 1 + argument.depth(); }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
    @JsonSubTypes({ @JsonSubTypes.Type(value = Equality.class, name = "equality"),
        @JsonSubTypes.Type(value = Atom.class, name = "atom"), @JsonSubTypes.Type(value = Witness.class, name = "witness") })
    sealed interface Formula permits Equality, Atom, Witness {
        String lean(String carrier);
    }
    record Equality(Term from, Term to) implements Formula {
        public String lean(String carrier) { return from.lean() + " = " + to.lean(); }
    }
    record Atom(String predicate, Term value) implements Formula {
        public String lean(String carrier) { return predicate + " " + value.lean(); }
    }
    /** The witness must satisfy predicates on itself and on an image of itself. */
    record Witness(String left, String right, String function) implements Formula {
        public String lean(String carrier) {
            return "∀ (result : Prop), ((w : " + carrier + ") → " + left + " w → " + right + " (" + function +
                " w) → result) → result";
        }
    }

    enum Rule { GIVEN, SYM, TRANS, CONGR, REWRITE, INTRO, REUSE }
    record Node(Rule rule, Formula conclusion, String operand, List<Node> inputs, int primitive) {
        static Node given(Formula formula, String proof) { return new Node(Rule.GIVEN, formula, proof, List.of(), 0); }
        static Node from(Rule rule, String operand, Node... inputs) {
            var a = inputs[0].conclusion();
            var b = inputs.length > 1 ? inputs[1].conclusion() : null;
            Formula result = switch (rule) {
                case SYM -> a instanceof Equality e && !e.from().equals(e.to()) ? new Equality(e.to(), e.from()) : null;
                case TRANS -> a instanceof Equality x && b instanceof Equality y && x.to().equals(y.from()) &&
                    !x.from().equals(y.to()) ? new Equality(x.from(), y.to()) : null;
                case CONGR -> a instanceof Equality e && e.from().depth() < 3 && e.to().depth() < 3 ?
                    new Equality(e.from().under(operand), e.to().under(operand)) : null;
                case REWRITE -> a instanceof Equality e && b instanceof Atom atom && e.from().equals(atom.value()) ?
                    new Atom(atom.predicate(), e.to()) : null;
                case INTRO -> a instanceof Atom p && b instanceof Atom q && q.value().argument() != null &&
                    q.value().name().equals(operand) && p.value().equals(q.value().argument()) ?
                    new Witness(p.predicate(), q.predicate(), operand) : null;
                case GIVEN, REUSE -> throw new IllegalArgumentException("Expected basic rule");
            };
            if (result == null) return null;
            int expanded = 1;
            for (var input : inputs) expanded += input.primitive();
            return new Node(rule, result, operand, List.of(inputs), expanded);
        }

        String lean(String carrier) { return render(carrier, Node::leanLeaf); }

        String render(String carrier, java.util.function.Function<Node,String> leaf) {
            if (rule == Rule.GIVEN) return leaf.apply(this);
            var first = inputs.getFirst().render(carrier, leaf);
            var second = inputs.size() == 1 ? "" : inputs.get(1).render(carrier, leaf);
            return switch (rule) {
                case SYM -> "(Eq.symm " + first + ")";
                case TRANS -> "(Eq.trans " + first + " " + second + ")";
                case CONGR -> "(congrArg " + operand + " " + first + ")";
                case REWRITE -> {
                    var p = (Atom)conclusion;
                    yield "(Eq.ndrec (motive := fun v : " + carrier + " => " + p.predicate() +
                        " v) " + second + " " + first + ")";
                }
                case INTRO -> "(fun result use => use " + ((Atom)inputs.getFirst().conclusion()).value().lean() +
                    " " + first + " " + second + ")";
                case REUSE -> operand;
                case GIVEN -> throw new IllegalStateException("Leaf already handled");
            };
        }

        private String leanLeaf() { return operand; }
    }

    /** Procedure values and symbols are typed by independent namespaces during matching. */
    static final class Bindings {
        final Map<String,Term> values = new LinkedHashMap<>();
        final Map<String,String> functions = new LinkedHashMap<>();
        final Map<String,String> predicates = new LinkedHashMap<>();

        Bindings() {}
        Bindings(Bindings prior) {
            values.putAll(prior.values);
            functions.putAll(prior.functions);
            predicates.putAll(prior.predicates);
        }

        boolean matches(Formula p, Formula actual) {
            return switch (p) {
                case Equality x -> actual instanceof Equality y && term(x.from(), y.from()) && term(x.to(), y.to());
                case Atom x -> actual instanceof Atom y && bind(predicates, x.predicate(), y.predicate()) && term(x.value(), y.value());
                case Witness x -> actual instanceof Witness y && bind(predicates, x.left(), y.left()) &&
                    bind(predicates, x.right(), y.right()) && bind(functions, x.function(), y.function());
            };
        }

        private boolean term(Term pattern, Term actual) {
            if (pattern.argument() == null) return bind(values, pattern.name(), actual);
            return actual.argument() != null && bind(functions, pattern.name(), actual.name()) &&
                term(pattern.argument(), actual.argument());
        }

        private static <T> boolean bind(Map<String,T> slot, String name, T value) {
            var existing = slot.putIfAbsent(name, value);
            return existing == null || existing.equals(value);
        }
    }

    record Symbols(List<String> variables, List<String> functions, List<String> predicates) {
        static Symbols of(List<Formula> formulas) {
            var variables = new TreeSet<String>();
            var functions = new TreeSet<String>();
            var predicates = new TreeSet<String>();
            for (var f : formulas) switch (f) {
                case Equality e -> { scan(e.from(), variables, functions); scan(e.to(), variables, functions); }
                case Atom a -> { predicates.add(a.predicate()); scan(a.value(), variables, functions); }
                case Witness w -> { predicates.add(w.left()); predicates.add(w.right()); functions.add(w.function()); }
            }
            return new Symbols(List.copyOf(variables), List.copyOf(functions), List.copyOf(predicates));
        }

        String binders(String carrier) {
            return bind(functions, carrier + " → " + carrier) + bind(predicates, carrier + " → Prop") + bind(variables, carrier);
        }

        private static String bind(List<String> names, String type) {
            return names.isEmpty() ? "" : "(" + String.join(" ", names) + " : " + type + ") ";
        }

        private static void scan(Term t, TreeSet<String> variables, TreeSet<String> functions) {
            if (t.argument() == null) variables.add(t.name());
            else { functions.add(t.name()); scan(t.argument(), variables, functions); }
        }
    }

    static final class Normalizer {
        private final Map<String,String> variables = new LinkedHashMap<>();
        private final Map<String,String> functions = new LinkedHashMap<>();
        private final Map<String,String> predicates = new LinkedHashMap<>();
        private final Map<Formula,Node> leaves = new LinkedHashMap<>();
        private final Map<Node,Node> graph = new LinkedHashMap<>();

        Node node(Node source) {
            var known = graph.get(source);
            if (known != null) return known;
            Formula result = formula(source.conclusion());
            Node next;
            if (source.rule() == Rule.GIVEN) {
                next = leaves.computeIfAbsent(result, key -> Node.given(key, "h" + leaves.size()));
            } else {
                var operand = source.operand();
                if (source.rule() == Rule.CONGR || source.rule() == Rule.INTRO) operand = assign(functions, operand, "f");
                next = new Node(source.rule(), result, operand, source.inputs().stream().map(this::node).toList(), source.primitive());
            }
            graph.put(source, next);
            return next;
        }

        List<Node> premises() { return List.copyOf(leaves.values()); }

        private Formula formula(Formula source) {
            return switch (source) {
                case Equality e -> new Equality(term(e.from()), term(e.to()));
                case Atom a -> new Atom(assign(predicates, a.predicate(), "p"), term(a.value()));
                case Witness w -> new Witness(assign(predicates, w.left(), "p"), assign(predicates, w.right(), "p"),
                    assign(functions, w.function(), "f"));
            };
        }

        private Term term(Term source) {
            return source.argument() == null ? Term.variable(assign(variables, source.name(), "x")) :
                term(source.argument()).under(assign(functions, source.name(), "f"));
        }

        private static String assign(Map<String,String> symbols, String name, String prefix) {
            return symbols.computeIfAbsent(name, key -> prefix + symbols.size());
        }
    }

    static List<Formula> formulas(Formula target, List<Node> premises) {
        var formulas = new ArrayList<Formula>();
        formulas.add(target);
        premises.forEach(p -> formulas.add(p.conclusion()));
        return formulas;
    }

    static String signature(Formula target, List<Node> premises, String carrier, String symbols) {
        var out = new StringBuilder("∀ ").append(symbols);
        for (var p : premises) out.append("(").append(p.operand()).append(" : (")
            .append(p.conclusion().lean(carrier)).append(")) ");
        return out.append(", (").append(target.lean(carrier)).append(")").toString();
    }

    static String wrap(String proof, List<Node> premises, List<String> parameters) {
        var names = new ArrayList<>(parameters);
        premises.forEach(p -> names.add(p.operand()));
        return names.isEmpty() ? proof : "fun " + String.join(" ", names) + " => " + proof;
    }

    private Deduction016() {}
}
