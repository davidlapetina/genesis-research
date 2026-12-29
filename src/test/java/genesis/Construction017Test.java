package genesis;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static genesis.Constructive.*;
import static genesis.ProofProgram09.atom;
import static genesis.Typed.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

final class Construction017Test {
    @TempDir Path temp;

    @Test void constructsAndAuditsAnEqualityBridge() throws Exception {
        Term a=new Variable(0), b=new Variable(1), c=new Variable(2);
        var goal=Constructive.close(List.of(U,U,U),new Implies(atom(a,b),new Implies(atom(b,c),atom(a,c))));
        var prompt=Words012.context("mixed",List.of(0,1,0,0),goal);
        var objective=new Holes017.Goal("bridge","regression","bridge",List.of(0,1,0,0),goal,prompt,false);
        var basis=Holes017.world(objective.profile());
        var result=Plans017.construct(objective,basis,List.of(),null,new Holes017.Meter(2600,128,1800));
        assertNotNull(result.certificate());
        assertTrue(result.proposals().stream().anyMatch(Holes017.Proposal::complete));
        var root=Holes017.nativeDeclaration(1_740_000,goal,result.certificate());
        var checked=Native015.check(ObservationStudy.verifier(),temp.resolve("native"),basis.declarations().stream()
            .map(p -> Factory012.lean(p,null)).toList(),List.of(root),90_000);
        Holes017.require(checked.roots().get(root.name()));
    }

    @Test void rejectsAnOutOfScopeConstructionAndAcceptsACompositeWitness() {
        var scope=Holes017.world(List.of(0,1,0,0));
        var witness=new Constructor(Holes017.T,1,List.of(new Constructor(Holes017.T,0,List.of(ProofProgram09.zero())),ProofProgram09.zero()));
        var atom=atom(new Apply(Holes017.F2,List.of(new Variable(0))),ProofProgram09.succ(ProofProgram09.zero()));
        var proposition=new Some(Holes017.T,atom);
        var task=new Holes017.Goal("fixture","regression","witness",scope.profile(),proposition,
            Words012.context("mixed",scope.profile(),proposition),false);
        var context=new Context(scope.declarations());
        assertNull(Holes017.close(task,List.of(new Variable(99)),context,new ArrayList<>(),new Holes017.Meter(100,16,1800)));
        assertNotNull(Holes017.close(task,List.of(witness),context,new ArrayList<>(),new Holes017.Meter(100,16,1800)));
    }

    @Test void reopensAnIdenticalProjectAndKeepsPausedWorkImmutable() throws Exception {
        var archive = Path.of("runs/v016-amplification/million-dataset.json");
        assumeTrue(Files.isRegularFile(archive), "Requires the authenticated v0.16 historical dataset manifest");
        var goal = new Lab017.Request("SOME_T EQ MF2 V0 U1 U0", "observers", List.of(0,1,0,0),
            new Lab017.Budget(2,2600,128,1800,90_000), "directed", 172103);
        var id = Lab017.submit(temp,goal);
        assertEquals(id,Lab017.submit(temp,goal));
        Lab017.pause(temp,id,true);
        assertNull(Lab017.advance(temp,id,null));
        assertTrue(Lab017.events(temp,id).isEmpty());
        Lab017.pause(temp,id,false);
        assertEquals("VERIFIED",Lab017.advance(temp,id,null).status());
        assertEquals(1,Lab017.events(temp,id).size());
        assertEquals("VERIFIED",Lab017.advance(temp,id,null).status());
        assertEquals(1,Lab017.events(temp,id).size());
    }
}
