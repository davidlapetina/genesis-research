package genesis;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Territory018.*;
import static org.junit.jupiter.api.Assertions.*;

final class Landmark024Test {
    @TempDir Path temp;

    @Test void refusesCircularObligationsBeforeProofExecution() {
        var spec=Territory018.spec("arithmetic");
        var a=new Goal(List.of(Sort.U),null,List.of(),new Eq(t("x0"),t("x0")));
        var b=new Goal(List.of(Sort.U),null,List.of(),new Eq(t("plus",t("U.z"),t("x0")),t("x0")));
        var nodes=List.of(new LandmarkGraph024.Node("a",a,List.of(new LandmarkGraph024.Plan("depends",List.of("b")))),
            new LandmarkGraph024.Node("b",b,List.of(new LandmarkGraph024.Plan("depends",List.of("a")))));
        assertThrows(IllegalArgumentException.class,()->LandmarkGraph024.execute(temp,spec,nodes,"a",null,Long.MAX_VALUE,true));
    }

    @Test void recoversThroughAnAlternativeAndProvidesIndependentAudit() throws Exception {
        var spec=Territory018.spec("arithmetic");
        var a=new Goal(List.of(Sort.U),null,List.of(),new Eq(t("plus",t("U.z"),t("x0")),t("x0")));
        var b=new Goal(List.of(Sort.U),null,List.of(),new Eq(t("U.s",t("x0")),t("x0")));
        var nodes=List.of(new LandmarkGraph024.Node("a",a,List.of(
            new LandmarkGraph024.Plan("blocked",List.of("b")),new LandmarkGraph024.Plan("independent",List.of()))),
            new LandmarkGraph024.Node("b",b,List.of(new LandmarkGraph024.Plan("test-obligation",List.of()))));
        var verified=LandmarkGraph024.execute(temp,spec,nodes,"a",ObservationStudy.verifier(),LandmarkForensics024.deadline(),true);
        assertEquals("VERIFIED",verified.status());
        assertTrue(verified.events().stream().anyMatch(e->e.outcome().equals("PREREQUISITE_UNRESOLVED")));
        var result=verified.root();
        assertEquals(LeanVerifier.Status.VERIFIED,result.declaration().recorded().status());
        Factory012.check(Path.of(result.source()),result.digest());
    }
}
