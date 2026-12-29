package genesis;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Constructive.*;
import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;

final class WitnessOracleTest {
    @TempDir Path output;

    @Test
    void explicitWitnessPassesLeanOnlyWhenItsObligationCloses() throws Exception {
        var zero=new Constructor(U,0,List.of());
        var next=new Constructor(U,1,List.of(zero));
        var goal=new Some(U,new Atom(new Equality(new Variable(0),zero)));
        var corpus=new Corpus(ObservationStudy.verifier());
        var invalid=WitnessOracle081.attempt(output.resolve("unclosed"),corpus.forkVerifiedPrefix(),goal,
            9861000,320,96,4000,WitnessOracle081.explicit(next));
        assertEquals("BOUNDED_UNRESOLVED",invalid.status());
        assertNull(invalid.audit());
        assertFalse(invalid.result().witnesses().getFirst().branchClosed());

        var check=WitnessOracle081.attempt(output.resolve("verified"),corpus.forkVerifiedPrefix(),goal,
            9861000,320,96,4000,WitnessOracle081.explicit(zero));
        assertTrue(check.checked(),check.status());
        assertTrue(check.audit().decision().axioms().isEmpty());
        assertTrue(check.result().witnesses().getFirst().branchClosed());
    }
}
