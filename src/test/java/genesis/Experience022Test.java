package genesis;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Territory018.*;
import static org.junit.jupiter.api.Assertions.*;

final class Experience022Test {
    @TempDir Path temp;

    @Test void boundedCheckoutRequiresAnIndependentAudit() throws Exception {
        var spec=Territory018.spec("arithmetic");
        var goal=new Goal(List.of(Sort.U),null,List.of(),new Eq(t("x0"),t("x0")));
        var verifier=ObservationStudy.verifier();
        var stopped=ExperienceSearch022.search(spec,goal,List.of(),"symbolic",null,temp.resolve("closed"),
            verifier,31,0,null);
        assertEquals("RESOURCE_CENSORED",stopped.status());
        assertTrue(stopped.audits().isEmpty());

        var completed=ExperienceSearch022.search(spec,goal,List.of(),"symbolic",null,temp.resolve("open"),
            verifier,31,5000,null);
        assertEquals("VERIFIED",completed.status());
        var audit=completed.audits().getLast();
        assertEquals(LeanVerifier.Status.VERIFIED,audit.decision().status());
        Factory012.check(Path.of(completed.certificates().getLast()),audit.sourceSha256());
    }

    @Test void rejectedForcedActionDoesNotInvokeAnotherRootStrategy() throws Exception {
        var spec=Territory018.spec("arithmetic");
        var goal=new Goal(List.of(Sort.U),null,List.of(),new Eq(t("x0"),t("x0")));
        var impossible=AgentEnvironment021.Action.simple(AgentEnvironment021.Kind.WITNESS,0);
        var result=ExperienceSearch022.search(spec,goal,List.of(),"symbolic",null,temp.resolve("forced"),
            null,31,1600,impossible);
        assertEquals("UNRESOLVED",result.status());
        assertEquals(1,result.visits().size());
        assertFalse(result.visits().getFirst().transition().admitted());
        assertEquals(result.visits().getFirst().before(),result.visits().getFirst().after());
        assertTrue(result.audits().isEmpty());
    }
}
