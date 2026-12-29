package genesis;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.AgentEnvironment021.*;
import static genesis.Territory018.*;
import static org.junit.jupiter.api.Assertions.*;

final class Agent021Test {
    @TempDir Path home;

    @Test void checkpointRestoresTheWholePendingInductionTree() throws Exception {
        var world=ProofFirst021.make(ProofFirst021.world("fixture","unary",219109));
        var goal=world.recipes().getFirst().goal();
        var agent=new AgentEnvironment021(world.spec(),goal,List.of());
        var root=agent.checkpoint();
        assertTrue(agent.step(Action.simple(Kind.INDUCT,0)).admitted());
        var split=agent.checkpoint();
        assertEquals(2,split.pending().size());
        assertTrue(agent.step(Action.simple(Kind.NORMALIZE,0)).admitted());
        var later=agent.checkpoint();
        assertEquals(1,later.pending().size());
        agent.restore(split);
        assertEquals(2,agent.observe().pending().size());
        assertTrue(agent.step(Action.simple(Kind.NORMALIZE,0)).admitted());
        assertEquals(later,agent.checkpoint());
        assertTrue(agent.step(Action.simple(Kind.NORMALIZE,0)).complete());
        assertEquals(LeanVerifier.Status.VERIFIED,agent.verify(home,ObservationStudy.verifier(),"agentRegression").decision().status());
        agent.restore(root);
        assertEquals(goal.conclusion(),agent.focus().equation());
    }

    @Test void witnessTypingAndMultiPremiseCompositionAreIndependent() throws Exception {
        var program=ProofFirst021.make(ProofFirst021.world("fixture","list-fold",219181));
        var spec=program.spec();
        var goal=new Goal(List.of(Sort.U),Sort.U,List.of(),new Eq(t("w"),t("U.s",t("x0"))));
        var env=new AgentEnvironment021(spec,goal,List.of());
        assertFalse(env.step(new Action(Kind.WITNESS,0,t("Seq.nil"),null)).admitted());
        assertTrue(env.step(new Action(Kind.WITNESS,0,t("U.s",t("x0")),null)).admitted());
        assertTrue(env.step(Action.simple(Kind.NORMALIZE,0)).complete());
        var verifier=ObservationStudy.verifier();
        assertEquals(LeanVerifier.Status.VERIFIED,env.verify(home,verifier,"witnessRegression").decision().status());
        var composition=program.recipes().getLast();
        var premise=new AgentEnvironment021(spec,composition.goal(),List.of());
        assertTrue(premise.step(new Action(Kind.BRIDGE,0,composition.bridge(),null)).admitted());
        assertTrue(premise.step(Action.simple(Kind.THEOREM,0)).admitted());
        assertTrue(premise.step(Action.simple(Kind.THEOREM,1)).complete());
        assertEquals(LeanVerifier.Status.VERIFIED,premise.verify(home,verifier,"premiseRegression").decision().status());
    }
}
