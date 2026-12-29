package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Function;

import static genesis.Constructive.*;
import static genesis.Grounded011.equality;
import static genesis.Grounded011.witness;
import static genesis.ProofProgram09.atom;
import static genesis.ProofProgram09.normalize;
import static genesis.ProofProgram09.succ;
import static genesis.ProofProgram09.zero;
import static genesis.Typed.*;

/** Scope-safe mathematical infilling and audited construction comparisons. */
public final class Holes017 {
    static final int T = Mixed012.TYPE;
    static final int F0 = Mixed012.UNARY;
    static final int F1 = Mixed012.BINARY;
    static final int F2 = Mixed012.TERNARY;
    static final List<String> WORDS = Words012.vocabulary();
    static final List<String> ARMS = List.of("optimized", "enumeration", "random", "frozen", "trained", "hybrid", "oracle", "oracle-extended");
    record Goal(String id, String lineage, String kind, List<Integer> profile, Proposition proposition, List<String> context,
                boolean unplanted) {}
    record Teacher(Goal goal, List<Term> term, List<String> tokens, String source, String digest) {}
    record Part(Proposition proposition, Certificate proof) {}
    record Outcome(String id, String lineage, String kind, String arm, boolean unplanted, String status, int calls, int work,
                   int attempts, long elapsedNanos, List<Term> candidate, boolean exposed, String source, String digest,
                   long verificationNanos, List<Proposition> intermediate, List<Proposal> proposals) {}
    record Proposal(List<Term> terms, List<Proposition> solved, boolean complete) {}
    record Open(List<Integer> locals, List<Integer> holes, List<Proposition> hypotheses, Proposition residual) {}
    record Prefix(List<String> words, List<Integer> todo, double score) {}
    record Op(String word, List<Integer> inputs) {}
    record Attempt(Certificate proof, List<Term> terms, List<Part> partial, Meter meter, long wall) {}

    static final class Meter {
        final long until;
        final int cap, candidateCap;
        int work, calls, candidates;
        boolean exhausted;
        final ArrayList<Proposal> proposals = new ArrayList<>();
        Meter(int cap, int alternatives, long millis) {
            this.cap = cap; candidateCap = alternatives; until = System.nanoTime() + millis * 1_000_000L;
        }
        boolean tick() {
            if (work >= cap || System.nanoTime() >= until) { exhausted = true; return false; }
            work++; return true;
        }
        boolean attempt() {
            if (candidates >= candidateCap) { exhausted = true; return false; }
            if (!tick()) return false;
            candidates++; return true;
        }
    }

    static Factory013.Basis world(List<Integer> profile) {
        int base = profile.get(0), stride = profile.get(1), head = profile.get(2), tail = profile.get(3);
        var declarations = new ArrayList<Concept.Proposal>();
        var fields = List.of(List.of(U), List.of(SELF, U));
        var rec = List.of(List.of(U), List.of(T, U));
        declarations.add(new Concept.Proposal(T, new Data(fields), List.of()));
        declarations.add(new Concept.Proposal(F0, new Operation(List.of(T), U, rec,
            List.of(wrap(new Variable(1), head), new Variable(3)), null), List.of()));
        declarations.add(new Concept.Proposal(F1, new Operation(List.of(T), U, rec,
            List.of(wrap(new Variable(1), tail), wrap(new Variable(2), tail)), null), List.of()));
        declarations.add(new Concept.Proposal(F2, new Operation(List.of(T), U, rec,
            List.of(wrap(zero(), base), wrap(new Variable(3), stride)), null), List.of()));
        return new Factory013.Basis(declarations, profile, "mixed", Experiment.digest(profile.toString()));
    }

    public static void main(String[] args) throws Exception {
        Study017.registration();
        var root = Path.of(args[0]).toRealPath();
        if (args.length == 1) prepare(root);
        else assess(root, args[1], args[2], null);
    }

    static void prepare(Path run) throws Exception {
        var path = Files.createDirectories(run.resolve("holes"));
        if (Files.exists(path.resolve("registration.json"))) return;
        var verifier = ObservationStudy.verifier();
        var taken = new HashSet<List<Integer>>();
        var scopes = new HashSet<String>();
        var hashes = new TreeMap<String,String>();
        for (String part : List.of("train", "validate", "evaluate", "unplanted")) {
            int sites = part.equals("train") ? 24 : part.equals("evaluate") ? 16 : 8;
            int units = part.equals("train") ? 24 : part.equals("validate") ? 6 : part.equals("unplanted") ? 3 : 6;
            long seed = switch (part) { case "train" -> 171103; case "validate" -> 171207; case "evaluate" -> 171309; default -> 171409; };
            var rng = new Random(seed);
            var goals = new ArrayList<Goal>();
            var teachers = new ArrayList<Teacher>();
            for (int site = 0; site < sites; site++) {
                String lineage = part + "-" + site;
                List<Integer> profile;
                do profile = List.of(rng.nextInt(7), 1 + rng.nextInt(4), rng.nextInt(6), rng.nextInt(6));
                while (!taken.add(profile));
                var basis = world(profile);
                var worker = Files.createDirectories(path.resolve(lineage));
                var context = new Context(basis.declarations());
                var candidates = new ArrayList<Goal>();
                var objects = new ArrayList<List<Term>>();
                var declarations = new ArrayList<LeanVerifier.Declaration>();
                for (int draw = 0; draw < 4096 && candidates.size() < units; draw++) {
                    int slot = candidates.size();
                    int holes = slot % 3 == 2 ? 2 : 1;
                    String kind = holes == 2 ? "two-stage" : slot % 3 == 0 ? "recursive-depth" : "cross-carrier";
                    boolean unplanted = part.equals("unplanted");
                    var teacher = new ArrayList<Term>();
                    if (!unplanted) for (int i = 0; i < holes; i++) teacher.add(tree(rng, 1 + rng.nextInt(slot % 3 == 1 ? 2 : 4)));
                    var prob = sample(context, rng, holes, kind, teacher);
                    String raw = profile + "/" + Factory012.canonical(prob);
                    if (!scopes.add(raw)) continue;
                    new Scope(basis.declarations()).validate(prob, List.of(), 0);
                    var prompt = Words012.context("mixed", profile, prob);
                    if (prompt.size() + (teacher.isEmpty() ? 32 : encode(teacher).size()) + 6 >= Words012.LIMIT) continue;
                    var task = new Goal(Experiment.digest(lineage + raw), lineage, kind, profile, prob, prompt, unplanted);
                    if (!unplanted) {
                        var result = close(task, teacher, context, new ArrayList<>(), new Meter(2600, 128, 1800));
                        if (result == null || teacher.stream().anyMatch(t -> mentioned(task.proposition(), t))) continue;
                        declarations.add(nativeDeclaration(1_711_000 + slot, task.proposition(), result));
                    }
                    candidates.add(task);
                    objects.add(List.copyOf(teacher));
                }
                if (candidates.size() != units) throw new IllegalStateException("Construction cohort exhausted " + lineage);
                if (!declarations.isEmpty()) {
                    var docket = worker.resolve("teacher-only");
                    var checked = Native015.check(verifier, docket, basis.declarations().stream().map(p -> Factory012.lean(p, null)).toList(),
                        declarations, 90_000);
                    for (int j = 0; j < candidates.size(); j++) {
                        require(checked.roots().get(declarations.get(j).name()));
                        teachers.add(new Teacher(candidates.get(j), objects.get(j), encode(objects.get(j)),
                            run.relativize(docket.resolve("Candidate.lean")).toString(), checked.batch().sourceSha256()));
                    }
                }
                goals.addAll(candidates);
            }
            var prompts = path.resolve(part + "-goals.json");
            Study017.commitOrCompare(prompts, goals);
            hashes.put(part + "Goals", Curriculum.sha(prompts));
            if (!teachers.isEmpty()) {
                var objects = path.resolve(part + "-teacher.json");
                Study017.commitOrCompare(objects, teachers);
                hashes.put(part + "Teachers", Curriculum.sha(objects));
            }
        }
        Study017.commitOrCompare(path.resolve("registration.json"), Map.of("protocol", Study017.PROTOCOL, "cohorts", hashes));
    }

    static Proposition sample(Context context, Random rng, int holes, String kind, List<Term> teacher) {
        var equations = new ArrayList<Proposition>();
        for (int i = 0; i < holes; i++) {
            var v = new Variable(3 + i);
            var roles = new ArrayList<>(kind.equals("cross-carrier") ? List.of(F0, F1) : List.of(F0, F1, F2));
            Collections.shuffle(roles, rng);
            for (int observation : roles) {
                var lhs = observed(observation, v);
                Term rhs = teacher.isEmpty() ? wrap(new Variable(rng.nextInt(3)), rng.nextInt(6)) :
                    normalize(context, observed(observation, teacher.get(i)), 32);
                if (teacher.isEmpty() && observation == F2) rhs = wrap(zero(), rng.nextInt(19));
                equations.add(rng.nextBoolean() ? atom(lhs, rhs) : atom(rhs, lhs));
            }
        }
        Collections.shuffle(equations, rng);
        Proposition body = equations.removeLast();
        while (!equations.isEmpty()) body = new Both(equations.removeLast(), body);
        for (int i = 0; i < holes; i++) body = new Some(T, body);
        return Constructive.close(List.of(U,U,U), body);
    }

    static Term tree(Random rng, int depth) {
        Term result = new Constructor(T, 0, List.of(wrap(new Variable(rng.nextInt(3)), rng.nextInt(3))));
        for (int i = 0; i < depth; i++) result = new Constructor(T, 1,
            List.of(result, wrap(new Variable(rng.nextInt(3)), rng.nextInt(3))));
        return result;
    }

    private static Term observed(int op, Term t) { return new Apply(op, List.of(t)); }
    static Term wrap(Term base, int count) {
        for (int i = 0; i < count; i++) base = succ(base);
        return base;
    }

    private static boolean mentioned(Proposition p, Term term) {
        return switch (p) {
            case Atom a -> contains(a.equality().left(), term) || contains(a.equality().right(), term);
            case Constructive.Relation r -> r.arguments().stream().anyMatch(t -> contains(t, term));
            case Some s -> mentioned(s.body(), term);
            case All a -> mentioned(a.body(), term);
            case Both b -> mentioned(b.left(), term) || mentioned(b.right(), term);
            case Implies i -> mentioned(i.premise(), term) || mentioned(i.conclusion(), term);
        };
    }

    private static boolean contains(Term expr, Term term) {
        return expr.equals(term) || children(expr).stream().anyMatch(t -> contains(t, term));
    }

    static Open open(Proposition goal) {
        var sorts = new ArrayList<Integer>();
        var premises = new ArrayList<Proposition>();
        var wants = new ArrayList<Integer>();
        while (goal instanceof All a) { sorts.add(a.sort()); goal = a.body(); }
        while (goal instanceof Implies i) { premises.add(i.premise()); goal = i.conclusion(); }
        while (goal instanceof Some q) { wants.add(q.sort()); goal = q.body(); }
        return new Open(sorts, wants, premises, goal);
    }

    static Certificate close(Goal task, List<Term> terms, Context context, List<Part> partial, Meter meter) {
        var opened = open(task.proposition());
        if (terms.size() != opened.holes().size()) return null;
        Proposition p = task.proposition();
        while (p instanceof All a) p = a.body();
        while (p instanceof Implies i) p = i.conclusion();
        try {
            for (int i = 0; i < terms.size(); i++) {
                var s = (Some)p;
                if (context.type(terms.get(i), opened.locals()) != s.sort()) return null;
                p = instantiate(s.body(), opened.locals().size(), terms.get(i));
            }
        } catch (IllegalArgumentException | IndexOutOfBoundsException error) { return null; }
        Certificate result = discharge(p, context, opened.locals(), opened.hypotheses(), partial, meter);
        if (result == null) return null;
        for (int i = terms.size() - 1; i >= 0; i--) result = witness(terms.get(i), result);
        for (int i = opened.hypotheses().size() - 1; i >= 0; i--) result = Certificate.step(Rule.ASSUMPTION, i, 0, 0, result);
        for (int i = opened.locals().size() - 1; i >= 0; i--) result = Certificate.step(Rule.FORALL, i, 0, 0, result);
        return result;
    }

    static Certificate discharge(Proposition p, Context context, List<Integer> locals, List<Proposition> hypotheses,
                                 List<Part> partial, Meter meter) {
        if (!meter.tick()) return null;
        if (p instanceof Both both) {
            var one = discharge(both.left(), context, locals, hypotheses, partial, meter);
            var two = discharge(both.right(), context, locals, hypotheses, partial, meter);
            return one == null || two == null ? null : Certificate.step(Rule.CONJUNCTION, 0, 0, 0, one, two);
        }
        int scoped = hypotheses.indexOf(p);
        if (scoped >= 0) return Certificate.step(Rule.LOCAL, scoped, 0, 0);
        if (!(p instanceof Atom a)) return null;
        var eq = a.equality();
        try {
            if (context.type(eq.left(), locals) != context.type(eq.right(), locals) ||
                !normalize(context, eq.left(), 32).equals(normalize(context, eq.right(), 32))) return null;
        } catch (IllegalArgumentException | IndexOutOfBoundsException error) { return null; }
        var proof = equality(new Convert(eq));
        var global = proof;
        for (int i = locals.size() - 1; i >= 0; i--) global = Certificate.step(Rule.FORALL, i, 0, 0, global);
        if (!eq.left().equals(eq.right())) partial.add(new Part(Constructive.close(locals, p), global));
        return proof;
    }

    static List<String> encode(List<Term> values) {
        var words = new ArrayList<String>();
        for (var term : values) emit(term, words);
        return List.copyOf(words);
    }

    private static void emit(Term term, List<String> out) {
        out.add(switch (term) {
            case Variable v -> "V" + v.index();
            case Constructor c -> (c.sort() == U ? "U" : "T") + c.ordinal();
            case Apply f -> "MF" + (f.function() - F0);
        });
        children(term).forEach(t -> emit(t, out));
    }

    private static List<Op> options(Open open, int sort) {
        var result = new ArrayList<Op>();
        for (int i = 0; i < open.locals().size(); i++) if (open.locals().get(i) == sort) result.add(new Op("V" + i,List.of()));
        if (sort == U) result.addAll(List.of(new Op("U0", List.of()), new Op("U1", List.of(U)),
            new Op("MF0", List.of(T)), new Op("MF1", List.of(T)), new Op("MF2", List.of(T))));
        else if (sort == T) result.addAll(List.of(new Op("T0", List.of(U)), new Op("T1", List.of(T,U))));
        return result;
    }

    private static List<Integer> transition(Prefix prefix, Op op) {
        var pending = new ArrayList<>(op.inputs());
        pending.addAll(prefix.todo().subList(1, prefix.todo().size()));
        return List.copyOf(pending);
    }

    private static List<Term> decode(Open open, List<String> words) {
        var offset = new int[1];
        var result = new ArrayList<Term>();
        for (int want : open.holes()) result.add(readTerm(open, words, offset, want));
        if (offset[0] != words.size()) throw new IllegalStateException("Malformed generation");
        return result;
    }

    static List<Term> generateTerms(Goal goal, List<Integer> locals, int sort, List<String> history,
                                    Function<int[],float[]> neural, Meter meter, int limit) {
        var scope = new Open(locals,List.of(sort),List.of(),goal.proposition());
        var base = prompt(goal,history).stream().mapToInt(WORDS::indexOf).toArray();
        var open = new PriorityQueue<Prefix>(Comparator.comparingDouble(Prefix::score).reversed().thenComparing(p -> p.words().toString()));
        open.add(new Prefix(List.of(),scope.holes(),0));
        var terms = new ArrayList<Term>();
        while (!open.isEmpty() && terms.size() < limit && meter.tick()) {
            var prefix = open.remove();
            if (prefix.todo().isEmpty()) { terms.add(decode(scope,prefix.words()).getFirst()); continue; }
            if (prefix.words().size() + prefix.todo().size() > 14 || base.length + prefix.words().size() >= Words012.LIMIT) continue;
            var choices = options(scope,prefix.todo().getFirst());
            float[] logits = null;
            if (neural != null && choices.size() > 1) {
                var ids = Arrays.copyOf(base,base.length+prefix.words().size());
                for (int i = 0; i < prefix.words().size(); i++) ids[base.length+i] = WORDS.indexOf(prefix.words().get(i));
                logits = neural.apply(ids);
                meter.calls++;
            }
            double norm = 0, maximum = Double.NEGATIVE_INFINITY;
            if (logits != null) {
                for (var op : choices) maximum = Math.max(maximum,logits[WORDS.indexOf(op.word())]);
                for (var op : choices) norm += Math.exp(logits[WORDS.indexOf(op.word())]-maximum);
            }
            for (var op : choices) {
                if (!meter.tick()) break;
                var words = new ArrayList<>(prefix.words()); words.add(op.word());
                var rest = transition(prefix,op);
                double rank = logits == null ? -words.size()-rest.size() :
                    prefix.score()+logits[WORDS.indexOf(op.word())]-maximum-Math.log(norm)-.025;
                open.add(new Prefix(List.copyOf(words),rest,rank));
            }
        }
        return terms;
    }

    private static Term readTerm(Open open, List<String> words, int[] offset, int sort) {
        String literal = words.get(offset[0]++);
        var selected = options(open, sort).stream().filter(op -> op.word().equals(literal)).findFirst().orElseThrow();
        var children = new ArrayList<Term>();
        for (int next : selected.inputs()) children.add(readTerm(open, words, offset, next));
        return switch (literal.charAt(0)) {
            case 'V' -> new Variable(literal.charAt(1) - '0');
            case 'M' -> new Apply(F0 + literal.charAt(2) - '0', children);
            default -> new Constructor(sort, literal.charAt(1) - '0', children);
        };
    }

    static List<String> prompt(Goal task, List<String> history) {
        var prefix = new ArrayList<>(task.context());
        prefix.add("N9");
        prefix.addAll(history);
        return List.copyOf(prefix);
    }

    private static List<List<Term>> proposals(Goal task, Open open, Meter meter, boolean targeted) {
        var leaves = new java.util.LinkedHashSet<Term>();
        if (targeted) collect(task.proposition(), leaves);
        for (int i = 0; i < open.locals().size(); i++) if (open.locals().get(i) == U) leaves.add(new Variable(i));
        leaves.add(zero());
        var values = new ArrayList<>(leaves);
        var result = new ArrayList<List<Term>>();
        if (!open.holes().stream().allMatch(sort -> sort == T)) return result;
        if (!targeted) return result;
        var byHole = new ArrayList<List<Term>>();
        for (int hole = 0; hole < open.holes().size(); hole++) {
            var equations = new ArrayList<Equality>();
            flatten(open.residual(), equations);
            var observed = new HashMap<Integer,Term>();
            for (var equation : equations) {
                insertObservation(observed, equation.left(), equation.right(), open.locals().size() + hole);
                insertObservation(observed, equation.right(), equation.left(), open.locals().size() + hole);
            }
            var head = peel(observed.get(F0), task.profile().get(2));
            var tail = peel(observed.get(F1), task.profile().get(3));
            var depthFormula = observed.get(F2);
            var count = numeral(depthFormula);
            var depths = count < task.profile().get(0) ? List.of(1,0,2,3,4) :
                List.of((count - task.profile().get(0)) / task.profile().get(1));
            var candidates = new ArrayList<Term>();
            for (int depth : depths) for (var a : head == null ? values.stream().limit(5).toList() : List.of(head))
                for (var b : tail == null ? values.stream().limit(5).toList() : List.of(tail)) {
                    if (depth < 0 || depth > 7 || !meter.tick()) continue;
                    Term value = new Constructor(T,0,List.of(a));
                    for (int k = 0; k < depth; k++) value = new Constructor(T,1,List.of(value,b));
                    candidates.add(value);
                }
            byHole.add(candidates);
        }
        compose(byHole, 0, new ArrayList<>(), result);
        return result;
    }

    private static void compose(List<List<Term>> options, int index, List<Term> path, List<List<Term>> output) {
        if (output.size() >= 128) return;
        if (index == options.size()) { output.add(List.copyOf(path)); return; }
        for (var t : options.get(index)) {
            path.add(t); compose(options, index + 1, path, output); path.removeLast();
            if (output.size() >= 128) break;
        }
    }

    private static void flatten(Proposition p, List<Equality> output) {
        if (p instanceof Atom a) output.add(a.equality());
        else if (p instanceof Both b) { flatten(b.left(), output); flatten(b.right(), output); }
    }

    private static void insertObservation(Map<Integer,Term> output, Term lhs, Term rhs, int slot) {
        if (lhs instanceof Apply a && a.args().equals(List.of(new Variable(slot))) && !contains(rhs, new Variable(slot)))
            output.putIfAbsent(a.function(), rhs);
    }

    private static Term peel(Term value, int count) {
        for (int i = 0; i < count; i++) {
            if (!(value instanceof Constructor c) || c.sort() != U || c.ordinal() != 1) return null;
            value = c.args().getFirst();
        }
        return value;
    }

    private static int numeral(Term term) {
        if (!(term instanceof Constructor c) || c.sort() != U) return -1_000;
        return c.ordinal() == 0 ? 0 : 1 + numeral(c.args().getFirst());
    }

    private static void collect(Proposition p, java.util.Set<Term> leaves) {
        var eqs = new ArrayList<Equality>();
        flatten(open(p).residual(), eqs);
        for (var e : eqs) for (var t : List.of(e.left(), e.right()))
            if (!contains(t, new Variable(3)) && !contains(t, new Variable(4))) leaves.add(t);
    }

    static Attempt solve(Goal goal, Factory013.Basis basis, String arm, List<String> history, Function<int[],float[]> neural,
                         List<Term> oracle, int work, int attempts, long millis, long seed) {
        long start = System.nanoTime();
        var meter = new Meter(work, attempts, millis);
        var context = new Context(basis.declarations());
        var open = open(goal.proposition());
        var partial = new ArrayList<Part>();
        var finalTerms = new ArrayList<Term>();
        Certificate proof = null;
        var tested = new HashSet<List<Term>>();
        if (arm.startsWith("oracle")) {
            if (oracle != null && !oracle.isEmpty()) {
                proof = trial(goal, context, oracle, partial, tested, meter);
                finalTerms.addAll(oracle);
            }
        } else {
            if (arm.equals("optimized") || arm.equals("hybrid")) {
                for (var values : proposals(goal, open, meter, true)) {
                    if (arm.equals("hybrid") && meter.candidates >= Math.max(1, attempts / 2)) break;
                    proof = trial(goal, context, values, partial, tested, meter);
                    if (proof != null) { finalTerms.addAll(values); break; }
                }
            }
            if (proof == null) {
                var sequence = prompt(goal, history).stream().mapToInt(WORDS::indexOf).toArray();
                var rng = new Random(seed);
                var queue = new PriorityQueue<Prefix>(Comparator.comparingDouble(Prefix::score).reversed().thenComparing(p -> p.words().toString()));
                if (!open.holes().isEmpty()) queue.add(new Prefix(List.of(),open.holes(),0));
                while (!queue.isEmpty() && meter.candidates < attempts && meter.tick()) {
                    var head = queue.remove();
                    if (head.todo().isEmpty()) {
                        var term = decode(open, head.words());
                        proof = trial(goal, context, term, partial, tested, meter);
                        if (proof != null) { finalTerms.addAll(term); break; }
                        continue;
                    }
                    if (head.words().size() + head.todo().size() > 28 || sequence.length + head.words().size() >= Words012.LIMIT) continue;
                    var options = options(open, head.todo().getFirst());
                    float[] logits = null;
                    if (neural != null && !arm.equals("optimized") && !arm.equals("enumeration") && !arm.equals("random") && options.size() > 1) {
                        var prefix = Arrays.copyOf(sequence, sequence.length + head.words().size());
                        for (int i = 0; i < head.words().size(); i++) prefix[sequence.length + i] = WORDS.indexOf(head.words().get(i));
                        logits = neural.apply(prefix);
                        meter.calls++;
                    }
                    double max = Double.NEGATIVE_INFINITY, sum = 0;
                    if (logits != null) {
                        for (var op : options) max = Math.max(max, logits[WORDS.indexOf(op.word())]);
                        for (var op : options) sum += Math.exp(logits[WORDS.indexOf(op.word())] - max);
                    }
                    for (var op : options) {
                        var pending = transition(head, op);
                        if (head.words().size() + 1 + pending.size() > 28 || !meter.tick()) continue;
                        var words = new ArrayList<>(head.words());
                        words.add(op.word());
                        double score = logits == null ? -words.size() - pending.size() + (arm.equals("random") ? rng.nextDouble() : 0) :
                            head.score() + logits[WORDS.indexOf(op.word())] - max - Math.log(sum) - .025;
                        queue.add(new Prefix(List.copyOf(words), pending, score));
                    }
                }
                if (meter.candidates >= attempts && proof == null) meter.exhausted = true;
            }
        }
        return new Attempt(proof, finalTerms, partial.stream().distinct().limit(24).toList(), meter, System.nanoTime() - start);
    }

    private static Certificate trial(Goal goal, Context context, List<Term> term, List<Part> partial, HashSet<List<Term>> seen, Meter meter) {
        if (!seen.add(term) || !meter.attempt()) return null;
        var checked = new ArrayList<Part>();
        var result = close(goal, term, context, checked, meter);
        partial.addAll(checked);
        meter.proposals.add(new Proposal(term, checked.stream().map(Part::proposition).distinct().toList(), result != null));
        return result;
    }

    static LeanVerifier.Declaration nativeDeclaration(int id, Proposition p, Certificate proof) {
        return Factory012.lean(new Concept.Proposal(id, new Theorem(p, proof), List.of()), null);
    }

    static void require(LeanVerifier.Decision receipt) {
        if (receipt == null || receipt.status() != LeanVerifier.Status.VERIFIED || !receipt.axioms().isEmpty() || !receipt.forbidden().isEmpty())
            throw new IllegalStateException("Independent certificate did not qualify");
    }

    public static String assess(Path run, String part, String arm, Function<int[],float[]> model) throws Exception {
        return assessAt(run, part, arm, arm, model);
    }

    public static String assessAt(Path run, String part, String arm, String tag, Function<int[],float[]> model) throws Exception {
        Study017.registration();
        if (!ARMS.contains(arm) || !List.of("validate","evaluate","unplanted").contains(part) || !tag.matches("[a-z0-9-]+"))
            throw new IllegalArgumentException("Unregistered construction assessment");
        var archive = run.resolve("holes");
        var index = Study017.read(archive.resolve("registration.json")).required("cohorts");
        var path = archive.resolve(part + "-goals.json");
        Factory012.check(path, index.required(part + "Goals").asText());
        var tasks = JsonFiles.JSON.readValue(path.toFile(), Goal[].class);
        var dockets = new TreeMap<String,List<Goal>>();
        for (var wanted : tasks) dockets.computeIfAbsent(wanted.lineage(), k -> new ArrayList<>()).add(wanted);
        var teachers = new HashMap<String,List<Term>>();
        if (arm.startsWith("oracle") && !part.equals("unplanted")) {
            var reference = archive.resolve(part + "-teacher.json");
            Factory012.check(reference, index.required(part + "Teachers").asText());
            for (var t : JsonFiles.JSON.readValue(reference.toFile(), Teacher[].class)) teachers.put(t.goal().id(), t.term());
        }
        var output = Files.createDirectories(archive.resolve(part + "-" + tag));
        var all = new ArrayList<Outcome>();
        var verifier = ObservationStudy.verifier();
        for (var group : dockets.entrySet()) {
            var folder = Files.createDirectories(output.resolve(group.getKey()));
            var ledger = folder.resolve("outcomes.json");
            if (Files.exists(ledger)) {
                var prior = JsonFiles.JSON.readValue(ledger.toFile(), Outcome[].class);
                for (var row : prior) if (!row.source().isEmpty()) Factory012.check(run.resolve(row.source()), row.digest());
                all.addAll(List.of(prior));
                continue;
            }
            var basis = world(group.getValue().getFirst().profile());
            var nativeProofs = new ArrayList<LeanVerifier.Declaration>();
            var attempts = new ArrayList<Attempt>();
            for (int i = 0; i < group.getValue().size(); i++) {
                var goal = group.getValue().get(i);
                boolean extended = arm.equals("oracle-extended");
                var searchArm = extended ? "optimized" : arm;
                var result = solve(goal, basis, searchArm, List.of(), model, teachers.get(goal.id()), extended ? 20_800 : 2600,
                    extended ? 1024 : 128, extended ? 5400 : 1800, Long.parseUnsignedLong(goal.id().substring(0,15),16));
                if (result.proof() != null) nativeProofs.add(nativeDeclaration(1_712_000+i, goal.proposition(), result.proof()));
                attempts.add(result);
            }
            var nativeFolder = folder.resolve("native");
            var checked = nativeProofs.isEmpty() ? null : Native015.check(verifier, nativeFolder,
                basis.declarations().stream().map(p -> Factory012.lean(p, null)).toList(), nativeProofs, 90_000);
            var records = new ArrayList<Outcome>();
            for (int i = 0; i < attempts.size(); i++) {
                var result = attempts.get(i);
                var goal = group.getValue().get(i);
                if (result.proof() != null) require(checked.roots().get("Genesis.c" + (1_712_000+i)));
                records.add(new Outcome(goal.id(), goal.lineage(), goal.kind(), arm, goal.unplanted(),
                    result.proof() != null ? "VERIFIED" : result.meter().exhausted ? "RESOURCE_CENSORED" : "UNRESOLVED",
                    result.meter().calls, result.meter().work, result.meter().candidates, result.wall(), result.terms(),
                    result.terms().stream().anyMatch(t -> mentioned(goal.proposition(), t)),
                    result.proof() == null ? "" : run.relativize(nativeFolder.resolve("Candidate.lean")).toString(),
                    result.proof() == null ? "" : checked.batch().sourceSha256(),
                    result.proof() == null ? 0 : checked.batch().verifierNanos(),
                    result.partial().stream().map(Part::proposition).toList(), List.copyOf(result.meter().proposals)));
            }
            Storage015.commit(ledger, records);
            all.addAll(records);
        }
        Storage015.commit(output.resolve("outcomes.json"), all);
        return output.resolve("outcomes.json").toString();
    }

    private Holes017() {}
}
