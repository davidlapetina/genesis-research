package genesis;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import static genesis.Deduction016.*;
import static genesis.LeanVerifier.Declaration;

/**
 * Independently acquired typed macro libraries and paired, audited proof-search trials.
 * Reusable typed dependency roots adapt the methods in TacMiner (arXiv:2503.24036)
 * and Wernhard's proof-structure generation study (arXiv:2602.15511).
 */
public final class Amplification016 {
    private static final long SOURCE = 161103, LOCAL = 161207, EVAL = 161309;
    private static final int ACQUISITION_LINEAGES = 12, GOALS = 4;
    private static final int PROBE = 1800;
    private static final long CPU_LIMIT = 85_000_000L;
    private static final List<String> ARMS = List.of("primitive", "concrete", "local", "transfer");
    private static final List<String> FAMILIES = List.of("recursion", "algebra", "predicate");
    record Scope(String carrier, List<String> variables, List<String> functions, List<String> predicates,
                         List<Node> givens, List<Declaration> definitions) {}
    private record Option(String name, String lineage, String domain, Node root, Scope scope) {}
    record Observed(String name, String lineage, String domain, Node root, Scope scope, String proof) {}
    record Evidence(String source, String digest, int declarations, long wallNanos) {}
    record Procedure(String id, String address, int generation, Node recipe, List<Node> premises, Symbols signature,
                             List<String> parents, List<String> support, List<String> lineages, Declaration declaration) {}
    record Catalog(List<Observed> observations, List<Procedure> procedures, List<Evidence> certificates,
                           long wallNanos, long cpuNanos) {}
    record Goal(String id, String family, String lineage, String mechanism, Formula target, Scope scope) {}
    private record BankEntry(String name, Node root, Scope scope, Declaration declaration) {}
    private record Trial(String id, String family, String lineage, String mechanism, String arm, String outcome,
                         int inspections, int expanded, int interpretationAttempts, int retrievalAttempts, long elapsedNanos,
                         long cpuNanos, List<String> inferredMapping, List<String> dependencies,
                         String certificate, String digest, long verificationGroupNanos) {}
    private record Result(Goal goal, Meter meter, Node node, Declaration declaration, String arm, long wall, long cpu) {}
    record Match(Bindings bindings, List<Node> premises) {}

    public static void main(String[] args) throws Exception {
        Panel016.registration();
        var run = Files.createDirectories(Path.of(args[0])).toRealPath();
        var directory = Files.createDirectories(run.resolve("abstraction"));
        var verifier = ObservationStudy.verifier();
        var source = library(verifier, directory.resolve("source"), SOURCE, "source", "generic");
        var locals = new TreeMap<String,Catalog>();
        for (int i = 0; i < FAMILIES.size(); i++) {
            String name = FAMILIES.get(i);
            locals.put(name, library(verifier, directory.resolve("local-" + name), LOCAL + 71L * i, "local" + i, name));
        }
        // Only register destination lineages and generate goals after the source address list is committed.
        var frozen = directory.resolve("frozen.json");
        var commitment = Map.of("protocol", Panel016.PROTOCOL, "protocolRevision", "typed-dag-1",
            "source", Curriculum.sha(directory.resolve("source/catalog.json")), "sourceSeed", SOURCE, "localSeed", LOCAL,
            "evaluationSeed", EVAL, "localCatalogs", digestLocals(directory, locals));
        if (Files.exists(frozen)) {
            if (!JsonFiles.JSON.readTree(frozen.toFile()).equals(JsonFiles.JSON.valueToTree(commitment)))
                throw new IllegalStateException("Frozen acquisition catalogs changed");
        } else Storage015.commit(frozen, commitment);
        var cohort = new ArrayList<Goal>();
        for (int family = 0; family < FAMILIES.size(); family++) {
            for (int site = 0; site < ACQUISITION_LINEAGES; site++) {
                String domain = FAMILIES.get(family);
                String lineage = domain + "-" + site;
                for (int item = 0; item < GOALS; item++) {
                    int identifier = family * 1000 + site * 10 + item;
                    var scope = scope("world" + identifier, domain, EVAL + family * 97L + identifier * 131L, true);
                    var target = target(scope, item, EVAL + identifier * 17L);
                    String mechanism = target instanceof Equality ? "rewriting" : target instanceof Atom ?
                        "conditional-transport" : "constructive-witness";
                    cohort.add(new Goal("goal" + identifier, domain, lineage, mechanism, target, scope));
                }
            }
        }
        var goals = directory.resolve("cohort.json");
        if (!Files.exists(goals)) Storage015.commit(goals, cohort);
        else if (!JsonFiles.JSON.readTree(goals.toFile()).equals(JsonFiles.JSON.valueToTree(cohort)))
            throw new IllegalStateException("Sealed evaluation goals drifted");
        var all = new ArrayList<Trial>();
        for (String domain : FAMILIES) {
            var family = cohort.stream().filter(g -> g.family().equals(domain)).toList();
            var concrete = bank(locals.get(domain));
            for (String arm : ARMS) {
                var treatment = switch (arm) {
                    case "transfer" -> source.procedures();
                    case "local" -> locals.get(domain).procedures();
                    default -> List.<Procedure>of();
                };
                for (int i = 0; i < family.size(); i += 4) {
                    var path = directory.resolve(domain + "-" + arm + "-" + i);
                    all.addAll(batch(run, path, verifier, family.subList(i, i + 4), arm, treatment, concrete));
                }
            }
        }
        Storage015.commit(run.resolve("amplification.json"), Map.of("protocol", Panel016.PROTOCOL, "trials", all,
            "cohortDigest", Curriculum.sha(goals), "source", source, "local", locals, "probes", PROBE,
            "neuralQualified", false, "perTargetCpuNanos", CPU_LIMIT, "historicalReservesOpened", false));
    }

    private static Map<String,String> digestLocals(Path directory, Map<String,Catalog> locals) throws Exception {
        var index = new TreeMap<String,String>();
        for (var key : locals.keySet()) index.put(key, Curriculum.sha(directory.resolve("local-" + key + "/catalog.json")));
        return index;
    }

    private static Catalog library(LeanVerifier verifier, Path directory, long seed, String prefix, String type) throws Exception {
        Files.createDirectories(directory);
        var out = directory.resolve("catalog.json");
        if (Files.exists(out)) {
            var stored = JsonFiles.JSON.readValue(out.toFile(), Catalog.class);
            for (var evidence : stored.certificates()) Factory012.check(Path.of(evidence.source()), evidence.digest());
            var cert = directory.resolve("catalog.commit");
            Factory012.check(out, Files.readString(cert).strip());
            return stored;
        }
        long begin = System.nanoTime(), beginCpu = cpu();
        var observations = new ArrayList<Option>();
        var declarations = new ArrayList<Declaration>();
        for (int site = 0; site < ACQUISITION_LINEAGES; site++) {
            var scope = scope(prefix + "Cal" + site, type, seed + site * 811L, false);
            var proposed = forward(scope, seed + site * 971L);
            String lineage = prefix + site;
            int index = 0;
            for (var node : proposed) {
                String name = prefix + "Root" + site + "i" + index++;
                observations.add(new Option(name, lineage, type, node, scope));
                var symbols = symbols(scope, true);
                declarations.add(thm(name, signature(node.conclusion(), scope.givens(), "α", "(α : Type) " + symbols.binders("α")),
                    wrap(node.lean("α"), scope.givens(), parameters(symbols, true))));
            }
        }
        var evidence = new ArrayList<Evidence>();
        evidence.add(check(verifier, directory.resolve("acquisition"), List.of(), declarations));
        var mined = mine(observations, prefix);
        var context = new ArrayList<Declaration>();
        var verified = new ArrayList<Procedure>();
        for (int generation = 1; generation <= 3; generation++) {
            var group = new ArrayList<Procedure>();
            for (var procedure : mined) {
                var pending = group(procedure, verified, generation);
                if (pending == null) continue;
                if (verified.stream().anyMatch(a -> a.address().equals(pending.address()))) continue;
                group.add(pending);
            }
            if (group.isEmpty()) continue;
            var destination = group.stream().limit(18).toList();
            var roots = destination.stream().map(Procedure::declaration).toList();
            evidence.add(check(verifier, directory.resolve("generation-" + generation), context, roots));
            context.addAll(roots);
            verified.addAll(destination);
        }
        var rows = new ArrayList<Observed>();
        for (int i = 0; i < observations.size(); i++) {
            var o = observations.get(i);
            var d = declarations.get(i);
            rows.add(new Observed(o.name(), o.lineage(), o.domain(), o.root(), o.scope(), d.source()));
        }
        var catalog = new Catalog(rows, verified, evidence, System.nanoTime() - begin, cpu() - beginCpu);
        Storage015.commit(out, catalog);
        Files.writeString(directory.resolve("catalog.commit"), Curriculum.sha(out) + "\n");
        return catalog;
    }

    static Scope scope(String tag, String type, long seed, boolean concrete) {
        var random = new Random(seed);
        var v = List.of("v0", "v1", "v2", "v3", "v4");
        var function = new ArrayList<>(List.of("f0", "f1"));
        var predicates = List.of("p0", "p1", "p2");
        var definitions = new ArrayList<Declaration>();
        String carrier = concrete ? (type.equals("recursion") ? "U" : tag + "Carrier") : "α";
        if (concrete) {
            if (!type.equals("recursion")) definitions.add(new Declaration("Genesis." + carrier, "inductive",
                "inductive " + carrier + " : Type where\n | q0 | q1 | q2", null));
            for (int n = 0; n < function.size(); n++) {
                var name = tag + "Op" + n;
                function.set(n, name);
                String body;
                if (type.equals("recursion")) {
                    int jump = 1 + random.nextInt(4);
                    String step = "acc";
                    for (int j = 0; j < jump; j++) step = "U.s (" + step + ")";
                    body = "U.rec (motive := fun _ => U) U.z (fun _ acc => " + step + ")";
                } else {
                    body = carrier + ".rec (motive := fun _ => " + carrier + ") " +
                        carrier + ".q" + random.nextInt(3) + " " + carrier + ".q" + random.nextInt(3) + " " +
                        carrier + ".q" + random.nextInt(3);
                }
                definitions.add(def(name, carrier + " → " + carrier, body));
            }
        }
        var terms = v.stream().map(Term::variable).toList();
        var order = new ArrayList<>(terms);
        java.util.Collections.shuffle(order, random);
        var facts = new ArrayList<Formula>();
        int chain = 2 + random.nextInt(2);
        for (int i = 0; i < chain; i++) facts.add(new Equality(order.get(i), order.get(i + 1)));
        facts.add(new Equality(order.get(chain), order.get(chain + 1)));
        int rung = 1 + random.nextInt(2);
        String f = function.get(random.nextInt(2));
        String g = function.get(random.nextInt(2));
        Term a = order.getFirst(), b = order.get(chain);
        for (int i = 0; i < rung; i++) { a = a.under(f); b = b.under(f); }
        facts.add(new Atom(predicates.get(0), a));
        facts.add(new Atom(predicates.get(1), b.under(g)));
        facts.add(new Atom(predicates.get(2), order.getLast().under(g)));
        var givens = new ArrayList<Node>();
        for (int i = 0; i < facts.size(); i++) givens.add(Node.given(facts.get(i), "given" + i));
        return new Scope(carrier, v, List.copyOf(function), predicates, givens, definitions);
    }

    static Formula target(Scope scope, int index, long seed) {
        var random = new Random(seed);
        var edges = scope.givens().stream().map(Node::conclusion).filter(Equality.class::isInstance)
            .map(Equality.class::cast).toList();
        var left = (Atom)scope.givens().get(edges.size()).conclusion();
        var right = (Atom)scope.givens().get(edges.size() + 1).conclusion();
        var endpoint = right.value().argument();
        if (index == 0) {
            Term a = edges.getFirst().from(), b = edges.getLast().to();
            for (int i = 0, depth = 1 + random.nextInt(3); i < depth; i++) {
                String f = scope.functions().get(random.nextInt(scope.functions().size()));
                a = a.under(f); b = b.under(f);
            }
            return new Equality(a, b);
        }
        if (index == 1) return new Atom(left.predicate(), endpoint);
        if (index == 2) return new Witness(left.predicate(), right.predicate(), right.value().name());
        String other = scope.functions().get(random.nextInt(scope.functions().size()));
        return new Witness(left.predicate(), scope.predicates().get(2), other);
    }

    static List<Node> forward(Scope scope, long seed) {
        var rng = new Random(seed);
        var known = new LinkedHashMap<Formula,Node>();
        scope.givens().forEach(p -> known.put(p.conclusion(), p));
        for (int round = 0; round < 5; round++) {
            var frontier = new ArrayList<>(known.values());
            java.util.Collections.shuffle(frontier, rng);
            var next = new ArrayList<Node>();
            for (var a : frontier) {
                if (a.primitive() > 5) continue;
                add(next, Node.from(Rule.SYM, "", a));
                for (String f : scope.functions()) add(next, Node.from(Rule.CONGR, f, a));
                for (var b : frontier) {
                    if (a.primitive() + b.primitive() > 8) continue;
                    add(next, Node.from(Rule.TRANS, "", a, b));
                    add(next, Node.from(Rule.REWRITE, "", a, b));
                    for (String f : scope.functions()) add(next, Node.from(Rule.INTRO, f, a, b));
                }
            }
            java.util.Collections.shuffle(next, rng);
            for (var node : next) {
                if (known.size() >= 230) break;
                known.putIfAbsent(node.conclusion(), node);
            }
        }
        var byKind = new LinkedHashMap<Class<?>,List<Node>>();
        for (var n : known.values()) if (n.primitive() >= 2)
            byKind.computeIfAbsent(n.conclusion().getClass(), unused -> new ArrayList<>()).add(n);
        var selection = new ArrayList<Node>();
        for (var group : byKind.values()) {
            java.util.Collections.shuffle(group, rng);
            selection.addAll(group.subList(0, Math.min(12, group.size())));
        }
        return selection;
    }

    private static void add(List<Node> list, Node node) { if (node != null) list.add(node); }

    private static List<Procedure> mine(List<Option> roots, String prefix) {
        var examples = new HashMap<String,Node>();
        var support = new TreeMap<String,Map<String,String>>();
        for (var root : roots) {
            var agenda = new ArrayDeque<Node>();
            agenda.add(root.root());
            while (!agenda.isEmpty()) {
                var work = agenda.removeFirst();
                if (work.primitive() < 2) continue;
                agenda.addAll(work.inputs());
                var normal = new Normalizer();
                var graph = normal.node(work);
                String key = graph.conclusion().lean("α") + " := " + graph.lean("α") + " " +
                    normal.premises().stream().map(p -> p.conclusion().lean("α")).toList();
                examples.putIfAbsent(key, work);
                support.computeIfAbsent(key, k -> new TreeMap<>()).putIfAbsent(root.lineage(), root.name());
            }
        }
        return support.entrySet().stream().filter(e -> e.getValue().size() >= 2).map(entry -> {
            var n = new Normalizer();
            var recipe = n.node(examples.get(entry.getKey()));
            var premises = n.premises();
            var address = Experiment.digest(entry.getKey());
            var signature = Symbols.of(formulas(recipe.conclusion(), premises));
            return new Procedure(prefix + "Proc" + address.substring(0, 20), address, 0, recipe, premises, signature,
                List.of(), List.copyOf(entry.getValue().values()), List.copyOf(entry.getValue().keySet()), null);
        }).sorted(Comparator.<Procedure>comparingInt(p -> -(p.recipe().primitive() - 1) * p.lineages().size())
            .thenComparing(Procedure::address)).toList();
    }

    private static Procedure group(Procedure raw, List<Procedure> prior, int generation) {
        var dependencies = new LinkedHashMap<String,Integer>();
        var compressed = compress(raw.recipe(), prior, false, dependencies);
        int level = 1 + dependencies.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        if (level != generation || generation == 1 && raw.recipe().primitive() != 2) return null;
        var symbols = raw.signature();
        var name = raw.id();
        var decl = thm(name, signature(raw.recipe().conclusion(), raw.premises(), "α", "(α : Type) " + symbols.binders("α")),
            wrap(compressed.lean("α"), raw.premises(), parameters(symbols, true)));
        return new Procedure(name, raw.address(), level, raw.recipe(), raw.premises(), symbols, List.copyOf(dependencies.keySet()),
            raw.support(), raw.lineages(), decl);
    }

    static Node compress(Node node, List<Procedure> prior, boolean proper, Map<String,Integer> dependencies) {
        if (node.primitive() < 2) return node;
        if (proper) {
            var leaves = new LinkedHashMap<Formula,Node>();
            gather(node, leaves);
            for (var candidate : prior) {
                if (candidate.recipe().primitive() > node.primitive()) continue;
                var match = match(candidate, node.conclusion(), List.copyOf(leaves.values()), new Meter(), 0, new Bindings(), new ArrayList<>());
                if (match != null) {
                    dependencies.put(candidate.id(), candidate.generation());
                    return invoke(candidate, node.conclusion(), "α", match);
                }
            }
        }
        var children = node.inputs().stream().map(n -> compress(n, prior, true, dependencies)).toList();
        return new Node(node.rule(), node.conclusion(), node.operand(), children, node.primitive());
    }

    private static void gather(Node node, Map<Formula,Node> leaves) {
        if (node.rule() == Rule.GIVEN) { leaves.putIfAbsent(node.conclusion(), node); return; }
        node.inputs().forEach(n -> gather(n, leaves));
    }

    private static List<BankEntry> bank(Catalog local) {
        return local.observations().stream().map(o -> new BankEntry(o.name(), o.root(), o.scope(),
            new Declaration("Genesis." + o.name(), "theorem", o.proof(), null))).toList();
    }

    private static List<Trial> batch(Path run, Path dir, LeanVerifier verifier, List<Goal> goals, String arm,
                                     List<Procedure> procedures, List<BankEntry> concrete) throws Exception {
        Files.createDirectories(dir);
        var receipt = dir.resolve("trials.json");
        if (Files.exists(receipt)) {
            var trials = JsonFiles.JSON.readValue(receipt.toFile(), Trial[].class);
            for (var t : trials) if (!t.certificate().isEmpty()) Factory012.check(run.resolve(t.certificate()), t.digest());
            return List.of(trials);
        }
        var context = new ArrayList<Declaration>();
        var declarations = new ArrayList<Declaration>();
        for (var goal : goals) context.addAll(goal.scope().definitions());
        procedures.stream().map(Procedure::declaration).forEach(context::add);
        var request = new ArrayList<Result>();
        var known = new HashSet<String>();
        for (var goal : goals) {
            long wall = System.nanoTime(), start = cpu();
            var meter = new Meter();
            var proof = prove(goal, arm, procedures, concrete, meter);
            for (var entry : concrete) if (meter.uses.contains(entry.name()) && known.add(entry.name())) context.add(entry.declaration());
            long measuredWall = System.nanoTime() - wall, measuredCpu = cpu() - start;
            Declaration declaration = null;
            if (proof != null) {
                var s = symbols(goal.scope(), false);
                var carrier = goal.scope().carrier();
                declaration = thm(goal.id(), signature(goal.target(), goal.scope().givens(), carrier, s.binders(carrier)),
                    wrap(proof.lean(carrier), goal.scope().givens(), parameters(s, false)));
                declarations.add(declaration);
            }
            request.add(new Result(goal, meter, proof, declaration, arm, measuredWall, measuredCpu));
        }
        Map<String,LeanVerifier.Decision> decisions = Map.of();
        String certificate = "", digest = "";
        long verifyNanos = 0;
        if (!declarations.isEmpty()) {
            long start = System.nanoTime();
            var checked = Native015.check(verifier, dir.resolve("native"), context, declarations, 90_000);
            verifyNanos = System.nanoTime() - start;
            certificate = run.relativize(dir.resolve("native/Candidate.lean")).toString();
            digest = checked.batch().sourceSha256();
            decisions = checked.roots();
        }
        var result = new ArrayList<Trial>();
        for (var row : request) {
            var goal = row.goal();
            var audit = row.declaration() == null ? null : decisions.get(row.declaration().name());
            if (row.node() != null && (audit == null || audit.status() != LeanVerifier.Status.VERIFIED ||
                !audit.axioms().isEmpty() || !audit.forbidden().isEmpty()))
                throw new IllegalStateException("Native proof audit did not qualify " + goal.id());
            if (audit != null && !row.meter().uses.isEmpty() && row.meter().uses.stream().noneMatch(n ->
                audit.dependencies().contains("Genesis." + n)))
                throw new IllegalStateException("Reported procedure is absent from native dependencies");
            result.add(new Trial(goal.id(), goal.family(), goal.lineage(), goal.mechanism(), arm,
                audit == null ? (row.meter().available() ? "UNRESOLVED" : "RESOURCE_CENSORED") : "VERIFIED",
                row.meter().work, row.node() == null ? 0 : row.node().primitive(), row.meter().interpretations, row.meter().retrievals,
                row.wall(), row.cpu(), row.meter().mappings, audit == null ? List.of() : audit.dependencies(),
                audit == null ? "" : certificate, audit == null ? "" : digest, audit == null ? 0 : verifyNanos));
        }
        Storage015.commit(receipt, result);
        return result;
    }

    private static Node prove(Goal goal, String arm, List<Procedure> procedures, List<BankEntry> concrete, Meter meter) {
        var scope = goal.scope();
        if (arm.equals("concrete")) {
            for (var entry : concrete) {
                if (!meter.tick()) return null;
                meter.retrievals++;
                var match = concrete(entry, goal);
                if (match != null) {
                    meter.uses.add(entry.name());
                    return match;
                }
            }
        }
        if (!procedures.isEmpty()) {
            for (var procedure : procedures) {
                if (!meter.tick() || meter.work > PROBE / 3) break;
                meter.retrievals++;
                var matched = match(procedure, goal.target(), scope.givens(), meter, 0, new Bindings(), new ArrayList<>());
                if (matched == null) continue;
                meter.uses.add(procedure.id());
                meter.mappings.add(procedure.id() + " carrier=" + scope.carrier() + " functions=" +
                    matched.bindings().functions + " predicates=" + matched.bindings().predicates + " premises=" +
                    matched.premises().stream().map(Node::operand).toList());
                return invoke(procedure, goal.target(), scope.carrier(), matched);
            }
        }
        return new Primitive(scope, meter).prove(goal.target());
    }

    static Node proveGrounded(Goal goal, List<Procedure> procedures, Meter meter) {
        return prove(goal, procedures.isEmpty() ? "primitive" : "transfer", procedures, List.of(), meter);
    }

    private static Node concrete(BankEntry item, Goal goal) {
        var scope = goal.scope();
        var source = item.scope();
        var bindings = new Bindings();
        for (int i = 0; i < source.functions().size(); i++) bindings.functions.put(source.functions().get(i), scope.functions().get(i));
        for (int i = 0; i < source.variables().size(); i++)
            bindings.values.put(source.variables().get(i), Term.variable(scope.variables().get(i)));
        for (int i = 0; i < source.predicates().size(); i++) bindings.predicates.put(source.predicates().get(i), scope.predicates().get(i));
        if (!bindings.matches(item.root().conclusion(), goal.target())) return null;
        var premises = new ArrayList<Node>();
        for (var required : source.givens()) {
            var premise = scope.givens().stream().filter(p -> bindings.matches(required.conclusion(), p.conclusion())).findFirst();
            if (premise.isEmpty()) return null;
            premises.add(premise.get());
        }
        var arguments = new ArrayList<String>();
        arguments.add(scope.carrier());
        arguments.addAll(scope.functions()); arguments.addAll(scope.predicates()); arguments.addAll(scope.variables());
        premises.forEach(p -> arguments.add(p.operand()));
        return new Node(Rule.REUSE, goal.target(), "(" + item.name() + " " + String.join(" ", arguments) + ")",
            premises, item.root().primitive());
    }

    static Match match(Procedure p, Formula goal, List<Node> facts, Meter budget, int index,
                               Bindings state, ArrayList<Node> applied) {
        int limit = PROBE / 3;
        if (budget.work >= limit || !budget.tick()) return null;
        if (index == 0 && !state.matches(p.recipe().conclusion(), goal)) return null;
        if (index == p.premises().size()) return new Match(state, List.copyOf(applied));
        for (var fact : facts) {
            if (budget.work >= limit || !budget.tick()) break;
            budget.interpretations++;
            var alternative = new Bindings(state);
            if (!alternative.matches(p.premises().get(index).conclusion(), fact.conclusion())) continue;
            applied.add(fact);
            var matched = match(p, goal, facts, budget, index + 1, alternative, applied);
            if (matched != null) return matched;
            applied.removeLast();
        }
        return null;
    }

    static Node invoke(Procedure p, Formula goal, String carrier, Match m) {
        var args = new ArrayList<String>();
        args.add(carrier);
        var b = m.bindings();
        p.signature().functions().forEach(s -> args.add(b.functions.get(s)));
        p.signature().predicates().forEach(s -> args.add(b.predicates.get(s)));
        p.signature().variables().forEach(s -> args.add(b.values.get(s).lean()));
        m.premises().forEach(n -> args.add(n.lean(carrier)));
        int work = p.recipe().primitive() + m.premises().stream().mapToInt(Node::primitive).sum();
        return new Node(Rule.REUSE, goal, "(" + p.id() + " " + String.join(" ", args) + ")", m.premises(), work);
    }

    static final class Primitive {
        final Scope scope;
        final Meter meter;
        final Map<Formula,Node> facts = new HashMap<>();
        final Map<Term,List<Node>> edges = new HashMap<>();
        final Map<Equality,Node> equalities = new HashMap<>();
        final HashSet<Equality> attempted = new HashSet<>();

        Primitive(Scope scope, Meter meter) {
            this.scope = scope;
            this.meter = meter;
            for (var p : scope.givens()) {
                facts.put(p.conclusion(), p);
                if (p.conclusion() instanceof Equality e) {
                    edges.computeIfAbsent(e.from(), key -> new ArrayList<>()).add(p);
                    var reverse = Node.from(Rule.SYM, "", p);
                    if (reverse != null) edges.computeIfAbsent(e.to(), key -> new ArrayList<>()).add(reverse);
                }
            }
        }

        Node prove(Formula target) {
            if (!meter.tick()) return null;
            if (facts.containsKey(target)) return facts.get(target);
            return switch (target) {
                case Equality e -> equal(e);
                case Atom a -> atom(a);
                case Witness w -> witness(w);
            };
        }

        private Node atom(Atom target) {
            for (var given : scope.givens()) {
                if (!meter.tick()) return null;
                if (!(given.conclusion() instanceof Atom p) || !p.predicate().equals(target.predicate())) continue;
                var equality = equal(new Equality(p.value(), target.value()));
                if (equality != null) return Node.from(Rule.REWRITE, "", equality, given);
            }
            return null;
        }

        private Node witness(Witness target) {
            var terms = new java.util.LinkedHashSet<Term>();
            for (var given : scope.givens()) if (given.conclusion() instanceof Atom p) {
                if (p.predicate().equals(target.right()) && p.value().argument() != null &&
                    p.value().name().equals(target.function())) terms.add(p.value().argument());
                if (p.predicate().equals(target.left())) terms.add(p.value());
            }
            scope.variables().stream().map(Term::variable).forEach(terms::add);
            for (var term : terms) {
                if (!meter.tick()) return null;
                var a = prove(new Atom(target.left(), term));
                if (a == null) continue;
                var b = prove(new Atom(target.right(), term.under(target.function())));
                if (b != null) return Node.from(Rule.INTRO, target.function(), a, b);
            }
            return null;
        }

        private Node equal(Equality e) {
            if (!meter.tick()) return null;
            if (facts.containsKey(e)) return facts.get(e);
            if (equalities.containsKey(e)) return equalities.get(e);
            if (!attempted.add(e) || e.from().equals(e.to())) return null;
            if (e.from().argument() != null && e.to().argument() != null && e.from().name().equals(e.to().name())) {
                var child = equal(new Equality(e.from().argument(), e.to().argument()));
                if (child != null) {
                    var p = Node.from(Rule.CONGR, e.from().name(), child);
                    if (p != null) return remember(e, p);
                }
            }
            var queue = new ArrayDeque<Term>();
            var paths = new HashMap<Term,Node>();
            paths.put(e.from(), null);
            queue.add(e.from());
            while (!queue.isEmpty() && meter.tick()) {
                var from = queue.removeFirst();
                for (var edge : edges.getOrDefault(from, List.of())) {
                    if (!meter.tick()) return null;
                    var to = ((Equality)edge.conclusion()).to();
                    if (paths.containsKey(to)) continue;
                    var prefix = paths.get(from);
                    var proof = prefix == null ? edge : Node.from(Rule.TRANS, "", prefix, edge);
                    if (to.equals(e.to())) return remember(e, proof);
                    paths.put(to, proof);
                    queue.add(to);
                }
            }
            return null;
        }

        private Node remember(Equality e, Node n) { equalities.put(e, n); return n; }
    }

    static final class Meter {
        final long start = cpu();
        int work, interpretations, retrievals;
        final List<String> uses = new ArrayList<>(), mappings = new ArrayList<>();
        boolean available() { return work < PROBE && cpu() - start < CPU_LIMIT; }
        boolean tick() {
            if (!available()) return false;
            work++;
            return true;
        }
    }

    static Symbols symbols(Scope scope, boolean includeFunctions) {
        return new Symbols(scope.variables(), includeFunctions ? scope.functions() : List.of(), scope.predicates());
    }

    static List<String> parameters(Symbols symbols, boolean polymorphic) {
        var params = new ArrayList<String>();
        if (polymorphic) params.add("α");
        params.addAll(symbols.functions()); params.addAll(symbols.predicates()); params.addAll(symbols.variables());
        return params;
    }

    static Declaration thm(String name, String type, String term) {
        return new Declaration("Genesis." + name, "theorem", "theorem " + name + " : " + type + " := " + term, null);
    }

    private static Declaration def(String name, String type, String term) {
        return new Declaration("Genesis." + name, "definition", "noncomputable def " + name + " : " + type + " := " + term, null);
    }

    static Evidence check(LeanVerifier verifier, Path dir, List<Declaration> context, List<Declaration> roots) throws Exception {
        long start = System.nanoTime();
        var checked = Native015.check(verifier, dir, context, roots, 90_000);
        for (var root : roots) {
            var receipt = checked.roots().get(root.name());
            if (receipt == null || receipt.status() != LeanVerifier.Status.VERIFIED || !receipt.axioms().isEmpty() ||
                !receipt.forbidden().isEmpty()) throw new IllegalStateException("Unverified abstraction evidence " + root.name());
        }
        return new Evidence(dir.resolve("Candidate.lean").toString(), checked.batch().sourceSha256(), roots.size(), System.nanoTime() - start);
    }

    static long cpu() {
        var bean = ManagementFactory.getThreadMXBean();
        return bean.isCurrentThreadCpuTimeSupported() && bean.isThreadCpuTimeEnabled() ? bean.getCurrentThreadCpuTime() : System.nanoTime();
    }

    private Amplification016() {}
}
