package genesis.learning;

import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.util.function.Function;

/** Exposes only frozen local Genesis weights to the laboratory. */
public final class LabLaunch017 {
    public static void main(String[] args) throws Exception {
        var run = Path.of(args[0]).toRealPath();
        var vocabulary = Fit017.vocabulary(Data.read(run.resolve("dataset.json")));
        var original = Fit017.start();
        var dir = run.resolve("constructor");
        var selected = Data.JSON.readValue(dir.resolve("selected.json").toFile(), Learn017.Point.class);
        var checkpoint = dir.resolve(selected.file());
        Data.require(Data.sha(checkpoint).equals(selected.hash()),"Lab weights changed");
        try (var trained = Fit014.model(vocabulary.size(),checkpoint); var pred = trained.prediction()) {
            Function<int[],float[]> policy = pred::next;
            if (args[1].equals("serve")) {
                invoke("genesis.LabServer017","serve",new Class<?>[]{Path.class,int.class,Function.class},
                    run.getParent().resolve("v017-laboratory-live"),Integer.parseInt(args[2]),policy);
            } else if (args[1].equals("compare")) {
                try (var frozen = Fit014.model(vocabulary.size(),original); var historic = frozen.prediction()) {
                    invoke("genesis.LabStudy017","compare",new Class<?>[]{Path.class,Function.class,Function.class},
                        run,(Function<int[],float[]>)historic::next,policy);
                }
            } else if (args[1].equals("challenge")) {
                invoke("genesis.Challenges017","run",new Class<?>[]{Path.class,Function.class},run,policy);
            } else if (args[1].equals("strongest")) {
                invoke("genesis.LabStudy017","strongest",new Class<?>[]{Path.class},run);
            } else throw new IllegalArgumentException("Expected serve, compare or challenge");
        }
    }

    private static void invoke(String klass,String method,Class<?>[] sig,Object... args) throws Exception {
        try {
            Class.forName(klass).getMethod(method,sig).invoke(null,args);
            if (method.equals("serve")) new java.util.concurrent.CountDownLatch(1).await();
        } catch (InvocationTargetException problem) {
            if (problem.getCause() instanceof Exception error) throw error;
            throw problem;
        }
    }

    private LabLaunch017() {}
}
