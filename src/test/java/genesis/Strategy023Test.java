package genesis;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.StrategyLanguage023.*;
import static genesis.Territory018.*;
import static org.junit.jupiter.api.Assertions.*;

final class Strategy023Test {
    @TempDir Path temp;

    @Test void restoringFailedBranchDoesNotDiscardTheNativeVerificationRequirement() throws Exception {
        var spec=Territory018.spec("arithmetic");
        var goal=new Goal(List.of(Sort.U),null,List.of(),new Eq(t("x0"),t("x0")));
        var bad=op(Code.THEN,0,op(Code.INDUCT,0),op(Code.THEOREM,0));
        var strategy=op(Code.CHOICE,0,bad,op(Code.NORMALIZE,0));
        var result=execute(strategy,spec,goal,List.of(),Map.of(),temp,ObservationStudy.verifier(),5000);
        assertEquals("VERIFIED",result.status());
        assertEquals(List.of(AgentEnvironment021.Kind.INDUCT,AgentEnvironment021.Kind.NORMALIZE),
            result.actions().stream().map(event->event.action().kind()).toList());
        assertEquals(LeanVerifier.Status.VERIFIED,result.audit().decision().status());
        Factory012.check(Path.of(result.certificate()),result.audit().sourceSha256());
    }

    @Test void typedProgramCallsRespectLibraryWithholding() throws Exception {
        var spec=Territory018.spec("arithmetic");
        var goal=new Goal(List.of(Sort.U),null,List.of(),new Eq(t("x0"),t("x0")));
        var target=op(Code.NORMALIZE,0);
        var strategy=call(target);
        var verifier=ObservationStudy.verifier();
        var with=execute(strategy,spec,goal,List.of(),Map.of(target.id(),target),temp.resolve("with"),verifier,5000);
        var without=execute(strategy,spec,goal,List.of(),Map.of(),temp.resolve("without"),verifier,5000);
        assertEquals(List.of(target.id()),with.calls());
        assertEquals("VERIFIED",with.status());
        assertEquals("UNRESOLVED",without.status());
        assertNull(without.audit());
        assertThrows(IllegalArgumentException.class,()->op(Code.WHEN,4,op(Code.STOP,0),op(Code.STOP,0)));
    }
}
