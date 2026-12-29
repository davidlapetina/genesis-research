package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Amplification016.*;
import static genesis.Deduction016.*;
import static genesis.LeanVerifier.Declaration;

/** Independently audited, balanced proof-procedure ranking examples. */
public final class SelectorCorpus016 {
    public static final String REGISTRATION = "b6c084e9349d766b52a50784897a5604c8ac09795dd54378ffd71f3b5d5ae157";
    record Query(String key, String lineage, String kind, List<String> context, List<Choice> candidates) {}
    record Choice(String address, int acquiredSupport, int work, List<String> context) {}
    record Answer(String key, String address, String status, String declaration, int expansions, int inspections,
                  long nanos, String file, String hash) {}

    public static void main(String[] args) throws Exception {
        Panel016.registration();
        Factory012.check(Path.of("V016_NEURAL_REGISTRATION.md"), REGISTRATION);
        var run = Path.of(args[0]).toRealPath();
        var output = Files.createDirectories(run.resolve("selector"));
        var source = run.resolve("abstraction/source/catalog.json");
        var frozen = JsonFiles.JSON.readTree(run.resolve("abstraction/frozen.json").toFile()).required("source").asText();
        Factory012.check(source, frozen);
        var library = JsonFiles.JSON.readValue(source.toFile(), Catalog.class).procedures();
        for (String part : List.of("train", "validate", "evaluate")) {
            int sites = part.equals("validate") ? 8 : 12;
            long seed = switch (part) { case "train" -> 161501; case "validate" -> 161509; default -> 161557; };
            build(run, output, library, part, sites, seed);
        }
        var registry = new LinkedHashMap<String,Object>();
        registry.put("protocol", REGISTRATION);
        registry.put("library", frozen);
        for (var split : List.of("train", "validate", "evaluate")) {
            registry.put(split + "Queries", Curriculum.sha(output.resolve(split + "-queries.json")));
            registry.put(split + "Answers", Curriculum.sha(output.resolve(split + "-answers.json")));
        }
        Storage015.commit(output.resolve("registration.json"), registry);
    }

    private static void build(Path run, Path out, List<Procedure> library, String split, int size, long seed) throws Exception {
        var requests = new ArrayList<Query>();
        var decisions = new ArrayList<Answer>();
        var signatures = new java.util.HashSet<String>();
        var nativeVerifier = ObservationStudy.verifier();
        for (int site = 0; site < size; site++) {
            var definitions = new ArrayList<Declaration>();
            library.stream().map(Procedure::declaration).forEach(definitions::add);
            var roots = new ArrayList<Declaration>();
            var pending = new ArrayList<Answer>();
            var kind = site % 3 == 0 ? "recursion" : site % 3 == 1 ? "algebra" : "predicate";
            var lineage = split + site;
            var world = scope("learn" + lineage, kind, seed + site * 1147L, true);
            definitions.addAll(world.definitions());
            var selected = new LinkedHashMap<Formula,Formula>();
            for (int slot = 0; slot < 4; slot++) {
                var wanted = target(world, slot, seed + slot * 173L + site * 701L);
                selected.put(wanted, wanted);
            }
            var draws = new ArrayList<>(forward(world, seed + site * 199L));
            java.util.Collections.shuffle(draws, new Random(seed ^ site));
            for (var p : draws) {
                if (selected.size() >= 6) break;
                selected.putIfAbsent(p.conclusion(), p.conclusion());
            }
            int serial = 0;
            for (Formula proposition : selected.values()) {
                var key = lineage + "g" + serial++;
                var head = context(world, proposition);
                if (!signatures.add(head.toString())) continue;
                var options = LibraryChoices.options(library, proposition, seed + (site * 13L) + (serial * 31L));
                var choices = new ArrayList<Choice>();
                for (int index = 0; index < options.size(); index++) {
                    var p = options.get(index);
                    var meter = new Meter();
                    long start = System.nanoTime();
                    var match = match(p, proposition, world.givens(), meter, 0, new Bindings(), new ArrayList<>());
                    var path = new ArrayList<>(head);
                    // The procedure address lives in the adapter. The model sees its mathematical contract and rule shape.
                    path.add("CTX");
                    append(path, p.recipe().conclusion(), p.signature().functions(), p.signature().predicates(), p.signature().variables());
                    for (var prerequisite : p.premises()) {
                        path.add("IMP");
                        append(path, prerequisite.conclusion(), p.signature().functions(), p.signature().predicates(), p.signature().variables());
                    }
                    shape(p.recipe(), path);
                    path.add("PROVE");
                    choices.add(new Choice(p.address(), p.support().size(), p.recipe().primitive(), List.copyOf(path)));
                    var name = key + "choice" + index;
                    long nanos = System.nanoTime() - start;
                    if (match == null) {
                        pending.add(new Answer(key, p.address(), meter.work >= 600 || !meter.available() ? "CENSORED" : "INAPPLICABLE",
                            "", 0, meter.work, nanos, "", ""));
                        continue;
                    }
                    var body = invoke(p, proposition, world.carrier(), match);
                    var symbols = symbols(world, false);
                    roots.add(thm(name, signature(proposition, world.givens(), world.carrier(), symbols.binders(world.carrier())),
                        wrap(body.lean(world.carrier()), world.givens(), parameters(symbols, false))));
                    pending.add(new Answer(key, p.address(), "PENDING", name, body.primitive(), meter.work, nanos, "", ""));
                }
                requests.add(new Query(key, lineage, proposition.getClass().getSimpleName(), head, choices));
            }
            Evidence checked = roots.isEmpty() ? null : check(nativeVerifier, out.resolve("audit-" + lineage), definitions, roots);
            for (var row : pending) {
                if (row.status().equals("PENDING")) {
                    decisions.add(new Answer(row.key(), row.address(), "VERIFIED", row.declaration(), row.expansions(),
                        row.inspections(), row.nanos(), run.relativize(Path.of(checked.source())).toString(), checked.digest()));
                } else decisions.add(row);
            }
        }
        Storage015.commit(out.resolve(split + "-queries.json"), requests);
        Storage015.commit(out.resolve(split + "-answers.json"), decisions);
    }

    private static List<String> context(Scope scope, Formula target) {
        var out = new ArrayList<>(List.of("BOS", scope.carrier().equals("U") ? "FOLD" : "MIXED", "CTX"));
        for (var premise : scope.givens()) {
            out.add("IMP");
            append(out, premise.conclusion(), scope.functions(), scope.predicates(), scope.variables());
        }
        append(out, target, scope.functions(), scope.predicates(), scope.variables());
        return out;
    }

    private static void append(List<String> out, Formula f, List<String> functions, List<String> predicates, List<String> vars) {
        switch (f) {
            case Equality e -> {
                out.add("EQ");
                append(out, e.from(), functions, vars);
                append(out, e.to(), functions, vars);
            }
            case Atom a -> {
                out.add("REL");
                out.add("N" + predicates.indexOf(a.predicate()));
                append(out, a.value(), functions, vars);
            }
            case Witness w -> {
                out.add("SOME_U");
                out.add("AND");
                out.add("N" + predicates.indexOf(w.left()));
                out.add("N" + predicates.indexOf(w.right()));
                out.add("MF" + functions.indexOf(w.function()));
            }
        }
    }

    private static void append(List<String> out, Term term, List<String> functions, List<String> vars) {
        if (term.argument() == null) out.add("V" + vars.indexOf(term.name()));
        else {
            out.add("MF" + functions.indexOf(term.name()));
            append(out, term.argument(), functions, vars);
        }
    }

    private static void shape(Node node, List<String> tokens) {
        tokens.add(switch (node.rule()) {
            case GIVEN -> "F_LOCAL";
            case SYM -> "F_SYM";
            case TRANS -> "F_TRANS";
            case CONGR -> "F_CONGR";
            case REWRITE -> "F_CONVERT";
            case INTRO -> "F_EXISTS";
            case REUSE -> "F_THEOREM";
        });
        node.inputs().forEach(n -> shape(n, tokens));
    }

    private static final class LibraryChoices {
        static List<Procedure> options(List<Procedure> library, Formula goal, long seed) {
            var eligible = new ArrayList<>(library.stream().filter(p ->
                p.recipe().conclusion().getClass().equals(goal.getClass())).toList());
            java.util.Collections.shuffle(eligible, new Random(seed));
            var selected = eligible.stream().limit(12).sorted(Comparator.comparing(Procedure::address)).toList();
            return List.copyOf(selected);
        }
    }

    private SelectorCorpus016() {}
}
