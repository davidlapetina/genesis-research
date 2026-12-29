package genesis.learning;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/** Supervised constructor adaptation with proof-level validation and immutable selections. */
public final class Learn017 {
    record Point(int step, int successes, int count, int distinct, long proofTokens, long nanos, String file, String hash) {}

    public static void main(String[] args) throws Exception {
        var run = Path.of(args[0]).toRealPath();
        var out = Files.createDirectories(run.resolve("constructor"));
        var vocab = Fit017.vocabulary(Data.read(run.resolve("dataset.json")));
        var inherited = Fit017.start();
        if (args.length == 1) {
            fit(run, out, vocab, inherited);
            return;
        }
        String part = args[1], arm = args[2];
        var checkpoint = inherited;
        if (arm.equals("trained") || arm.equals("hybrid")) {
            var chosen = Data.JSON.readValue(out.resolve("selected.json").toFile(), Point.class);
            checkpoint = out.resolve(chosen.file());
            Data.require(Data.sha(checkpoint).equals(chosen.hash()), "Constructor checkpoint changed");
        }
        try (var model = Fit014.model(vocab.size(), checkpoint); var prediction = model.prediction()) {
            evaluate(run, part, arm, arm, prediction);
        }
    }

    private static void fit(Path run, Path out, List<String> vocab, Path inherited) throws Exception {
        var archive = run.resolve("holes");
        var index = Data.read(archive.resolve("registration.json"));
        Data.require(index.required("protocol").asText().equals(Fit017.PROTOCOL), "Uncommitted infilling data");
        var source = archive.resolve("train-teacher.json");
        Data.require(Data.sha(source).equals(index.required("cohorts").required("trainTeachers").asText()), "Uncommitted teacher data");
        var examples = new ArrayList<Transformer012.Example>();
        var mechanisms = new HashSet<String>();
        var lineages = new HashSet<String>();
        var checked = new HashSet<String>();
        for (var teacher : Data.read(source)) {
            var goal = teacher.required("goal");
            var artifact = teacher.required("source").asText();
            if (checked.add(artifact))
                Data.require(Data.sha(run.resolve(artifact)).equals(teacher.required("digest").asText()), "Teacher Lean source changed");
            var all = new ArrayList<Integer>();
            goal.required("context").forEach(w -> all.add(vocab.indexOf(w.asText())));
            all.add(vocab.indexOf("N9"));
            int proofStart = all.size();
            teacher.required("tokens").forEach(w -> all.add(vocab.indexOf(w.asText())));
            Data.require(all.size() <= Transformer012.CAP && all.stream().allMatch(i -> i >= 0), "Invalid typed infilling encoding");
            String kind = goal.required("kind").asText();
            mechanisms.add(kind);
            lineages.add(goal.required("lineage").asText());
            examples.add(new Transformer012.Example(all.stream().mapToInt(Integer::intValue).toArray(), proofStart,
                "construction", kind, 0, goal.required("id").asText()));
        }
        boolean qualified = examples.size() >= 256 && lineages.size() >= 8 && mechanisms.size() >= 2;
        Fit014.save(out.resolve("qualification.json"), Map.of("qualified", qualified, "roots", examples.size(),
            "lineages", lineages.size(), "mechanisms", mechanisms, "teacherDigest", Data.sha(source)));
        if (!qualified || Files.exists(out.resolve("selected.json"))) return;
        var rng = new Random(171103);
        var order = new ArrayList<>(examples);
        Collections.shuffle(order, rng);
        var history = new ArrayList<Point>();
        var seen = new HashSet<String>();
        int cursor = 0;
        long proofTokens = 0, start = System.nanoTime();
        try (var model = Fit014.model(vocab.size(), inherited)) {
            for (int step = 0; step <= 768; step++) {
                if (step % 192 == 0) {
                    var path = out.resolve("step-" + step + ".weights");
                    if (Files.exists(path)) {
                        var replay = Files.createTempDirectory(out, "replay-").resolve("weights.bin");
                        model.save(replay);
                        Data.require(Data.sha(path).equals(Data.sha(replay)), "Constructor replay drift");
                    } else model.save(path);
                    String result;
                    try (var pred = model.prediction()) { result = evaluate(run, "validate", "trained", "step-" + step, pred); }
                    var rows = Data.read(Path.of(result));
                    int success = (int)rows.valueStream().filter(r -> r.required("status").asText().equals("VERIFIED")).count();
                    var point = new Point(step, success, rows.size(), seen.size(), proofTokens, System.nanoTime() - start,
                        path.getFileName().toString(), Data.sha(path));
                    history.add(point);
                    Fit014.save(out.resolve("progress.json"), history);
                    System.out.printf("%d updates, %d/%d verified on validation%n", step, success, rows.size());
                }
                if (step == 768) break;
                var batch = new ArrayList<Transformer012.Example>();
                for (int i = 0; i < 8; i++) {
                    if (cursor == order.size()) { Collections.shuffle(order, rng); cursor = 0; }
                    var ex = order.get(cursor++);
                    seen.add(ex.id());
                    proofTokens += ex.sequence().length - ex.proofStart();
                    batch.add(ex);
                }
                Data.require(Float.isFinite(model.trainProofTargets(batch)), "Nonfinite infilling update");
            }
        }
        var best = history.stream().max(Comparator.<Point>comparingInt(Point::successes).thenComparingInt(p -> -p.step())).orElseThrow();
        Fit014.save(out.resolve("selected.json"), best);
    }

    private static String evaluate(Path run, String part, String arm, String tag, Transformer012.Prediction pred) throws Exception {
        try {
            var method = Class.forName("genesis.Holes017").getMethod("assessAt", Path.class, String.class, String.class, String.class, Function.class);
            return (String)method.invoke(null, run, part, arm, tag, (Function<int[],float[]>)pred::next);
        } catch (InvocationTargetException problem) {
            if (problem.getCause() instanceof Exception error) throw error;
            throw problem;
        }
    }

    private Learn017() {}
}
