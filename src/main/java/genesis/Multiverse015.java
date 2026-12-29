package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.IntStream;

import static genesis.LeanVerifier.Declaration;

/** Bounded proof-forest evolution, typed interpretations and matched knowledge withholding. */
public final class Multiverse015 {
    private static final String REGISTRATION = "58d8f54e6f36431105f2e77790e5578366ee16c2ad5a480710dd6a675c952e25";
    private static final int CARRIER = 3;
    private static final String EMPTY = "(∀ p : Prop, p)";
    record Tree(Tree left, Tree right) {
        static Tree leaf() { return new Tree(null, null); }
        boolean atomic() { return left == null; }
        int width() { return atomic() ? 1 : left.width() + right.width(); }
        int depth() { return atomic() ? 0 : 1 + Math.max(left.depth(), right.depth()); }
        String shape() { return atomic() ? "x" : "(" + left.shape() + right.shape() + ")"; }
    }
    record Forest(String name, String environment, String parents, String proposal, int width, int depth, String operation) {}
    record Abstraction(String name, int generation, String schema, List<String> parents, String home, int support) {}
    record Edge(String left, String right, String proof) {}
    record Goal(String id, List<String> variables, List<Edge> hypotheses, String from, String to, boolean mapped) {}
    record Universe(String name, String family, String carrier, String structure, String relation, String mapping) {}
    record World(Universe name, List<Declaration> basis, List<Declaration> bank, List<Declaration> control,
                 List<Declaration> transferred, String step, String mapper, int width) {}
    record Proof(String expression, int work, int expanded, boolean invoked) {}
    record Trial(String goal, String environment, String arm, int cap, int work, int expanded,
                 String status, boolean procedureInvoked, List<String> dependencies, String source, String digest) {}
    private record Request(Goal goal, String arm, int cap, Proof proof, String declaration) {}
    record Refutation(String environment, List<Integer> witness, String conjecture, boolean refinedVerified,
                      boolean repairedRelationVerified, String source, String digest, List<String> dependencies) {}
    private record SkepticTrial(String environment, List<List<Boolean>> edges, List<Integer> witness, int addedEdges,
                                String original, String guided, String random, List<Integer> randomWitness) {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || args.length == 2 && !args[1].equals("skeptic"))
            throw new IllegalArgumentException("Usage: Multiverse015 RUN [skeptic]");
        Factory012.check(Path.of("V015_RESEARCH_PROTOCOL.md"), Storage015.PROTOCOL);
        Factory012.check(Path.of("V015_TRANSFER_EXECUTION.md"), REGISTRATION);
        Factory012.check(Path.of("V015_NATIVE_RECOVERY.md"), "b9b233d209cfabd61bf46ddfc907d517bd24547b57e4716b00c23ce673d63a4f");
        Factory012.check(Path.of("V015_RESUMPTION_ADDENDUM.md"), Native015.REGISTRATION);
        var root = Files.createDirectories(Path.of(args[0])).toRealPath();
        if (args.length == 2) {
            blindSkeptic(root);
            return;
        }
        if (Files.exists(root.resolve("multiverse.json"))) return;
        var verifier = ObservationStudy.verifier();
        var run = Files.createDirectories(root.resolve("multiverse"));
        var forests = new ArrayList<Forest>();
        var units = new ArrayList<Universe>();
        var source = new ArrayList<Declaration>();
        var archived = new TreeMap<String,List<String>>();
        var shapes = new TreeMap<String,Tree>();
        for (int site = 0; site < 4; site++) {
            var rng = new Random(150511L + 109L * site);
            var id = "a" + site;
            int base = rng.nextInt(4);
            int growth = 1 + rng.nextInt(3);
            source.add(def(id + "Fold", "U → U", "U.rec (motive := fun _ => U) " + successors("U.z", base) +
                " (fun _ acc => " + successors("acc", growth) + ")"));
            source.add(def(id + "Rel", "U → U → Prop", "fun a b => " + id + "Fold a = " + id + "Fold b"));
            source.add(step(id, "U", "fun a b c ab bc => Eq.trans ab bc"));
            units.add(new Universe(id, "recursive", "Genesis.U", id + "Fold", id + "Rel", "recursor"));
            for (int width = 2; width <= 4; width++) {
                var tree = width == 4 && site < 2 ? balanced(4) : randomTree(width, rng);
                var name = id + "Observation" + width;
                var all = vertices(width);
                var edges = edges(all);
                source.add(thm(name, signature("U", id + "Rel", all, edges, "", all.getFirst(), all.getLast()),
                    bind(all, edges) + emit(tree, edges, id + "Step").proof()));
                var shape = tree.shape();
                archived.computeIfAbsent(shape, ignored -> new ArrayList<>()).add(name);
                shapes.put(shape, tree);
                forests.add(new Forest(name, id, width == 2 ? "" : id + "Observation" + (width - 1), shape,
                    width, tree.depth(), width == 2 ? "composition" : "generalization"));
            }
        }
        check(verifier, run.resolve("A-observations"), source, List.of());
        // MAP-Elites-style partition by number of premises and association depth, with exact duplicate merging.
        var archive = new TreeMap<String,String>();
        for (var entry : shapes.entrySet()) {
            var tree = entry.getValue();
            String cell = tree.width() + "/" + tree.depth();
            String current = archive.get(cell);
            if (current == null || archived.get(entry.getKey()).size() > archived.get(current).size())
                archive.put(cell, entry.getKey());
        }
        var best = archive.values().stream().map(shapes::get).filter(t -> t.width() == 4 && archived.get(t.shape()).size() >= 2)
            .min(Comparator.comparingInt(Tree::depth).thenComparing(Tree::shape)).orElseThrow();
        var selected = new Abstraction("pathSchema015", 1, best.shape(), archived.get(best.shape()), "recursive",
            archived.get(best.shape()).size());
        var schema = generic(selected.name(), best, false, "");
        check(verifier, run.resolve("generation-1"), List.of(schema), List.of());

        var worlds = new ArrayList<World>();
        var bParents = new ArrayList<String>();
        for (int site = 0; site < 4; site++) {
            var world = algebra(site, best, schema);
            worlds.add(world);
            var library = new ArrayList<>(world.basis());
            library.addAll(world.transferred());
            var name = world.name().name() + "ImageObservation";
            var all = vertices(best.width());
            var edges = edges(all);
            var step = world.name().name() + "Preserve";
            var expressions = all.stream().map(Function.identity()).toList();
            var chain = world.name().name() + "Reuse " + String.join(" ", expressions) + " " +
                String.join(" ", edges.stream().map(Edge::proof).toList());
            var sample = thm(name, signature(world.name().carrier(), world.name().relation(), all, edges,
                world.mapper(), all.getFirst(), all.getLast()), bind(all, edges) + step + " " + all.getFirst() +
                " " + all.getLast() + " (" + chain + ")");
            check(verifier, run.resolve("B-development-" + site), library, List.of(sample));
            bParents.add(name);
            forests.add(new Forest(name, world.name().name(), selected.name(), "map(" + best.shape() + ")",
                best.width(), best.depth() + 1, "composition-with-preservation"));
        }
        if (bParents.size() < 2) throw new IllegalStateException("Insufficient independent image derivations");
        var parents = new ArrayList<>(bParents);
        parents.add(selected.name());
        var next = new Abstraction("mappedSchema015", 2, "map(" + best.shape() + ")", List.copyOf(parents),
            "algebra", bParents.size());
        var mapSchema = generic(next.name(), best, true, selected.name());
        var second = check(verifier, run.resolve("generation-2"), List.of(schema), List.of(mapSchema));
        if (!second.roots().get(mapSchema.name()).dependencies().contains(schema.name()))
            throw new IllegalStateException("Second generation lost its proof ancestry");
        // The entire C family is first generated here, after the second schema has been committed.
        var refutations = new ArrayList<Refutation>();
        for (int site = 0; site < 4; site++) {
            var world = relation(site, best, schema, mapSchema);
            worlds.add(world);
            refutations.add(refute(verifier, run, world));
        }
        var trials = new ArrayList<Trial>();
        for (var world : worlds) {
            units.add(world.name());
            trials.addAll(assess(verifier, run, world));
        }
        var result = Map.of("protocol", Storage015.PROTOCOL, "registration", REGISTRATION, "universes", units,
            "archive", archive, "observedForests", forests, "abstractions", List.of(selected, next), "withholding", trials,
            "refutations", refutations, "finalOpened", false, "heldOutFamily", "relation-function");
        JsonFiles.write(root.resolve("multiverse.json"), result);
    }

    private static void blindSkeptic(Path root) throws Exception {
        Factory012.check(Path.of("V015_SKEPTIC_CONTROL.md"),
            "403ffde8ebc552ded910eba871439ed5b0e11fe5ca0df8284e4a61d0a201fdd5");
        var saved = root.resolve("blind-skeptic.json");
        if (Files.exists(saved)) return;
        var directory = root.resolve("blind-skeptic");
        var context = new ArrayList<Declaration>();
        var certificates = new ArrayList<Declaration>();
        var observations = new ArrayList<SkepticTrial>();
        var random = new Random(157193);
        for (int site = 0; site < 16; site++) {
            String type = "Skeptic" + site;
            String name = "skeptic" + site;
            context.add(data(type));
            boolean[][] edges = new boolean[CARRIER][CARRIER];
            var table = new ArrayList<List<Boolean>>();
            for (int i = 0; i < CARRIER; i++) {
                var row = new ArrayList<Boolean>();
                for (int j = 0; j < CARRIER; j++) {
                    edges[i][j] = random.nextBoolean();
                    row.add(edges[i][j]);
                }
                table.add(List.copyOf(row));
            }
            var witness = seek(edges);
            String original = witness.isEmpty() ? "VERIFIED_TRANSITIVE" : "CERTIFIED_REFUTATION";
            addLawObservation(type, name, edges, witness, context, certificates);
            if (witness.isEmpty()) {
                observations.add(new SkepticTrial(name, table, witness, 0, original, "NOT_RUN", "NOT_RUN", List.of()));
                continue;
            }
            var guided = cloneTable(edges);
            int additions = 0;
            for (var missing = witness; !missing.isEmpty(); missing = seek(guided)) {
                guided[missing.get(0)][missing.get(2)] = true;
                additions++;
            }
            var blind = cloneTable(edges);
            var available = new ArrayList<int[]>();
            for (int i = 0; i < CARRIER; i++) for (int j = 0; j < CARRIER; j++)
                if (!edges[i][j]) available.add(new int[]{i, j});
            Collections.shuffle(available, random);
            for (int i = 0; i < additions; i++) blind[available.get(i)[0]][available.get(i)[1]] = true;
            var randomWitness = seek(blind);
            addLawObservation(type, name + "Guided", guided, List.of(), context, certificates);
            addLawObservation(type, name + "Random", blind, randomWitness, context, certificates);
            observations.add(new SkepticTrial(name, table, witness, additions, original, "VERIFIED_TRANSITIVE",
                randomWitness.isEmpty() ? "VERIFIED_TRANSITIVE" : "CERTIFIED_REFUTATION", randomWitness));
        }
        var checked = check(ObservationStudy.verifier(), directory, context, certificates);
        Storage015.commit(saved, Map.of("trials", observations, "source", "blind-skeptic/Candidate.lean",
            "digest", checked.batch().sourceSha256(), "pairedBudget", "Same number of added edges",
            "independentCertificates", certificates.size()));
    }

    private static List<Integer> seek(boolean[][] table) {
        for (int i = 0; i < CARRIER; i++) for (int j = 0; j < CARRIER; j++) for (int k = 0; k < CARRIER; k++)
            if (table[i][j] && table[j][k] && !table[i][k]) return List.of(i, j, k);
        return List.of();
    }

    private static boolean[][] cloneTable(boolean[][] table) {
        return Arrays.stream(table).map(boolean[]::clone).toArray(boolean[][]::new);
    }

    private static void addLawObservation(String type, String id, boolean[][] table, List<Integer> witness,
                                          List<Declaration> context, List<Declaration> certificates) {
        String predicate = id + "Rel";
        context.add(predicate(predicate, type, table));
        if (witness.isEmpty()) {
            certificates.add(step(id, type, finiteFunction(type, 3,
                v -> predicate + " " + v.get(0) + " " + v.get(1) + " → " + predicate + " " + v.get(1) + " " +
                    v.get(2) + " → " + predicate + " " + v.get(0) + " " + v.get(2),
                ix -> table[ix[0]][ix[1]] ? table[ix[1]][ix[2]] ? "fun _ _ => rfl" : "fun _ h => h _" : "fun h _ => h _")));
            return;
        }
        String law = "∀ x y z : " + type + ", " + predicate + " x y → " + predicate + " y z → " + predicate + " x z";
        certificates.add(thm(id + "Counterexample", "(" + law + ") → " + EMPTY,
            "fun law => law " + con(type, witness.get(0)) + " " + con(type, witness.get(1)) + " " +
                con(type, witness.get(2)) + " rfl rfl"));
    }

    private static World algebra(int site, Tree tree, Declaration schema) {
        String id = "b" + site;
        String t = "Algebra" + site;
        var rng = new Random(150683L + 131L * site);
        var definitions = new ArrayList<Declaration>();
        definitions.add(data(t));
        int[][] table = new int[CARRIER][CARRIER];
        for (int i = 0; i < CARRIER; i++) for (int j = 0; j < CARRIER; j++) table[i][j] = rng.nextInt(CARRIER);
        int pivot = rng.nextInt(CARRIER);
        definitions.add(def(id + "Op", t + " → " + t + " → " + t, finiteFunction(t, 2,
            ignored -> t, branch -> con(t, table[branch[0]][branch[1]]))));
        definitions.add(def(id + "Rel", t + " → " + t + " → Prop", "fun x y => " + id + "Op x " +
            con(t, pivot) + " = " + id + "Op y " + con(t, pivot)));
        definitions.add(step(id, t, "fun a b c ab bc => Eq.trans ab bc"));
        int[] mapping = new int[CARRIER];
        for (int i = 0; i < CARRIER; i++) {
            int fixed = i;
            var options = IntStream.range(0, CARRIER).filter(j -> table[j][pivot] == table[fixed][pivot]).boxed().toList();
            mapping[i] = options.get(rng.nextInt(options.size()));
        }
        definitions.add(def(id + "Map", t + " → " + t,
            finiteFunction(t, 1, ignored -> t, branch -> con(t, mapping[branch[0]]))));
        // The generated endomap stays inside each observed fibre of the binary operation.
        definitions.add(thm(id + "Preserve", "∀ a b : " + t + ", " + id + "Rel a b → " + id +
            "Rel (" + id + "Map a) (" + id + "Map b)", finiteFunction(t, 2,
            v -> id + "Rel " + String.join(" ", v) + " → " + id + "Rel (" + id + "Map " + v.get(0) + ") (" + id + "Map " + v.get(1) + ")",
            branch -> "fun h => h")));
        var local = List.of(local(id, t));
        var transferred = List.of(schema, specialize(id, t, tree, schema, false));
        var bank = List.of(ground(id, t));
        return new World(new Universe(id, "binary-algebra", t, id + "Op", id + "Rel", id + "Map"),
            definitions, bank, local, transferred, id + "Step", id + "Map", tree.width());
    }

    private static World relation(int site, Tree tree, Declaration schema, Declaration mapped) {
        String id = "c" + site;
        String t = "Relational" + site;
        var rng = new Random(150997L + 137L * site);
        var order = new ArrayList<>(List.of(0, 1, 2));
        Collections.shuffle(order, rng);
        int[] ranks = new int[CARRIER];
        for (int i = 0; i < CARRIER; i++) ranks[order.get(i)] = i;
        int[] images = IntStream.range(0, CARRIER).map(i -> rng.nextInt(CARRIER)).sorted().toArray();
        int[] map = IntStream.range(0, CARRIER).map(i -> order.get(images[ranks[i]])).toArray();
        boolean[][] graph = new boolean[CARRIER][CARRIER];
        for (int i = 0; i < CARRIER; i++) for (int j = 0; j < CARRIER; j++) graph[i][j] = ranks[i] <= ranks[j];
        var definitions = new ArrayList<Declaration>();
        definitions.add(data(t));
        definitions.add(predicate(id + "Rel", t, graph));
        definitions.add(step(id, t, finiteFunction(t, 3,
            v -> id + "Rel " + v.get(0) + " " + v.get(1) + " → " + id + "Rel " + v.get(1) + " " + v.get(2) +
                " → " + id + "Rel " + v.get(0) + " " + v.get(2),
            ix -> graph[ix[0]][ix[1]] ? graph[ix[1]][ix[2]] ? "fun _ _ => rfl" : "fun _ bc => bc _" : "fun ab _ => ab _")));
        definitions.add(def(id + "Map", t + " → " + t, finiteFunction(t, 1, v -> t, ix -> con(t, map[ix[0]]))));
        definitions.add(thm(id + "Preserve", "∀ a b : " + t + ", " + id + "Rel a b → " + id +
            "Rel (" + id + "Map a) (" + id + "Map b)", finiteFunction(t, 2,
            v -> id + "Rel " + String.join(" ", v) + " → " + id + "Rel (" + id + "Map " + v.get(0) + ") (" + id + "Map " + v.get(1) + ")",
            ix -> graph[ix[0]][ix[1]] ? "fun _ => rfl" : "fun h => h _")));
        var local = List.of(local(id, t));
        var transferred = List.of(schema, mapped, specialize(id, t, tree, mapped, true));
        return new World(new Universe(id, "relation-function", t, Arrays.deepToString(graph), id + "Rel", id + "Map"),
            definitions, List.of(ground(id, t)), local, transferred, id + "Step", id + "Map", tree.width());
    }

    private static Refutation refute(LeanVerifier verifier, Path root, World world) throws Exception {
        String prefix = world.name().name().replace("c", "bad");
        String carrier = world.name().carrier();
        var rng = new Random(150311L + Long.parseLong(prefix.substring(3)));
        var witness = new ArrayList<>(List.of(0, 1, 2));
        Collections.shuffle(witness, rng);
        int a = witness.get(0), b = witness.get(1), c = witness.get(2);
        var edges = new boolean[CARRIER][CARRIER];
        edges[a][b] = edges[b][c] = true;
        String label = prefix + "Rel";
        var basis = new ArrayList<>(world.basis());
        basis.add(predicate(label, carrier, edges));
        var conjecture = "∀ x y z : " + carrier + ", " + label + " x y → " + label + " y z → " + label + " x z";
        var bad = thm(prefix + "Counterexample", "(" + conjecture + ") → " + EMPTY,
            "fun law => law " + con(carrier, a) + " " + con(carrier, b) + " " + con(carrier, c) + " rfl rfl");
        // The failed global conjecture is weakened to an explicit local composition premise.
        var type = "(∀ x y z : " + carrier + ", " + label + " x y → " + label + " y z → " + label + " x z)";
        var refined = thm(prefix + "Refined", type + " → ∀ w x y z : " + carrier + ", " + label +
            " w x → " + label + " x y → " + label + " y z → " + label + " w z",
            "fun join w x y z wx xy yz => join w y z (join w x y wx xy) yz");
        var repaired = prefix + "Repair";
        edges[a][c] = true;
        basis.add(predicate(repaired + "Rel", carrier, edges));
        var closure = step(repaired, carrier, finiteFunction(carrier, 3,
            v -> repaired + "Rel " + v.get(0) + " " + v.get(1) + " → " + repaired + "Rel " + v.get(1) + " " +
                v.get(2) + " → " + repaired + "Rel " + v.get(0) + " " + v.get(2),
            ix -> edges[ix[0]][ix[1]] ? edges[ix[1]][ix[2]] ? "fun _ _ => rfl" : "fun _ h => h _" : "fun h _ => h _"));
        var dir = root.resolve(prefix + "-skeptic");
        var verdict = check(verifier, dir, basis, List.of(bad, refined, closure));
        return new Refutation(world.name().name(), witness, conjecture,
            verdict.roots().get(refined.name()).status() == LeanVerifier.Status.VERIFIED,
            verdict.roots().get(closure.name()).status() == LeanVerifier.Status.VERIFIED,
            "multiverse/" + dir.getFileName() + "/Candidate.lean", verdict.batch().sourceSha256(),
            verdict.roots().get(bad.name()).dependencies());
    }

    private static List<Trial> assess(LeanVerifier verifier, Path run, World world) throws Exception {
        var result = new ArrayList<Trial>();
        var rng = new Random(150773L + world.name().name().charAt(1));
        var goals = new ArrayList<Goal>();
        for (int width = 2; width <= 7; width++) {
            var variables = vertices(width);
            var path = new ArrayList<>(variables);
            Collections.shuffle(path, rng);
            var facts = new ArrayList<>(edges(path));
            facts.add(new Edge(path.getLast(), path.getFirst(), "h" + width));
            Collections.shuffle(facts, rng);
            goals.add(new Goal(world.name().name() + "Goal" + width, variables, facts, path.getFirst(), path.getLast(),
                world.name().family().equals("relation-function")));
        }
        var context = new ArrayList<>(world.basis());
        context.addAll(world.bank());
        context.addAll(world.control());
        context.addAll(world.transferred());
        var directory = run.resolve(world.name().name() + "-comparison");
        var requests = new ArrayList<Request>();
        var declarations = new ArrayList<Declaration>();
        for (var arm : List.of("primitive", "concrete", "local", "transferred")) for (int cap : List.of(9, 32)) {
            for (var goal : goals) {
                var proof = search(world, goal, arm, cap);
                String name = goal.id() + arm + cap;
                requests.add(new Request(goal, arm, cap, proof, name));
                if (proof.expression() != null) declarations.add(thm(name, signature(world.name().carrier(),
                    world.name().relation(), goal.variables(), goal.hypotheses(), goal.mapped() ? world.mapper() : "",
                    goal.from(), goal.to()), bind(goal.variables(), goal.hypotheses()) + proof.expression()));
            }
        }
        var checked = check(verifier, directory, context, declarations);
        for (var request : requests) {
            var found = checked.roots().get("Genesis." + request.declaration());
            var proof = request.proof();
            var dependencies = found == null ? List.<String>of() : found.dependencies();
            var allowed = new java.util.HashSet<>(world.basis().stream().map(Declaration::name).toList());
            switch (request.arm()) {
                case "concrete" -> world.bank().forEach(x -> allowed.add(x.name()));
                case "local" -> world.control().forEach(x -> allowed.add(x.name()));
                case "transferred" -> world.transferred().forEach(x -> allowed.add(x.name()));
            }
            var library = context.stream().map(Declaration::name).toList();
            if (dependencies.stream().anyMatch(x -> library.contains(x) && !allowed.contains(x)))
                throw new IllegalStateException("Knowledge arm escaped its declaration allowlist: " + request.declaration());
            result.add(new Trial(request.goal().id(), world.name().name(), request.arm(), request.cap(), proof.work(), proof.expanded(),
                found == null ? "BUDGET_CENSORED" : found.status().name(), found != null && proof.invoked(), dependencies,
                "multiverse/" + directory.getFileName() + "/Candidate.lean", checked.batch().sourceSha256()));
        }
        return result;
    }

    private static Proof search(World world, Goal goal, String arm, int cap) {
        var links = new TreeMap<String,List<Edge>>();
        for (var fact : goal.hypotheses()) links.computeIfAbsent(fact.left(), ignored -> new ArrayList<>()).add(fact);
        var path = new ArrayList<Edge>();
        String cursor = goal.from();
        int cost = arm.equals("concrete") ? 1 : 0;
        String element = con(world.name().carrier(), 0);
        if (arm.equals("concrete") && !goal.mapped() && goal.from().equals(element) && goal.to().equals(element))
            return new Proof(world.name().name() + "Concrete", cost, 0, true);
        while (!cursor.equals(goal.to())) {
            if (cost == cap) return new Proof(null, cost, 0, false);
            var adjacency = links.getOrDefault(cursor, List.of());
            if (adjacency.size() != 1 || path.size() > goal.variables().size()) throw new IllegalStateException("Invalid path");
            var edge = adjacency.getFirst();
            path.add(edge);
            cursor = edge.right();
            cost++;
        }
        int expanded = path.size() - 1 + (goal.mapped() ? 1 : 0);
        String id = world.name().name();
        boolean use = arm.equals("transferred") && path.size() >= world.width();
        if (use) {
            int charge = path.size() - world.width() + 1;
            if (cost + charge > cap) return new Proof(null, cap, 0, false);
            // Compress the suffix into the last edge of the abstract argument.
            var group = new ArrayList<>(path.subList(0, world.width() - 1));
            var suffix = path.subList(world.width() - 1, path.size());
            group.add(emit(balanced(suffix.size()), suffix, world.step()));
            cost += suffix.size();
            var args = new ArrayList<String>();
            args.add(group.getFirst().left());
            group.forEach(e -> args.add(e.right()));
            group.forEach(e -> args.add("(" + e.proof() + ")"));
            return new Proof(id + "Reuse " + String.join(" ", args), cost, expanded, true);
        }
        if (cost + expanded > cap) return new Proof(null, cap, 0, false);
        var derived = emit(balanced(path.size()), path, arm.equals("local") ? id + "Local" : world.step());
        cost += path.size() - 1;
        if (goal.mapped()) return new Proof(id + "Preserve " + goal.from() + " " + goal.to() +
            " (" + derived.proof() + ")", cost + 1, expanded, false);
        return new Proof(derived.proof(), cost, expanded, false);
    }

    private static Declaration generic(String name, Tree tree, boolean mapped, String parent) {
        var all = vertices(tree.width());
        var edges = edges(all);
        String props = "(α : Type) (R : α → α → Prop) (join : ∀ a b c, R a b → R b c → R a c) ";
        if (mapped) props += "(f : α → α) (preserve : ∀ a b, R a b → R (f a) (f b)) ";
        String proof = emit(tree, edges, "join").proof();
        if (mapped) proof = "preserve " + all.getFirst() + " " + all.getLast() + " (" + parent +
            " α R join " + String.join(" ", all) + " " + String.join(" ", edges.stream().map(Edge::proof).toList()) + ")";
        return thm(name, "∀ " + props + signature("α", "R", all, edges, mapped ? "f" : "", all.getFirst(), all.getLast()).substring(2),
            "fun α R join " + (mapped ? "f preserve " : "") + bind(all, edges).substring(4) + proof);
    }

    private static Declaration specialize(String id, String type, Tree tree, Declaration template, boolean mapped) {
        var all = vertices(tree.width());
        var path = edges(all);
        return thm(id + "Reuse", signature(type, id + "Rel", all, path, mapped ? id + "Map" : "", all.getFirst(), all.getLast()),
            template.name() + " " + type + " " + id + "Rel " + id + "Step" +
                (mapped ? " " + id + "Map " + id + "Preserve" : ""));
    }

    private static Declaration local(String id, String type) {
        return thm(id + "Local", "∀ a b c : " + type + ", " + id + "Rel a b → " + id + "Rel b c → " + id + "Rel a c", id + "Step");
    }

    private static Declaration ground(String id, String type) {
        return thm(id + "Concrete", id + "Rel " + con(type, 0) + " " + con(type, 0), "rfl");
    }

    private static String signature(String type, String relation, List<String> vars, List<Edge> hypotheses,
                                    String map, String a, String b) {
        return "∀ (" + String.join(" ", vars) + " : " + type + "), " +
            String.join(" ", hypotheses.stream().map(h -> relation + " " + h.left() + " " + h.right() + " →").toList()) +
            " " + relation + " " + (map.isEmpty() ? a + " " + b : "(" + map + " " + a + ") (" + map + " " + b + ")");
    }

    private static String bind(List<String> variables, List<Edge> hypotheses) {
        return "fun " + String.join(" ", variables) + " " + String.join(" ", hypotheses.stream().map(Edge::proof).toList()) + " => ";
    }

    private static Declaration step(String id, String carrier, String proof) {
        String r = id + "Rel";
        return thm(id + "Step", "∀ a b c : " + carrier + ", " + r + " a b → " + r + " b c → " + r + " a c", proof);
    }

    private static Declaration predicate(String name, String type, boolean[][] table) {
        return def(name, type + " → " + type + " → Prop",
            finiteFunction(type, 2, v -> "Prop", ix -> table[ix[0]][ix[1]] ? "(U.z = U.z)" : EMPTY));
    }

    private static String finiteFunction(String type, int arity, Function<List<String>,String> goal,
                                         Function<int[],String> body) {
        return recurse(type, arity, new int[0], goal, body);
    }

    private static String recurse(String type, int arity, int[] fixed, Function<List<String>,String> goal,
                                  Function<int[],String> body) {
        if (fixed.length == arity) return body.apply(fixed);
        int index = fixed.length;
        var names = new ArrayList<String>();
        for (int i = 0; i < arity; i++) names.add(i < index ? con(type, fixed[i]) : "a" + i);
        String variable = names.get(index);
        var rest = names.subList(index + 1, arity);
        String motive = rest.isEmpty() ? goal.apply(names) : "∀ " + String.join(" ", rest) + " : " + type + ", " + goal.apply(names);
        var text = new StringBuilder("fun ").append(variable).append(" => ").append(type).append(".rec (motive := fun ")
            .append(variable).append(" => ").append(motive).append(")");
        for (int point = 0; point < CARRIER; point++) {
            int[] next = Arrays.copyOf(fixed, index + 1);
            next[index] = point;
            text.append(" (").append(recurse(type, arity, next, goal, body)).append(")");
        }
        return text.append(" ").append(variable).toString();
    }

    private static Edge emit(Tree plan, List<Edge> edges, String step) {
        if (plan.atomic()) return edges.getFirst();
        var a = emit(plan.left(), edges.subList(0, plan.left().width()), step);
        var b = emit(plan.right(), edges.subList(plan.left().width(), edges.size()), step);
        return new Edge(a.left(), b.right(), step + " " + a.left() + " " + a.right() + " " + b.right() +
            " (" + a.proof() + ") (" + b.proof() + ")");
    }

    private static Tree balanced(int width) {
        return width == 1 ? Tree.leaf() : new Tree(balanced(width / 2), balanced(width - width / 2));
    }

    private static Tree randomTree(int width, Random rng) {
        if (width == 1) return Tree.leaf();
        int left = 1 + rng.nextInt(width - 1);
        return new Tree(randomTree(left, rng), randomTree(width - left, rng));
    }

    private static List<String> vertices(int edges) { return IntStream.rangeClosed(0, edges).mapToObj(i -> "x" + i).toList(); }
    private static List<Edge> edges(List<String> path) {
        return IntStream.range(0, path.size() - 1).mapToObj(i -> new Edge(path.get(i), path.get(i + 1), "h" + i)).toList();
    }

    private static Declaration data(String symbol) {
        return new Declaration("Genesis." + symbol, "inductive", "inductive " + symbol + " : Type where\n | q0 | q1 | q2", null);
    }

    private static String con(String carrier, int c) { return carrier + ".q" + c; }
    private static String successors(String a, int n) { return n == 0 ? a : "U.s (" + successors(a, n - 1) + ")"; }
    private static Declaration def(String name, String type, String body) { return declare("definition", "noncomputable def", name, type, body); }
    private static Declaration thm(String name, String type, String body) { return declare("theorem", "theorem", name, type, body); }

    private static Declaration declare(String kind, String keyword, String name, String type, String body) {
        return new Declaration("Genesis." + name, kind, keyword + " " + name + " : " + type + " := " + body, null);
    }

    private static LeanVerifier.Checked check(LeanVerifier verifier, Path directory, List<Declaration> context,
                                               List<Declaration> candidates) throws Exception {
        return Native015.check(verifier, directory, context, candidates, 90_000);
    }

    private Multiverse015() {}
}
