package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class Factory020Test {
    @TempDir Path home;

    @Test void newSymbolsAndQuantifiersRoundTripThroughTheRepairGrammar() {
        var spec=World020.spec("lists",0);
        var goal=Theory018.parse(spec,"∀ (a : Seq) (b : Seq), (a = b) → lineageOp a Seq.nil = lineageOp b Seq.nil");
        var tokens=RepairCodec020.lemma(spec,goal);
        assertEquals(goal,RepairCodec020.decode(spec,tokens).lemma());
        var invalid=new ArrayList<>(tokens);
        invalid.set(invalid.size()-2,39);
        assertThrows(IllegalArgumentException.class,()->RepairCodec020.decode(spec,invalid));
        assertEquals("REVERSE_INDUCTION",RepairCodec020.decode(spec,List.of(RepairCodec020.STRATEGY,RepairCodec020.END)).kind());
    }

    @Test void externalKnowledgeRetentionIsExplicitAndCanBeReused() throws Exception {
        var seed="∀ (a : U), plus a U.z = a";
        var first=Research020.submit(home,"arithmetic",seed,false);
        assertEquals("VERIFIED",first.proof().outcome());
        assertFalse(Files.exists(home.resolve("external/arithmetic-memory.json")));
        var persistent=Research020.submit(home,"arithmetic",seed,true);
        assertFalse(persistent.weightUpdates());
        assertTrue(Files.exists(home.resolve("external/arithmetic-memory.json")));
        var next=Research020.submit(home,"arithmetic","∀ (a : U), U.s (plus a U.z) = U.s a",true);
        assertEquals("VERIFIED",next.proof().outcome());
        assertFalse(next.proof().priorUsed().isEmpty());
    }

    @Test void factoryWorldsKeepDeclaredComputationsInsideThePinnedAudit() throws Exception {
        var verifier=ObservationStudy.verifier();
        for(var territory:Lineage019.TERRITORIES) {
            var spec=World020.spec(territory,2);
            var outcome=Native015.check(verifier,home.resolve(territory),spec.basis(),List.of(),4000);
            assertEquals(spec.basis().size(),outcome.roots().size());
            assertNotEquals(World020.world(territory,2).definitionHash(),World020.world(territory,3).definitionHash());
        }
    }
}
