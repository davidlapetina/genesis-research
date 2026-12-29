package genesis;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static genesis.Typed.*;

/** Frozen v0.6.6 control. The original unconditional grammar and checkpoint receive the same verified corpus. */
final class FrozenLemmaProposals {
    static ObstacleLemma.Stream generate(Context context, long seed, Path learner, Path directory, long deadline, int cap)
            throws IOException {
        var old = Path.of("runs/v066-confirmation");
        var weights = old.resolve("final/updated/decoder.weights");
        var lock = JsonFiles.JSON.readTree(old.resolve("final/evaluation-lock.json").toFile());
        if (learner == null || !Curriculum.sha(learner).equals(lock.required(old.resolve("final/learner.jar").toString()).asText())
            || !Curriculum.sha(weights).equals(lock.required(weights.toString()).asText())) {
            throw new IOException("Frozen checkpoint or runtime changed");
        }
        var result = new ArrayList<ObstacleLemma.Proposal>();
        var random = new Random(seed);
        try (var decoder = new GenerativeStudy.Server(learner, weights, directory.resolve("decoder.log"))) {
            for (int i = 0; i < cap && !LemmaFeasibility.spent(deadline); i++) {
                var grammar = new GenerativeGrammar(context, LemmaFeasibility.GENERATION);
                while (!grammar.complete() && !LemmaFeasibility.spent(deadline)) {
                    var input = grammar.input();
                    var legal = input.legal();
                    grammar.advance(legal.length == 1 ? legal[0] : decoder.choose(input, random.nextDouble()));
                }
                if (grammar.complete()) result.add(new ObstacleLemma.Proposal("frozen-unconditional", grammar.statement()));
            }
        }
        return new ObstacleLemma.Stream(List.copyOf(result), result.size());
    }

    private FrozenLemmaProposals() {}
}
