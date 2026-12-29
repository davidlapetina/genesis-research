package genesis;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static genesis.Syntax.*;

final class Concept {
    record Options(int version, List<Integer> functionArities, boolean predicates, boolean relations,
                   boolean quantified, boolean conditional, boolean inductive, boolean generalize, int window) {
        static final Options OFF = new Options(1, List.of(), false, false, false, false, false, false, 16);

        Options {
            functionArities = List.copyOf(functionArities);
            if (version != 1 || window < 2 || window > 64 || !functionArities.stream().allMatch(n -> n >= 1 && n <= 3)
                || functionArities.stream().distinct().count() != functionArities.size()) {
                throw new IllegalArgumentException("Invalid concept experiment options");
            }
        }
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "form")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Function.class, name = "function"),
        @JsonSubTypes.Type(value = Relation.class, name = "relation"),
        @JsonSubTypes.Type(value = Data.class, name = "inductive"),
        @JsonSubTypes.Type(value = Fold.class, name = "fold"),
        @JsonSubTypes.Type(value = Lift.class, name = "lift"),
        @JsonSubTypes.Type(value = Witness.class, name = "witness"),
        @JsonSubTypes.Type(value = Conditional.class, name = "conditional"),
        @JsonSubTypes.Type(value = Generalized.class, name = "generalization"),
        @JsonSubTypes.Type(value = ProvenFamily.class, name = "provenFamily"),
        @JsonSubTypes.Type(value = TypeRelation.class, name = "typeRelation"),
        @JsonSubTypes.Type(value = Typed.Data.class, name = "typedInductive"),
        @JsonSubTypes.Type(value = Typed.Operation.class, name = "typedOperation"),
        @JsonSubTypes.Type(value = Typed.Relation.class, name = "typedRelation"),
        @JsonSubTypes.Type(value = Typed.Claim.class, name = "typedClaim"),
        @JsonSubTypes.Type(value = Constructive.Definition.class, name = "constructiveDefinition"),
        @JsonSubTypes.Type(value = Constructive.Theorem.class, name = "constructiveTheorem"),
        @JsonSubTypes.Type(value = Parametric.Schema.class, name = "parameterizedSchema"),
        @JsonSubTypes.Type(value = Parametric.Instance.class, name = "parameterizedInstance")
    })
    sealed interface Shape permits Function, Relation, Data, Fold, Lift, Witness, Conditional, Generalized, ProvenFamily, TypeRelation,
        Typed.Data, Typed.Operation, Typed.Relation, Typed.Claim, Constructive.Definition, Constructive.Theorem,
        Parametric.Schema, Parametric.Instance {}

    record Function(List<Variable> parameters, Term body) implements Shape {}
    record Relation(Equation equation, List<Variable> quantified) implements Shape {}
    record Data(List<Integer> fields, boolean recursive) implements Shape {}
    record TypeRelation(int leftType, int leftConstructor, int rightType, int rightConstructor) implements Shape {}
    record Fold(int function, Equation statement, Term occurrence, List<Term> arguments, int lemma) implements Shape {}
    record Lift(int function, int arity, Equation statement, int lemma) implements Shape {}
    record Witness(int relation, Relation body, int lemma) implements Shape {}
    record Conditional(int relation, Equation statement) implements Shape {}
    record Generalized(Equation statement, Proof proof) implements Shape {}
    record Instance(int source, Equation statement, List<Term> arguments, boolean reverse) {}
    record Refinement(String source, Variable detached, Term replacement, int counterexampleValue, int refinedValue) {}
    record ProvenFamily(Equation statement, Proof proof, List<Instance> instances,
                        Refinement refinement, String proofStrategy) implements Shape {}
    record Proposal(int id, Shape shape, List<Integer> origins) {
        String name() { return "c" + id; }

        String kind() {
            return switch (shape) {
                case Function ignored -> "definition";
                case Relation ignored -> "definition";
                case Data ignored -> "inductive";
                case TypeRelation ignored -> "definition";
                case Typed.Data ignored -> "inductive";
                case Typed.Operation ignored -> "definition";
                case Typed.Relation ignored -> "definition";
                case Constructive.Definition ignored -> "definition";
                default -> "theorem";
            };
        }

        boolean theorem() { return kind().equals("theorem"); }

        List<String> references() {
            if (shape instanceof Typed.Data || shape instanceof Typed.Operation
                || shape instanceof Typed.Relation || shape instanceof Typed.Claim) return Typed.references(shape);
            var result = new java.util.TreeSet<String>();
            Equation equation = switch (shape) {
                case Function f -> {
                    Interest.calls(f.body()).forEach(n -> result.add("Genesis.f" + n));
                    yield null;
                }
                case Data ignored -> null;
                case Typed.Data ignored -> null;
                case Typed.Operation ignored -> null;
                case Typed.Relation ignored -> null;
                case Typed.Claim ignored -> null;
                case Constructive.Definition d -> { result.addAll(Constructive.references(d)); yield null; }
                case Constructive.Theorem t -> { result.addAll(Constructive.references(t)); yield null; }
                case Parametric.Schema ignored -> null;
                case Parametric.Instance i -> { result.addAll(i.references()); yield null; }
                case TypeRelation(var a, var i, var b, var j) -> {
                    result.add("Genesis.c" + a);
                    result.add("Genesis.c" + b);
                    yield null;
                }
                case Relation r -> r.equation();
                case Fold f -> { result.add("Genesis.c" + f.function()); result.add("Genesis.t" + f.lemma()); yield f.statement(); }
                case Lift l -> { result.add("Genesis.c" + l.function()); result.add("Genesis.t" + l.lemma()); yield l.statement(); }
                case Witness w -> { result.add("Genesis.c" + w.relation()); result.add("Genesis.t" + w.lemma()); yield w.body().equation(); }
                case Conditional c -> { result.add("Genesis.c" + c.relation()); yield c.statement(); }
                case Generalized g -> {
                    if (g.proof() != null) {
                        Experience.lemmaReferences(g.proof()).forEach(n -> result.add("Genesis.t" + n));
                        Experience.conceptLemmaReferences(g.proof()).forEach(n -> result.add("Genesis.c" + n));
                    }
                    yield g.statement();
                }
                case ProvenFamily g -> {
                    if (g.proof() != null) {
                        Experience.lemmaReferences(g.proof()).forEach(n -> result.add("Genesis.t" + n));
                        Experience.conceptLemmaReferences(g.proof()).forEach(n -> result.add("Genesis.c" + n));
                    }
                    yield g.statement();
                }
            };
            if (equation != null) Interest.concepts(equation).forEach(n -> result.add("Genesis.f" + n));
            return List.copyOf(result);
        }

        int nodes() {
            return switch (shape) {
                case Function f -> f.body().size();
                case Relation r -> size(r.equation());
                case Data d -> d.fields().stream().mapToInt(Integer::intValue).sum() + d.fields().size();
                case TypeRelation ignored -> 12;
                case Typed.Data ignored -> Typed.nodes(shape);
                case Typed.Operation ignored -> Typed.nodes(shape);
                case Typed.Relation ignored -> Typed.nodes(shape);
                case Typed.Claim ignored -> Typed.nodes(shape);
                case Constructive.Definition d -> Constructive.nodes(d.body());
                case Constructive.Theorem t -> Constructive.nodes(t.proposition());
                case Parametric.Schema s -> s.iterations() * 4 + 8;
                case Parametric.Instance i -> i.iterations() * 4 + 8;
                case Fold f -> size(f.statement());
                case Lift l -> size(l.statement());
                case Witness w -> size(w.body().equation());
                case Conditional c -> size(c.statement());
                case Generalized g -> size(g.statement());
                case ProvenFamily g -> size(g.statement());
            };
        }

        String canonical(java.util.function.IntFunction<String> functions,
                         java.util.function.IntFunction<String> concepts) {
            return switch (shape) {
                case Function(var parameters, var body) -> "fn:" + parameters.size() + ":" + fixed(body, parameters, functions);
                case Relation(var equation, var quantified) -> {
                    var all = parameters(equation, quantified);
                    all.addAll(quantified);
                    yield "rel:" + quantified.size() + ":" + fixed(equation.left(), all, functions)
                        + "=" + fixed(equation.right(), all, functions);
                }
                case Data(var fields, var recursive) -> "ind:" + fields + ":" + recursive;
                case TypeRelation(var a, var i, var b, var j) -> "typed-relation:" + concepts.apply(a) + ":" + i
                    + ":" + concepts.apply(b) + ":" + j;
                case Fold(var function, var statement, var occurrence, var args, var lemma) ->
                    "fold:" + concepts.apply(function) + ":" + statement.canonical(functions)
                        + ":" + fixed(occurrence, statement.binders(), functions);
                case Lift(var function, var arity, var statement, var lemma) ->
                    "lift:" + concepts.apply(function) + ":" + statement.canonical(functions);
                case Witness(var relation, var body, var lemma) -> "witness:" + concepts.apply(relation);
                case Conditional(var relation, var statement) -> "conditional:" + concepts.apply(relation);
                case Generalized(var statement, var proof) -> "generalized:" + statement.canonical(functions);
                case ProvenFamily g -> "family:" + g.statement().canonical(functions);
                case Typed.Data ignored -> Typed.canonical(shape, concepts);
                case Typed.Operation ignored -> Typed.canonical(shape, concepts);
                case Typed.Relation ignored -> Typed.canonical(shape, concepts);
                case Typed.Claim ignored -> Typed.canonical(shape, concepts);
                case Constructive.Definition d -> Constructive.key(d, concepts);
                case Constructive.Theorem t -> Constructive.key(t.proposition(), concepts);
                case Parametric.Schema s -> "parameterized:" + s.iterations();
                case Parametric.Instance i -> i.canonical(concepts);
            };
        }
    }

    static List<Variable> parameters(Equation equation, List<Variable> quantified) {
        var parameters = new ArrayList<>(equation.binders());
        parameters.removeAll(quantified);
        return parameters;
    }

    static int size(Equation equation) {
        return equation.left().size() + equation.right().size();
    }

    private static String fixed(Term term, List<Variable> binders, java.util.function.IntFunction<String> functions) {
        var binding = new java.util.EnumMap<Variable, Integer>(Variable.class);
        for (int i = 0; i < binders.size(); i++) binding.put(binders.get(i), i);
        return term.key(binding, functions);
    }

    static String lean(Proposal proposal) {
        String name = proposal.name();
        return switch (proposal.shape()) {
            case Typed.Data ignored -> TypedLean.declaration(proposal);
            case Typed.Operation ignored -> TypedLean.declaration(proposal);
            case Typed.Relation ignored -> TypedLean.declaration(proposal);
            case Typed.Claim ignored -> TypedLean.declaration(proposal);
            case Constructive.Definition ignored -> Constructive.lean(proposal);
            case Constructive.Theorem ignored -> Constructive.lean(proposal);
            case Parametric.Schema s -> Parametric.leanSchema(name, s);
            case Parametric.Instance i -> Parametric.leanInstance(name, i);
            case Function(var params, var body) -> "noncomputable def " + name + bind(params) + " : U := "
                + LeanEmitter.term(body) + "\n";
            case Relation(var equation, var quantified) -> "def " + name + bind(parameters(equation, quantified))
                + " : Prop := " + (quantified.isEmpty() ? "" : "∀" + bind(quantified) + ", ")
                + LeanEmitter.equation(equation) + "\n";
            case Data(var fields, var recursive) -> {
                var out = new StringBuilder("inductive ").append(name).append(" : Type where\n");
                for (int i = 0; i < fields.size(); i++) {
                    out.append("  | j").append(i).append(" : ").append("U → ".repeat(fields.get(i)));
                    if (recursive && i > 0) out.append(name).append(" → ");
                    out.append(name).append('\n');
                }
                yield out.toString();
            }
            case TypeRelation(var a, var i, var b, var j) ->
                "def " + name + " (x : c" + a + ") (y : c" + b + ") : Prop :=\n"
                    + "  ∀ (p : Prop), ((u : U) → x = c" + a + ".j" + i + " u → y = c" + b + ".j" + j
                    + " u → p) → p\n";
            case Fold(var function, var statement, var occurrence, var arguments, var lemma) -> {
                String folded = application(function, arguments);
                yield theorem(name, statement.binders(), rendered(statement.left(), occurrence, folded) + " = "
                    + rendered(statement.right(), occurrence, folded), old(lemma, statement.binders()));
            }
            case Lift(var function, var arity, var statement, var lemma) -> {
                String suffix = " U.z".repeat(arity - 1);
                var left = "(c" + function + " " + LeanEmitter.term(statement.left()) + suffix + ")";
                var right = "(c" + function + " " + LeanEmitter.term(statement.right()) + suffix + ")";
                yield theorem(name, statement.binders(), left + " = " + right,
                    "congrArg (fun (v : U) => c" + function + " v" + suffix + ") (" + old(lemma, statement.binders()) + ")");
            }
            case Witness(var relation, var body, var lemma) -> {
                var params = parameters(body.equation(), body.quantified());
                String apply = application(relation, params.stream().<Term>map(Var::new).toList());
                String proof = (body.quantified().isEmpty() ? "" : "fun" + bind(body.quantified()) + " => ")
                    + old(lemma, body.equation().binders());
                yield theorem(name, params, apply, proof);
            }
            case Conditional(var relation, var statement) ->
                theorem(name, statement.binders(), "∀ (v : U), "
                    + application(relation, statement.binders().stream().<Term>map(Var::new).toList())
                    + " → v = " + LeanEmitter.term(statement.left()) + " → v = " + LeanEmitter.term(statement.right()),
                    "fun v h e => Eq.trans e h");
            case Generalized(var statement, var proof) ->
                theorem(name, statement.binders(), LeanEmitter.equation(statement), LeanEmitter.proof(proof));
            case ProvenFamily g -> {
                var source = new StringBuilder(familyDeclaration(name, g));
                for (var instance : g.instances()) {
                    source.append("example").append(bind(instance.statement().binders())).append(" : ")
                        .append(LeanEmitter.equation(instance.statement())).append(" :=\n  ")
                        .append(instanceProof(name, instance)).append('\n');
                }
                yield source.toString();
            }
        };
    }

    static String familyDeclaration(String name, ProvenFamily g) {
        return theorem(name, g.statement().binders(), LeanEmitter.equation(g.statement()), LeanEmitter.proof(g.proof()));
    }

    static String instanceProof(String name, Instance instance) {
        String call = name + instance.arguments().stream().map(t -> " " + LeanEmitter.term(t)).collect(Collectors.joining());
        return instance.reverse() ? "Eq.symm (" + call + ")" : call;
    }

    static String instanceDeclaration(Instance instance, String generalization) {
        return theorem("t" + instance.source(), instance.statement().binders(),
            LeanEmitter.equation(instance.statement()), instanceProof(generalization, instance));
    }

    private static String rendered(Term term, Term target, String replacement) {
        if (term.equals(target)) return replacement;
        return switch (term) {
            case Succ(var child) -> "(U.s " + rendered(child, target, replacement) + ")";
            case Call(var id, var a, var b) ->
                "(f" + id + " " + rendered(a, target, replacement) + " " + rendered(b, target, replacement) + ")";
            default -> LeanEmitter.term(term);
        };
    }

    private static String bind(List<Variable> variables) {
        return variables.isEmpty() ? "" : " (" + variables.stream().map(LeanEmitter::variable)
            .collect(Collectors.joining(" ")) + " : U)";
    }

    private static String old(int lemma, List<Variable> args) {
        return "t" + lemma + args.stream().map(v -> " " + LeanEmitter.variable(v)).collect(Collectors.joining());
    }

    private static String application(int concept, List<Term> args) {
        return "(c" + concept + args.stream().map(t -> " " + LeanEmitter.term(t)).collect(Collectors.joining()) + ")";
    }

    private static String theorem(String name, List<Variable> vars, String statement, String proof) {
        return "theorem " + name + bind(vars) + " : " + statement + " :=\n  " + proof + "\n";
    }

    private Concept() {}
}
