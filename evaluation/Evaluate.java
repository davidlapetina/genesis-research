import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

// Compile or source-launch separately. The discovery artifact contains no evaluator.
public class Evaluate {
    private enum Variable { A, P, R, X, Y, Z }
    private sealed interface Term permits Zero, Var, Succ, Call {}
    private record Zero() implements Term {}
    private record Var(Variable variable) implements Term {}
    private record Succ(Term child) implements Term {}
    private record Call(int id, Term left, Term right) implements Term {}
    private record Definition(Term base, Term step) {}
    private record Equation(Term left, Term right) {}

    private record Dataset(Map<Integer, Definition> definitions, List<Equation> equations) {
        int apply(int id, int a, int b) {
            if (a < 0 || b < 0 || a > 1024 || b > 1024) throw new ArithmeticException("Evaluation bound");
            Definition definition = definitions.get(id);
            int result = evaluate(definition.base(), Map.of(Variable.A, a));
            for (int p = 0; p < b; p++) {
                result = evaluate(definition.step(), Map.of(Variable.A, a, Variable.P, p, Variable.R, result));
            }
            return result;
        }

        private int evaluate(Term term, Map<Variable, Integer> variables) {
            return switch (term) {
                case Zero ignored -> 0;
                case Var(var variable) -> variables.get(variable);
                case Succ(var child) -> Math.addExact(1, evaluate(child, variables));
                case Call(var id, var left, var right) -> apply(id, evaluate(left, variables), evaluate(right, variables));
            };
        }

        List<String> recognition() {
            var results = new ArrayList<String>();
            for (int id : definitions.keySet()) {
                boolean addition = true;
                boolean multiplication = true;
                try {
                    for (int a = 0; a <= 7; a++) {
                        for (int b = 0; b <= 7; b++) {
                            int value = apply(id, a, b);
                            addition &= value == a + b;
                            multiplication &= value == a * b;
                        }
                    }
                    if (addition) results.add("f" + id + " matches addition on 64 inputs");
                    if (multiplication) results.add("f" + id + " matches multiplication on 64 inputs");
                } catch (ArithmeticException e) {
                    results.add("f" + id + " exceeded the evaluator bounds");
                }
            }
            return results;
        }

        Set<String> statements() {
            var definitionsByShape = new HashMap<Integer, String>();
            var result = new TreeSet<String>();
            for (Equation equation : equations) {
                String forward = key(equation.left(), equation.right(), definitionsByShape);
                String reverse = key(equation.right(), equation.left(), definitionsByShape);
                result.add(forward.compareTo(reverse) <= 0 ? forward : reverse);
            }
            return result;
        }

        private String key(Term left, Term right, Map<Integer, String> shapes) {
            var binders = new EnumMap<Variable, Integer>(Variable.class);
            return shape(left, shapes, binders) + "=" + shape(right, shapes, binders);
        }

        private String shape(Term term, Map<Integer, String> shapes, Map<Variable, Integer> binders) {
            return switch (term) {
                case Zero ignored -> "0";
                case Var(var v) -> binders == null ? v.name() : "v" + binders.computeIfAbsent(v, unused -> binders.size());
                case Succ(var child) -> "s(" + shape(child, shapes, binders) + ")";
                case Call(var id, var left, var right) -> "[" + definitionShape(id, shapes) + "]("
                    + shape(left, shapes, binders) + "," + shape(right, shapes, binders) + ")";
            };
        }

        private String definitionShape(int id, Map<Integer, String> shapes) {
            if (!shapes.containsKey(id)) {
                Definition d = definitions.get(id);
                shapes.put(id, shape(d.base(), shapes, null) + "/" + shape(d.step(), shapes, null));
            }
            return shapes.get(id);
        }
    }

    private static Term term(JsonNode node) {
        if (node.isTextual()) return node.asText().equals("O") ? new Zero() : new Var(variable(node.asText()));
        if (node.isArray()) {
            String operator = node.get(0).asText();
            return operator.equals("S") ? new Succ(term(node.get(1))) :
                new Call(Integer.parseInt(operator.substring(1)), term(node.get(1)), term(node.get(2)));
        }
        return switch (node.required("node").asText()) {
            case "zero" -> new Zero();
            case "variable" -> new Var(variable(node.required("variable").asText()));
            case "successor" -> new Succ(term(node.required("child")));
            case "call" -> new Call(node.required("id").asInt(), term(node.required("left")), term(node.required("right")));
            default -> throw new IllegalArgumentException("Unrecognized term");
        };
    }

    private static Variable variable(String name) {
        return Variable.valueOf(name.toUpperCase(java.util.Locale.ROOT));
    }

    private static Dataset read(JsonNode node, boolean historical) {
        var definitions = new LinkedHashMap<Integer, Definition>();
        var equations = new ArrayList<Equation>();
        for (JsonNode def : node.required(historical ? "defs" : "definitions")) {
            int id = historical ? Integer.parseInt(def.required("name").asText().substring(1)) : def.required("id").asInt();
            definitions.put(id, new Definition(term(def.required("base")), term(def.required("step"))));
        }
        for (JsonNode theorem : node.required(historical ? "facts" : "theorems")) {
            if (historical && !theorem.required("status").asText().equals("verified")) {
                throw new IllegalArgumentException("Historical comparison requires verified reference results");
            }
            JsonNode equation = historical ? theorem : theorem.required("equation");
            equations.add(new Equation(term(equation.required(historical ? "l" : "left")),
                term(equation.required(historical ? "r" : "right"))));
        }
        return new Dataset(definitions, equations);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected Java corpus.json and historical discovery.json");
        var json = new ObjectMapper();
        Dataset port = read(json.readTree(Path.of(args[0]).toFile()), false);
        Dataset baseline = read(json.readTree(Path.of(args[1]).toFile()), true);
        Set<String> java = port.statements();
        Set<String> historical = baseline.statements();
        var shared = new TreeSet<>(java);
        shared.retainAll(historical);
        var javaOnly = new TreeSet<>(java);
        javaOnly.removeAll(shared);
        var baselineOnly = new TreeSet<>(historical);
        baselineOnly.removeAll(shared);
        var report = new LinkedHashMap<String, Object>();
        report.put("javaRecognition", port.recognition());
        report.put("referenceRecognition", baseline.recognition());
        report.put("javaCanonicalCount", java.size());
        report.put("referenceCanonicalCount", historical.size());
        report.put("sharedCanonicalCount", shared.size());
        report.put("javaOnly", javaOnly);
        report.put("referenceOnly", baselineOnly);
        System.out.println(json.writerWithDefaultPrettyPrinter().writeValueAsString(report));
    }
}
