package genesis;

import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.Typed.*;

/** Resumable research projects over typed Genesis goals and independently checked local memory. */
public final class Lab017 {
    static final String REGISTRATION = "b1408c08e7f659ebe7d2653faffdec270dff2fab3a1bd5030e1946958e5a3024";
    static final List<String> MODES = List.of("symbolic", "neural", "exploration", "directed", "memory");
    record Budget(int rounds, int inspections, int candidates, int searchMillis, int nativeMillis) {
        Budget {
            if (rounds < 1 || rounds > 16 || inspections < 1 || inspections > 25_000 || candidates < 1 || candidates > 1024 ||
                searchMillis < 1 || searchMillis > 30_000 || nativeMillis < 1000 || nativeMillis > 90_000)
                throw new IllegalArgumentException("Research budget outside registered local limits");
        }
    }
    record Request(String words, String environment, List<Integer> profile, Budget budget, String mode, long seed) {}
    record Project(String id, Request request, Factory013.Basis basis, Holes017.Goal goal) {}
    record Entry(int id, String key, String origin, String originStatement, Proposition proposition, Certificate proof, String source,
                 String digest, LeanVerifier.Decision audit) {}
    record Event(int round, String origin, String status, String obstacle, List<Proposition> subgoals,
                 List<Holes017.Proposal> proposals, int inspections, int modelCalls, long searchNanos, long nativeNanos,
                 List<Integer> admitted, List<Integer> used, List<String> rewardEvidence, String certificate, String digest) {}

    static void registration() throws Exception {
        Study017.registration();
        Factory012.check(Path.of("V017_GOAL_DISCOVERY_PROTOCOL.md"), REGISTRATION);
    }

    public static String submit(Path home, Request request) throws Exception {
        registration();
        var profile = List.copyOf(request.profile());
        if (!MODES.contains(request.mode()) || request.words().length() > 3500 || request.words().isBlank())
            throw new IllegalArgumentException("Unsupported goal or strategy");
        Factory013.Basis basis;
        if (request.environment().equals("observers")) {
            if (profile.size() != 4 || profile.stream().anyMatch(i -> i < 0 || i > 9) || profile.get(1) == 0)
                throw new IllegalArgumentException("Use four bounded observer parameters with positive stride");
            basis = Holes017.world(profile);
        } else {
            if (!List.of("fold", "mixed").contains(request.environment()) || profile.size() != 1 || profile.getFirst() < 0 ||
                profile.getFirst() >= (request.environment().equals("fold") ? 48 : 64))
                throw new IllegalArgumentException("Use a registered fold or mixed world number");
            basis = Factory013.basis(request.environment(), profile.getFirst());
        }
        var alphabet = List.of(request.words().strip().split("\\s+"));
        var scope = new Scope(basis.declarations());
        var reader = new Reader(alphabet, scope.typed);
        Proposition theorem = reader.formula(0);
        if (reader.index != alphabet.size()) throw new IllegalArgumentException("Trailing tokens after proposition");
        scope.validate(theorem, List.of(), 0);
        var prompt = Words012.context(basis.environment(), basis.profile(), theorem);
        if (prompt.size() > 158 || prompt.stream().anyMatch(word -> !Holes017.WORDS.contains(word)))
            throw new IllegalArgumentException("The supported model context would exceed the registered vocabulary or length");
        String id = Experiment.digest(basis.fingerprint() + "/" + Factory012.canonical(theorem) + "/" +
            JsonFiles.JSON.writeValueAsString(request)).substring(0, 24);
        var directory = Files.createDirectories(job(home, id));
        var goal = new Holes017.Goal(id, "submitted", "research", basis.profile(), theorem, prompt, true);
        var target = directory.resolve("project.json");
        var project = new Project(id, request, basis, goal);
        if (!Files.exists(target)) Storage015.commit(target,project);
        else if (!JsonFiles.JSON.readValue(target.toFile(),Project.class).equals(project))
            throw new IllegalStateException("Committed research project changed");
        return id;
    }

    static Path job(Path home, String id) {
        if (!id.matches("[0-9a-f]{24}")) throw new IllegalArgumentException("Invalid project identifier");
        return home.resolve("projects").resolve(id);
    }

    public static void pause(Path home, String id, boolean paused) throws Exception {
        var folder = job(home, id);
        if (!Files.isRegularFile(folder.resolve("project.json"))) throw new IllegalArgumentException("Unknown project");
        Storage015.commit(folder.resolve("control.json"), Map.of("paused", paused));
    }

    public static List<Event> events(Path home, String id) throws Exception {
        var directory = job(home, id);
        var list = new ArrayList<Event>();
        for (int i = 0; Files.exists(directory.resolve("round-" + i + ".json")); i++)
            list.add(JsonFiles.JSON.readValue(directory.resolve("round-" + i + ".json").toFile(), Event.class));
        return List.copyOf(list);
    }

    public static Event advance(Path home, String id, Function<int[],float[]> model) throws Exception {
        registration();
        var directory = job(home, id);
        try (var channel = FileChannel.open(directory.resolve("research.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock == null) throw new IllegalStateException("Project is already running");
            var spec = JsonFiles.JSON.readValue(directory.resolve("project.json").toFile(), Project.class);
            var prior = events(home, id);
            var control = directory.resolve("control.json");
            if (Files.exists(control) && Study017.read(control).required("paused").asBoolean()) return null;
            if (prior.size() >= spec.request().budget().rounds() || !prior.isEmpty() && prior.getLast().status().equals("VERIFIED"))
                return prior.isEmpty() ? null : prior.getLast();
            return round(home, directory, spec, prior, model);
        }
    }

    private static Event round(Path home, Path directory, Project project, List<Event> history,
                               Function<int[],float[]> model) throws Exception {
        var spec = project.request();
        var goal = project.goal();
        var budget = spec.budget();
        var basis = project.basis();
        int slot = history.size();
        var docket = Files.createDirectories(directory.resolve("native-" + slot));
        var opened = Holes017.open(goal.proposition());
        var subgoals = new ArrayList<Proposition>();
        goals(opened.residual(), subgoals);
        String obstacle = opened.holes().isEmpty() ? "unresolved deduction" : "missing typed construction";
        var context = new Context(basis.declarations());
        long start = System.nanoTime();
        var partial = new ArrayList<Holes017.Part>();
        var candidates = new ArrayList<Holes017.Proposal>();
        var index = load(home, basis);
        var body = (Certificate)null;
        int inspections = 0, calls = 0;
        var used = new HashSet<Integer>();
        var tokens = new ArrayList<String>();
        if (slot > 0) tokens.add("N" + Math.min(8, slot));
        if (!index.isEmpty() && spec.mode().equals("memory")) tokens.add("N" + Math.min(8, index.size()));
        if (history.stream().anyMatch(e -> e.status().equals("RESOURCE_CENSORED"))) tokens.add("N8");
        if (!Files.exists(home.resolve("freeze-memory.json"))) {
            if (!history.isEmpty() && !history.getLast().proposals().isEmpty()) {
                var previous = history.getLast().proposals().getLast();
                tokens.add("CTX");
                tokens.addAll(Holes017.encode(previous.terms()).stream().limit(10).toList());
            }
            if (spec.mode().equals("memory") && !index.isEmpty()) {
                var words = Words012.context(basis.environment(),basis.profile(),index.getLast().proposition());
                int begin = words.indexOf("CTX");
                tokens.addAll(words.subList(begin,Math.min(words.size()-1,begin+13)));
            }
        }
        if (spec.mode().equals("memory")) {
            var meter = new Holes017.Meter(Math.max(1, budget.inspections() / 4), budget.candidates(), budget.searchMillis() / 4 + 1);
            body = recall(goal.proposition(), List.of(), index, Factory012.canonical(goal.proposition()), used, meter);
            inspections += meter.work;
        }
        if (body == null && spec.mode().equals("symbolic")) {
            var solved = Symbolic013.compare(basis, goal.proposition(), budget.inspections(), budget.searchMillis(), true);
            body = solved.proof();
            inspections += solved.work();
        } else if (body == null && spec.mode().equals("neural") && model != null && budget.inspections() >= 2600 && !spec.environment().equals("observers")) {
            var solved = Interactive013.prove(basis, goal.proposition(), goal.context(), Interactive013.Mode.WIDTH_LIMITED, model,
                spec.seed() + slot, budget.searchMillis());
            body = solved.proof();
            inspections += solved.inspections();
            calls += solved.calls();
        } else if (body == null && inspections < budget.inspections()) {
            String method = switch (spec.mode()) {
                case "exploration" -> "random";
                case "neural" -> "frozen";
                default -> model == null ? "optimized" : "hybrid";
            };
            long remaining = Math.max(1, budget.searchMillis() - (System.nanoTime() - start) / 1_000_000L);
            if (opened.holes().isEmpty()) {
                var meter = new Holes017.Meter(Math.max(1, budget.inspections() - inspections), budget.candidates(), remaining);
                body = Holes017.close(goal, List.of(), context, partial, meter);
                if (body == null && (spec.mode().equals("directed") || spec.mode().equals("memory"))) {
                    var plan = Plans017.construct(goal,basis,tokens,model,meter);
                    body = plan.certificate();
                    partial.addAll(plan.intermediate());
                    candidates.addAll(plan.proposals());
                }
                inspections += meter.work;
                calls += meter.calls;
            } else {
                var search = Holes017.solve(goal, basis, method, tokens, model, null, Math.max(1, budget.inspections() - inspections),
                    budget.candidates(), remaining, spec.seed() + slot);
                body = search.proof();
                inspections += search.meter().work;
                calls += search.meter().calls;
                partial.addAll(search.partial());
                candidates.addAll(search.meter().proposals);
            }
        }
        var verifier = ObservationStudy.verifier();
        long searchNanos = System.nanoTime() - start;
        List<Entry> added = List.of();
        String certificate = "", digest = "";
        long verifyNanos = 0;
        var reward = new ArrayList<String>();
        if (body == null) used.clear();
        if (body != null) {
            var foundations = nativeBasis(basis);
            for (var entry : index) if (used.contains(entry.id())) {
                Factory012.check(home.resolve(entry.source()), entry.digest());
                foundations.add(Holes017.nativeDeclaration(entry.id(), entry.proposition(), entry.proof()));
            }
            var declaration = Holes017.nativeDeclaration(1_714_000, goal.proposition(), body);
            var checked = Native015.check(verifier, docket.resolve("target"), foundations, List.of(declaration), budget.nativeMillis());
            var receipt = checked.roots().get(declaration.name());
            Holes017.require(receipt);
            for (int dependency : used) if (!receipt.dependencies().contains("Genesis.c" + dependency))
                throw new IllegalStateException("Reported memory fact is absent from final proof");
            certificate = home.relativize(docket.resolve("target/Candidate.lean")).toString();
            digest = checked.batch().sourceSha256();
            verifyNanos += checked.batch().verifierNanos();
            reward.add("complete independently verified proof");
            if (!used.isEmpty()) reward.add("memory fact in audited proof dependencies");
        } else if (!partial.isEmpty() && !spec.mode().equals("symbolic") && !spec.mode().equals("neural") &&
                   !Files.exists(home.resolve("freeze-memory.json"))) {
            long verifyStart = System.nanoTime();
            added = admit(home, basis, verifier, project.id(), Factory012.canonical(goal.proposition()), partial, budget.nativeMillis());
            verifyNanos += System.nanoTime() - verifyStart;
            if (!added.isEmpty()) reward.add("independently verified scoped subgoal");
        }
        if (reward.isEmpty()) reward.add("unresolved under registered work");
        var event = new Event(slot, project.id(), body != null ? "VERIFIED" : inspections >= budget.inspections() ?
            "RESOURCE_CENSORED" : "UNRESOLVED", obstacle, subgoals, candidates, inspections, calls,
            searchNanos, verifyNanos, added.stream().map(Entry::id).toList(),
            used.stream().sorted().toList(), reward, certificate, digest);
        Storage015.commit(directory.resolve("round-" + slot + ".json"), event);
        return event;
    }

    private static void goals(Proposition target, List<Proposition> result) {
        if (target instanceof Both b) { goals(b.left(),result); goals(b.right(),result); } else result.add(target);
    }

    private static Certificate recall(Proposition goal, List<Integer> sorts, List<Entry> entries, String target,
                                      java.util.Set<Integer> used, Holes017.Meter meter) {
        if (!meter.tick()) return null;
        for (var fact : entries) {
            if (!meter.tick()) return null;
            if (fact.originStatement().equals(target)) continue;
            Proposition candidate = fact.proposition();
            Certificate proof = Certificate.step(Rule.VERIFIED, fact.id(),0,0);
            for (int i = 0; i < sorts.size() && candidate instanceof All all && all.sort() == sorts.get(i); i++) {
                var variable = new Variable(i);
                candidate = all.body();
                proof = new Certificate(Rule.INSTANTIATE,0,0,0,List.of(variable),null,List.of(proof));
            }
            if (candidate.equals(goal)) { used.add(fact.id()); return proof; }
        }
        if (goal instanceof All all) {
            var next = recall(all.body(), extend(sorts,all.sort()), entries, target, used, meter);
            return next == null ? null : Certificate.step(Rule.FORALL,sorts.size(),0,0,next);
        }
        if (goal instanceof Both both) {
            var before = new HashSet<>(used);
            var first = recall(both.left(), sorts, entries, target, used, meter);
            var second = recall(both.right(), sorts, entries, target, used, meter);
            if (first != null && second != null) return Certificate.step(Rule.CONJUNCTION,0,0,0,first,second);
            used.retainAll(before);
        }
        return null;
    }

    static List<Entry> load(Path home, Factory013.Basis basis) throws Exception {
        var path = home.resolve("memory").resolve(basis.fingerprint()).resolve("ledger.json");
        if (!Files.exists(path)) return List.of();
        var list = List.of(JsonFiles.JSON.readValue(path.toFile(), Entry[].class));
        var verified = new HashSet<String>();
        for (var row : list) {
            Holes017.require(row.audit());
            if (verified.add(row.source())) Factory012.check(home.resolve(row.source()), row.digest());
        }
        return list;
    }

    private static List<Entry> admit(Path home, Factory013.Basis basis, LeanVerifier verifier, String origin, String originStatement,
                                     List<Holes017.Part> candidates, int millis) throws Exception {
        var folder = Files.createDirectories(home.resolve("memory").resolve(basis.fingerprint()));
        try (var channel = FileChannel.open(folder.resolve("memory.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             var lock = channel.tryLock()) {
            if (lock == null) return List.of();
            var old = new ArrayList<>(load(home, basis));
            if (old.size() >= 512) return List.of();
            var names = new HashSet<String>();
            old.forEach(x -> names.add(x.key()));
            var accepted = new ArrayList<Holes017.Part>();
            for (var candidate : candidates) {
                String key = Factory012.canonical(candidate.proposition());
                try {
                    new Scope(basis.declarations()).validate(candidate.proposition(), List.of(), 0);
                    if (names.add(key)) accepted.add(candidate);
                } catch (IllegalArgumentException | IndexOutOfBoundsException ignored) {
                    // Scoped proof fragments may remain unexportable.
                }
                if (accepted.size() >= 8 || old.size() + accepted.size() >= 512) break;
            }
            if (accepted.isEmpty()) return List.of();
            var nativeProofs = new ArrayList<LeanVerifier.Declaration>();
            for (int i = 0; i < accepted.size(); i++) {
                var p = accepted.get(i);
                nativeProofs.add(Holes017.nativeDeclaration(1_715_000 + old.size() + i, p.proposition(), p.proof()));
            }
            var docket = Files.createTempDirectory(folder, "acquired-").resolve("native");
            var checked = Native015.check(verifier, docket, nativeBasis(basis), nativeProofs, millis);
            var admissions = new ArrayList<Entry>();
            for (int i = 0; i < accepted.size(); i++) {
                var p = accepted.get(i);
                var audit = checked.roots().get(nativeProofs.get(i).name());
                Holes017.require(audit);
                if (audit.dependencies().stream().anyMatch(n -> n.startsWith("Genesis.c1714") || n.startsWith("Genesis.c1715")))
                    throw new IllegalStateException("Circular or unapproved knowledge dependency");
                admissions.add(new Entry(1_715_000 + old.size() + i, Factory012.canonical(p.proposition()),origin,originStatement,
                    p.proposition(),p.proof(), home.relativize(docket.resolve("Candidate.lean")).toString(),
                    checked.batch().sourceSha256(), audit));
            }
            old.addAll(admissions);
            Storage015.commit(folder.resolve("ledger.json"), old);
            return admissions;
        }
    }

    private static ArrayList<LeanVerifier.Declaration> nativeBasis(Factory013.Basis basis) {
        return new ArrayList<>(basis.declarations().stream().map(p -> Factory012.lean(p,null)).toList());
    }

    private static final class Reader {
        final List<String> words;
        final Context scope;
        int index;
        Reader(List<String> words, Context scope) { this.words = words; this.scope = scope; }

        Proposition formula(int depth) {
            if (depth > 10) throw new IllegalArgumentException("Proposition nesting exceeds supported bound");
            return switch (take()) {
                case "EQ" -> new Atom(new Equality(term(0),term(0)));
                case "AND" -> new Both(formula(depth+1), formula(depth+1));
                case "IMP" -> new Implies(formula(depth+1),formula(depth+1));
                case "ALL_U" -> new All(U,formula(depth+1));
                case "ALL_T" -> new All(Holes017.T,formula(depth+1));
                case "SOME_U" -> new Some(U,formula(depth+1));
                case "SOME_T" -> new Some(Holes017.T,formula(depth+1));
                case "REL" -> new Constructive.Relation(Mixed012.PREDICATE,List.of(term(0),term(0)));
                default -> throw new IllegalArgumentException("Expected a Genesis proposition token at " + index);
            };
        }

        Term term(int depth) {
            if (depth > 32) throw new IllegalArgumentException("Term exceeds supported nesting");
            String word = take();
            if (word.matches("V[0-7]")) return new Variable(word.charAt(1)-'0');
            if (word.matches("[UT][0-1]")) {
                int sort = word.charAt(0) == 'U' ? U : Holes017.T;
                int count = word.charAt(1)-'0';
                var constructors = scope.data.get(sort);
                if (constructors == null) throw new IllegalArgumentException("Constructor outside declared world");
                return new Constructor(sort,count,args(constructors.get(count).size(),depth));
            }
            if (word.matches("(MF[0-2]|FF[0-1])")) {
                int id = (word.startsWith("MF") ? Holes017.F0 : 901000) + word.charAt(2)-'0';
                var type = scope.operations.get(id);
                if (type == null) throw new IllegalArgumentException("Operation outside declared world");
                return new Apply(id,args(type.inputs().size(),depth));
            }
            throw new IllegalArgumentException("Expected typed term at " + index);
        }

        private List<Term> args(int count, int depth) {
            var result = new ArrayList<Term>();
            for (int i = 0; i < count; i++) result.add(term(depth + 1));
            return List.copyOf(result);
        }

        private String take() {
            if (index >= words.size()) throw new IllegalArgumentException("Incomplete formal goal");
            return words.get(index++);
        }
    }

    private Lab017() {}
}
