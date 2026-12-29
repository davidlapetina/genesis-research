package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static genesis.Amplification016.*;
import static genesis.Deduction016.*;
import static genesis.LeanVerifier.Declaration;

/** Independently proved premise banks for cross-universe procedure interpretation. */
public final class ClosedTransfer016 {
    private static final String REGISTRATION = "47948f463ce20d4b74b4eb0105065dff3df9c1126ce94d95738e14085ce281c1";
    record Structure(String name, String carrier, List<String> operations, List<String> predicates,
                     List<String> constants, List<List<Integer>> tables) {}
    record Record(String goal, String lineage, String arm, boolean verified, int inspections, int expanded, long cpuNanos,
                  List<String> mappings, List<String> dependencies, String evidence, String digest) {}
    record World(Structure structure, Evidence bank, List<Formula> targets, List<Record> outcomes) {}

    public static void main(String[] args) throws Exception {
        Panel016.registration();
        Factory012.check(Path.of("V016_CLOSED_TRANSFER_PROBE.md"), REGISTRATION);
        var run = Path.of(args[0]).toRealPath();
        var out = Files.createDirectories(run.resolve("closed-transfer"));
        var source = run.resolve("abstraction/source/catalog.json");
        var hash = JsonFiles.JSON.readTree(run.resolve("abstraction/frozen.json").toFile()).required("source").asText();
        Factory012.check(source, hash);
        var library = JsonFiles.JSON.readValue(source.toFile(), Catalog.class).procedures();
        var structures = new ArrayList<World>();
        var verifier = ObservationStudy.verifier();
        for (int site = 0; site < 18; site++) {
            var name = "closed" + site;
            var structure = generate(name, 3 + site % 3, 162613L + site * 61L);
            var definitions = definitions(structure);
            var terms = terms(structure);
            var facts = bank(structure, terms, 162613L + site * 193L);
            var premiseProofs = facts.stream().map(p -> thm(p.operand(), p.conclusion().lean(structure.carrier()), "rfl")).toList();
            var directory = Files.createDirectories(out.resolve(name));
            var evidence = check(verifier, directory.resolve("premises"), definitions, premiseProofs);
            var scope = new Scope(structure.carrier(), structure.constants(), structure.operations(), structure.predicates(),
                facts, List.of());
            var targets = sample(structure, terms, facts, 162809L + site * 503L);
            var outcomes = new ArrayList<Record>();
            var context = new ArrayList<>(definitions);
            context.addAll(premiseProofs);
            for (String arm : List.of("primitive", "transfer")) {
                var treatment = arm.equals("transfer") ? library : List.<Procedure>of();
                var visible = new ArrayList<>(context);
                treatment.stream().map(Procedure::declaration).forEach(visible::add);
                compare(verifier, directory.resolve(arm), arm, scope, treatment, targets, visible, name, outcomes);
            }
            structures.add(new World(structure, evidence, targets, outcomes));
        }
        Storage015.commit(run.resolve("closed-transfer.json"), Map.of("library", hash, "protocol", REGISTRATION,
            "worlds", structures));
    }

    private static void compare(LeanVerifier verifier, Path directory, String arm, Scope scope, List<Procedure> treatment,
                                List<Formula> targets, List<Declaration> context, String lineage, List<Record> records) throws Exception {
        var roots = new ArrayList<Declaration>();
        var nodes = new ArrayList<Node>();
        var cost = new ArrayList<Meter>();
        var nanos = new ArrayList<Long>();
        for (int i = 0; i < targets.size(); i++) {
            var target = targets.get(i);
            String name = lineage + "goal" + i;
            var budget = new Meter();
            long start = cpu();
            var proof = proveGrounded(new Goal(name, "ground", lineage, target.getClass().getSimpleName(), target, scope),
                treatment, budget);
            nanos.add(cpu() - start);
            cost.add(budget);
            nodes.add(proof);
            if (proof != null) roots.add(thm(name, target.lean(scope.carrier()), proof.lean(scope.carrier())));
        }
        var checked = roots.isEmpty() ? null : Native015.check(verifier, directory, context, roots, 90_000);
        for (int i = 0; i < targets.size(); i++) {
            var name = lineage + "goal" + i;
            var node = nodes.get(i);
            var meter = cost.get(i);
            var verdict = node == null ? null : checked.roots().get("Genesis." + name);
            if (node != null && (verdict == null || verdict.status() != LeanVerifier.Status.VERIFIED ||
                !verdict.axioms().isEmpty() || !verdict.forbidden().isEmpty()))
                throw new IllegalStateException("Grounded transfer did not audit " + name);
            if (!meter.uses.isEmpty() && (verdict == null || meter.uses.stream().noneMatch(n ->
                verdict.dependencies().contains("Genesis." + n)) || verdict.dependencies().stream().noneMatch(n -> n.startsWith("Genesis." + lineage + "fact"))))
                throw new IllegalStateException("Missing source or closed-premise attribution " + name);
            records.add(new Record(name, lineage, arm, verdict != null, meter.work, node == null ? 0 : node.primitive(),
                nanos.get(i), meter.mappings, verdict == null ? List.of() : verdict.dependencies(),
                verdict == null ? "" : directory.resolve("Candidate.lean").toString(),
                verdict == null ? "" : checked.batch().sourceSha256()));
        }
    }

    private static Structure generate(String name, int size, long seed) {
        var random = new Random(seed);
        String carrier = name + "Carrier";
        var points = new ArrayList<String>();
        for (int i = 0; i < size; i++) points.add(carrier + ".q" + i);
        var tables = new ArrayList<List<Integer>>();
        for (int i = 0; i < 4; i++) {
            var row = new ArrayList<Integer>();
            for (int j = 0; j < size; j++) row.add(i < 2 ? random.nextInt(size) : random.nextInt(2));
            tables.add(row);
        }
        return new Structure(name, carrier, List.of(name + "f0", name + "f1"),
            List.of(name + "p0", name + "p1"), points, tables);
    }

    private static List<Declaration> definitions(Structure s) {
        var out = new ArrayList<Declaration>();
        var carrier = s.carrier();
        var inductive = new StringBuilder("inductive ").append(carrier).append(" : Type where\n");
        for (int i = 0; i < s.constants().size(); i++) inductive.append(" | q").append(i).append("\n");
        out.add(new Declaration("Genesis." + carrier, "inductive", inductive.toString(), null));
        for (int i = 0; i < 4; i++) {
            String name = i < 2 ? s.operations().get(i) : s.name() + "obs" + i;
            String result = carrier + ".rec (motive := fun _ => " + carrier + ") " +
                String.join(" ", s.tables().get(i).stream().map(j -> s.constants().get(j)).toList());
            out.add(def(name, carrier + " → " + carrier, result));
            if (i >= 2) out.add(def(s.predicates().get(i - 2), carrier + " → Prop",
                "fun x => " + name + " x = " + s.constants().getFirst()));
        }
        return out;
    }

    private static Declaration def(String name, String type, String term) {
        return new Declaration("Genesis." + name, "definition", "noncomputable def " + name + " : " + type + " := " + term, null);
    }

    private static List<Term> terms(Structure s) {
        var leaves = s.constants().stream().map(Term::variable).toList();
        var result = new ArrayList<>(leaves);
        for (String a : s.operations()) for (Term leaf : leaves) {
            var applied = leaf.under(a);
            result.add(applied);
            for (String b : s.operations()) result.add(applied.under(b));
        }
        return result;
    }

    private static int value(Structure s, Term term) {
        if (term.argument() == null) return s.constants().indexOf(term.name());
        return s.tables().get(s.operations().indexOf(term.name())).get(value(s, term.argument()));
    }

    private static List<Node> bank(Structure s, List<Term> terms, long seed) {
        var random = new Random(seed);
        var facts = new java.util.LinkedHashSet<Formula>();
        for (int j = 0; j < 1400 && facts.size() < 12; j++) {
            var a = terms.get(random.nextInt(terms.size()));
            var b = terms.get(random.nextInt(terms.size()));
            if (!a.equals(b) && value(s, a) == value(s, b)) facts.add(new Equality(a, b));
        }
        for (int j = 0; j < 1400 && facts.size() < 18; j++) {
            var a = terms.get(random.nextInt(terms.size()));
            int p = random.nextInt(s.predicates().size());
            if (s.tables().get(p + 2).get(value(s, a)) == 0) facts.add(new Atom(s.predicates().get(p), a));
        }
        var result = new ArrayList<Node>();
        for (var fact : facts) result.add(Node.given(fact, s.name() + "fact" + result.size()));
        return result;
    }

    private static List<Formula> sample(Structure s, List<Term> terms, List<Node> facts, long seed) {
        var random = new Random(seed);
        var exposed = new HashSet<Formula>();
        facts.forEach(n -> exposed.add(n.conclusion()));
        var targets = new ArrayList<Formula>();
        while (targets.size() < 6) {
            int i = targets.size();
            int p = random.nextInt(2), q = random.nextInt(2), f = random.nextInt(2);
            var a = terms.get(random.nextInt(terms.size()));
            var b = terms.get(random.nextInt(terms.size()));
            Formula proposed = i < 2 ? new Equality(a, b) : i < 4 ? new Atom(s.predicates().get(p), a) :
                new Witness(s.predicates().get(p), s.predicates().get(q), s.operations().get(f));
            if (proposed instanceof Equality e && e.from().equals(e.to())) continue;
            if (exposed.add(proposed)) targets.add(proposed);
        }
        return targets;
    }

    private ClosedTransfer016() {}
}
