package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class Theory018Test {
    @TempDir Path home;

    @Test void restrictedLeanIsTypedAndDoesNotPassThroughCommands() {
        var spec=Territory018.spec("lists");
        var a=Theory018.parse(spec,"∀ (a : Seq), (a = Seq.nil) → cat a Seq.nil = a");
        var b=Theory018.parse(spec,"forall (v : Seq), (v = Seq.nil) -> cat v Seq.nil = v");
        assertEquals(a,b);
        assertThrows(IllegalArgumentException.class,()->Theory018.parse(spec,"∀ (a : Seq), cat a U.z = a"));
        assertThrows(IllegalArgumentException.class,()->Theory018.parse(spec,"U.z = U.z\nset_option maxHeartbeats 0"));
        assertThrows(IllegalArgumentException.class,()->Theory018.parse(spec,"∀ (a : Seq), a = x0"));
    }

    @Test void certifiesInductionAndConstructsAnIndependentCounterproof() throws Exception {
        var verifier=ObservationStudy.verifier();
        var math=Territory018.spec("arithmetic");
        var goal=Theory018.parse(math,"∀ (a : U), plus a U.z = a");
        var memory=new ArrayList<Theory018.Fact>();
        var docket=home.resolve("proof");
        var proved=Theory018.research(math,goal,docket,verifier,memory,"direct",false,180113);
        assertEquals("PROVED",proved.status(),proved.toString());
        assertEquals(proved,Theory018.research(math,goal,docket,verifier,memory,"direct",false,180113));
        var falseGoal=Theory018.parse(math,"∀ (a : U), U.s a = a");
        var refutation=Theory018.research(math,falseGoal,home.resolve("refutation"),verifier,memory,"direct",false,180113);
        assertEquals("REFUTED",refutation.status(),refutation.toString());
        assertTrue(refutation.attempts().stream().anyMatch(a->a.role().equals("skeptic") && a.status().equals("VERIFIED")));
        assertTrue(memory.isEmpty());
    }

    @Test void qualifiesDefinitionsAndSeparatesExternalWork() throws Exception {
        var verifier=ObservationStudy.verifier();
        for(String territory:Territory018.NAMES) {
            var spec=Territory018.spec(territory);
            var result=Native015.check(verifier,home.resolve(territory),spec.basis(),List.of(),10000);
            assertEquals(spec.basis().size(),result.roots().size());
        }
        var outside=Campaign018.prepare(home,"logic","∃ a : U, plus a U.z = U.z",null);
        assertTrue(outside.startsWith("external/"));
        var result=Campaign018.solve(home,outside);
        assertEquals("PROVED",result.status(),result.toString());
        assertFalse(Files.exists(home.resolve("endogenous")));
    }
}
