package genesis;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.*;

/** Incremental proof-first corpus with post-generation exposure screening. */
public final class ProofCorpus091 {
    record Site(String role, long seed, int budget) {
        String directory() { return role + "-" + seed; }
    }

    record Position(int offset, ProofProgram09.Obligation focused, List<ProofProgram09.Obligation> pending,
                    String phase, Example legacy, Example structured) {}
    record Lesson(String site, int index, int level, String family, String key, boolean scoped, List<Position> positions) {}
    record Target(String site, RowRef ref) {}
    record RowRef(int index, int level, String family, String key, Proposition statement, String rendered) {
        RowRef(ProofCampaign09.Row row) {
            this(row.index(), row.level(), row.family(), row.key(), row.statement(), row.rendered());
        }
    }

    static final List<Site> PILOT = List.of(new Site("train", 91101, 35), new Site("train", 91103, 35));
    static final List<Site> EXTENSION = List.of(new Site("train", 91107, 55), new Site("train", 91109, 55),
        new Site("train", 91111, 55), new Site("train", 91121, 55));
    static final List<Site> VALIDATION = List.of(new Site("validation", 91201, 30), new Site("validation", 91207, 30));
    static final List<Site> FRESH = List.of(new Site("development", 91409, 60), new Site("unplanted", 91417, 12));
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: genesis.ProofCorpus091 RUN V09_ARCHIVE");
        Path run = Files.createDirectory(Path.of(args[0])).toAbsolutePath().normalize();
        Path archive = Path.of(args[1]).toRealPath();
        var verifier = ObservationStudy.verifier();
        JsonFiles.write(run.resolve("registration.json"), Map.of("protocol", Curriculum.sha(Path.of("V091_RESEARCH_PROTOCOL.md")),
            "archive", Curriculum.sha(archive.resolve("evidence.sha256")), "pilot", PILOT, "extension", EXTENSION,
            "validation", VALIDATION, "fresh", FRESH, "lean", verifier.binaryHash(), "core", verifier.coreHash()));
        new ProofCorpus091(run, archive, verifier).collect();
    }

    private final Path run;
    private final Path archive;
    private final LeanVerifier verifier;
    private final Set<String> seen = new HashSet<>();
    private final List<Lesson> scoped = new ArrayList<>();
    private final List<Lesson> archived = new ArrayList<>();
    private final List<Lesson> added = new ArrayList<>();
    private final List<Lesson> validation = new ArrayList<>();
    private final List<Target> validationTargets = new ArrayList<>();

    ProofCorpus091(Path run, Path archive, LeanVerifier verifier) {
        this.run = run;
        this.archive = archive;
        this.verifier = verifier;
    }

    void collect() throws Exception {
        loadArchive(true);
        var arithmetic = new TreeMap<String,Object>();
        for (var site : PILOT) collect(site);
        int levels = (int)added.stream().map(Lesson::level).distinct().count();
        var skeletons = new HashSet<List<String>>();
        for (var site : PILOT) {
            for (var row : ProofCampaign09.readRows(run.resolve(site.directory()))) {
                if (row.included()) skeletons.add(row.quality().skeleton());
            }
        }
        boolean expand = added.size() >= 30 && levels >= 4 && skeletons.size() >= 8;
        arithmetic.put("attempted", 70);
        arithmetic.put("newDistinct", added.size());
        arithmetic.put("levels", levels);
        arithmetic.put("skeletons", skeletons.size());
        arithmetic.put("expanded", expand);
        JsonFiles.write(run.resolve("pilot.json"), arithmetic);
        if (expand) for (var site : EXTENSION) collect(site);
        for (var site : VALIDATION) collect(site);

        var train = new ArrayList<Lesson>(archived);
        train.addAll(added);
        Collections.shuffle(train, new Random(91319));
        JsonFiles.write(run.resolve("train.json"), train);
        JsonFiles.write(run.resolve("scoped-training.json"), scoped);
        JsonFiles.write(run.resolve("validation.json"), validation);
        var panel = panel(validationTargets, 8);
        JsonFiles.write(run.resolve("validation-panel.json"), panel);
        JsonFiles.write(run.resolve("exposure.json"), new java.util.TreeSet<>(seen));
        var manifest = new TreeMap<String,Object>();
        manifest.put("archival", archived.size());
        manifest.put("new", added.size());
        manifest.put("train", train.size());
        manifest.put("scoped", scoped.size());
        manifest.put("validation", validation.size());
        manifest.put("validationPanel", panel.size());
        for (String file : List.of("train", "scoped-training", "validation", "validation-panel", "exposure")) {
            manifest.put(file + "Seal", Curriculum.sha(run.resolve(file + ".json")));
        }
        JsonFiles.write(run.resolve("collection.json"), manifest);
    }

    void fresh() throws Exception {
        var seal = JsonFiles.JSON.readTree(run.resolve("collection.json").toFile());
        if (!Curriculum.sha(run.resolve("exposure.json")).equals(seal.required("exposureSeal").asText())) {
            throw new IOException("Exposure seal changed");
        }
        seen.addAll(Arrays.asList(JsonFiles.JSON.readValue(run.resolve("exposure.json").toFile(), String[].class)));
        for (var site : FRESH) collect(site);
        var observed = new ArrayList<Target>();
        for (var site : FRESH) {
            var eligible = Arrays.stream(ProofCampaign09.readRows(run.resolve(site.directory()))).filter(ProofCampaign09.Row::included)
                .map(row -> new Target(site.directory(), new RowRef(row))).toList();
            observed.addAll(site.role().equals("development") ? panel(eligible, 18) : eligible);
        }
        JsonFiles.write(run.resolve("benchmark-panel.json"), observed);
    }

    private void loadArchive(boolean train) throws Exception {
        for (String role : List.of("train", "validation", "development", "unplanted")) {
            var folder = archive.resolve(role);
            var basis = basis(folder);
            for (var row : ProofCampaign09.readRows(folder)) {
                if (!row.included()) continue;
                String key = canonical(row.statement(), basis);
                if (seen.add(key) && train && role.equals("train")) {
                    var path = archive.resolve(row.certificate()).normalize();
                    require(path.startsWith(archive) && Curriculum.sha(path).equals(row.audit().sourceSha256())
                        && row.audit().decision().status() == LeanVerifier.Status.VERIFIED, "Archived teacher receipt changed");
                    archived.add(lesson("archive-train", row.index(), row.level(), row.family(), key,
                        row.statement(), row.program(), basis, false));
                }
            }
        }
    }

    private void collect(Site site) throws Exception {
        Path directory = Files.createDirectory(run.resolve(site.directory()));
        var world = ProofFirst09.world(site.seed());
        var basis = ProofCampaign09.createBasis(run, directory, verifier, world);
        var context = new ProofProgram09.Context(basis.concepts());
        var random = new Random(site.seed() ^ 0x9010L);
        var rows = new ArrayList<ProofCampaign09.Row>();
        for (int i = 0; i < site.budget(); i++) {
            if (site.role().equals("unplanted")) {
                var goal = ProofFirst09.unplanted(random);
                String key = canonical(goal, context);
                rows.add(new ProofCampaign09.Row(i, 0, "unplanted", key, goal, Constructive.lean(goal, 0, 0), List.of(),
                    null, null, "NONE", new ProofCampaign09.Quality(List.of(), List.of(), List.of(), 0),
                    "UNPLANTED", seen.add(key), null, null));
                continue;
            }

            var candidate = ProofFirst09.generate(random, world, 1 + i % 5);
            var goal = candidate.derivation().goal();
            var tokens = candidate.derivation().program();
            String key = canonical(goal, context);
            var checked = inspect(context, goal, tokens, false, false);
            require(checked.proof() != null, "Generator emitted invalid program at " + site + " / " + i);
            var quality = ProofCampaign09.quality(context, goal, checked.proof(), tokens, seen.contains(key));
            var output = directory.resolve("candidate-" + i);
            LeanVerifier.Outcome audit = null;
            String receipt = null;
            if (quality.useful()) {
                audit = ProofCampaign09.verify(basis, goal, checked.proof(), output, 4000);
                receipt = run.relativize(output.resolve("Candidate.lean")).toString();
            }
            boolean included = audit != null && audit.decision().status() == LeanVerifier.Status.VERIFIED;
            var row = new ProofCampaign09.Row(i, candidate.level(), candidate.family(), key, goal,
                Constructive.lean(goal, 0, 0), tokens, checked.proof(), candidate.witness(),
                ProofCampaign09.witnessClass(goal, candidate.witness()), quality,
                audit == null ? "SCREENED" : audit.decision().status().name(), included, audit, receipt);
            rows.add(row);
            JsonFiles.write(directory.resolve("row-" + i + ".json"), row);
            if (!included) continue;
            seen.add(key);
            if (site.role().equals("train")) {
                added.add(lesson(site.directory(), i, row.level(), row.family(), key, goal, tokens, context, false));
                if (added.size() % 9 == 0 && scoped.size() < 12) {
                    var cut = scoped(directory, i, row, context, basis);
                    if (cut != null) scoped.add(cut);
                }
            } else if (site.role().equals("validation")) {
                validation.add(lesson(site.directory(), i, row.level(), row.family(), key, goal, tokens, context, false));
                validationTargets.add(new Target(site.directory(), new RowRef(row)));
            }
        }
        JsonFiles.write(directory.resolve("rows.json"), rows);
        System.out.printf("%s: %d / %d%n", site.directory(), rows.stream().filter(ProofCampaign09.Row::included).count(), rows.size());
    }

    private Lesson scoped(Path dir, int index, ProofCampaign09.Row row, Context context, Corpus basis) throws Exception {
        var parsed = inspect(context, row.statement(), row.program(), false, true);
        for (var piece : parsed.scopedProofs()) {
            if (piece.start() == 0 || piece.end() - piece.start() < 4 || piece.scope().facts().isEmpty()) continue;
            var frame = piece.scope();
            if (!(frame.goal() instanceof Atom)) continue;
            var goal = frame.goal();
            for (int i = frame.facts().size() - 1; i >= 0; i--) goal = new Implies(frame.facts().get(i), goal);
            goal = Constructive.close(Collections.nCopies(frame.variables(), Typed.U), goal);
            var program = new ArrayList<>(Collections.nCopies(frame.variables(), Token.ALL));
            program.addAll(Collections.nCopies(frame.facts().size(), Token.ASSUME));
            program.addAll(row.program().subList(piece.start(), piece.end()));
            var key = canonical(goal, context);
            var rebuilt = inspect(context, goal, program, false, false);
            if (rebuilt.proof() == null || seen.contains(key) ||
                !ProofCampaign09.quality(context, goal, rebuilt.proof(), program, false).useful()) continue;
            var path = dir.resolve("scoped-" + index);
            var audit = ProofCampaign09.verify(basis, goal, rebuilt.proof(), path, 4000);
            JsonFiles.write(dir.resolve("scoped-" + index + ".json"), Map.of("parent", row.key(), "goal", goal, "program",
                program, "scope", frame, "audit", audit, "certificate", run.relativize(path.resolve("Candidate.lean")).toString()));
            if (audit.decision().status() == LeanVerifier.Status.VERIFIED) {
                seen.add(key);
                return lesson(dir.getFileName().toString(), index, row.level(), row.family(), key, goal, program, context, true);
            }
            break;
        }
        return null;
    }

    static Lesson lesson(String site, int index, int level, String family, String key, Proposition goal, List<Token> tokens,
                         Context context, boolean scoped) {
        var positions = new ArrayList<Position>();
        for (int offset = 0; offset < tokens.size(); offset++) {
            var prefix = tokens.subList(0, offset);
            var state = inspect(context, goal, prefix, true, false);
            if (!state.legal().contains(tokens.get(offset))) throw new IllegalStateException("Teacher prefix rejected");
            if (state.legal().size() < 2) continue;
            var legal = state.legal().stream().mapToInt(Enum::ordinal).toArray();
            int target = tokens.get(offset).ordinal();
            positions.add(new Position(offset, state.focused(), state.pending(), state.phase(),
                new Example(state.legacy(), legal, target), new Example(ProofState091.encode(context, state, prefix), legal, target)));
        }
        return new Lesson(site, index, level, family, key, scoped, List.copyOf(positions));
    }

    static Context basis(Path folder) throws IOException {
        return new Context(storedBasis(folder).entries().stream().map(TypedStudy.Admission::declaration).toList());
    }

    static ProofCampaign09.Basis storedBasis(Path folder) throws IOException {
        return JsonFiles.JSON.readValue(folder.resolve("basis.json").toFile(), ProofCampaign09.Basis.class);
    }

    static String canonical(Proposition goal, Context context) {
        int n = 0;
        var body = goal;
        while (body instanceof All universal) {
            body = universal.body();
            n++;
        }
        var permutations = new ArrayList<Integer>();
        for (int i = 0; i < n; i++) permutations.add(i);
        var keys = new ArrayList<String>();
        canonical(goal, context, permutations, 0, keys);
        return Collections.min(keys);
    }

    private static void canonical(Proposition goal, Context context, List<Integer> order, int index, List<String> keys) {
        if (index == order.size()) {
            var replacements = new java.util.HashMap<Integer,Typed.Term>();
            for (int i = 0; i < order.size(); i++) replacements.put(i, new Typed.Variable(order.get(i)));
            keys.add(ProofCampaign09.key(Constructive.rename(goal, replacements), context));
            return;
        }
        for (int i = index; i < order.size(); i++) {
            Collections.swap(order, index, i);
            canonical(goal, context, order, index + 1, keys);
            Collections.swap(order, index, i);
        }
    }

    private static List<Target> panel(List<Target> rows, int limit) {
        var selected = new ArrayList<Target>();
        for (int depth = 0; selected.size() < limit; depth++) {
            boolean found = false;
            for (int level = 1; level <= 5 && selected.size() < limit; level++) {
                int next = level;
                var group = rows.stream().filter(row -> row.ref().level() == next).toList();
                if (depth < group.size()) {
                    selected.add(group.get(depth));
                    found = true;
                }
            }
            if (!found) break;
        }
        return selected;
    }

    private static void require(boolean test, String message) throws IOException {
        if (!test) throw new IOException(message);
    }
}
