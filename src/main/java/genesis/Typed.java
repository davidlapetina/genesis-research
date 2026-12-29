package genesis;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Positional, monomorphic typed syntax for the bounded structural fragment. */
final class Typed {
    static final int U = 0;
    static final int SELF = -1;

    record Data(List<List<Integer>> constructors) implements Concept.Shape {
        Data {
            constructors = constructors.stream().map(List::copyOf).toList();
            if (constructors.isEmpty() || constructors.size() > 5
                || constructors.stream().anyMatch(xs -> xs.size() > 3 || xs.stream().anyMatch(n -> n < SELF))
                || constructors.stream().noneMatch(xs -> !xs.contains(SELF))) {
                throw new IllegalArgumentException("Expected a bounded inhabited single inductive signature");
            }
        }
    }

    /** Fold branches bind fields followed by recursive results. Empty branches denote a composition. */
    record Operation(List<Integer> inputs, int output, List<List<Integer>> signature, List<Term> branches, Term body) implements Concept.Shape {
        Operation {
            inputs = List.copyOf(inputs);
            signature = signature.stream().map(List::copyOf).toList();
            branches = List.copyOf(branches);
            if (inputs.isEmpty() || inputs.size() > 3 || output < 0 || inputs.stream().anyMatch(n -> n < 0)
                || branches.isEmpty() == (body == null)) throw new IllegalArgumentException("Invalid typed operation");
        }
    }

    record Relation(List<Integer> sorts, Equality equation) implements Concept.Shape {
        Relation { sorts = List.copyOf(sorts); }
    }

    record Statement(List<Integer> sorts, Equality goal, List<Equality> premises, int relation, List<Term> relationArgs) {
        Statement(List<Integer> sorts, Equality goal, List<Equality> premises, int relation) {
            this(sorts, goal, premises, relation, List.of());
        }

        Statement {
            sorts = List.copyOf(sorts);
            premises = List.copyOf(premises);
            relationArgs = List.copyOf(relationArgs);
        }
    }

    record Claim(Statement statement, Proof proof) implements Concept.Shape {}
    record Equality(Term left, Term right) {}

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "node")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Variable.class, name = "variable"),
        @JsonSubTypes.Type(value = Constructor.class, name = "constructor"),
        @JsonSubTypes.Type(value = Apply.class, name = "application")
    })
    sealed interface Term permits Variable, Constructor, Apply {}
    record Variable(int index) implements Term {}
    record Constructor(int sort, int ordinal, List<Term> args) implements Term {
        Constructor { args = List.copyOf(args); }
    }
    record Apply(int function, List<Term> args) implements Term {
        Apply { args = List.copyOf(args); }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "proof")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Convert.class, name = "conversion"),
        @JsonSubTypes.Type(value = Use.class, name = "application"),
        @JsonSubTypes.Type(value = Hypothesis.class, name = "hypothesis"),
        @JsonSubTypes.Type(value = Symmetry.class, name = "symmetry"),
        @JsonSubTypes.Type(value = Chain.class, name = "transitivity"),
        @JsonSubTypes.Type(value = Congruence.class, name = "congruence"),
        @JsonSubTypes.Type(value = Eliminate.class, name = "elimination")
    })
    sealed interface Proof permits Convert, Use, Hypothesis, Symmetry, Chain, Congruence, Eliminate {}
    record Convert(Equality equality) implements Proof {}
    record Use(int concept, List<Term> arguments, List<Proof> premises) implements Proof {}
    record Hypothesis(int index) implements Proof {}
    record Symmetry(Proof inner) implements Proof {}
    record Chain(Proof first, Proof second) implements Proof {}
    record Congruence(int sort, int hole, Term context, Proof inner) implements Proof {}
    record Branch(List<Integer> fields, List<Integer> hypotheses, Proof proof) {}
    record Eliminate(int sort, int variable, Equality motive, List<Branch> branches) implements Proof {}

    static final class Context {
        final Map<Integer, List<List<Integer>>> data = new java.util.LinkedHashMap<>();
        final Map<Integer, Operation> operations = new java.util.LinkedHashMap<>();
        final Map<Integer, Claim> claims = new java.util.LinkedHashMap<>();
        final Map<Integer, Relation> relations = new java.util.LinkedHashMap<>();

        Context(List<Concept.Proposal> verified) {
            data.put(U, List.of(List.of(), List.of(U)));
            for (var named : verified) {
                switch (named.shape()) {
                    case Data d -> data.put(named.id(), d.constructors().stream()
                        .map(fields -> fields.stream().map(n -> n == SELF ? named.id() : n).toList()).toList());
                    case Concept.Data d -> data.put(named.id(), IntStream.range(0, d.fields().size()).mapToObj(i -> {
                        var fields = new ArrayList<>(java.util.Collections.nCopies(d.fields().get(i), U));
                        if (d.recursive() && i > 0) fields.add(named.id());
                        return List.copyOf(fields);
                    }).toList());
                    case Operation f -> operations.put(named.id(), f);
                    case Claim c -> claims.put(named.id(), c);
                    case Relation r -> relations.put(named.id(), r);
                    default -> { }
                }
            }
        }

        int type(Term term, List<Integer> locals) {
            return switch (term) {
                case Variable v -> locals.get(v.index());
                case Constructor c -> {
                    checkArgs(c.args(), data.get(c.sort()).get(c.ordinal()), locals);
                    yield c.sort();
                }
                case Apply a -> {
                    var op = operations.get(a.function());
                    if (op == null) throw new IllegalArgumentException("Unknown function");
                    checkArgs(a.args(), op.inputs(), locals);
                    yield op.output();
                }
            };
        }

        private void checkArgs(List<Term> values, List<Integer> types, List<Integer> locals) {
            if (types.size() != values.size()) throw new IllegalArgumentException("Arity mismatch");
            for (int i = 0; i < types.size(); i++) {
                if (type(values.get(i), locals) != types.get(i)) throw new IllegalArgumentException("Sort mismatch");
            }
        }

        void validate(Concept.Shape shape) {
            switch (shape) {
                case Data d -> d.constructors().forEach(fields -> fields.forEach(sort -> {
                    if (sort != SELF && !data.containsKey(sort)) throw new IllegalArgumentException("Unknown payload sort");
                }));
                case Operation op -> {
                    if (!data.keySet().containsAll(op.inputs()) || !data.containsKey(op.output())) {
                        throw new IllegalArgumentException("Unknown operation sort");
                    }
                    if (op.body() != null) {
                        if (!op.signature().isEmpty()) throw new IllegalArgumentException("Unexpected composition signature");
                        if (type(op.body(), op.inputs()) != op.output()) throw new IllegalArgumentException("Operation codomain mismatch");
                    } else {
                        var constructors = data.get(op.inputs().getFirst());
                        if (!constructors.equals(op.signature()) || constructors.size() != op.branches().size()) throw new IllegalArgumentException("Missing fold branch");
                        for (int i = 0; i < constructors.size(); i++) {
                            if (type(op.branches().get(i), branchSorts(op, constructors.get(i))) != op.output()) {
                                throw new IllegalArgumentException("Fold codomain mismatch");
                            }
                        }
                    }
                }
                case Claim claim -> {
                    var st = claim.statement();
                    check(st.goal(), st.sorts());
                    st.premises().forEach(eq -> check(eq, st.sorts()));
                    if (st.relation() > 0) {
                        var relation = relations.get(st.relation());
                        if (relation == null) throw new IllegalArgumentException("Unverified relation");
                        checkArgs(st.relationArgs(), relation.sorts(), st.sorts());
                        var args = new HashMap<Integer, Term>();
                        for (int i = 0; i < st.relationArgs().size(); i++) args.put(i, st.relationArgs().get(i));
                        if (!st.goal().equals(substitute(relation.equation(), args))) {
                            throw new IllegalArgumentException("Relation statement mismatch");
                        }
                    } else if (!st.relationArgs().isEmpty()) throw new IllegalArgumentException("Unexpected relation arguments");
                }
                case Relation r -> check(r.equation(), r.sorts());
                default -> { }
            }
        }

        private void check(Equality eq, List<Integer> sorts) {
            if (!data.keySet().containsAll(sorts) || type(eq.left(), sorts) != type(eq.right(), sorts)) {
                throw new IllegalArgumentException("Ill-typed equality");
            }
        }

        Term reduce(Term term) {
            if (!(term instanceof Apply a)) return term;
            var op = operations.get(a.function());
            if (op == null) return term;
            var values = new HashMap<Integer, Term>();
            for (int i = 0; i < a.args().size(); i++) values.put(i, a.args().get(i));
            if (op.body() != null) return substitute(op.body(), values);
            if (!(a.args().getFirst() instanceof Constructor c)) return term;
            int k = a.args().size();
            var fields = data.get(c.sort()).get(c.ordinal());
            for (Term field : c.args()) values.put(k++, field);
            for (int i = 0; i < fields.size(); i++) {
                if (fields.get(i) == c.sort()) {
                    var args = new ArrayList<>(a.args());
                    args.set(0, c.args().get(i));
                    values.put(k++, new Apply(a.function(), args));
                }
            }
            return substitute(op.branches().get(c.ordinal()), values);
        }
    }

    static List<Integer> branchSorts(Operation op, List<Integer> fields) {
        var sorts = new ArrayList<>(op.inputs());
        sorts.addAll(fields);
        for (int field : fields) if (field == op.inputs().getFirst()) sorts.add(op.output());
        return sorts;
    }

    static List<Term> children(Term t) {
        return switch (t) {
            case Variable ignored -> List.of();
            case Constructor c -> c.args();
            case Apply a -> a.args();
        };
    }

    static Term withChildren(Term t, List<Term> children) {
        return switch (t) {
            case Variable ignored -> t;
            case Constructor c -> new Constructor(c.sort(), c.ordinal(), children);
            case Apply a -> new Apply(a.function(), children);
        };
    }

    static Term substitute(Term t, Map<Integer, Term> replacements) {
        if (t instanceof Variable v) return replacements.getOrDefault(v.index(), v);
        return withChildren(t, children(t).stream().map(child -> substitute(child, replacements)).toList());
    }

    static Equality substitute(Equality eq, Map<Integer, Term> replacements) {
        return new Equality(substitute(eq.left(), replacements), substitute(eq.right(), replacements));
    }

    static int nodes(Term t) { return 1 + children(t).stream().mapToInt(Typed::nodes).sum(); }
    static int nodes(Equality eq) { return nodes(eq.left()) + nodes(eq.right()); }
    static int nodes(Concept.Shape shape) {
        return switch (shape) {
            case Data d -> d.constructors().size() + d.constructors().stream().mapToInt(List::size).sum();
            case Operation f -> f.body() != null ? nodes(f.body()) : f.branches().stream().mapToInt(Typed::nodes).sum();
            case Relation r -> nodes(r.equation());
            case Claim c -> nodes(c.statement().goal()) + c.statement().premises().stream().mapToInt(Typed::nodes).sum();
            default -> throw new IllegalArgumentException("Expected typed shape");
        };
    }

    static String key(Term term, IntFunction<String> names) {
        return switch (term) {
            case Variable v -> "v" + v.index();
            case Constructor c -> sortKey(c.sort(), names) + "#" + c.ordinal() + keys(c.args(), names);
            case Apply a -> names.apply(a.function()) + keys(a.args(), names);
        };
    }
    private static String keys(List<Term> terms, IntFunction<String> names) {
        return terms.stream().map(t -> key(t, names)).collect(Collectors.joining(",", "(", ")"));
    }
    private static String sortKey(int sort, IntFunction<String> names) {
        return sort == U ? "U" : sort == SELF ? "self" : names.apply(sort);
    }
    private static String eqKey(Equality eq, IntFunction<String> names) {
        String left = key(eq.left(), names), right = key(eq.right(), names);
        return left.compareTo(right) <= 0 ? left + "=" + right : right + "=" + left;
    }
    static String canonical(Concept.Shape shape, IntFunction<String> names) {
        IntFunction<String> sort = id -> sortKey(id, names);
        return switch (shape) {
            case Data d -> "type:" + d.constructors().stream().map(xs -> xs.stream().map(sort::apply).toList()).toList();
            case Operation op -> "op:" + op.inputs().stream().map(sort::apply).toList() + ":" + sort.apply(op.output())
                + ":" + (op.body() != null ? key(op.body(), names) : keys(op.branches(), names));
            case Relation r -> "relation:" + r.sorts().stream().map(sort::apply).toList() + ":" + eqKey(r.equation(), names);
            case Claim c -> "claim:" + c.statement().sorts().stream().map(sort::apply).toList() + ":"
                + c.statement().premises().stream().map(eq -> eqKey(eq, names)).toList()
                + ":" + eqKey(c.statement().goal(), names);
            default -> throw new IllegalArgumentException("Expected typed shape");
        };
    }
    static List<String> references(Concept.Shape shape) {
        var result = new TreeSet<String>();
        canonical(shape, id -> {
            result.add("Genesis.c" + id);
            return "c" + id;
        });
        if (shape instanceof Claim claim) {
            if (claim.statement().relation() > 0) result.add("Genesis.c" + claim.statement().relation());
            proofReferences(claim.proof(), result);
        }
        return List.copyOf(result);
    }
    static Set<String> proofReferences(Proof proof) {
        var references = new TreeSet<String>();
        proofReferences(proof, references);
        return java.util.Collections.unmodifiableSet(references);
    }

    static int proofNodes(Proof proof) {
        if (proof == null) return 0;
        return 1 + switch (proof) {
            case Use p -> p.premises().stream().mapToInt(Typed::proofNodes).sum();
            case Chain p -> proofNodes(p.first()) + proofNodes(p.second());
            case Symmetry p -> proofNodes(p.inner());
            case Congruence p -> proofNodes(p.inner());
            case Eliminate p -> p.branches().stream().mapToInt(b -> proofNodes(b.proof())).sum();
            default -> 0;
        };
    }

    private static void proofReferences(Proof proof, Set<String> result) {
        if (proof == null) return;
        switch (proof) {
            case Use u -> {
                result.add("Genesis.c" + u.concept());
                u.premises().forEach(p -> proofReferences(p, result));
            }
            case Chain p -> { proofReferences(p.first(), result); proofReferences(p.second(), result); }
            case Symmetry p -> proofReferences(p.inner(), result);
            case Congruence p -> proofReferences(p.inner(), result);
            case Eliminate p -> p.branches().forEach(b -> proofReferences(b.proof(), result));
            default -> { }
        }
    }

    private Typed() {}
}
