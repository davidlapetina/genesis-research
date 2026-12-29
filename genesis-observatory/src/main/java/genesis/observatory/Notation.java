package genesis.observatory;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

final class Notation {
    static String term(JsonNode t) {
        return switch (t.path("node").asText()) {
            case "zero" -> "0ᵁ";
            case "variable" -> t.has("index") ? "v" + t.required("index").asInt()
                : t.required("variable").asText().toLowerCase(java.util.Locale.ROOT);
            case "constructor" -> apply(sort(t.required("sort").asInt()) + ".j" + t.required("ordinal").asInt(), t.required("args"));
            case "application" -> apply("c" + t.required("function").asInt(), t.required("args"));
            case "successor" -> "S(" + term(t.required("child")) + ")";
            case "call" -> "f" + t.required("id").asInt() + "(" + term(t.required("left")) + ", " + term(t.required("right")) + ")";
            default -> t.toString();
        };
    }

    private static String sort(int id) { return id == 0 ? "U" : "c" + id; }

    private static String apply(String operator, JsonNode args) {
        var formatted = new java.util.ArrayList<String>();
        args.forEach(a -> formatted.add(term(a)));
        return formatted.isEmpty() ? operator : operator + "(" + String.join(", ", formatted) + ")";
    }

    static JsonNode equation(JsonNode action) {
        var eq = action.path("theorem").path("equation");
        if (eq.isObject()) return eq;
        var shape = action.path("concept").path("shape");
        if (shape.path("form").asText().equals("typedClaim")) return shape.path("statement").path("goal");
        return shape.path("statement").isObject() ? shape.path("statement") : shape.path("equation");
    }

    static String notation(JsonNode a, String lean) {
        var definition = a.path("definition");
        if (definition.isObject()) {
            String name = a.required("id").asText();
            return name + "(a, 0ᵁ) = " + term(definition.required("base")) + "\n"
                + name + "(a, S(p)) = " + term(definition.required("step")).replaceAll("\\br\\b", name + "(a, p)");
        }
        var shape = a.path("concept").path("shape");
        if (shape.path("form").asText().startsWith("typed")) return lean.lines()
            .takeWhile(line -> !line.isBlank()).limit(8).reduce((x,y) -> x + "\n" + y).orElse(lean);
        var eq = equation(a);
        if (eq.has("left") && eq.has("right")) return term(eq.required("left")) + " = " + term(eq.required("right"));
        return lean.lines().takeWhile(line -> !line.isBlank()).limit(8).reduce((x,y) -> x + "\n" + y).orElse(lean);
    }

    static String explain(JsonNode a) {
        if (a.path("definition").isObject()) return "A binary operation obtained by primitive recursion on its second argument. The step uses the previous recursive value wherever r occurs.";
        var shape = a.path("concept").path("shape");
        switch (shape.path("form").asText()) {
            case "typedInductive": return "A generated inductive signature. Subsequent operations and properties are linked in the lineage view.";
            case "typedOperation": return "An operation defined over the displayed carriers. The Lean source gives the constructor branches or composition.";
            case "typedRelation": return "A generated relation with the displayed carriers and body.";
            case "typedClaim": return "A kernel-checked property of the displayed carriers. The Lean source gives all binders and premises.";
            default: break;
        }
        if (shape.has("fields")) return "An inductively generated type with the constructor signatures shown.";
        if (shape.has("instances")) return "A generalization with separately checked instances of earlier results.";
        var eq = equation(a);
        if (eq.has("left")) {
            if (commuted(eq.path("left"), eq.path("right"))) return "The result is invariant when the two arguments of this operation are exchanged.";
            return "The displayed terms are equal for the variables bound in the original declaration.";
        }
        return "Generated concept. Its exact quantifiers and hypotheses are in the Lean declaration.";
    }

    static String domain(JsonNode a) {
        if (a.path("definition").isObject()) return "Primitive recursion";
        var shape = a.path("concept").path("shape");
        switch (shape.path("form").asText()) {
            case "typedInductive": return "Generated inductive types";
            case "typedOperation": return "Operations on generated types";
            case "typedRelation": return "Relations between types";
            case "typedClaim": return shape.path("statement").path("relation").asInt() > 0
                ? "Verified relation instances" : "Properties of generated types";
            default: break;
        }
        if (shape.has("fields")) return "Inductive types";
        if (equation(a).has("left")) return "Equational reasoning";
        return "Generated relations and structures";
    }

    static Map<String,String> symbols(JsonNode action) {
        var keys = new TreeSet<String>();
        visit(action.path("definition"), keys);
        visit(equation(action), keys);
        var meanings = new LinkedHashMap<String,String>();
        for (String k : keys) meanings.put(k, switch (k) {
            case "0ᵁ" -> "Base constructor of U";
            case "S" -> "Successor constructor of U";
            default -> "Generated operation in this universe";
        });
        return meanings;
    }

    private static void visit(JsonNode t, TreeSet<String> keys) {
        if (t.path("node").asText().equals("zero")) keys.add("0ᵁ");
        if (t.path("node").asText().equals("successor")) keys.add("S");
        if (t.path("node").asText().equals("application")) keys.add("c" + t.path("function").asInt());
        if (t.path("node").asText().equals("call")) keys.add("f" + t.path("id").asInt());
        for (var child : t) if (child.isContainerNode()) visit(child, keys);
    }

    static boolean commuted(JsonNode l, JsonNode r) {
        return l.path("node").asText().equals("call") && r.path("node").asText().equals("call")
            && l.path("id").equals(r.path("id")) && l.path("left").equals(r.path("right"))
            && l.path("right").equals(r.path("left")) && !l.path("left").equals(l.path("right"));
    }
}
